/*
 * The MIT License (MIT)
 *
 * Copyright (c) 2015-2026 Stephan Pauxberger
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in all
 * copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
 * SOFTWARE.
 */
'use strict';
// Related: #488. This local read-only resolver never publishes or creates release records.
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');
const {execFileSync, spawn} = require('node:child_process');
const {performance} = require('node:perf_hooks');
const {setTimeout: delay} = require('node:timers/promises');

const PENDING = 'published; public availability proof pending';
const CHANNELS = {
  portal: {project: 'plugin-consumer', task: 'verifyPublicPlugins', evidence: v => [
    `build/verification/public-plugins-${v}.txt`,
    ...['schema-plugin-consumer', 'model-plugin-consumer', 'groovy-convention-consumer']
      .map(p => `${p}/build/verification/plugin-marker.txt`)]},
  maven: {project: 'maven-consumer', task: 'verifyPublicMavenProduct',
    evidence: v => [`build/verification/public-maven-product-${v}.txt`]}
};

function options(args) {
  const result = {};
  const names = ['stage', 'version', 'commit', 'receipt', 'output', 'timeout-seconds', 'poll-seconds'];
  for (let i = 0; i < args.length; i += 2) {
    const key = args[i].slice(2);
    if (!args[i].startsWith('--') || !names.includes(key) || result[key] !== undefined || !args[i + 1])
      throw new Error('Supply each documented --option exactly once with a value. See RELEASING.md.');
    result[key] = args[i + 1];
  }
  if (names.some(n => result[n] === undefined)) throw new Error(`Required options: ${names.join(', ')}`);
  const pattern = result.stage === 'candidate' ? /^\d+\.\d+\.\d+-rc\.[1-9]\d*$/ : /^\d+\.\d+\.\d+$/;
  if (!['candidate', 'final'].includes(result.stage) || !pattern.test(result.version) || !/^[a-f0-9]{40}$/.test(result.commit))
    throw new Error('Require an exact candidate/final version and full lowercase source SHA.');
  for (const key of ['timeout-seconds', 'poll-seconds']) {
    if (!/^[1-9]\d*$/.test(result[key]) || !Number.isSafeInteger(Number(result[key])))
      throw new Error(`${key} must be a finite positive integer.`);
    result[key] = Number(result[key]);
  }
  if (result['timeout-seconds'] > 7200 || result['poll-seconds'] > result['timeout-seconds'])
    throw new Error('Timeout must be at most 7200 seconds; poll interval must not exceed it.');
  return result;
}

function git(root, ...args) {
  return execFileSync('git', ['-C', root, ...args], {encoding: 'utf8', timeout: 30000}).trim();
}

function validate(root, opts) {
  if (process.platform === 'win32') throw new Error('Use a POSIX host (macOS or Linux) with Node.js 20+ and JDK 17.');
  if (git(root, 'rev-parse', 'HEAD') !== opts.commit || git(root, 'status', '--porcelain=v1'))
    throw new Error('Run from the clean exact published source checkout.');
  const receipt = JSON.parse(fs.readFileSync(opts.receipt, 'utf8'));
  const line = `release/${opts.version.split('.').slice(0, 2).join('.')}.x`;
  if (receipt.schemaVersion !== 1 || receipt.stage !== opts.stage || receipt.version !== opts.version ||
      receipt.sha !== opts.commit || receipt.outcome !== PENDING ||
      !['master', line].includes(receipt.sourceBranch) || !/^\d+\.\d+$/.test(receipt.receiptRun) ||
      !/^[a-f0-9]{40}$/.test(receipt.workflowSha))
    throw new Error('Publication receipt must match the explicit stage, version, source SHA and allowed source line.');
  return receipt;
}

function exportSource(root, sha, destination) {
  const archive = execFileSync('git', ['-C', root, 'archive', sha, 'gradlew', 'gradle/wrapper',
    'release/plugin-consumer', 'release/maven-consumer'], {timeout: 30000});
  execFileSync('tar', ['-xf', '-', '-C', destination], {input: archive, timeout: 30000});
}

function cleanEnvironment(home, gradleHome) {
  // An allowlist excludes tokens, Gradle properties, init scripts and JVM injection variables.
  return {...Object.fromEntries(['PATH', 'JAVA_HOME', 'LANG', 'LC_ALL'].filter(k => process.env[k])
    .map(k => [k, process.env[k]])), HOME: home, GRADLE_USER_HOME: gradleHome, TMPDIR: home};
}

