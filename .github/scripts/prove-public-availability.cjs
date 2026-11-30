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
const {spawn} = require('node:child_process');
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
  const pattern = result.stage === 'milestone' ? /^\d+\.\d+\.\d+-m\.[1-9]\d*$/ : result.stage === 'candidate' ? /^\d+\.\d+\.\d+-rc\.[1-9]\d*$/ : /^\d+\.\d+\.\d+$/;
  if (!['milestone', 'candidate', 'final'].includes(result.stage) || !pattern.test(result.version) || !/^[a-f0-9]{40}$/.test(result.commit))
    throw new Error('Require an exact milestone/candidate/final version and full lowercase source SHA.');
  for (const key of ['timeout-seconds', 'poll-seconds']) {
    if (!/^[1-9]\d*$/.test(result[key]) || !Number.isSafeInteger(Number(result[key])))
      throw new Error(`${key} must be a finite positive integer.`);
    result[key] = Number(result[key]);
  }
  if (result['timeout-seconds'] > 7200 || result['poll-seconds'] > result['timeout-seconds'])
    throw new Error('Timeout must be at most 7200 seconds; poll interval must not exceed it.');
  return result;
}

function validate(opts) {
  if (process.platform === 'win32') throw new Error('Use a POSIX host (macOS or Linux) with Node.js 20+ and JDK 17.');
  const receipt = JSON.parse(fs.readFileSync(opts.receipt, 'utf8'));
  const line = `release/${opts.version.split('.').slice(0, 2).join('.')}.x`;
  if (receipt.schemaVersion !== 1 || receipt.stage !== opts.stage || receipt.version !== opts.version ||
      receipt.sha !== opts.commit || receipt.outcome !== PENDING ||
      !(opts.stage === 'milestone' ? ['master'] : ['master', line]).includes(receipt.sourceBranch) || !/^\d+\.\d+$/.test(receipt.receiptRun) ||
      (!/^[a-f0-9]{40}$/.test(receipt.workflowSha) || (opts.stage === 'milestone' && receipt.workflowSha !== opts.commit)))
    throw new Error('Publication receipt must match the explicit stage, version, source SHA and allowed source line.');
  return receipt;
}

function remainingTime(deadline) {
  return Math.min(deadline.elapsed - performance.now(), deadline.utc - Date.now());
}

function retainRecord(output, record, initial = false) {
  const file = path.join(output, 'public-availability.json');
  const next = initial ? file : `${file}.tmp`;
  fs.writeFileSync(next, JSON.stringify(record, null, 2) + '\n', {flag: 'wx'});
  if (!initial) fs.renameSync(next, file);
}

async function exportSource(root, sha, destination, home, output, deadline, signal) {
  const archive = `${destination}.tar`;
  const env = cleanEnvironment(home, path.join(home, 'gradle'));
  const steps = [
    {command: ['git', '-C', root, 'archive', `--output=${archive}`, sha, 'gradlew', 'gradle/wrapper',
      'release/plugin-consumer', 'release/maven-consumer'], log: 'source-archive.log'},
    {command: ['tar', '-xf', archive, '-C', destination], log: 'source-extract.log'}
  ];
  for (const step of steps) {
    if (await runCommand(home, env, step.command, path.join(output, step.log), deadline, signal) !== 0)
      throw new Error(`Committed source preparation failed. See ${step.log}.`);
  }
}

function cleanEnvironment(home, gradleHome) {
  // An allowlist excludes tokens, Gradle properties, init scripts and JVM injection variables.
  return {...Object.fromEntries(['PATH', 'JAVA_HOME', 'LANG', 'LC_ALL'].filter(k => process.env[k])
    .map(k => [k, process.env[k]])), HOME: home, GRADLE_USER_HOME: gradleHome, TMPDIR: home};
}

async function runCommand(cwd, env, command, logFile, deadline, signal) {
  signal.throwIfAborted();
  const remaining = remainingTime(deadline);
  if (remaining <= 0) throw new Error('Public availability deadline expired.');
  const log = fs.openSync(logFile, 'wx');
  try {
    const child = spawn(command[0], command.slice(1), {cwd, env, detached: true, stdio: ['ignore', log, log]});
    return await new Promise((resolve, reject) => {
      const kill = () => { try { process.kill(-child.pid, 'SIGKILL'); } catch (error) { if (error.code !== 'ESRCH') throw error; } };
      const interrupt = () => { kill(); reject(new Error('Public availability proof interrupted.')); };
      const timer = setTimeout(() => { kill(); reject(new Error('Public availability deadline expired.')); }, remaining);
      signal.addEventListener('abort', interrupt, {once: true});
      const cleanup = () => { clearTimeout(timer); signal.removeEventListener('abort', interrupt); };
      child.once('error', error => { cleanup(); reject(error); });
      child.once('exit', code => { cleanup(); resolve(code); });
    });
  } finally {
    fs.closeSync(log);
  }
}

