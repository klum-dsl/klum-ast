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
// @Issue('1127'): fixtures for the qualification policy; no hosted build or GitHub writes.
const {test} = require('node:test');
const assert = require('node:assert/strict');
const {execFileSync} = require('node:child_process');
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');
const q = require('./pr-qualification.cjs');
const repoId = {id: 40505913, full_name: 'klum-dsl/klum-ast'};
const a = 'a'.repeat(40), b = 'b'.repeat(40), c = 'c'.repeat(40);
const live = {number: 7, state: 'open', draft: false, mergeable: true, base: {repo: repoId, ref: 'master', sha: a},
  head: {repo: repoId, sha: b}, merge_commit_sha: c};
const event = {repository: repoId, number: 7, action: 'opened', pull_request: live};
const api = async p => {
  if (p.includes('/git/ref/heads/')) return {body:{ref:'refs/heads/master',object:{type:'commit',sha:a}}};
  if (p.endsWith('/pulls/7')) return {body: structuredClone(live)};
  throw new Error('GitHub API returned HTTP 404');
};
function fixture(t) {
  const repo = fs.mkdtempSync(path.join(os.tmpdir(), 'prose-1127-'));
  t.after(() => fs.rmSync(repo, {recursive: true, force: true}));
  const git = (...args) => execFileSync('git', ['-C', repo, ...args], {encoding: 'utf8', stdio: ['ignore','pipe','pipe']}).trim();
  git('init', '-q', '--initial-branch=master'); git('config', 'user.name', 'Fixture'); git('config', 'user.email', 'fixture@example.invalid');
  const write = (name, text) => { fs.mkdirSync(path.dirname(path.join(repo, name)), {recursive: true}); fs.writeFileSync(path.join(repo, name), text); };
  write('CONTEXT.md', '# Context\n'); write('source.java', 'base\n'); git('add', '.'); git('commit', '-qm', 'base');
  const base = git('rev-parse', 'HEAD'); git('checkout', '-qb', 'topic');
  const commit = () => { git('add', '.'); git('commit', '-qm', 'change'); return git('rev-parse', 'HEAD'); };
  const merge = () => { const head = git('rev-parse', 'HEAD'); git('checkout', '-q', 'master'); git('merge', '--no-ff', '-qm', 'merge', head); return git('rev-parse', 'HEAD'); };
  return {repo, git, write, base, commit, merge};
}
test('flat architecture plans and evidence qualify without artificial naming', () => {
  for (const p of ['CONTEXT.md', 'docs/adr/0034-test.md', 'docs/implementation/adr-0034-test.md',
    'docs/implementation/issue-1129-struct-scalar-alternatives.md', 'docs/implementation/issue-1132-bounded-raw-data.md',
    'docs/implementation/evidence/issue-1114-yaml-qualification.md']) assert.ok(q.ALLOW.test(p));
  for (const p of ['README.md', 'CHANGES.md', 'AGENTS.md', 'docs/user/X.md', 'docs/adr/nested/0034-test.md',
    'docs/implementation/fixtures/example.md', 'docs/implementation/evidence/probe/README.md',
    'docs/implementation/evidence/check.py', '.github/workflows/ci.yml']) assert.ok(!q.ALLOW.test(p));
});
test('complete diff rejects earlier code even when final commit is prose', t => {
  const f = fixture(t); f.write('source.java', 'code\n'); f.commit(); f.write('CONTEXT.md', '# Changed\n'); const head=f.commit();
  assert.throws(() => q.classifyGit(f.repo, f.base, head, f.merge()), /path\/status/);
});
test('unique merge base with advancing base and exact integration content', t => {
  const f=fixture(t); f.write('CONTEXT.md', '# Changed\n'); const head=f.commit();
  f.git('checkout', '-q', 'master'); f.write('source.java', 'base advanced\n'); const base=f.commit(); f.git('checkout','-q','topic');
  const result=q.classifyGit(f.repo,base,head,f.merge()); assert.equal(result.mergeBase,f.base); assert.equal(result.records.length,1);
  assert.equal(result.records[0].paths[0],'CONTEXT.md');
});
for (const kind of ['delete','rename','copy','executable','symlink','binary','utf8','lfs','budget']) test(`full fallback for ${kind}`, t => {
  const f=fixture(t);
  if(kind==='delete') fs.unlinkSync(path.join(f.repo,'CONTEXT.md'));
  if(kind==='rename') f.git('mv','CONTEXT.md','docs.md');
  if(kind==='copy') f.write('docs/adr/0001-test.md','# Context\n');
  if(kind==='executable') fs.chmodSync(path.join(f.repo,'CONTEXT.md'),0o755);
  if(kind==='symlink') {fs.unlinkSync(path.join(f.repo,'CONTEXT.md'));fs.symlinkSync('source.java',path.join(f.repo,'CONTEXT.md'));}
  if(kind==='binary') f.write('CONTEXT.md',Buffer.from([0]));
  if(kind==='utf8') f.write('CONTEXT.md',Buffer.from([0xff]));
  if(kind==='lfs') f.write('CONTEXT.md','version https://git-lfs.github.com/spec/v1\n');
  if(kind==='budget') f.write('CONTEXT.md','# Context\n'+'x'.repeat(262144));
  const head=f.commit(); assert.throws(()=>q.classifyGit(f.repo,f.base,head,f.merge()));
});
test('missing or mismatched merge evidence refuses docs', t => {
  const f=fixture(t); f.write('CONTEXT.md','# New\n'); const head=f.commit();
  assert.throws(()=>q.classifyGit(f.repo,f.base,head,head),/parents/);
  assert.throws(()=>q.classifyGit(f.repo,f.base,head,a));
});
test('empty, malformed, duplicate and truncated NUL records reject', () => {
  const header=`:100644 100644 ${a} ${b} M\0CONTEXT.md\0`;
  for(const raw of ['',header.slice(0,-1),header+header,':bad\0',`:100644 100644 ${a} ${b} R100\0one\0`]) assert.throws(()=>q.parseRaw(Buffer.from(raw)));
});
test('event/current PR identities, forks and retargets are distinguished', async () => {
  assert.equal(q.pin(event,live).head,b);
  for(const changed of [{...live,head:{...live.head,sha:a}}, {...live,base:{...live.base,ref:'release/4.2.x'}}, {...live,state:'closed'}]) assert.throws(()=>q.pin(event,changed));
  const result=await q.classify({eventName:'merge_group',event,repo:'.',runSha:c},api); assert.equal(result.lane,'full');
  const retarget=await q.classify({eventName:'pull_request',event:{...event,action:'edited',changes:{base:{ref:{from:'other'}}}},repo:'.',runSha:c},api);
  assert.equal(retarget.lane,'full'); assert.match(retarget.reasons[0],/Edited event/);
});
test('literal success required, stale identities fail, prose has no full check requirement', async () => {
  const result={lane:'docs',identity:q.pin(event,live),eventName:'pull_request',runSha:c};
  await q.confirm(result,event,{prose_tests:'success',policy_tests:'success',docs:'success'},api);
  for(const status of ['skipped','failure','cancelled','timed_out',undefined]) await assert.rejects(q.confirm(result,event,{prose_tests:'success',policy_tests:'success',docs:status},api));
  await assert.rejects(q.confirm(result,event,{prose_tests:'success',policy_tests:'success',docs:'success'},async p=>p.endsWith('/pulls/7')?{body:{...live,base:{...live.base,sha:b}}}:api(p)));
  await assert.rejects(q.confirm({...result,lane:'full'},event,{build:'success'},api));
  await assert.rejects(q.confirm({...result,lane:'unknown'},event,{prose_tests:'success',policy_tests:'success',docs:'success'},api));
});
test('authentic exact-head Sonar selects the fresh quality gate across repeat records', async () => {
  const start = '2026-11-28T01:00:00Z', old = '2026-11-27T01:00:00Z', newer = '2026-11-28T02:00:00Z';
  const success = {id:1,name:'SonarCloud Code Analysis',app:{id:12526},head_sha:b,
    status:'completed',conclusion:'success',started_at:start};
  const repeat = {...success,id:3,started_at:newer};
  const security = {...success,id:2,name:'SonarCloud',app:{id:57789}};
  function checksApi(checks) {
    return async p => p.includes('check-suites') ? {body:{total_count:1,check_suites:[{}]}} :
      {body:{total_count:checks.length,check_runs:checks}};
  }
  assert.equal(await q.verifySonar(checksApi([security,success]),b,start,1),1);
  assert.equal(await q.verifySonar(checksApi([success,repeat,security]),b,start,1),3);
  assert.equal(await q.verifySonar(checksApi([{...success,conclusion:'failure'},repeat]),b,start,1),3);
  for (const checks of [[],[security],[{...success,app:{id:1}}],[{...success,conclusion:'failure'}],
    [{...success,status:'in_progress'}],[{...success,head_sha:a}],[{...success,started_at:old}],
    [success,{...repeat,conclusion:'failure'}],[success,{...repeat,status:'in_progress'}],
    [success,{...repeat,status:'queued',started_at:null}],[success,{...repeat,started_at:'invalid'}],
    [success,{...success,id:4,conclusion:'failure'}]]) {
    await assert.rejects(q.verifySonar(checksApi(checks),b,start,1));
  }
  assert.equal(q.selectPrSonar([success,{...success,id:4}],b,start).id,4);
});

