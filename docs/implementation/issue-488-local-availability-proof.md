# REL-POLL — local public availability proof

Date: 2026-11-29. Related: [#488](https://github.com/klum-dsl/klum-ast/issues/488).

**Current recovery disposition:** option B was explicitly approved by the maintainer on 2026-11-29 after the
technical remediation. The runbook, ADR 0012 and implementation plan now distinguish immutable publication/product
failure from recoverable read-only observation failure. Earlier strict-rule and pending-decision statements below
record the reviewed history, not the current policy. No additional time for an individual release is authorized.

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

## Remediation qualification and disposition

Independent Standards and Specification re-reviews of `41ee6b51bdf088f22541b8eb1d57a8e6f3824390` report no
remaining findings. The synchronous SIGTERM timeout P2 is addressed; all external probes/source preparation now
use the same bounded asynchronous process-group runner. See the primary [Node child-process timeout contract](https://nodejs.org/api/child_process.html#child_processspawnsynccommand-args-options).
The Specification reviewer also checked the proposed recovery boundaries, without granting policy authority.

- Final monitor suite: **14 passed**. Focused workflow contract: **9 passed**; renderer passed together in **22s**
  (42 tasks). Log: `/private/tmp/rel-poll-remediation-focused-final.log`.
- Full root `check` at clean committed `41ee6b51b`: **passed in 15m 24s**, 141 tasks (36 executed, 105 up-to-date),
  including the complete plugin suite and Groovy 3/4/5 qualification. Unchanged completed work from earlier local
  execution was reused by Gradle's ordinary task inputs, without reducing the root-check contract.
- Protected release workflows, root release tasks, exact wrapper and all consumer fixtures remain unchanged
  by the remediation. Existing real offline Gradle cancellation evidence is retained without repetition.

One invalidated local run was cancelled: I edited a runbook line after its clean-head configuration. Nebula then
made the nested fixture publisher produce `4.3.0-dev.87.uncommitted+codex.rel.poll.41ee6b5`, while its parent expected
`4.3.0-dev.87+codex.rel.poll.41ee6b5`. Source-mirror fixture resolution failed accordingly. The exact requested and
produced coordinates were inspected. Restoring clean committed `41ee6b51b` fixed the version-state discrepancy;
the stable rerun kept the working tree unchanged. The invalidated run is not passing evidence and led to no
production-code or test-standard workaround. Logs are retained separately as
`/private/tmp/rel-poll-remediation-check.log` and `/private/tmp/rel-poll-remediation-check-stable.log`.

### Recovery decision history — pending at revision 703934a37

The original approved scope explicitly said timeout/failure burns the published version. ADR 0012 adopted that
rule. This was an explicit decision, not merely an inferred property of the old hosted polling loop. The conflict
was reported to Hive before any normative policy change. Two concrete alternatives remain:

- **A:** retain the current strict rule.
- **B (proposed):** preserve burns for partial/inconsistent/invalid publication and confirmed published-product
  identity mismatch or incompatibility. Local invocation/prerequisite/toolchain failure alone does not establish
  bad publication. An authorized proof operator may recover from process/host/temporary-connectivity failure by
  a documented read-only restart using the identical successful REL-1 receipt, stage, version and full source SHA.
  Preserve every prior output/log and use a new output directory with fresh public-resolution state. Once the
  initial identity-bound record is written, its `deadlineAt` governs, including prerequisite/checkout failures;
  argument/receipt rejection before a record creates no new window and erases no earlier window. A restart must
  fit within the original remaining window. Expired, exhausted or unprovable windows require explicit
  maintainer/Hive disposition: reject the version, or authorize a specified additional bounded read-only window.
  Record the reason, authorization/window and old/new evidence paths in the release audit. No observation retry
  authorizes registry repair, republishing, artifact replacement or release-identity changes. Tag/release creation
  remains blocked without complete successful proof inside its authorized window. REL-2/Pages and independent
  external-consumer qualification remain unchanged. This is a manual documented restart, not a resume engine,
  scheduler or retry-ledger service.

**Disposition:** decision pending. No normative recovery relaxation is implemented or authorized by this
proposal. ADR 0012 and the runbook retain the accepted strict rule until explicit maintainer/Hive disposition.
The technical fixes can be reviewed independently; the recovery finding remains open.

Both reviewers also checked the final documentation-only tail: no Standards or Specification findings.
Markdown fences and all 18 local targets/anchors across the affected runbook, ADR, plan and evidence passed;
CJS syntax and `git diff --check` passed. The final prose tail does not change executable behavior.


## Approved recovery amendment

On 2026-11-29 the maintainer explicitly approved option B as documented in PR #1149 and authorized merge after
policy amendment and final qualification. The accepted rule preserves publication/product burns while permitting
controlled credential-free read-only proof recovery, retaining the original deadline and exact publication identity
and every prior record/log. Additional bounded observation time requires explicit maintainer/Hive authorization.
The runbook, ADR and plan now carry that rule consistently; the former proposal and pending disposition above
remain historical evidence. Existing monitor inputs and behavior are unchanged. The operator checks the new record's
deadline/completion against the original or explicitly authorized absolute deadline; a relative invocation timeout
never grants additional observation time. No automatic recovery engine or new infrastructure is added.

Applicable amendment validation: focused workflow/monitor regressions, documentation renderer, Markdown/local-link
and diff checks. The existing full local root qualification at executable revision `41ee6b51b` remains applicable
because this amendment changes documentation only. No process-management experiment or full product rerun is needed
locally; full hosted CI and authentic SonarCloud are still required at the final PR head before merge.

Independent Standards review of the approved amendment found no violations or actionable smells. Specification
review requested one P3 clarification: the legacy RC consumer rejection row now explicitly names independent
external-consumer qualification after local proof and REL-2, avoiding ambiguity with recoverable local observation
failures. No independent qualification requirement is relaxed. Monitor regressions: **14 passed**; Markdown fences
and all **22 local targets/anchors** across the affected documents passed, as did `git diff --check`.


## Final integration qualification

The approved recovery amendment is `e28ab0274`. Reviewed commits are preserved. Two subsequent additive master
merges refreshed integration evidence: `43f459a8` incorporates the #1033 plan at `be172be5`; `110ca4b83` incorporates
RawData R1 at `9fb47699`. The release-tooling diff is unchanged by that runtime integration; both changelog entries
were preserved without conflicts. No rebasing, policy redesign or release action was performed.

Hosted runs `46247962044` (e28) and `46253529973` (43f) passed build, annotation, JUnit, compatibility, landing and
authentic SonarCloud gates, but their final qualification correctly **failed** because live master differed from the
pinned PR base. Those runs are not passing qualification evidence. A current-base final-head hosted proof is required.

Full local root `check` at clean committed `110ca4b83` **passed in 19m 17s**, 141 tasks (24 executed, 117 up-to-date).
The complete plugin report has **726 tests, zero failures/errors/skips**, including **9 workflow-contract tests** and
the embedded **14 monitor regressions**. Compiler Groovy 3/4/5 and the other completed checks retain their valid
unchanged inputs from the preceding invocation; remaining checks completed in the successful retry.
The preceding invocation failed after the Gradle 8.14.4 installation used by TestKit disappeared from its ordinary
wrapper-cache path: one missing compiler class, followed by 201 connection failures. The path was confirmed absent;
disk space remained available. The unchanged committed wrapper restored that exact installation with `--version`,
and the retry used `--no-daemon` without stopping unrelated daemons, deleting caches or changing source/tests.
Logs: `/private/tmp/rel-poll-rawdata-integration-check.log` and
`/private/tmp/rel-poll-rawdata-integration-check-restored.log`. This environment incident concerns ordinary build/TestKit
qualification; the local availability monitor still uses only its private isolated distribution state.

The final evidence-only follow-up changes no executable behavior. Final-head hosted CI and authentic SonarCloud must
still pass before the user-authorized merge. Record the final live results and merge identity in the PR conversation
after qualification and merge.