async function prerequisites(root, opts, home, deadline, output, signal) {
  const log = path.join(output, 'preflight.log');
  fs.writeFileSync(log, `Node.js ${process.versions.node}; platform ${process.platform}\n`, {flag: 'wx'});
  if (!['linux', 'darwin'].includes(process.platform) || Number(process.versions.node.split('.')[0]) < 20)
    throw new Error('Local prerequisites require macOS/Linux and Node.js 20+. See preflight.log.');
  const env = cleanEnvironment(home, path.join(home, 'gradle'));
  const check = async (name, executable, args) => {
    const file = `preflight-${name}.log`;
    const limit = {elapsed: Math.min(deadline.elapsed, performance.now() + 10000),
      utc: Math.min(deadline.utc, Date.now() + 10000)};
    fs.appendFileSync(log, `${executable} ${args.join(' ')} -> ${file}\n`);
    let exitCode;
    try {
      exitCode = await runCommand(home, env, [executable, ...args], path.join(output, file), limit, signal);
    } catch (error) {
      fs.appendFileSync(log, `${name}: ${error.message}\n`);
      throw new Error(`Local prerequisite did not complete: ${name}. See preflight.log.`, {cause: error});
    }
    if (exitCode !== 0) throw new Error(`Local prerequisite execution failed: ${name}. See ${file}.`);
    return fs.readFileSync(path.join(output, file), 'utf8');
  };
  for (const tool of ['git', 'tar', 'bash']) await check(tool, tool, ['--version']);
  const head = await check('source-head', 'git', ['-C', root, 'rev-parse', 'HEAD']);
  const status = await check('source-status', 'git', ['-C', root, 'status', '--porcelain=v1']);
  if (head.trim() !== opts.commit || status.trim())
    throw new Error('Run from the clean exact published source checkout. See preflight-source logs.');
  const java = env.JAVA_HOME ? path.join(env.JAVA_HOME, 'bin/java') : 'java';
  // Stable VM properties establish the selected JDK; no dependency-resolution log classification.
  const properties = await check('java', java, [`-Duser.home=${home}`, '-XshowSettings:properties', '-version']);
  const javaHome = properties.match(/^\s*java\.home\s*=\s*(.+)$/m)?.[1].trim();
  if (!/^\s*java\.specification\.version\s*=\s*17\s*$/m.test(properties) || !javaHome)
    throw new Error('The effective Java executable must be JDK 17. See preflight-java.log.');
  const compiler = await check('javac', path.join(javaHome, 'bin/javac'), ['--version']);
  if (!/^javac 17(?:[.\s]|$)/m.test(compiler))
    throw new Error('The effective Java home must include the JDK 17 compiler. See preflight.log.');
  return javaHome;
}

async function prepareToolchain(root, workspace, output, opts, deadline, record, signal) {
  const home = path.join(workspace, 'toolchain-home');
  fs.mkdirSync(home);
  record.phase = 'local-preflight';
  const javaHome = await prerequisites(root, opts, home, deadline, output, signal);
  record.javaHome = javaHome;
  const template = path.join(workspace, 'source');
  fs.mkdirSync(template);
  await exportSource(root, opts.commit, template, home, output, deadline, signal);
  const configuration = fs.readFileSync(path.join(template, 'gradle/wrapper/gradle-wrapper.properties'), 'utf8');
  for (const [key, value] of Object.entries({distributionBase: 'GRADLE_USER_HOME', zipStoreBase: 'GRADLE_USER_HOME',
    distributionPath: 'wrapper/dists', zipStorePath: 'wrapper/dists'})) {
    if (!configuration.split(/\r?\n/).includes(`${key}=${value}`))
      throw new Error(`Isolated toolchain reuse requires committed ${key}=${value}.`);
  }
  record.phase = 'toolchain-preparation';
  const cwd = path.join(workspace, 'toolchain-project');
  fs.cpSync(template, cwd, {recursive: true});
  const gradleHome = path.join(home, 'gradle');
  const env = {...cleanEnvironment(home, gradleHome), JAVA_HOME: javaHome};
  const command = ['bash', 'gradlew', '--version', '--no-daemon', `-Duser.home=${home}`];
  record.toolchain = {command, log: 'toolchain.log'};
  const exitCode = await runCommand(cwd, env, command, path.join(output, 'toolchain.log'), deadline, signal);
  record.toolchain.exitCode = exitCode;
  if (exitCode !== 0) throw new Error('Gradle wrapper toolchain preparation failed. See toolchain.log.');
  const distributions = path.join(gradleHome, 'wrapper/dists');
  if (!fs.statSync(distributions).isDirectory()) throw new Error('The wrapper did not prepare its distribution directory.');
  return {source: template, javaHome, distributions};
}