test('all supported activity types classify fresh positive identities; unsafe input stays full', async t => {
  const f=fixture(t); f.write('CONTEXT.md','# New context\n'); const head=f.commit(); const merge=f.merge();
  const current={...live,base:{...live.base,sha:f.base},head:{...live.head,sha:head},merge_commit_sha:merge};
  const currentApi=async p=>p.endsWith('/pulls/7')?{body:current}:p.includes('/git/ref/heads/')?{body:{ref:'refs/heads/master',object:{type:'commit',sha:f.base}}}:api(p);
  const previous=process.env.QUALIFICATION_TOOLS_SHA;
  process.env.QUALIFICATION_TOOLS_SHA=f.base;
  t.after(()=>{if(previous===undefined)delete process.env.QUALIFICATION_TOOLS_SHA;else process.env.QUALIFICATION_TOOLS_SHA=previous;});
  for(const action of ['opened','synchronize','reopened','ready_for_review']) {
    const result=await q.classify({eventName:'pull_request',event:{...event,pull_request:current,action},repo:f.repo,runSha:merge},currentApi);
    assert.equal(result.lane,'docs',result.reasons.join(';'));
  }
  for(const change of [{base:{...current.base,ref:'release/4.2.x'}},{head:{...current.head,repo:{id:1,full_name:'fork/repo'}}}]) {
    const pr={...current,...change};
    const result=await q.classify({eventName:'pull_request',event:{...event,pull_request:pr},repo:f.repo,runSha:merge},async()=>({body:pr}));
    assert.equal(result.lane,'full');
  }
  delete process.env.QUALIFICATION_TOOLS_SHA;
  assert.equal((await q.classify({eventName:'pull_request',event:{...event,pull_request:current},repo:f.repo,runSha:merge},currentApi)).lane,'full');
});

