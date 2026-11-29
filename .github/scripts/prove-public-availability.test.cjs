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
// @Issue('488'): harmless local fake consumers only; never query a registry or publish.
const {test} = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');
const {execFileSync} = require('node:child_process');
const {setTimeout: delay} = require('node:timers/promises');
const monitor = require('./prove-public-availability.cjs');

function fixture(t, mode = 'success') {
  const base = fs.mkdtempSync(path.join(os.tmpdir(), 'rel-poll-test-'));
  t.after(() => fs.rmSync(base, {recursive: true, force: true}));
  const root = path.join(base, 'repo');
  fs.mkdirSync(root);
  const git = (...args) => execFileSync('git', ['-C', root, ...args], {encoding: 'utf8'}).trim();
  const write = (p, content) => { fs.mkdirSync(path.dirname(path.join(root, p)), {recursive: true}); fs.writeFileSync(path.join(root, p), content); };
  git('init', '-q'); git('config', 'user.name', 'Fixture'); git('config', 'user.email', 'fixture@example.invalid');
  write('gradlew', 'exec node "$(dirname "$0")/release/plugin-consumer/probe.cjs" "$@"\n');
  write('gradle/wrapper/gradle-wrapper.properties', '# fixture\n');
  write('release/maven-consumer/settings.gradle', 'mavenCentral()\n');
  write('release/plugin-consumer/settings.gradle', 'gradlePluginPortal()\n');
  write('release/plugin-consumer/probe.cjs', `
    const fs = require('node:fs'), path = require('node:path');
    const assert = require('node:assert/strict');
    const args = process.argv.slice(2);
    const project = args[args.indexOf('-p') + 1];
    const version = args.find(a => a.startsWith('-PreleaseVersion=')).split('=')[1];
    const portal = project.endsWith('plugin-consumer');
    const allowed = ['PATH', 'JAVA_HOME', 'LANG', 'LC_ALL', 'HOME', 'GRADLE_USER_HOME', 'TMPDIR', 'PWD', 'SHLVL', '_', '__CF_USER_TEXT_ENCODING'];
    assert.deepEqual(Object.keys(process.env).filter(k => !allowed.includes(k)), []);
    assert(args.includes('--refresh-dependencies') && args.includes('--no-build-cache') && args.includes('--no-daemon') && args.includes('--rerun-tasks'));
    assert(args.includes(portal ? 'verifyPublicPlugins' : 'verifyPublicMavenProduct'));
    assert(args.includes('-Duser.home=' + process.env.HOME));
    assert(!fs.existsSync(process.env.GRADLE_USER_HOME));
    assert(!fs.existsSync(path.join(project, 'build')));
    fs.mkdirSync(process.env.GRADLE_USER_HOME, {recursive: true});
    const mode = ${JSON.stringify(mode)};
    console.log('fresh public consumer: ' + project + ', version ' + version);
    if (mode === 'hang') {
      require('node:child_process').spawn(process.execPath, ['-e', ${JSON.stringify(`setTimeout(() => require('node:fs').writeFileSync(${JSON.stringify(path.join(base, 'escaped-child'))}, 'escaped'), 2000)`)}]);
      setTimeout(() => {}, 10000);
    } else {
      if (mode === 'portal-fails' && portal) process.exit(1);
      if (mode === 'maven-fails' && !portal) process.exit(1);
      if (mode === 'maven-retry' && !portal && path.basename(process.cwd()) === 'maven-1') process.exit(1);
      if (mode === 'missing-evidence') process.exit(0);
      const evidence = portal ? ['build/verification/public-plugins-' + version + '.txt',
        ...['schema-plugin-consumer', 'model-plugin-consumer', 'groovy-convention-consumer'].map(p => p + '/build/verification/plugin-marker.txt')]
        : ['build/verification/public-maven-product-' + version + '.txt'];
      const maven = ['klum-ast-annotations', 'klum-ast', 'klum-ast-runtime', 'klum-ast-test-support',
        'klum-ast-jackson', 'klum-ast-bean-validation', 'klum-ast-gradle-plugin']
        .map(p => 'com.blackbuild.klum.ast:' + p + ':' + (mode === 'wrong-version' ? '0.0.0' : version)).join('\\n') + '\\n';
      for (const file of evidence) { const p = path.join(project, file); fs.mkdirSync(path.dirname(p), {recursive: true}); fs.writeFileSync(p, portal ? 'fixture evidence ' + version + '\\n' : maven); }
    }
  `);
  git('add', '.'); git('commit', '-qm', 'fixture');
  const sha = git('rev-parse', 'HEAD');
  const receiptPath = path.join(base, 'publication.json');
  const receipt = {schemaVersion: 1, stage: 'candidate', version: '9.8.7-rc.1', sha, sourceBranch: 'master',
    receiptRun: '123.1', workflowSha: 'a'.repeat(40), outcome: monitor.PENDING};
  fs.writeFileSync(receiptPath, JSON.stringify(receipt));
  const opts = {stage: receipt.stage, version: receipt.version, commit: sha, receipt: receiptPath,
    output: path.join(base, 'proof'), 'timeout-seconds': 5, 'poll-seconds': 1};
  const record = () => JSON.parse(fs.readFileSync(path.join(opts.output, 'public-availability.json')));
  return {base, root, git, write, opts, receipt, receiptPath, record};
}