async function resolveChannel(template, workspace, output, channel, attempt, opts, deadline, record, signal, toolchain) {
  signal.throwIfAborted();
  const spec = CHANNELS[channel];
  const name = `${channel}-${attempt}`;
  const cwd = path.join(workspace, name);
  fs.cpSync(template, cwd, {recursive: true});
  const home = path.join(cwd, 'home');
  fs.mkdirSync(home);
  const gradleHome = path.join(home, 'gradle');
  fs.mkdirSync(path.join(gradleHome, 'wrapper'), {recursive: true});
  fs.symlinkSync(toolchain.distributions, path.join(gradleHome, 'wrapper/dists'), 'dir');
  const command = ['gradlew', '--refresh-dependencies', '-p', `release/${spec.project}`, spec.task,
    `-PreleaseVersion=${opts.version}`, `-Duser.home=${home}`, '--no-build-cache', '--no-daemon', '--rerun-tasks'];
  const entry = {channel, attempt, command: ['bash', ...command], log: `${name}.log`, outcome: 'failed'};
  record.attempts.push(entry);
  console.log(`Resolving ${channel}, attempt ${attempt}.`);
  entry.exitCode = await runCommand(cwd, {...cleanEnvironment(home, gradleHome), JAVA_HOME: toolchain.javaHome},
    ['bash', ...command], path.join(output, entry.log), deadline, signal);
  if (remainingTime(deadline) <= 0) throw new Error('Public availability deadline expired.');
  if (entry.exitCode !== 0) return false;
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
  if (remainingTime(deadline) <= 0) throw new Error('Public availability deadline expired.');
  entry.outcome = 'publicly-resolved';
  return true;
}

async function prove(root, opts) {
  const receipt = validate(opts);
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
  const budget = opts['timeout-seconds'] * 1000;
  const deadline = {elapsed: performance.now() + budget, utc: Date.now() + budget};
  record.deadlineAt = new Date(deadline.utc).toISOString();
  record.phase = 'local-preflight';
  retainRecord(output, {...record, outcome: 'public-availability-incomplete'}, true);
  const workspace = fs.mkdtempSync(path.join(os.tmpdir(), 'klum-public-proof-'));
  try {
    const toolchain = await prepareToolchain(root, workspace, output, opts, deadline, record, controller.signal);
    const template = toolchain.source;
    record.phase = 'public-resolution';
    if (!await resolveChannel(template, workspace, output, 'portal', 1, opts, deadline, record, controller.signal, toolchain))
      throw new Error('Plugin Portal proof failed.');
    for (let attempt = 1; remainingTime(deadline) > 0; attempt++) {
      if (await resolveChannel(template, workspace, output, 'maven', attempt, opts, deadline, record, controller.signal, toolchain)) {
        if (remainingTime(deadline) <= 0) throw new Error('Public availability deadline expired.');
        record.outcome = 'public-availability-proved';
        return record;
      }
      const remaining = remainingTime(deadline);
      if (remaining > 0) await delay(Math.min(opts['poll-seconds'] * 1000, remaining), undefined, {signal: controller.signal});
    }
    throw new Error('Public availability deadline expired.');
  } catch (error) {
    record.failure = error.message;
    throw error;
  } finally {
    record.finishedAt = new Date().toISOString();
    retainRecord(output, record);
    process.off('SIGINT', interrupt);
    process.off('SIGTERM', interrupt);
    fs.rmSync(workspace, {recursive: true, force: true});
    console.log(`Proof record: ${path.join(output, 'public-availability.json')} (${record.outcome}).`);
  }
}

if (require.main === module) {
  const root = path.resolve(__dirname, '../..');
  Promise.resolve().then(() => prove(root, options(process.argv.slice(2)))).catch(error => {
    console.error(`${error.message} Do not create a tag/release after failed proof; see RELEASING.md for the required disposition.`);
    process.exitCode = 1;
  });
}
module.exports = {options, prove, PENDING};