function edit(changes = {title: {from: 'Old title'}}) {
  return {...structuredClone(event), action: 'edited', number: 7, changes,
    pull_request: {...structuredClone(live), title: 'New title', body: 'New body'}};
}
test('only proven title and body edits omit qualification, including nullable bodies', () => {
  for (const changes of [{title: {from: 'Old title'}}, {body: {from: 'Old body'}},
    {title: {from: 'Old title'}, body: {from: ''}}]) {
    assert.equal(q.metadataOnly('pull_request', edit(changes)), true);
  }
  const removed = edit({body: {from: 'Old body'}});
  removed.pull_request.body = null;
  assert.equal(q.metadataOnly('pull_request', removed), true);
});
test('base retargets and source updates always require qualification', async () => {
  for (const changes of [{base: {ref: {from: 'release/4.2.x'}}},
    {title: {from: 'Old title'}, base: {ref: {from: 'release/4.2.x'}}},
    {head: {sha: {from: a}}}]) {
    assert.equal(q.metadataOnly('pull_request', edit(changes)), false);
  }
  for (const action of ['opened', 'synchronize', 'reopened']) {
    assert.equal(q.metadataOnly('pull_request', {...edit(), action}), false);
  }
  // Every edited event reaching normal qualification selects full, including ambiguous payloads.
  for (const changes of [undefined, {}, {title: {from: 'Old title'}}, {base: {ref: {from: 'other'}}}]) {
    const result = await q.classify({eventName: 'pull_request', event: {...edit(), changes}, repo: '.', runSha: c}, api);
    assert.equal(result.lane, 'full');
    assert.match(result.reasons[0], /Edited event/);
  }
});
test('missing malformed or ambiguous edits retain conservative qualification', () => {
  for (const changes of [null, [], {}, 'title', {title: null}, {title: {}}, {title: {from: 1}},
    {title: {from: null}}, {title: {from: 'New title'}}, {title: {from: 'Old title', extra: true}},
    {body: {from: {}}}, {body: {from: null}}, {unknown: {from: 'old'}},
    {title: {from: 'Old title'}, unknown: {from: 'old'}}]) {
    assert.equal(q.metadataOnly('pull_request', edit(changes)), false, JSON.stringify(changes));
  }
  for (const patch of [{changes: undefined}, {pull_request: null}, {number: 8}, {repository: {}},
    {before: a}, {after: b}]) {
    assert.equal(q.metadataOnly('pull_request', {...edit(), ...patch}), false);
  }
  for (const patch of [{state: 'closed'}, {number: 0}, {number: '7'}, {title: null}, {title: undefined},
    {body: undefined}, {body: 42},
    {merge_commit_sha: null}, {head: {sha: 'bad', repo: repoId}},
    {base: {...live.base, ref: ''}}, {base: {...live.base, sha: null}},
    {head: {...live.head, repo: {id: 1, full_name: 'fork/repo'}}}]) {
    const input = edit(); input.pull_request = {...input.pull_request, ...patch};
    assert.equal(q.metadataOnly('pull_request', input), false, JSON.stringify(patch));
  }
  for (const input of [undefined, null, {}, []]) assert.equal(q.metadataOnly('pull_request', input), false);
});
test('meaningful jobs share only their PR group; metadata and other events cannot enter it', () => {
  const policy = (input, eventName = 'pull_request', runId = 10, attempt = 1) =>
    q.qualificationEvent({eventName, event: input, runId, attempt, previewEnabled: false});
  const source = {...edit(), action: 'synchronize'};
  const meaningful = policy(source);
  const metadata = policy(edit());
  assert.equal(meaningful.metadata, false);
  assert.equal(metadata.metadata, true);
  assert.notEqual(metadata.group, meaningful.group);
  assert.notEqual(metadata.group, policy(edit(), 'pull_request', 11).group);
  assert.notEqual(metadata.group, policy(edit(), 'pull_request', 10, 2).group);
  assert.equal(meaningful.group, policy(source, 'pull_request', 11).group);
  assert.equal(meaningful.group, policy(edit({base: {ref: {from: 'other'}}})).group);
  assert.equal(meaningful.group, policy({...edit(), changes: null}).group);
  const other = {...source, number: 8, pull_request: {...source.pull_request, number: 8}};
  assert.notEqual(meaningful.group, policy(other).group);
  for (const eventName of ['merge_group', 'push', 'workflow_dispatch']) {
    assert.equal(policy(edit(), eventName).metadata, false);
    assert.notEqual(meaningful.group, policy(source, eventName).group);
    assert.notEqual(policy(source, eventName).group, policy(source, eventName, 11).group);
  }
  for (const input of [null, {}, {...source, number: 8}, {...source, repository: {}}]) {
    assert.notEqual(meaningful.group, policy(input).group);
  }
});
test('event CLI emits only routing outputs and a scope notice; malformed JSON fails without admission', t => {
  const directory = fs.mkdtempSync(path.join(os.tmpdir(), 'event-1127-'));
  t.after(() => fs.rmSync(directory, {recursive: true, force: true}));
  const input = path.join(directory, 'event.json'), output = path.join(directory, 'output');
  const summary = path.join(directory, 'summary');
  const run = () => execFileSync(process.execPath, [path.join(__dirname, 'pr-qualification.cjs'), 'event'], {
    cwd: directory, stdio: ['ignore', 'pipe', 'pipe'],
    env: {...process.env, GH_TOKEN: '', GITHUB_EVENT_NAME: 'pull_request', GITHUB_EVENT_PATH: input,
      GITHUB_OUTPUT: output, GITHUB_STEP_SUMMARY: summary, GITHUB_RUN_ID: '10', GITHUB_RUN_ATTEMPT: '1'},
  });
  fs.writeFileSync(input, JSON.stringify(edit()));
  run();
  assert.equal(fs.readFileSync(output, 'utf8'), `metadata_only=true\ndraft_preview=false\ntiming_policy=${q.DRAFT_PREVIEW_ENABLED ? 'draft-preview-v1' : 'inactive'}\nconcurrency_group=klum-pr-qualification-metadata-run-10-1\n`);
  assert.match(fs.readFileSync(summary, 'utf8'), /no new qualification/);
  assert.equal(fs.existsSync(path.join(directory, 'pr-qualification.json')), false);
  fs.unlinkSync(output);
  fs.writeFileSync(input, '{');
  assert.throws(run);
  assert.equal(fs.existsSync(output), false);
});
test('event CLI logs one bounded admission notice when live identity is unavailable', t => {
  const {repo} = fixture(t);
  const input = path.join(repo, 'event.json'), output = path.join(repo, 'output'), summary = path.join(repo, 'summary');
  fs.writeFileSync(input, JSON.stringify(timingInput().event));
  const stdout = execFileSync(process.execPath, [path.join(__dirname, 'pr-qualification.cjs'), 'event'], {
    cwd: repo, encoding: 'utf8',
    env: {...process.env, GH_TOKEN: '', GITHUB_EVENT_NAME: 'pull_request', GITHUB_EVENT_PATH: input,
      GITHUB_OUTPUT: output, GITHUB_STEP_SUMMARY: summary, GITHUB_RUN_ID: '10', GITHUB_RUN_ATTEMPT: '1'},
  });
  assert.equal(stdout.trim(), q.DRAFT_PREVIEW_ENABLED ? '::notice::Admission notice: Live identity check unavailable' : '');
  assert.match(fs.readFileSync(output, 'utf8'), /^draft_preview=false$/m);
  assert.equal(fs.existsSync(path.join(repo, 'pr-qualification.json')), false);
});
test('metadata is not a qualification lane and cannot satisfy selected producers', async () => {
  await assert.rejects(q.confirm({lane: 'metadata'}, edit(), {}, api), /Unknown qualification lane/);
  const result = {lane: 'full', identity: q.pin(event, live), eventName: 'pull_request', runSha: c};
  const required = ['policy_tests', 'prose_tests', 'build', 'annotation', 'junit', 'compatibility', 'landing', 'sonar'];
  const success = Object.fromEntries(required.map(name => [name, 'success']));
  for (const name of required) {
    for (const outcome of ['skipped', 'cancelled', 'failure', undefined]) {
      await assert.rejects(q.confirm(result, event, {...success, [name]: outcome}, api), /Selected validation/);
    }
  }
});
test('queued qualification binds Sonar freshness to the successful current-attempt build step', async () => {
  const queued = '2026-11-28T01:00:00Z', olderAnalysis = '2026-11-28T01:30:00Z';
  const started = '2026-11-28T02:00:00Z', ended = '2026-11-28T03:00:00Z';
  const run = {id: 10, run_attempt: 2, run_started_at: queued};
  const build = {name: 'Build with Gradle', status: 'completed', conclusion: 'success', started_at: started, completed_at: ended};
  const job = {id: 20, name: 'PR qualification', run_id: 10, run_attempt: 2, head_sha: b, status: 'in_progress', steps: [build]};
  const jobsApi = jobs => async p => {
    assert.equal(p, '/repos/klum-dsl/klum-ast/actions/runs/10/attempts/2/jobs?per_page=100&page=1');
    return {body: {total_count: jobs.length, jobs}};
  };
  assert.equal(await q.fullBuildStart(jobsApi([job]), run, b), started);
  assert.equal(await q.fullBuildStart(jobsApi([{id: 21, name: 'PR event classification'}, job]), run, b), started);
  const old = {id: 1, name: 'SonarCloud Code Analysis', app: {id: 12526}, head_sha: b,
    status: 'completed', conclusion: 'success', started_at: olderAnalysis};
  assert.equal(q.selectPrSonar([old], b, queued).id, 1);
  assert.equal(q.selectPrSonar([old], b, await q.fullBuildStart(jobsApi([job]), run, b)), undefined);
  assert.equal(q.selectPrSonar([old, {...old, id: 2, started_at: ended}], b, started).id, 2);
  for (const jobs of [[], [job, job], [job, {...job, id: 21}], [{...job, name: 'Metadata edit (no qualification)'}],
    [{...job, run_id: 11}], [{...job, run_attempt: 1}], [{...job, head_sha: a}],
    [{...job, status: 'completed'}], [{...job, steps: []}], [{...job, steps: [build, build]}]]) {
    await assert.rejects(q.fullBuildStart(jobsApi(jobs), run, b));
  }
  for (const patch of [{conclusion: 'failure'}, {conclusion: 'cancelled'}, {status: 'queued'},
    {started_at: olderAnalysis, completed_at: queued}, {started_at: 'invalid'}, {started_at: '2026-11-27T00:00:00Z'}]) {
    await assert.rejects(q.fullBuildStart(jobsApi([{...job, steps: [{...build, ...patch}]}]), run, b));
  }
});
test('PR triggering and final validation do not hide retargets or selected work', () => {
  const pr=fs.readFileSync(path.resolve(__dirname,'../workflows/pr-qualification.yml'),'utf8');
  assert.ok(!pr.includes('paths-ignore:')); assert.ok(!pr.includes('branches:')); assert.ok(!pr.includes('pull_request_target:'));
  assert.match(pr,/types: \[ opened, synchronize, reopened, edited, ready_for_review \]/);
  assert.match(pr,/name: Confirm selected validation\n        if: always\(\)/);
});
test('shallow history and empty net diffs refuse prose', t => {
  const f=fixture(t); f.write('CONTEXT.md','# New\n'); f.commit(); f.write('CONTEXT.md','# Context\n'); const head=f.commit(); const merge=f.merge();
  assert.throws(()=>q.classifyGit(f.repo,f.base,head,merge),/Empty/);
  const shallow=path.join(os.tmpdir(),`shallow-1127-${process.pid}`);
  t.after(()=>fs.rmSync(shallow,{recursive:true,force:true}));
  execFileSync('git',['clone','-q','--depth=1',`file://${f.repo}`,shallow]);
  assert.throws(()=>q.classifyGit(shallow,f.base,head,merge),/Shallow/);
});
test('ambiguous merge bases and altered integration content refuse prose', t => {
  const f=fixture(t); f.write('CONTEXT.md','# New\n'); const head=f.commit(); let merge=f.merge();
  f.write('CONTEXT.md','# Integration changed\n'); f.git('add','.'); f.git('commit','--amend','-qm','altered merge'); merge=f.git('rev-parse','HEAD');
  assert.throws(()=>q.classifyGit(f.repo,f.base,head,merge),/Merge changed/);
  const tree=f.git('rev-parse',`${f.base}^{tree}`);
  const left=f.git('commit-tree',tree,'-p',f.base,'-m','left');
  const right=f.git('commit-tree',tree,'-p',f.base,'-m','right');
  const base=f.git('commit-tree',tree,'-p',left,'-p',right,'-m','base');
  const crissHead=f.git('commit-tree',tree,'-p',right,'-p',left,'-m','head');
  const crissMerge=f.git('commit-tree',tree,'-p',base,'-p',crissHead,'-m','merge');
  assert.throws(()=>q.classifyGit(f.repo,base,crissHead,crissMerge),/unique merge base/);
});
test('live ref advancement and identity API failure cannot produce success', async () => {
  const result={lane:'docs',identity:q.pin(event,live),eventName:'pull_request',runSha:c};
  const outcomes={policy_tests:'success',prose_tests:'success',docs:'success'};
  await assert.rejects(q.confirm(result,event,outcomes,async p=>p.includes('/git/ref/heads/')?{body:{ref:'refs/heads/master',object:{type:'commit',sha:b}}}:api(p)),/Live base tip/);
  await assert.rejects(q.confirm(result,event,outcomes,async p=>p.includes('/git/ref/')?Promise.reject(new Error('API unavailable')):api(p)),/API unavailable/);
});