test('requires explicit exact identities and finite timeout/interval', () => {
  const args = ['--stage', 'candidate', '--version', '9.8.7-rc.1', '--commit', 'a'.repeat(40),
    '--receipt', '/tmp/receipt.json', '--output', '/tmp/proof', '--timeout-seconds', '7200', '--poll-seconds', '600'];
  assert.equal(monitor.options(args)['timeout-seconds'], 7200);
  for (const [index, value] of [[1, 'snapshot'], [3, '9.8.7'], [5, 'main'], [11, 'Infinity'], [11, '7201'], [13, '0'], [13, '7201']]) {
    const invalid = [...args]; invalid[index] = value; assert.throws(() => monitor.options(invalid));
  }
  assert.throws(() => monitor.options(args.slice(0, -2)));
  assert.throws(() => monitor.options([...args, '--stage', 'candidate']));
});

test('binds both clean public consumers to the receipt and excludes ambient credentials/settings', async t => {
  const f = fixture(t);
  fs.writeFileSync(path.join(f.root, '.git/info/exclude'), 'release/**/build/\n.gradle/\n');
  f.write('release/plugin-consumer/build/verification/cached.txt', 'must not enter the proof');
  f.write('.gradle/init.gradle', 'throw new RuntimeException("local injection")');
  const saved = process.env.ORG_GRADLE_PROJECT_privateRepository;
  process.env.ORG_GRADLE_PROJECT_privateRepository = 'must-not-be-inherited';
  t.after(() => { if (saved === undefined) delete process.env.ORG_GRADLE_PROJECT_privateRepository; else process.env.ORG_GRADLE_PROJECT_privateRepository = saved; });
  const result = await monitor.prove(f.root, f.opts);
  assert.equal(result.outcome, 'public-availability-proved');
  assert.equal(result.sha, f.opts.commit); assert.equal(result.receiptRun, '123.1');
  assert.deepEqual(result.attempts.map(a => a.channel), ['portal', 'maven']);
  assert.equal(result.attempts[0].evidence.length, 4);
  assert.equal(result.attempts[1].evidence.length, 1);
  for (const attempt of result.attempts) for (const file of attempt.evidence)
    assert(fs.readFileSync(path.join(f.opts.output, file), 'utf8').includes(f.opts.version));
  assert.equal(f.git('status', '--porcelain'), '');
  await assert.rejects(monitor.prove(f.root, f.opts), /EEXIST/);
});

test('rejects receipt mismatch, dirty source, wrong source and output within checkout before resolving', async t => {
  const f = fixture(t);
  for (const change of [{sha: 'b'.repeat(40)}, {version: '9.8.7'}, {stage: 'final'}, {sourceBranch: 'release/9.9.x'}, {outcome: 'success'}, {receiptRun: ''}]) {
    fs.writeFileSync(f.receiptPath, JSON.stringify({...f.receipt, ...change}));
    await assert.rejects(monitor.prove(f.root, f.opts), /receipt must match/);
    assert(!fs.existsSync(f.opts.output));
  }
  fs.writeFileSync(f.receiptPath, JSON.stringify(f.receipt));
  await assert.rejects(monitor.prove(f.root, {...f.opts, commit: 'b'.repeat(40)}), /clean exact/);
  await assert.rejects(monitor.prove(f.root, {...f.opts, output: path.join(f.root, 'proof')}), /outside/);
  f.write('untracked', 'dirty');
  await assert.rejects(monitor.prove(f.root, f.opts), /clean exact/);
});

test('a failed Portal proof stops before Maven and retains failure evidence', async t => {
  const f = fixture(t, 'portal-fails');
  await assert.rejects(monitor.prove(f.root, f.opts), /Plugin Portal proof failed/);
  assert.equal(f.record().outcome, 'public-availability-failed');
  assert.deepEqual(f.record().attempts.map(a => a.channel), ['portal']);
  assert(fs.existsSync(path.join(f.opts.output, 'portal-1.log')));
});

test('Maven propagation retries from fresh caches and fresh project outputs', async t => {
  const f = fixture(t, 'maven-retry');
  const result = await monitor.prove(f.root, f.opts);
  assert.equal(result.outcome, 'public-availability-proved');
  assert.deepEqual(result.attempts.map(a => a.exitCode), [0, 1, 0]);
});

test('Maven propagation stops at the finite deadline without successful proof', async t => {
  const f = fixture(t, 'maven-fails'); f.opts['timeout-seconds'] = 1;
  const started = Date.now();
  await assert.rejects(monitor.prove(f.root, f.opts), /deadline expired/);
  assert(Date.now() - started < 3000);
  assert.equal(f.record().outcome, 'public-availability-failed');
});

test('the deadline kills a stuck resolver and its descendant processes', async t => {
  const f = fixture(t, 'hang'); f.opts['timeout-seconds'] = 1;
  await assert.rejects(monitor.prove(f.root, f.opts), /deadline expired/);
  assert.equal(f.record().outcome, 'public-availability-failed');
  await delay(1300);
  assert(!fs.existsSync(path.join(f.base, 'escaped-child')));
});

test('a zero exit without consumer evidence cannot authorize the manual tag/release', async t => {
  const f = fixture(t, 'missing-evidence');
  await assert.rejects(monitor.prove(f.root, f.opts), /omitted its required consumer evidence/);
  assert.equal(f.record().outcome, 'public-availability-failed');
});

test('resolved product versions must equal the requested release identity', async t => {
  const f = fixture(t, 'wrong-version');
  await assert.rejects(monitor.prove(f.root, f.opts), /exact requested version/);
  assert.equal(f.record().outcome, 'public-availability-failed');
});