async function resolveChannel(template, workspace, output, channel, attempt, opts, deadline, record, signal) {
  signal.throwIfAborted();
  const spec = CHANNELS[channel];
  const name = `${channel}-${attempt}`;
  const cwd = path.join(workspace, name);
  fs.cpSync(template, cwd, {recursive: true});
  const home = path.join(cwd, 'home');
  fs.mkdirSync(home);
  const command = ['gradlew', '--refresh-dependencies', '-p', `release/${spec.project}`, spec.task,
    `-PreleaseVersion=${opts.version}`, `-Duser.home=${home}`, '--no-build-cache', '--no-daemon', '--rerun-tasks'];
  const entry = {channel, attempt, command: ['bash', ...command], log: `${name}.log`, outcome: 'failed'};
  record.attempts.push(entry);
  const remaining = deadline - performance.now();
  if (remaining <= 0) throw new Error('Public availability deadline expired.');
  console.log(`Resolving ${channel}, attempt ${attempt}; ${Math.ceil(remaining / 1000)} seconds remain.`);
  const log = fs.openSync(path.join(output, entry.log), 'wx');
  let child;
  try {
    child = spawn('bash', command, {cwd, env: cleanEnvironment(home, path.join(home, 'gradle')),
      detached: true, stdio: ['ignore', log, log]});
    await new Promise((resolve, reject) => {
      const kill = () => { try { process.kill(-child.pid, 'SIGKILL'); } catch (error) { if (error.code !== 'ESRCH') throw error; } };
      const interrupt = () => { kill(); reject(new Error('Public availability proof interrupted.')); };
      const timer = setTimeout(() => { kill(); reject(new Error('Public availability deadline expired.')); }, remaining);
      signal.addEventListener('abort', interrupt, {once: true});
      const cleanup = () => { clearTimeout(timer); signal.removeEventListener('abort', interrupt); };
      child.once('error', error => { cleanup(); reject(error); });
      child.once('exit', code => { cleanup(); resolve(code); });
    }).then(code => { entry.exitCode = code; });
  } finally {
    fs.closeSync(log);
  }
  if (entry.exitCode !== 0 || performance.now() >= deadline) return false;
  const evidence = spec.evidence(opts.version);
  if (evidence.some(p => !fs.existsSync(path.join(cwd, 'release', spec.project, p))))
    throw new Error(`Successful ${channel} process omitted its required consumer evidence.`);
  const retained = path.join(output, name);
  fs.mkdirSync(retained);
  for (const file of evidence) {
    const target = path.join(retained, file);
    fs.mkdirSync(path.dirname(target), {recursive: true});
    fs.copyFileSync(path.join(cwd, 'release', spec.project, file), target);
  }
  entry.evidence = evidence.map(p => `${name}/${p}`);
  if (channel === 'maven') {
    const product = fs.readFileSync(path.join(cwd, 'release', spec.project, evidence[0]), 'utf8')
      .trim().split('\n').filter(line => line.startsWith('com.blackbuild.klum.ast:'));
    // Seven JARs; the eighth coordinate is the BOM resolved by the consumer's platform dependency.
    if (product.length !== 7 || product.some(line => !line.endsWith(`:${opts.version}`)))
      throw new Error('Maven evidence must contain every product artifact at the exact requested version.');
  }
  entry.outcome = 'publicly-resolved';
  return true;
}

async function prove(root, opts) {
  const receipt = validate(root, opts);
  const output = path.resolve(opts.output);
  // Refuse reuse/overwrite and keep evidence outside the source checkout.
  const parent = fs.realpathSync(path.dirname(output));
  const relative = path.relative(fs.realpathSync(root), parent);
  if (!relative.startsWith(`..${path.sep}`) && relative !== '..')
    throw new Error('Choose a new output directory outside the source checkout.');
  fs.mkdirSync(output);
  const record = {...receipt, outcome: 'public-availability-failed', startedAt: new Date().toISOString(),
    timeoutSeconds: opts['timeout-seconds'], pollSeconds: opts['poll-seconds'], attempts: []};
  const controller = new AbortController();
  const interrupt = () => controller.abort(new Error('Public availability proof interrupted.'));
  process.once('SIGINT', interrupt);
  process.once('SIGTERM', interrupt);
  const deadline = performance.now() + opts['timeout-seconds'] * 1000;
  const workspace = fs.mkdtempSync(path.join(os.tmpdir(), 'klum-public-proof-'));
  try {
    const template = path.join(workspace, 'source');
    fs.mkdirSync(template);
    exportSource(root, opts.commit, template);
    if (!await resolveChannel(template, workspace, output, 'portal', 1, opts, deadline, record, controller.signal))
      throw new Error('Plugin Portal proof failed.');
    for (let attempt = 1; performance.now() < deadline; attempt++) {
      if (await resolveChannel(template, workspace, output, 'maven', attempt, opts, deadline, record, controller.signal)) {
        record.outcome = 'public-availability-proved';
        return record;
      }
      const remaining = deadline - performance.now();
      if (remaining > 0) await delay(Math.min(opts['poll-seconds'] * 1000, remaining), undefined, {signal: controller.signal});
    }
    throw new Error('Public availability deadline expired.');
  } catch (error) {
    record.failure = error.message;
    throw error;
  } finally {
    record.finishedAt = new Date().toISOString();
    fs.writeFileSync(path.join(output, 'public-availability.json'), JSON.stringify(record, null, 2) + '\n', {flag: 'wx'});
    process.off('SIGINT', interrupt);
    process.off('SIGTERM', interrupt);
    fs.rmSync(workspace, {recursive: true, force: true});
    console.log(`Proof record: ${path.join(output, 'public-availability.json')} (${record.outcome}).`);
  }
}

if (require.main === module) {
  const root = path.resolve(__dirname, '../..');
  Promise.resolve().then(() => prove(root, options(process.argv.slice(2)))).catch(error => {
    console.error(`${error.message} Do not create a tag/release after failed proof; a published version is burned. See RELEASING.md.`);
    process.exitCode = 1;
  });
}
module.exports = {options, prove, PENDING};