test('already stale merge selecting full can never qualify a different pinned merge', async () => {
  const result=await q.classify({eventName:'pull_request',event,repo:'.',runSha:'d'.repeat(40)},api);
  assert.equal(result.lane,'full');
  const outcomes=Object.fromEntries(['policy_tests','prose_tests','build','annotation','junit','compatibility','landing','sonar'].map(name=>[name,'success']));
  await assert.rejects(q.confirm(result,event,outcomes,api),/Tested merge differs/);
});

test('known noneligible full changes preserve their complete enumeration for audit', t => {
  const f=fixture(t); f.write('source.java','code\n'); f.write('CONTEXT.md','# New\n'); const head=f.commit();
  const report={};
  assert.throws(()=>q.classifyGit(f.repo,f.base,head,f.merge(),report),/path\/status/);
  assert.equal(report.mergeBase,f.base);
  assert.deepEqual(report.records.flatMap(record=>record.paths),['CONTEXT.md','source.java']);
});

// Regression controls for the D3 timing amendment; no scheduler or hosted race simulator.
function timingInput(pr = {...live, draft: true}, action = 'synchronize') {
  const inputEvent = {...event, action, pull_request: pr};
  return {eventName: 'pull_request', event: inputEvent, runId: 10, attempt: 1,
    runSha: pr.merge_commit_sha, toolsSha: pr.base.sha, previewEnabled: true};
}
function identityApi(pr) {
  return async p => p.endsWith('/pulls/7') ? {body: structuredClone(pr)} :
    {body: {ref: `refs/heads/${pr.base.ref}`, object: {type: 'commit', sha: pr.base.sha}}};
}
test('inactive timing retains actual qualification; metadata omits without identity reads in either mode', async () => {
  const unavailable = async () => { throw new Error('must not read API'); };
  const inactive = await q.routeEvent({...timingInput(), previewEnabled: false}, unavailable);
  assert.equal(inactive.preview, false);
  assert.equal(inactive.timingPolicy, 'inactive');
  for (const previewEnabled of [true, false]) {
    const metadata = await q.routeEvent({...timingInput(), event: edit(), previewEnabled}, unavailable);
    assert.equal(metadata.metadata, true); assert.equal(metadata.preview, false);
    assert.match(metadata.group, /metadata-run-10-1$/);
  }
  assert.throws(() => q.preview({...timingInput(), previewEnabled: false}), /inactive/);
});
test('only exact live same-repository drafts enter preview; unknown fork retarget and tooling inputs decline preview', async () => {
  const input = timingInput(), draft = input.event.pull_request;
  for (const action of ['opened', 'synchronize', 'reopened']) {
    const result = await q.routeEvent({...input, event: {...input.event, action}}, identityApi(draft));
    assert.equal(result.preview, true); assert.match(result.group, /preview-pr-7$/);
  }
  for (const patch of [{draft: undefined}, {draft: 'true'}, {draft: false}, {state: 'closed'},
    {mergeable: null}, {mergeable: false}, {merge_commit_sha: null},
    {base: {...draft.base, sha: b}}, {base: {...draft.base, ref: 'release/4.2.x'}},
    {head: {...draft.head, repo: {id: 1, full_name: 'fork/repo'}}}]) {
    const changed = {...draft, ...patch};
    assert.equal((await q.routeEvent(input, identityApi(changed))).preview, false, JSON.stringify(patch));
  }
  for (const patch of [{toolsSha: b}, {runSha: b}, {event: {...input.event, action: 'ready_for_review'}},
    {event: {...input.event, action: 'edited', changes: {base: {ref: {from: 'other'}}}}},
    {event: {...input.event, action: 'edited'}}, {event: {...input.event, number: 8}}]) {
    assert.equal((await q.routeEvent({...input, ...patch}, identityApi(draft))).preview, false);
  }
  const unavailable = await q.routeEvent(input, async () => {throw new Error('raw response\n::warning::untrusted');});
  assert.equal(unavailable.preview, false);
  assert.equal(unavailable.reason, 'Live identity check unavailable');
});
test('preview ready and metadata namespaces isolate pending and redraft arrivals in either order', async () => {
  const draftInput = timingInput(), draft = draftInput.event.pull_request;
  const promotion = timingInput(live, 'ready_for_review');
  const ready = await q.routeEvent(promotion, identityApi(live));
  assert.match(ready.group, /ready-pr-7$/); assert.equal(ready.preview, false);
  const duplicate = await q.routeEvent({...promotion, runId: 11}, identityApi(live));
  assert.equal(duplicate.group, ready.group); // both run; no success or dedup inferred from grouping
  for (const input of [draftInput, timingInput(draft), {...draftInput, runId: 11}]) {
    for (const current of [draft, live]) {
      const preview = await q.routeEvent(input, identityApi(current));
      assert.notEqual(preview.group, ready.group);
    }
  }
  // A stale full event rejected at admission cannot replace the genuine ready pending slot.
  for (const current of [draft, {...live, head: {...live.head, sha: a}}, {...live, base: {...live.base, sha: b}}]) {
    const stale = await q.routeEvent(promotion, identityApi(current));
    assert.notEqual(stale.group, ready.group); assert.equal(stale.preview, false);
  }
  const metadata = await q.routeEvent({...promotion, event: edit()}, identityApi(live));
  assert.notEqual(metadata.group, ready.group);
  // A later new promotion asks for qualification again even with unchanged source identities.
  assert.equal((await q.routeEvent({...promotion, runId: 12}, identityApi(live))).preview, false);
});
test('ready confirmation rejects live redraft and unknown readiness even after every full producer succeeds', async () => {
  const result = {lane: 'full', eventName: 'pull_request', runSha: c, identity: q.pin(event, live)};
  const outcomes = Object.fromEntries(['policy_tests','prose_tests','build','annotation','junit','compatibility','landing','sonar']
    .map(name => [name, 'success']));
  await q.confirm(result, event, outcomes, api, true);
  // A transient mergeability recomputation after metadata does not change pinned ready identity.
  await q.confirm(result, event, outcomes, identityApi({...live, mergeable: null}), true);
  for (const draft of [true, null, undefined, 'false']) {
    await assert.rejects(q.confirm(result, event, outcomes, identityApi({...live, draft}), true), /readiness/);
  }
  await assert.rejects(q.confirm({...result, lane: 'preview'}, event, outcomes, api, true), /Unknown/);
  const staleEvent = {...event, pull_request: {...live, base: {...live.base, sha: b}}};
  await assert.rejects(q.confirm(result, staleEvent, outcomes, api, true), /identity differs/);
});
test('promotion without push runs complete positive prose admission or full for earlier code', async t => {
  const f = fixture(t); f.write('CONTEXT.md', '# New\n'); let head = f.commit(), merge = f.merge();
  const previous = process.env.QUALIFICATION_TOOLS_SHA; process.env.QUALIFICATION_TOOLS_SHA = f.base;
  t.after(() => { if (previous === undefined) delete process.env.QUALIFICATION_TOOLS_SHA; else process.env.QUALIFICATION_TOOLS_SHA = previous; });
  async function classifyCurrent() {
    const current = {...live, base: {...live.base, sha: f.base}, head: {...live.head, sha: head}, merge_commit_sha: merge};
    const input = {...timingInput(current, 'ready_for_review'), repo: f.repo};
    await q.readyIdentity(input.event, identityApi(current), f.repo, merge, true);
    return q.classify(input, identityApi(current));
  }
  assert.equal((await classifyCurrent()).lane, 'docs');
  f.git('checkout', '-q', 'topic'); f.write('source.java', 'code\n'); f.commit();
  f.write('CONTEXT.md', '# Final prose\n'); head = f.commit();
  f.git('checkout', '-q', 'master'); f.git('reset', '--hard', f.base); f.git('checkout', '-q', 'topic'); merge = f.merge();
  assert.equal((await classifyCurrent()).lane, 'full');
});
test('preview rejects stale checkout and tooling and checks complete diff whitespace', async t => {
  const f = fixture(t); f.write('source.java', 'new code\n'); const head = f.commit(), merge = f.merge();
  const draft = {...live, draft: true, base: {...live.base, sha: f.base}, head: {...live.head, sha: head}, merge_commit_sha: merge};
  const input = {...timingInput(draft), repo: f.repo};
  q.previewWhitespace(f.repo, {base: f.base, head});
  assert.throws(() => q.preview({...input, toolsSha: a}), /not positively admitted/);
  assert.throws(() => q.preview({...input, runSha: a}), /identity differs/);
  assert.throws(() => q.preview({...input, toolsDirectory: f.repo}), /tooling differs/);
  await assert.rejects(q.readyIdentity(input.event, identityApi(draft), f.repo, merge, true), /withheld before product/);
  f.git('checkout', '-q', 'topic');
  assert.throws(() => q.preview(input), /Actual checkout/);
  f.write('source.java', 'trailing whitespace \n'); f.commit();
  f.write('CONTEXT.md', '# Last prose\n'); const badHead = f.commit();
  assert.throws(() => q.previewWhitespace(f.repo, {base: f.base, head: badHead}), /Git failed/);
});

