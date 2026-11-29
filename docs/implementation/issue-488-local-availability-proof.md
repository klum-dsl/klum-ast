# REL-POLL — local public availability proof

Date: 2026-11-29. Related: [#488](https://github.com/klum-dsl/klum-ast/issues/488).

## Scope and decision

The maintainer-approved correction moves the original post-publication proof off Actions runners. REL-1 retains its
protected input/identity/CI/Sonar/pending-documentation/signing/Sonatype/Portal gates, then records
`published; public availability proof pending`. A successful REL-1 is publication, not a completed release.

A repository command is necessary to make the manual/agent boundary repeatable: exact source and receipt binding,
fresh caches and project outputs, a total finite deadline including resolver execution, controlled environment and
retained failure/success evidence cannot be supplied safely by copying the old loop into an arbitrary local shell.
The command reuses the existing two consumer tasks without changing their public product boundary. It does not
introduce a daemon, scheduler, credentials, publication, release-record writer or replacement for REL-2.

[ADR 0012](../adr/0012-shared-prerelease-channel-policy.md), its
[implementation plan](adr-0012-public-release-record-finalization.md), [RELEASING.md](../../RELEASING.md#local-public-availability-proof)
and the unreleased changelog describe the resulting order. Runtime/API/user DSL behavior and migration navigation
are unaffected; no documentary DSL example applies. The runbook supplies the operational command example.

## Source and overlap

- Fresh isolated worktree: `/private/tmp/klum-rel-poll`; branch `codex/rel-poll`.
- Verified fetched `origin/master` and live `ls-remote refs/heads/master` agreed on
  `bb8f9f2f3455739bb14099fdda0b9fbaf4efdda1` before worktree creation.
- Original assigned worktree remained untouched. No real publication, protected credentials, tag/release creation,
  workflow dispatch or external consumer publication was performed.
- Live owner review found #488's release-process scope covers this correction; #903 owns the preserved preflight
  and protected-operation gates. Hive selected `Related: #488`, no new issue, no closing syntax, curation impact none.
- Open PR path/concept review: #1146 keyed-producer characterization is disjoint. #1144 RawData shares only
  `CHANGES.md`, with independent entries; no release workflow/tooling/policy overlap. No stack or rebase is justified.
- D2 validation proposal: release/build topology tier, full local root `check`, focused workflow/monitor regressions,
  YAML/shell and documentation/diff checks. Full hosted qualification and authentic Sonar remain required; no D1
  exception or evidence reuse is requested.

## Standards self-review

Reviewed without subagents against AGENTS.md, coding style, testing, commits and PR policy. New Groovy tests carry
`@Issue('488')`, types use simple names, and CJS files retain the MIT header. The script uses existing Node tooling
and standard modules only. Child resolvers receive an environment allowlist and fresh HOME/GRADLE_USER_HOME,
no ambient Gradle/JVM injection settings or credentials. Only exact committed wrapper/consumer files are exported;
no local build/cache output enters the proof. Existing output is never overwritten. Consumer deadline termination
kills the resolver process group; the offline real-Gradle probe below also verifies single-use daemon shutdown. The local record is a maintainer-reviewed identity handoff,
not a signature or an artifact-to-source byte attestation. The post-publication receipt adds no CI attestation
or protected-operation authority; ADR 0030's GitHub/environment gates and ordinary CI outputs remain unchanged. No new public API, compatibility change, license bypass,
release-history rewrite or unrelated issue update is included.

## Specification self-review

- Compared REL-1 against the base: every byte before the former Portal job is preserved, including the complete
  protected publish job and its immediate CI/Sonar recheck. No poll/sleep/resolver remains after publication.
- The new short receipt job requires successful `publish`, has no environment or secrets and retains exact
  stage/version/source/line/workflow/receipt-run identity with the truthful pending outcome.
- The command requires explicit stage/version/full SHA, matching receipt, clean exact checkout, finite timeout
  (maximum 7200 seconds), explicit positive interval and new external output directory. Portal marker proof runs
  once; Maven retries follow only after success. Every attempt starts from a fresh source export copy and cache.
- Success requires zero resolver exits and the existing consumer evidence, retained alongside logs and attempt
  commands. Failure, timeout, interruption or incomplete evidence blocks the manual record and burns the version.
- Manual annotated tag/GitHub release still follow local proof. REL-2, all consumer fixtures and root Gradle release
  tasks are byte-unchanged from the base; REL-2 validates the record/source line, creates its own clean public proof,
  and passes only that independent proof to protected Pages promotion. Independent consumer qualification remains.
- The receipt artifact follows GitHub's normal success-only [`needs` semantics](https://docs.github.com/en/actions/reference/workflows-and-actions/workflow-syntax#jobsjob_idneeds)
  and [workflow artifact retention](https://docs.github.com/en/actions/tutorials/store-and-share-data). Its `receiptRun`
  names the receipt job's current workflow run/attempt, not a potentially retained successful publish-job attempt
  ([GitHub variable semantics](https://docs.github.com/en/actions/reference/workflows-and-actions/variables#default-environment-variables)). No new
  concurrency, workflow chaining or artifact attestation mechanism is introduced.

## Validation

- `node --test --test-reporter=tap .github/scripts/prove-public-availability.test.cjs`: **9 passed**. Harmless fake
  consumers cover exact identity/receipt inputs, dirty source rejection, both channels, ambient settings exclusion,
  fresh caches/project outputs, Portal failure, Maven retry and expiry, stuck descendant termination, missing
  evidence, wrong resolved product versions and output overwrite rejection. No registry request is made by these fixtures.
- An isolated offline Gradle 8.14.4 `hold` task (no plugins, dependencies, credentials or publication tasks) verified
  real process cancellation. The single-use daemon had its own process group; killing the launcher group closed
  its client, and the daemon exited within the two-second observation window. No owned descendants remained.
  This checks actual Gradle behavior in addition to the synthetic same-group descendant regression.
- `node --check` on both new CJS files: passed.
- Ruby YAML parse and `bash -n` for all 11 REL-1 run blocks: passed. Changed Markdown fenced-block and
  local-link/anchor checks: all 55 destinations/anchors passed.
- Executed the receipt shell with synthetic candidate/version/SHA/run inputs, no credentials: exact JSON identity
  and pending summary matched, including a retry whose `receiptRun` is `123.2` without claiming a new publication attempt.
- Base comparison: REL-1 protected prefix byte-identical; REL-2, consumer fixtures and root Gradle release tasks
  unchanged. `git diff --check`: passed.
- `JAVA_HOME=$(/usr/libexec/java_home -v 17) ./gradlew check --console=plain --no-parallel --max-workers=2`:
  **passed in 39m 6s**, 141 actionable tasks (88 executed, 53 up-to-date). Includes Groovy 3/4/5 suites, lane isolation,
  all coverage lanes, license checks, documentation renderer and full Gradle-plugin suite. Final
  `ReleaseCiWorkflowTest` report: **9 tests, zero failures/errors/skips**. An initial focused run exposed a
  line-break-sensitive documentation assertion; it was normalized before the successful full check.
- Commit sequence reviewed: first the local command and its synthetic regressions; then the REL-1 handoff,
  policy/documentation and workflow/renderer contracts. No unrelated edits are included. Local raw logs are
  `/private/tmp/rel-poll-check.log` and `/private/tmp/rel-poll-monitor.log`; these are verification, not release proof.

No real release rehearsal is part of validation. Hosted CI/Sonar results must be read at the delivered PR head;
local checks do not attest to external publication or complete a release.


## Focused review remediation

Reviewed baseline: `6caca3f626be37bed05bbf2d5c50a26a0d8ceeee` (draft PR #1149). Reviewed history is preserved.
The original validation above describes that baseline; the following checks describe the additive remediation.

- **P2 distribution reuse:** prepare the exact committed wrapper once with `--version` in a separate disposable
  project/home. Share only its `wrapper/dists` directory through a link in each fresh attempt home. The wrapper
  JAR, version, distribution URL and integrity configuration are unchanged; dependency caches, properties,
  init-script state and project outputs are never shared. No user cache or persistent shared cache is consulted.
  The command deliberately supports the committed standard wrapper cache layout, failing local preparation for
  a changed layout instead of introducing cache-path configuration.
- **P2 local preflight:** check supported host/Node and Git/tar/Bash, read stable VM properties from the effective
  Java executable, require its JDK 17 compiler and pin that Java home for subsequent commands. Preflight and
  wrapper preparation have separate failure phases/logs and cannot count as unsuccessful Maven attempts.
  Source export, preparation, consumer execution and waits share one deadline, bounded by elapsed and absolute
  clocks. An incomplete identity/deadline record is retained before preparation and finalized atomically.
- **P3 completeness:** remove the redundant seven-line/version check and its synthetic artifact list. The existing
  committed consumer owns complete product verification and evidence; monitor success still requires its zero
  exit and all required evidence. The unchanged workflow contract checks the eight Maven coordinates (including
  the BOM) and three Portal markers. No second product manifest is introduced.
- **P3 test inputs:** bound release fixture inputs to the three consumer source trees' Gradle files, excluding
  `build` and `.gradle`. Monitor scripts, workflow definitions, runbook and exact wrapper inputs remain declared.
- The existing process-group cancellation implementation was extracted for reuse by wrapper preparation without
  changing its lifecycle. Reuse the original real offline Gradle cancellation evidence; do not repeat that probe.

Focused evidence:

- **13 monitor tests passed**, including shared-distribution/fresh-product-cache assertions across Portal/Maven
  retries, wrong Java version, missing compiler, preparation failure/timeout, retained incomplete record and
  absolute deadline expiry; existing identity, isolation, interruption and required-evidence regressions remain.
- A one-off offline probe used the **committed wrapper JAR** with a tiny synthetic local Gradle distribution and
  checksum. After preparation, the distribution ZIP was deleted: Portal and two Maven-style launches still reused
  the installed distribution while each had an empty product cache. A clean install with a wrong checksum failed.
  This verifies the real wrapper mechanism without accessing a registry or copying ordinary user caches. Probe:
  `/private/tmp/rel-poll-wrapper-reuse-probe.py`; output: `/private/tmp/rel-poll-wrapper-reuse-probe.log`.
- Focused `ReleaseCiWorkflowTest`, renderer and actual test-input inspection passed together in **23s** (43 tasks).
  The input probe planted transient `.gradle` and `build` Gradle files; neither appeared in the declared input set.
  Both temporary files were removed. Log: `/private/tmp/rel-poll-remediation-focused.log`.
- The current no-recovery rule was explicit in the original maintainer-approved assignment and ADR 0012. A concrete
  observation-versus-publication recovery alternative has been sent to Hive for approval before policy changes.
  This section records that request rather than assuming authorization; the strict normative rule is unchanged here.


Independent review of `711ef1855458562d4aa319482a5df12226c1ff39`:

- Standards: zero documented violations or actionable smell findings.
- Specification: one P2—the synchronous prerequisite/source-export timeout could wait indefinitely after its
  default SIGTERM. Addressed by routing all external prerequisite, clean-source identity and source-export
  commands through the existing asynchronous process-group runner. No new error classifier is added. A
  SIGTERM-ignoring Java prerequisite is forcibly bounded without entering registry resolution.
- Updated monitor suite: **14 passing tests**. This is an additive review fix; earlier reviewed commits are retained.
