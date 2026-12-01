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
// Issue #1127: routing is conservative; only a complete positive classification may omit full work.
const {spawnSync, execFileSync} = require('node:child_process');
const fs = require('node:fs');
const path = require('node:path');
const os = require('node:os');
const {TextDecoder} = require('node:util');
const {githubApi, list} = require('./verify-release-ci.cjs');
const REPOSITORY = 'klum-dsl/klum-ast';
const REPOSITORY_ID = 40505913;
const SONAR_APP = 12526;
const ROOT = `/repos/${REPOSITORY}`;
const SHA = /^[0-9a-f]{40}$/;
const ALLOW = /^(?:CONTEXT\.md|docs\/adr\/[^/]+\.md|docs\/implementation\/(?:evidence\/)?[^/]+\.md)$/;
const MAX_BYTES = 1048576;
// Activation requires a separate reviewed change after maintainer trust review and pilot approval.
// This is read from committed base tooling, never a PR label, repository variable or candidate input.
const DRAFT_PREVIEW_ENABLED = false;
const TIMING_ACTIVITIES = ['opened', 'synchronize', 'reopened', 'ready_for_review', 'converted_to_draft'];
function requireEvidence(condition, message) { if (!condition) throw new Error(message); }
function decode(bytes) { return new TextDecoder('utf-8', {fatal: true}).decode(bytes); }
function git(repo, ...args) {
  const result = spawnSync('git', ['-C', repo, ...args], {
    timeout: 30000, maxBuffer: 4 * MAX_BYTES, stdio: ['ignore', 'pipe', 'pipe'],
    env: {...process.env, GIT_NO_REPLACE_OBJECTS: '1', GIT_NO_LAZY_FETCH: '1', GIT_TERMINAL_PROMPT: '0'},
  });
  requireEvidence(!result.error && result.status === 0 && result.stderr.length === 0, 'Git failed, warned or timed out');
  return result.stdout;
}
function parseRaw(bytes) {
  requireEvidence(bytes.length > 0 && bytes.length <= MAX_BYTES && bytes.at(-1) === 0, 'Empty, oversized or truncated diff');
  const fields = decode(bytes).slice(0, -1).split('\0');
  const records = [];
  const seen = new Set();
  for (let i = 0; i < fields.length;) {
    const match = /^:([0-7]{6}) ([0-7]{6}) ([0-9a-f]{40}) ([0-9a-f]{40}) ([A-Z][0-9]*)$/.exec(fields[i++]);
    requireEvidence(match, 'Malformed diff header');
    const [, oldMode, newMode, oldOid, newOid, status] = match;
    const count = /^[RC]/.test(status) ? 2 : 1;
    requireEvidence(i + count <= fields.length, 'Truncated paths');
    const paths = fields.slice(i, i += count);
    for (const path of paths) {
      requireEvidence(path && !/[\x00-\x1f\x7f]/.test(path) && !seen.has(path), 'Invalid or duplicate path');
      seen.add(path);
    }
    records.push({status, paths, oldMode, newMode, oldOid, newOid});
  }
  requireEvidence(records.length <= 500, 'Diff exceeds 500-file routing budget');
  return records;
}
function classifyChanges(repo, base, head, report = {}) {
  requireEvidence([base, head].every(sha => SHA.test(sha)), 'Full SHA required');
  requireEvidence(decode(git(repo, 'rev-parse', '--is-shallow-repository')).trim() === 'false', 'Shallow history');
  for (const sha of [base, head]) {
    requireEvidence(decode(git(repo, 'rev-parse', `${sha}^{commit}`)).trim() === sha, 'Missing commit');
  }
  const bases = decode(git(repo, 'merge-base', '--all', base, head)).trim().split('\n');
  requireEvidence(bases.length === 1 && SHA.test(bases[0]), 'No unique merge base');
  const records = parseRaw(git(repo, 'diff', '--raw', '-z', '--no-abbrev', '--no-ext-diff', '--no-textconv',
    '--ignore-submodules=none', '--find-renames=50%', '--find-copies=50%', '--find-copies-harder', bases[0], head, '--'));
  // Preserve the complete known set even when an eligibility guard below selects full.
  Object.assign(report, {mergeBase: bases[0], records});
  let total = 0;
  for (const record of records) {
    requireEvidence(['A', 'M'].includes(record.status) && record.paths.every(path => ALLOW.test(path)), 'Non-allowlisted path/status');
    requireEvidence(record.newMode === '100644' && record.oldMode === (record.status === 'A' ? '000000' : '100644'), 'Non-regular file mode');
    for (const oid of [record.oldOid, record.newOid].filter(oid => oid !== '0'.repeat(40))) {
      const size = Number(decode(git(repo, 'cat-file', '-s', oid)).trim());
      total += size;
      requireEvidence(Number.isSafeInteger(size) && size <= 262144 && total <= MAX_BYTES, 'Blob routing budget exceeded');
      const blob = git(repo, 'cat-file', 'blob', oid);
      requireEvidence(blob.length === size && !blob.includes(0), 'Binary or incomplete blob');
      requireEvidence(!decode(blob).startsWith('version https://git-lfs.github.com/spec/v1'), 'LFS pointer');
    }
  }
  return {mergeBase: bases[0], records};
}
function classifyGit(repo, base, head, merge, report = {}) {
  requireEvidence(SHA.test(merge), 'Full merge SHA required');
  const changes = classifyChanges(repo, base, head, report);
  const parents = decode(git(repo, 'show', '-s', '--format=%P', merge)).trim().split(' ');
  requireEvidence(parents.length === 2 && parents[0] === base && parents[1] === head, 'Merge parents differ from pinned base/head');
  for (const record of changes.records) {
    // The integration tree must retain the same admitted bytes/mode, without conflict resolutions.
    requireEvidence(decode(git(repo, 'ls-tree', merge, '--', record.paths[0])).trim() ===
      `100644 blob ${record.newOid}\t${record.paths[0]}`, 'Merge changed admitted content');
  }
  return changes;
}
function localProse(baseRef, headRef = 'HEAD') {
  requireEvidence(baseRef, 'Usage: node .github/scripts/pr-qualification.cjs local BASE [HEAD]');
  const repo = process.cwd();
  const resolve = ref => decode(git(repo, 'rev-parse', '--verify', '--end-of-options', `${ref}^{commit}`)).trim();
  const base = resolve(baseRef), head = resolve(headRef);
  const changes = classifyChanges(repo, base, head);
  const directory = fs.mkdtempSync(path.join(os.tmpdir(), 'klum-prose-'));
  try {
    const manifest = path.join(directory, 'classification.json');
    fs.writeFileSync(manifest, JSON.stringify({...changes, lane: 'docs', identity: {head, merge: head}}));
    console.log(`Local prose checks at committed head ${head}; no integration or hosted qualification claim.`);
    execFileSync(path.join(repo, 'gradlew'), ['verifyProseDocumentation', '--no-daemon',
      `-PproseObjectDirectory=${repo}`, `-PproseClassificationFile=${manifest}`], {stdio: 'inherit'});
  } finally { fs.rmSync(directory, {recursive: true, force: true}); }
}
function repoMatches(repo) { return repo?.id === REPOSITORY_ID && repo.full_name === REPOSITORY; }
function object(value) { return value !== null && typeof value === 'object' && !Array.isArray(value); }
function metadataOnly(eventName, event) {
  if (eventName !== 'pull_request' || event?.action !== 'edited') return false;
  const pr = event.pull_request, changes = event.changes;
  if (!repoMatches(event.repository) || !repoMatches(pr?.base?.repo) || !repoMatches(pr?.head?.repo) ||
      !Number.isSafeInteger(pr?.number) || pr.number < 1 || event.number !== pr.number || pr.state !== 'open' ||
      ![pr.head.sha, pr.base.sha, pr.merge_commit_sha].every(sha => typeof sha === 'string' && SHA.test(sha)) ||
      typeof pr.title !== 'string' || !(pr.body === null || typeof pr.body === 'string') ||
      typeof pr.base.ref !== 'string' || !pr.base.ref || !object(changes) ||
      Object.hasOwn(event, 'before') || Object.hasOwn(event, 'after')) return false;
  const fields = Object.keys(changes);
  return fields.length > 0 && fields.every(field => {
    if (!['title', 'body'].includes(field)) return false;
    const change = changes[field];
    return object(change) && Object.keys(change).length === 1 && Object.hasOwn(change, 'from') &&
      typeof change.from === 'string' && change.from !== pr[field];
  });
}
function qualificationEvent({eventName, event, runId, attempt, previewEnabled = DRAFT_PREVIEW_ENABLED}) {
  const metadata = metadataOnly(eventName, event);
  const number = event?.pull_request?.number;
  const identifiedPr = eventName === 'pull_request' && repoMatches(event?.repository) &&
    Number.isSafeInteger(number) && number > 0 && event.number === number;
  const draftRequest = event?.pull_request?.draft === true || event?.action === 'converted_to_draft';
  // Unknown/stale active requests use a per-run ready scope until live identity positively agrees.
  const scope = metadata ? 'metadata' : draftRequest ? 'preview' : 'ready';
  const grouped = identifiedPr && !metadata && (!previewEnabled || draftRequest);
  const group = grouped ? `pr-${number}` : `run-${runId}-${attempt}`;
  return {metadata, preview: false, timingPolicy: previewEnabled ? 'draft-preview-v1' : 'inactive',
    group: `klum-pr-qualification-${scope}-${group}`};
}
function identitySignature(identity) {
  // Mergeability is a preview admission fact, not a revision; GitHub can recompute it after metadata edits.
  const pinned = {...identity};
  delete pinned.mergeable;
  return JSON.stringify(pinned);
}
function timingIdentity(event, identity, draft, runSha) {
  const pr = event.pull_request;
  requireEvidence(typeof pr?.draft === 'boolean' && pr.draft === draft && identity.draft === draft,
    'PR readiness changed or unknown');
  requireEvidence(event.number === identity.number && pr.state === 'open' && repoMatches(pr.base?.repo) &&
    pr.base.sha === identity.base && pr.merge_commit_sha === identity.merge && runSha === identity.merge &&
    Number.isSafeInteger(identity.sourceRepositoryId) && identity.sourceRepositoryId > 0 &&
    typeof identity.sourceRepository === 'string' && identity.sourceRepository.length > 0 &&
    pr.head?.repo?.id === identity.sourceRepositoryId && pr.head.repo.full_name === identity.sourceRepository,
    'Event/base/head/merge identity differs');
}
function previewIdentity(event, identity, runSha, toolsSha) {
  timingIdentity(event, identity, true, runSha);
  requireEvidence(TIMING_ACTIVITIES.includes(event.action) && event.action !== 'ready_for_review' &&
    !event.changes && repoMatches(event.pull_request.head?.repo) && identity.mergeable === true &&
    identity.target === 'master' && identity.sameRepository &&
    toolsSha === identity.base, 'Draft preview not positively admitted');
}
async function routeEvent(input, api) {
  const result = qualificationEvent(input);
  if (result.metadata || result.timingPolicy === 'inactive' || input.eventName !== 'pull_request') return result;
  try {
    const identity = await readIdentity(input.event, api);
    if (input.event.pull_request?.draft === true) {
      previewIdentity(input.event, identity, input.runSha, input.toolsSha);
      result.preview = true;
    } else {
      timingIdentity(input.event, identity, false, input.runSha);
      requireEvidence(TIMING_ACTIVITIES.includes(input.event.action) && !input.event.changes,
        'Unknown or edited event retains isolated full fallback');
      result.group = `klum-pr-qualification-ready-pr-${identity.number}`;
    }
  } catch (error) { result.reason = error.message; }
  return result;
}
function checkoutIdentity(repo, identity) {
  requireEvidence(decode(git(repo, 'rev-parse', 'HEAD')).trim() === identity.merge, 'Actual checkout differs from merge');
  const parents = decode(git(repo, 'show', '-s', '--format=%P', identity.merge)).trim().split(' ');
  requireEvidence(parents.length === 2 && parents[0] === identity.base && parents[1] === identity.head,
    'Merge parents differ from pinned base/head');
}
async function readyIdentity(event, api, repo, runSha, previewEnabled = DRAFT_PREVIEW_ENABLED) {
  const identity = await readIdentity(event, api);
  if (previewEnabled) timingIdentity(event, identity, false, runSha);
  checkoutIdentity(repo, identity);
  return identity;
}
async function previewStart(input, api) {
  requireEvidence(input.previewEnabled ?? DRAFT_PREVIEW_ENABLED, 'Draft preview inactive');
  const identity = await readIdentity(input.event, api);
  previewIdentity(input.event, identity, input.runSha, input.toolsSha);
  checkoutIdentity(input.repo, identity);
  return {lane: 'preview', identity, runSha: input.runSha, toolsSha: input.toolsSha,
    commands: ['complete-diff git diff --check', 'base Node qualification regressions'],
    omissions: ['Gradle', 'JUnit', 'coverage', 'Sonar', 'merge qualification']};
}
function previewChecks(result, repo, toolsDirectory) {
  requireEvidence(result.lane === 'preview', 'Not preview evidence');
  checkoutIdentity(repo, result.identity);
  requireEvidence(decode(git(toolsDirectory, 'rev-parse', 'HEAD')).trim() === result.toolsSha &&
    result.toolsSha === result.identity.base, 'Preview tooling differs from pinned base');
  previewWhitespace(repo, result.identity);
  execFileSync(process.execPath, ['--test', path.join(toolsDirectory, '.github/scripts/pr-qualification.test.cjs')],
    {cwd: toolsDirectory, stdio: 'inherit', timeout: 90000});
  result.outcomes = {identity: 'success', whitespace: 'success', baseNodeTests: 'success'};
}
function previewWhitespace(repo, identity) {
  requireEvidence(decode(git(repo, 'rev-parse', '--is-shallow-repository')).trim() === 'false', 'Shallow history');
  const bases = decode(git(repo, 'merge-base', '--all', identity.base, identity.head)).trim().split('\n');
  requireEvidence(bases.length === 1 && SHA.test(bases[0]), 'No unique merge base');
  // No prose allowlist: check the whole PR delta, including earlier executable commits.
  git(repo, 'diff', '--check', '--no-ext-diff', '--no-textconv', bases[0], identity.head, '--');
}
async function previewConfirm(result, event, api, previewEnabled = DRAFT_PREVIEW_ENABLED) {
  requireEvidence(previewEnabled && result.lane === 'preview', 'Draft preview inactive or unknown');
  requireEvidence(['identity', 'whitespace', 'baseNodeTests'].every(name => result.outcomes?.[name] === 'success'),
    'Preview checks missing or unsuccessful');
  const current = await readIdentity(event, api);
  previewIdentity(event, current, result.runSha, result.toolsSha);
  requireEvidence(identitySignature(current) === identitySignature(result.identity), 'Draft identity changed during preview');
}
function pin(event, live) {
  const pr = event.pull_request;
  requireEvidence(Number.isSafeInteger(pr?.number) && pr.number > 0 && live?.number === pr.number && live.state === 'open', 'Missing active PR');
  requireEvidence(repoMatches(event.repository) && repoMatches(live.base?.repo) &&
    live.head?.sha === pr.head?.sha && live.base?.ref === pr.base?.ref, 'PR event identity changed');
  requireEvidence([live.head.sha, live.base.sha, live.merge_commit_sha].every(sha => typeof sha === 'string' && SHA.test(sha)), 'Missing pinned revisions');
  return {number: live.number, head: live.head.sha, base: live.base.sha, target: live.base.ref,
    merge: live.merge_commit_sha, sameRepository: repoMatches(live.head.repo), draft: live.draft, mergeable: live.mergeable,
    sourceRepositoryId: live.head.repo?.id, sourceRepository: live.head.repo?.full_name};
}
async function readIdentity(event, api) {
  const identity = pin(event, (await api(`${ROOT}/pulls/${event.pull_request?.number}`)).body);
  const {body: ref} = await api(`${ROOT}/git/ref/heads/${encodeURIComponent(identity.target)}`);
  requireEvidence(ref.ref === `refs/heads/${identity.target}` && ref.object?.type === 'commit' &&
    ref.object.sha === identity.base, 'Live base tip differs from PR merge evidence');
  return identity;
}
async function classify({eventName, event, repo, runSha, previewEnabled = DRAFT_PREVIEW_ENABLED}, api) {
  const result = {version: 1, lane: 'full', started: Date.now(), runSha, eventName, eventBase: event.pull_request?.base?.sha, toolsSha: process.env.QUALIFICATION_TOOLS_SHA, reasons: [], records: []};
  try {
    requireEvidence(eventName === 'pull_request', 'Only pull_request can admit prose');
    result.identity = await readIdentity(event, api);
    requireEvidence([...TIMING_ACTIVITIES, 'edited'].includes(event.action), 'Unsupported PR activity');
    if (previewEnabled) timingIdentity(event, result.identity, false, runSha);
    requireEvidence(event.action !== 'edited', 'Edited event not omitted by metadata gate requires full qualification');
    requireEvidence(result.identity.target === 'master' && result.identity.sameRepository &&
      !event.changes?.base && result.identity.merge === runSha, 'Fork, retarget, unsupported base or stale merge input');
    // Only committed base tooling can classify. Its checkout must be this pinned base.
    requireEvidence(process.env.QUALIFICATION_TOOLS_SHA === result.identity.base, 'Trusted base tooling unavailable or stale');
    Object.assign(result, classifyGit(repo, result.identity.base, result.identity.head, result.identity.merge, result));
    result.lane = 'docs';
    result.reasons = ['Complete merge-base allowlist under maintainer/Hive qualification policy'];
  } catch (error) { result.reasons = [error.message]; }
  result.classificationMs = Date.now() - result.started;
  return result;
}
function timestamp(value) {
  requireEvidence(typeof value === 'string' && /^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}Z$/.test(value) &&
    Number.isFinite(Date.parse(value)) && new Date(value).toISOString() === value.replace('Z', '.000Z'), 'Malformed check/attempt timestamp');
  return Date.parse(value);
}
function selectPrSonar(checks, sha, notBefore) {
  // The security integration's separate "SonarCloud" check is not this quality gate.
  const sonar = checks.filter(check => check.app?.id === SONAR_APP && check.name === 'SonarCloud Code Analysis');
  for (const check of sonar) {
    requireEvidence(check.head_sha === sha && Number.isSafeInteger(check.id) && check.id > 0, 'Untrusted Sonar identity');
    if (check.started_at != null) timestamp(check.started_at);
  }
  // A queued authoritative record with no start time prevents falling back to an old green result.
  if (!sonar.length || sonar.some(check => check.started_at == null)) return undefined;
  const newest = Math.max(...sonar.map(check => timestamp(check.started_at)));
  if (newest < timestamp(notBefore)) return undefined;
  const latest = sonar.filter(check => timestamp(check.started_at) === newest);
  if (latest.some(check => check.status !== 'completed')) return undefined;
  requireEvidence(latest.every(check => check.conclusion === 'success'), 'Latest Sonar quality gate did not succeed');
  // Tied timestamps are safe only when every possible newest record succeeded.
  return latest.sort((a, b) => b.id - a.id)[0];
}
async function verifySonar(api, sha, notBefore, attempts = 40, pause = ms => new Promise(resolve => setTimeout(resolve, ms))) {
  timestamp(notBefore);
  for (let attempt = 0; attempt < attempts; attempt++) {
    const checks = await list(api, `${ROOT}/commits/${sha}/check-runs?filter=all`, 'check_runs');
    const selected = selectPrSonar(checks, sha, notBefore);
    if (selected) return selected.id;
    if (attempt + 1 < attempts) await pause(15000);
  }
  throw new Error('Fresh trusted exact-head Sonar unavailable after bounded wait');
}
async function fullBuildStart(api, run, sha) {
  const jobs = await list(api, `${ROOT}/actions/runs/${run.id}/attempts/${run.run_attempt}/jobs?`, 'jobs');
  const matches = jobs.filter(job => job.name === 'PR qualification');
  requireEvidence(matches.length === 1, 'Missing or ambiguous current qualification job');
  const job = matches[0];
  requireEvidence(job.run_id === run.id && job.run_attempt === run.run_attempt && job.head_sha === sha &&
    job.status === 'in_progress', 'Qualification job does not belong to the current attempt');
  const builds = job.steps?.filter(step => step.name === 'Build with Gradle');
  requireEvidence(builds?.length === 1 && builds[0].status === 'completed' && builds[0].conclusion === 'success',
    'Current full build did not succeed');
  const start = timestamp(builds[0].started_at);
  requireEvidence(start >= timestamp(run.run_started_at) && timestamp(builds[0].completed_at) >= start,
    'Full build timestamps differ from current attempt');
  return builds[0].started_at;
}
async function confirm(result, event, outcomes, api, previewEnabled = DRAFT_PREVIEW_ENABLED) {
  requireEvidence(['docs', 'full'].includes(result.lane), 'Unknown qualification lane');
  const docs = result.lane === 'docs';
  const required = docs ? ['docs'] : ['policy_tests', 'prose_tests', 'build', 'annotation', 'junit', 'compatibility', 'landing', 'sonar'];
  requireEvidence(required.every(name => outcomes[name] === 'success'), 'Selected validation missing, skipped or unsuccessful');
  if (result.eventName === 'pull_request') {
    requireEvidence(result.identity && result.runSha === result.identity.merge, 'Tested merge differs from pinned PR identity');
    const current = await readIdentity(event, api);
    if (previewEnabled) timingIdentity(event, current, false, result.runSha);
    requireEvidence(identitySignature(current) === identitySignature(result.identity), 'PR base/head/merge changed during validation');
  } else {
    requireEvidence(result.eventName === 'merge_group' && event.merge_group?.head_sha === result.runSha, 'Unsupported qualification event');
  }
}
module.exports = {DRAFT_PREVIEW_ENABLED, routeEvent, timingIdentity, readyIdentity, previewStart, previewChecks, previewWhitespace, previewConfirm, parseRaw, classifyChanges, classifyGit, metadataOnly, qualificationEvent, pin, readIdentity, classify, selectPrSonar, verifySonar, fullBuildStart, confirm, ALLOW};
if (require.main === module) {
  (async () => {
    if (process.argv[2] === 'local') {
      requireEvidence(process.argv.length >= 4 && process.argv.length <= 5, 'Expected local BASE [HEAD]');
      localProse(process.argv[3], process.argv[4]);
      return;
    }
    const env = process.env;
    const event = JSON.parse(fs.readFileSync(env.GITHUB_EVENT_PATH));
    const path = env.QUALIFICATION_RESULT || 'pr-qualification.json';
    if (process.argv[2] === 'event') {
      const result = await routeEvent({eventName: env.GITHUB_EVENT_NAME, event,
        runId: env.GITHUB_RUN_ID, attempt: env.GITHUB_RUN_ATTEMPT, runSha: env.GITHUB_SHA,
        toolsSha: DRAFT_PREVIEW_ENABLED && !metadataOnly(env.GITHUB_EVENT_NAME, event)
          ? decode(git('.', 'rev-parse', 'HEAD')).trim() : undefined},
        (...args) => githubApi(env.GH_TOKEN)(...args));
      fs.appendFileSync(env.GITHUB_OUTPUT, `metadata_only=${result.metadata}\ndraft_preview=${result.preview}\ntiming_policy=${result.timingPolicy}\nconcurrency_group=${result.group}\n`);
      fs.appendFileSync(env.GITHUB_STEP_SUMMARY, result.metadata
        ? 'Title/body-only edit: no new qualification. Existing build/JUnit/Sonar results are unchanged.\n'
        : result.preview ? 'Draft preview is advisory only; no merge qualification.\n'
          : 'Source/base or unproven event: normal qualification required.\n');
      return;
    }
    const api = (...args) => githubApi(env.GH_TOKEN)(...args);
    if (process.argv[2] === 'ready') {
      await readyIdentity(event, api, '.', env.GITHUB_SHA);
    } else if (process.argv[2] === 'preview-start') {
      const result = await previewStart({event, repo: '.', runSha: env.GITHUB_SHA,
        toolsSha: env.QUALIFICATION_TOOLS_SHA}, api);
      fs.writeFileSync(path, JSON.stringify(result, null, 2) + '\n');
    } else if (process.argv[2] === 'preview-checks') {
      const result = JSON.parse(fs.readFileSync(path));
      previewChecks(result, '.', env.QUALIFICATION_TOOLS_DIRECTORY);
      fs.writeFileSync(path, JSON.stringify(result, null, 2) + '\n');
    } else if (process.argv[2] === 'preview-confirm') {
      const result = JSON.parse(fs.readFileSync(path));
      await previewConfirm(result, event, api);
      result.outcomes.finalIdentity = 'success';
      fs.writeFileSync(path, JSON.stringify(result, null, 2) + '\n');
      fs.appendFileSync(env.GITHUB_STEP_SUMMARY, '### KlumAST draft preview (advisory)\n\n' +
        JSON.stringify(result, null, 2) + '\nNo build, JUnit, coverage, Sonar or merge qualification.\n');
    } else if (process.argv[2] === 'classify') {
      const result = await classify({eventName: env.GITHUB_EVENT_NAME, event, repo: '.', runSha: env.GITHUB_SHA}, api);
      fs.writeFileSync(path, JSON.stringify(result, null, 2) + '\n');
      fs.appendFileSync(env.GITHUB_OUTPUT, `lane=${result.lane}\n`);
      console.log(`Selected ${result.lane}: ${result.reasons.join('; ')}`);
    } else if (process.argv[2] === 'sonar') {
      const sha = event.pull_request?.head?.sha || event.merge_group?.head_sha;
      requireEvidence(SHA.test(sha), 'Missing exact head for Sonar');
      const run = (await api(`${ROOT}/actions/runs/${env.GITHUB_RUN_ID}`)).body;
      requireEvidence(run.id === Number(env.GITHUB_RUN_ID) && run.run_attempt === Number(env.GITHUB_RUN_ATTEMPT) &&
        run.head_sha === sha && run.event === env.GITHUB_EVENT_NAME && run.path === '.github/workflows/pr-qualification.yml',
      'Qualification run attempt changed or has the wrong identity');
      // PR jobs can wait after workflow start; merge groups retain their existing run-level boundary.
      const notBefore = env.GITHUB_EVENT_NAME === 'pull_request' ? await fullBuildStart(api, run, sha) : run.run_started_at;
      const checkId = await verifySonar(api, sha, notBefore);
      console.log(`Fresh exact-head Sonar quality gate passed: check ${checkId}, attempt ${run.run_attempt}`);
    } else if (process.argv[2] === 'confirm') {
      let result = {version: 1, lane: 'full', eventName: env.GITHUB_EVENT_NAME, runSha: env.GITHUB_SHA, reasons: ['Classifier infrastructure unavailable']};
      if (fs.existsSync(path)) result = JSON.parse(fs.readFileSync(path));
      // A classifier infrastructure failure still runs full work; establish identity for the final race check.
      if (!result.identity && env.GITHUB_EVENT_NAME === 'pull_request') {
        result.identity = await readIdentity(event, api);
        requireEvidence(result.identity.merge === env.GITHUB_SHA, 'Full fallback tested a stale merge');
      }
      if (env.CLASSIFICATION_OUTCOME !== 'success') {
        result.lane = 'full';
        result.reasons = ['Classifier infrastructure failure; actual full validation selected'];
      }
      const outcomes = JSON.parse(env.VALIDATION_OUTCOMES);
      try { await confirm(result, event, outcomes, api); }
      finally {
        const measurement = {...result, outcomes, elapsedSinceClassificationMs: result.started ? Date.now() - result.started : null,
          runId: env.GITHUB_RUN_ID, attempt: env.GITHUB_RUN_ATTEMPT};
        fs.writeFileSync(path, JSON.stringify(measurement, null, 2) + '\n');
        fs.appendFileSync(env.GITHUB_STEP_SUMMARY, `### PR qualification\n\nScope: ${result.lane === 'docs' ? 'prose only' : 'full product'}.\n\n` +
          '```json\n' + JSON.stringify(measurement, null, 2) + '\n```\n\nProse qualification supplies no build, JUnit, Sonar, generated-site or release proof.\n');
      }
    } else throw new Error('Unknown qualification command');
  })().catch(error => { console.error(`PR qualification rejected: ${error.message}`); process.exitCode = 1; });
}