test('preview CLI uses base checks without credentials or persisted evidence', t => {
  const f = fixture(t);
  f.git('checkout', '-q', 'master');
  f.write('.github/scripts/pr-qualification.test.cjs',
    "const {test}=require('node:test');const assert=require('node:assert/strict');" +
    "test('installed policy without credentials',()=>assert.equal(process.env.GH_TOKEN,undefined));\n");
  const base = f.commit(); f.git('checkout', '-B', 'topic', base);
  // Candidate tests must not be executed by preview.
  f.write('.github/scripts/pr-qualification.test.cjs', "throw new Error('candidate policy must not run');\n");
  const head = f.commit(), merge = f.merge();
  const tools = path.join(f.repo, 'base-tools');
  f.git('clone', '-q', '--no-hardlinks', f.repo, tools);
  execFileSync('git', ['-C', tools, 'checkout', '-q', '--detach', base]);
  const payload = path.join(f.repo, 'event.json'), summary = path.join(f.repo, 'summary');
  const draft = {...live, draft: true, mergeable: null, base: {...live.base, sha: base}, head: {...live.head, sha: head}, merge_commit_sha: merge};
  fs.writeFileSync(payload, JSON.stringify({...event, action: 'synchronize', pull_request: draft}));
  const environment = {...process.env, GITHUB_EVENT_PATH: payload, GITHUB_SHA: merge, GITHUB_STEP_SUMMARY: summary,
    QUALIFICATION_TOOLS_SHA: base, QUALIFICATION_TOOLS_DIRECTORY: tools};
  for (const name of ['GH_TOKEN', 'GITHUB_TOKEN', 'SONAR_TOKEN']) delete environment[name];
  // Exercise an activated installed command without activating this checkout.
  const script = path.join(f.repo, 'preview.cjs');
  fs.writeFileSync(script, fs.readFileSync(path.join(__dirname, 'pr-qualification.cjs'), 'utf8')
    .replace('const DRAFT_PREVIEW_ENABLED = false;', 'const DRAFT_PREVIEW_ENABLED = true;'));
  fs.copyFileSync(path.join(__dirname, 'verify-release-ci.cjs'), path.join(f.repo, 'verify-release-ci.cjs'));
  const output = execFileSync(process.execPath, [script, 'preview'],
    {cwd: f.repo, env: environment, encoding: 'utf8', stdio: ['ignore', 'pipe', 'pipe']});
  assert.match(output, /PASS: complete-diff/);
  assert.match(output, /PASS: installed-base Node/);
  assert.match(fs.readFileSync(summary, 'utf8'), /No Gradle, JUnit, coverage, Sonar or merge qualification/);
  assert.equal(fs.existsSync(path.join(f.repo, 'pr-qualification.json')), false);
});

test('active draft preview rejection fails closed before work while inactive drafts keep ordinary qualification', async t => {
  const f = fixture(t); f.write('source.java', 'code\n'); const head = f.commit(), merge = f.merge();
  const draft = {...live, draft: true, mergeable: null, base: {...live.base, sha: f.base},
    head: {...live.head, sha: head}, merge_commit_sha: merge};
  const input = {...timingInput(draft), repo: f.repo};
  const routed = await q.routeEvent(input, identityApi(draft));
  assert.equal(routed.preview, false);
  assert.match(routed.reason, /mergeability unknown/);
  await assert.rejects(q.readyIdentity(input.event, identityApi(draft), f.repo, merge, true), /withheld before product work/);
  await q.readyIdentity(input.event, identityApi(draft), f.repo, merge, false);
  const stale = {...draft, base: {...draft.base, sha: a}};
  await assert.rejects(q.readyIdentity(input.event, identityApi(stale), f.repo, merge, true));
});

test('current ready forks and retargets keep real full qualification while stale identity is rejected', async t => {
  const f = fixture(t); f.write('CONTEXT.md', '# New\n'); const head = f.commit(), merge = f.merge();
  const current = {...live, base: {...live.base, sha: f.base}, head: {...live.head, sha: head}, merge_commit_sha: merge};
  for (const patch of [{head: {...current.head, repo: {id: 1, full_name: 'fork/repo'}}},
    {base: {...current.base, ref: 'release/4.2.x'}}]) {
    const ready = {...current, ...patch};
    const input = {...timingInput(ready, 'ready_for_review'), repo: f.repo};
    await q.readyIdentity(input.event, identityApi(ready), f.repo, merge, true);
    assert.equal((await q.classify(input, identityApi(ready))).lane, 'full');
  }
  const input = {...timingInput(current, 'ready_for_review'), repo: f.repo};
  await assert.rejects(q.readyIdentity(input.event, identityApi({...current, head: {...current.head, sha: a}}), f.repo, merge, true), /identity changed/);
});
