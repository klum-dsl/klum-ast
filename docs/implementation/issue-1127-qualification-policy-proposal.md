# #1127 — PR qualification implementation plan

Date: 2026-11-28. Governing decision: [ADR 0035](../adr/0035-proportionate-pr-qualification.md), **accepted D1–D6 and O1**.
Implementation status: **S1 implemented as [manual procedure and Git regression](issue-1127-s1-manual-admission.md); S2–S6 not started.**
The [D3 draft/ready timing amendment](#draftready-timing-amendment) was accepted 2026-11-30. Its separately assigned
[operational rollout](issue-1127-draft-ready-timing.md) records the separately accepted trust boundary, installed-base switch
and pending hosted pilot.
Related: [#1127](https://github.com/klum-dsl/klum-ast/issues/1127). The original documentation-only delivery recorded the settled
policy and implementation sequence. S1 adds the linked manual procedure, decision table and Git regression; it changes
no workflow, settings, protections, CI behavior, precheck, Vortex integration or production code. The filename is retained so existing evidence/handoff locators remain valid.

## Observed baseline and failure path

Pinned research/branch base: `7a74f22977a69303f41a289489a5bc9d56244c02`. At this revision:

- [PR qualification](../../.github/workflows/pr-qualification.yml) uses complete-diff positive admission for architecture
  prose; other/unknown inputs and merge groups run full producers. One PR-controlled workflow invokes base tooling;
  this is not independent workflow trust. Confirmation rereads base/head/merge identities and can reject passing steps.
- [Push CI](../../.github/workflows/ci.yml) retains `check --scan sonar --info`, all three annotation-artifact tasks,
  JUnit, compatibility evidence and landing checks. [Release verification](../../.github/scripts/verify-release-ci.cjs)
  admits exact-SHA push CI under ADR 0030; no reduced PR/tree/queue evidence is eligible release proof.
- Root [Sonar wiring](../../build.gradle) explicitly depends on all aggregate JaCoCo tasks. The
  [coverage convention](../../buildSrc/src/main/groovy/klum-ast.jacoco-conventions.gradle) imports the G3 report;
  [aggregation](../../code-coverage-report/build.gradle) keeps G4/G5 separately. Filters, skip flags or `-x test`
  cannot establish a truthful, narrower producer contract.
- #1136's run `46131848718` checked out synthetic merge `507047ab…`, whose whole tree equals integration `27ab4704…`.
  All required product steps succeeded, but overall freshness confirmation failed. Final head `c766c151…` adds an evidence
  page and its run was cancelled. Neither result is relabelled; the later delta and any admission remain separate.

The [evidence record](evidence/issue-1127-qualification-policy-evidence.md) contains full identities, replayable patch/tree
comparisons, artifact hashes, dated durations and limitations. Five eligible historical full jobs total 311m07s; #1136's
observed interrupted duplicate cost 3m27s. These are opportunity observations, not realized savings or replacement costs.

## Boundaries and affected seams

| Seam | Future responsibility and invariant |
| --- | --- |
| `pr-qualification.cjs` and fixtures | Complete diff/topology selection, exact checkout versus event identities, genuine outcomes, conservative fallback. No worker label can lower the minimum. |
| PR workflow / trusted producer | Independently controlled deterministic minimum, scope-bearing results and unconditional failure evaluation. Base tooling inside a PR-controlled workflow or Actions App identity alone is insufficient. |
| Gradle/root/coverage conventions | Preserve complete fresh G3 baseline, normal coverage and full-source hosted Sonar. Narrow only additional G4/G5, JPMS, artifact-consumer/plugin checks with demonstrated consumer closure. |
| Compiler/runtime/generated contracts and fixtures | Determine concept overlap and downstream tests; shared metadata, generated linkage and test harnesses can interact without path overlap. Unknown scope remains full/Hive. |
| Push CI / release verifier | Every master push remains full in first rollout. Exact release-head full CI and independent protected/publication/consumer gates remain unchanged. |
| Agent/testing/PR policy documents | Reconcile accepted overlap and evidence-admission rules without changing reviewed-history, required-context or issue-lifecycle authority. |
| Local feedback | Narrow advisory changed-source findings only; initially non-gating. SonarLint complementary; global hooks deferred. No claimed Sonar equivalence. |

No public/generated API, Model/Builder lifecycle, ownership, serialization, metadata protocol, dependencies or Groovy
compatibility surface changes in this design. Preserve the single production artifact and independently compiled lanes.
User pages, migration navigation and CHANGES need no update for repository policy and an offline regression; future user-visible
behavior would require its owning documentation. No DSL/client usage example applies; the S1 regression is linked above.

## Selection and evidence design

Routine S1 overlap records follow the [proportionate procedure](issue-1127-s1-manual-admission.md#before-pr-creation-o1-overlap-and-d2-validation-proposal);
exceptional reuse follows its mandatory D1 checklist. Neither requires a duplicate evidence registry.
Future S2 deterministic policy independently reads complete Git/topology facts and computes minimum checks; Hive handles
disagreements, unmodelled seams and exceptions. A worker proposal cannot reduce that minimum. Retain native GitHub evidence.

Unknown/incomplete history, renames/modes/binaries/submodules, graph ownership gaps, selection-tool changes or uncertain
shared contracts must not accidentally admit a weaker lane. Review deletion/suppression of tests and coverage-config
changes explicitly. Bind evidence to actual checkout, not only a PR event's `headSha`; enumerate latest applicable
attempts before considering success. The operative D1 checklist lives in the S1 runbook under ADR 0035.

Proposed coverage implementation safeguards, subordinate to accepted D3:

- Isolate fresh baseline and focused outputs; retain source/base, test filters/counts, toolchain and matching class/exec
  identities. Filtered execution must not overwrite evidence later described as full-suite coverage.
- Report changed executable lines and branches, covered/missed counts and unmapped lines. Missing classes/reports,
  stale inputs, mismatches or unexplained empty denominators fail eligibility; they are not silently excluded.
- Keep focused counters diagnostic with omitted tests/modules visible. Never upload them as the canonical complete
  report, reuse stale module XML, narrow Sonar source scope/exclusions or double-count production classes across lanes.
- Validate complete normal G3 coverage imports and actual hosted metrics as well as gate success. G4/G5 remain independent
  compatibility evidence. Bytecode identity is not source freshness, test adequacy or proof of a whole-project percentage.

The concrete consumer map, trusted execution mechanism and coverage wiring require implementation design/qualification.
They are not unresolved policy choices and cannot be activated by this PR.

## Status names and branch-protection migration

Current contexts are `PR qualification`, push `build`, `JUnit Test Report`, and authoritative `SonarCloud Code Analysis`
from App 12526 (`sonarqubecloud`). Separate `SonarCloud` security integration is not that gate. The live settings read in
the evidence report was incomplete; do not derive effective protection solely from workflow YAML.

| Proposed result | Truthful success meaning | Protection consequence |
| --- | --- | --- |
| `KlumAST PR gate` | Independent minimum recomputation plus accepted evidence for the current declared route | Stable always-evaluated required gate only after trusted producer is qualified; initial manual equivalence attestation cannot impersonate it. |
| `KlumAST prose checks` | Actual admitted head/integration or separately isolated prose-delta checks passed | Not build, JUnit, Sonar or product proof. |
| `KlumAST affected checks` | Complete G3 baseline/normal coverage/hosted Sonar plus required additional topology checks passed | Scope visible; never named full verification. |
| `KlumAST equivalence` | Real independent tree/context/delta admission check, citing earlier complete proof | Future automation only; initial Hive/maintainer checklist. Never a copied build/Sonar success. |
| `KlumAST full verification` | Every current full producer passed on the tested PR/queue revision | Cannot replace exact-SHA push release proof. |
| Existing `CI/build` and authentic Sonar | Complete exact-head push verification | Preserve approved workflow ID/path/event and reviewed release job/step/check contract. |

These names are a design sketch, not checks created or passed. Inventory effective classic protection/rulesets, contexts,
expected Apps/workflows and freshness before migration. Qualify a trusted replacement before changing required names or
source rules; old requirements remain binding until a separately authorized migration. If an exception is prohibited,
obtain genuine required checks or stop. No bypass, synthetic green status, broad path skip or conditional skipped-success.
Use unconditional result evaluation for selected dependencies; a skipped workflow can leave required contexts pending.
[Required-check semantics](https://docs.github.com/en/pull-requests/how-tos/merge-and-close-pull-requests/troubleshooting-required-status-checks).

A merge queue is a separate future option. It needs actual group-SHA `merge_group` results and supported Sonar identity,
reviewed settings/concurrency/merge method, and failure handling; the current full fallback is not end-to-end qualification.
Queue batching does not necessarily batch builds. [Queue semantics](https://docs.github.com/en/repositories/configuring-branches-and-merges-in-your-repository/configuring-pull-request-merges/managing-a-merge-queue),
[event identities](https://docs.github.com/en/actions/reference/workflows-and-actions/events-that-trigger-workflows).

## Implementation sequence and acceptance

All slices relate to #1127 and need separate execution authorization. Keep each reasoning step, its meaningful tests and
matching documentation together; commit the qualification contract before wiring that depends on it.

| Slice / decisions | Reasoned commit boundaries | Acceptance before activation |
| --- | --- | --- |
| S1 policy/overlap and manual admission — O1, D1, D2 | Reconcile operative guidance; retain one Git regression and a compact manual decision table in the S1 runbook. | Conflicting/composable/disjoint-concept examples; actual checkout versus stale event; equal patches/unequal trees; equal tree/changed context; later prose delta; failed product versus policy-only hold; no attempt mixing or manufactured result. |
| S2 independent conservative selection — D2 | Reviewed topology facts and deterministic classifier with tests; separately qualify its trusted execution/gate producer. | Complete rename/mode/binary/deletion/submodule enumeration, shallow/missing/truncated input, unknown consumers, self-edited tooling, worker disagreement and required-result failure/skip propagation. Worker input cannot reduce minimum. |
| S3 first affected topology and coverage — D3 | Establish one bounded consumer closure and fresh normal G3 producers with tests; then wire only eligible additional checks. Reconcile #573/ADR 0030 full-producer constraints explicitly. | Complete baseline including plugin/module tests; G4/G5/JPMS/artifact consumers when affected; missing/stale/mismatched coverage, changed base, empty selection and suppressed/deleted tests cannot inflate quality. Inspect real hosted source/coverage results through naturally authorized qualification, not a research upload. |
| S4 capstone operation — D4, D5 | Record related sets/last full SHA and reasoned cadence variations; qualify enforcement/reporting while master pushes stay full. | Normal three-merge/24h/end-of-set trigger, recorded exception, owner absence, master movement and failed latest attempt. A cadence exception cannot waive release exact-head full verification or supply missing product evidence. |
| S5 advisory feedback — D6 | Small changed-source parser-backed diagnostics and known-bad/fixed controls; keep initially non-gating. No probe/install in this slice. | Complexity/nesting, semantic literals and appropriate braces; guard clauses/incidental test strings; syntax/unsupported scope and justified exceptions. No regex-as-Groovy-grammar or Sonar-parity claim. |
| S6 measured follow-ups — D5, D6 | Measure natural qualified routes; separately propose queue/push omission or an explicit-file Vortex experiment. | Selection/coverage/capstone qualified first. Omission requires accepted premerge proof, qualified complete context and no capstone due under recorded cadence. Vortex requires entitlement, source-transfer/user-token policy and actual Groovy TEST-rule/completeness evidence; global hooks remain deferred. |

Cheap local feedback should precede publication, but advisory findings are not merge gates. The existing
[Sonar research](evidence/issue-1127-local-sonar-research.md) supplies the IDE/Scanner/agent distinction, fail-open hook
limits and historical-pair probe. SonarLint remains complementary; Vortex is server-side source transfer with no coverage
producer. No global hooks, credentials, scans or source upload follow from design acceptance.

## Capstone and measurement operations

The accepted normal cadence is three reduced/equivalence merges, 24 hours since the first, or end-of-related-set,
whichever first, with a recorded reasoned exception permitted. Proposed set records name last exact-head full push,
intended PRs, risk/consumer closure and next verification checkpoint. Precise freeze/fallback/recording mechanics are
implementation details, not an absolute cadence rule. Hive owns triggering; do not silently reset cadence via grouping.

A successful capstone requires the full latest-attempt producer at its exact final head, including independent G3/G4/G5
lanes/isolation/coverage, annotation artifacts, docs/Javadocs, real JUnit/uploads and authentic Sonar. A moved head or
pending/failed/unavailable result is not that final-head capstone. Release remains unconditional and separate.

Every master push stays full in the first rollout. Use native run/job/step time, queue delay and billing where exposed;
compare natural admitted routes to dated historical controls, retaining cancellations and fallback counts separately.
Do not dispatch sampling builds, extrapolate a local batch into hosted speedup, add overlapping task intervals, or infer
cache/critical-path attribution from inaccessible scans. Future omission is measured and separately authorized.

## Design delivery and ensuing decisions

D1–D6 and O1 are settled; no further policy interview is required for this design PR. Next decisions are implementation
admission and ordering, the trusted producer/protection mechanism, one demonstrably bounded topology and its concrete
coverage wiring, and capstone exception/enforcement mechanics. The future omission/queue/Vortex work remains separate.

The design and S1 deliveries are `Related: #1127`, not issue-closure candidates. S1 adds no automated enforcement,
hosted savings, analyzer/precheck or workflow/settings mutation. Preserve historical evidence and process/audit disclosures; report current head, real PR/CI state and external conditions to Hive for reconciliation.

## Draft/ready timing amendment

The [operational runbook](issue-1127-draft-ready-timing.md) owns current routing, observed trust limitations, proposed
operational acceptance, pilot and rollback. This plan retains scope, sequencing and acceptance controls.

Accepted by the maintainer through Hive on 2026-11-30 after external review:
[explicit D3 timing amendment](../adr/0035-proportionate-pr-qualification.md#d3-amendment--draft-preview-and-ready-qualification).
Implement only after policy merge in a separate assignment. Activation and pilot require separate explicit approval after
check-source/trust/protection compatibility is established. #1127/ADR 0035 remain the owners; S1 and S2–S6 keep their scope.
Draft deferral is distinct from reduced authoritative admission. No public/generated API, lifecycle, serialization, ownership,
module or Groovy compatibility change; user pages, migration and CHANGES need no update. No DSL/API example applies.

### Verified starting point and primary-source limits

Fresh `origin/master`: `42576f2719715ba9db32895836f4e9cc87aa0e3e`; live #1127 open and no open PRs at preparation.
The current [workflow](../../.github/workflows/pr-qualification.yml) subscribes to `opened`, `synchronize`, `reopened`,
`edited` and `merge_group.checks_requested`, with no draft distinction or promotion subscription. The
[classifier/confirmation](../../.github/scripts/pr-qualification.cjs) accepts no `ready_for_review` prose activity and
does not check draft state. Adding only a workflow condition would therefore be insufficient.
Retain the [prose](issue-1127-docs-qualification.md), [metadata](issue-1127-metadata-qualification.md) and
[S1 admission](issue-1127-s1-manual-admission.md) contracts rather than duplicating their rules here.

Read-only Schelm precedent at `e383580d90381e60e96c92d316c0fdb8cdcc7a27`:
[worker guidance](https://github.com/klum-dsl/schelm/blob/e383580d90381e60e96c92d316c0fdb8cdcc7a27/doc/agents/workflow.md)
uses focused feedback and final-head evidence; its
[CI](https://github.com/klum-dsl/schelm/blob/e383580d90381e60e96c92d316c0fdb8cdcc7a27/.github/workflows/ci.yml)
has Markdown path filters and no draft/ready conditions or promotion trigger. It does **not** establish equivalent
Actions policy. No peer changes or messages followed.

Official sources checked 2026-11-30:

- [GitHub PR events](https://docs.github.com/en/actions/reference/workflows-and-actions/events-that-trigger-workflows#pull_request):
  readiness activities require explicit selection; PR checkout normally tests a synthetic merge. This bounded
  implementation selects promotion only and observes re-draft through live checks, as recorded in the operational runbook.
  Conflicts can prevent PR workflows from starting. Fork secrets/approvals differ; do not introduce `pull_request_target`.
- [Skipped jobs](https://docs.github.com/en/actions/how-tos/write-workflows/choose-when-workflows-run/control-jobs-with-conditions):
  skipped jobs report success even when required. A job-level draft condition under `PR qualification` would be unsafe.
- [Trigger/token rules](https://docs.github.com/en/actions/how-tos/write-workflows/choose-when-workflows-run/trigger-a-workflow):
  `GITHUB_TOKEN` promotion does not trigger this activity's run. Current documented approval exceptions for
  `opened`/`synchronize`/`reopened` do not cover `ready_for_review`.
  A human or separately authorized ordinary `gh pr ready <number>` promotion is the simplest initial path
  ([CLI](https://cli.github.com/manual/gh_pr_ready)); verify a real run appears. Missing runs mean unqualified, not green.
- [Concurrency](https://docs.github.com/en/actions/how-tos/write-workflows/choose-when-workflows-run/control-workflow-concurrency):
  the default pending slot can be replaced; ordering is not source revision order. Concurrency alone is not deduplication.
- [Sonar PR analysis](https://docs.sonarsource.com/sonarqube-cloud/analyzing-source-code/pull-request-analysis):
  PR metrics use new-code conditions and depend on target analysis freshness. This documents neither a safe draft
  advisory namespace nor ready-event rerun identity for this project. Preserve the existing hosted analysis/freshness
  verifier and its accepted same-head correlation limitation; qualify actual ready-event decoration in a later pilot.

### Small decision table and preview budget

| Live situation after existing metadata gate | Accepted policy for future implementation | Meaning |
| --- | --- | --- |
| Open, mergeable same-repository draft into master; exact identities agree | `KlumAST draft preview (advisory)` | Only named executed checks; no merge proof. |
| Ready PR, including promotion without a push | Existing full/prose route with exact live confirmation | Complete authoritative minimum; prose only after existing positive admission. |
| Proven title/body-only edit, draft or ready | Existing metadata omission and name | No new qualification; cannot repair old failure or missing proof. |
| Fork, retarget, unknown/ambiguous state, unavailable trusted tooling | Existing conservative full fallback or fail closed | Never admit preview on uncertain inputs; unavailable credentials cannot be replaced by green. |
| Merge group / master push / release | Existing independent routes | No draft policy, omission or new reuse. |

Use **no automatic Gradle** for the first preview: one job with an initial three-minute budget including checkout
and identity work, bounded Git/API reads, complete-diff `git diff --check`, and the existing Node qualification regressions.
Confine a read-only GitHub token to identity reads; preview commands receive no credentials. No Sonar token, scanner,
publication, JUnit or coverage. Count the existing routing job separately in net cost; do not broaden token scope or
candidate privilege, add a service or introduce `pull_request_target`.
Report exact checkout, tooling revision, commands/outcomes and omissions; timeout/failure stays advisory failure.
Base-tooling checks protect the installed policy, not a claim that candidate tooling changes passed. Candidate workflow/
selector/coverage edits still require full qualification before acceptance. Do not create a new general test selector.

The three-minute budget is not a measured duration or saving. The earlier 311m07s historical full-job total is opportunity
evidence; it is neither draft workload cost nor an avoided-cost forecast. Include later ready runs, duplicates and full master
pushes when measuring net cost. Do not claim a hosted speedup from local timings.

First preview has **no Sonar upload**. A focused/partial report or same-head draft analysis could contaminate canonical
metrics or satisfy the existing freshness heuristic incorrectly. Advisory-analysis expansion is outside this amendment.

### Identity, races and acceptance controls

For preview admission, compare event and live repository/PR, open state, Boolean draft flag, target and exact head/base/
synthetic-merge SHA; verify live base ref and actual checkout/parents. Ready start and final confirmation additionally
require live ready state and the existing complete-diff route and executed outcomes. Re-read immediately before merge
under existing Hive/maintainer authority. Base/head/integration movement invalidates ordinary qualification; S1 D1 is
still a separately attested exception. No equality inference from head alone, a newer metadata edit or event arrival order.
For the pilot, require genuine fresh qualification on each readiness cycle with native promotion/run evidence; no
automatic reuse. Readiness is not a semantic product input, and unchanged prior exact evidence is not inherently invalid.
Future reuse needs a later decision under exact identity/context/freshness and D1; it is not implemented here.

| Acceptance control for future implementation | Required observation |
| --- | --- |
| Open/update/reopen a draft, executable and architecture-only variants | Exact live draft gets advisory preview only; no authoritative build/JUnit/Sonar/qualification success. Reopen recomputes complete scope. |
| Promote with no push | `ready_for_review` produces actual full executable work or genuinely eligible prose work at current head/base/merge. Draft preview is never reused as qualification. Extend classifier activity admission as well as trigger wiring. |
| Ordinary ready open/reopen/synchronize | Existing full/prose selection requalifies the complete PR, including earlier code beneath a final prose commit; no head-only cache. |
| Synchronize and promotion overlap, either delivery order | Preview and full groups are disjoint; a stale draft event seeing ready state cannot suppress or cancel full work. Valid full proof survives newer preview arrival. |
| Two full runs for the same candidate | Initial pilot permits both; no automatic dedup suppression or cross-attempt evidence mixing. Keep running jobs and truthful conclusions. Latest applicable failure/incomplete evidence cannot be hidden by an older success. |
| Full event queued, then re-drafted; preview queued, then promoted | Read live state before work and confirmation. Do not downgrade a full request to a skipped authoritative success. On re-draft retain completed step evidence but withhold ready qualification; next promotion requests fresh qualification. |
| Draft-to-ready-to-draft-to-ready with unchanged head | Pilot obtains a fresh real qualification for each promotion. Prior unchanged product evidence retains its factual meaning but is not automatically reused; no stale preview cancellation of valid full work. |
| Title/body-only edit while full is pending/running/failed | Existing metadata predicate/name and isolated concurrency remain unchanged. No new proof, repair, invalidation solely for text, or cancellation of meaningful work. |
| Retarget, source markers or ambiguous edited payload | Existing full fallback, even if live draft or architecture-only. Old-base proof cannot qualify new integration. |
| Base advances with same head; stale/missing merge or conflicting Git/API data | No preview admission or authoritative success; full fallback can only succeed on correctly pinned integration. Conflict/missing event requires resolution and genuine qualification, never a fabricated check. |
| Fork/Dependabot or unavailable secrets/approval | No new preview exemption or privilege escalation. Existing conservative path can remain blocked/failed; document missing proof. |
| Merge group versus PR, push and release | Separate event identity/groups; unchanged full producers, landing test, coverage and release exact-SHA selector. PR/preview proof is ineligible release proof. |

Start with **three separate concurrency namespaces: draft preview, ready qualification, metadata-only**. Keep authoritative
`cancel-in-progress: false`, existing PR scoping and metadata per-run isolation; other events retain their current scoping.
Exact head/base/integration/profile identities belong in admission, evidence and final confirmation, not every group key.
A pending slot may be replaced by an out-of-order request: cancellation remains cancellation, and missing current proof
requires genuine qualification. Exercise that race and re-draft/promotion without letting a stale preview or metadata
event suppress ready work. Occasional duplicate full pilot runs are acceptable. Add grouping only when evidence warrants;
no run registry, deduplication mechanism or scheduler. Never combine incomplete attempts or treat an older same-head
success as current applicable proof.

### Bounded implementation, activation and rollback plan

1. **Contract/tests commit:** after policy merge and separate assignment, extend existing Node fixtures with representative
   controls from the table: promotion without a push, check identities, stale/unknown readiness and namespace races. Extend
   `ReleaseCiWorkflowTest` for distinct advisory/skipped names, unconditional full outcome confirmation and unchanged
   push/release/landing/metadata routes. Keep Sonar latest-result/current-attempt controls; no focused canonical upload.
   Use these maintained seams, not an exhaustive cross-product, simulator or permanent research corpus.
2. **Reviewed wiring commit:** subscribe to promotion, use live checks for re-draft, and preserve truthful route naming, live readiness
   checks and isolated concurrency. A draft-omitted job must have a distinct nonauthoritative name before any skip;
   only real selected execution can publish `PR qualification` success. Inventory effective protections/expected sources
   read-only; leave every required context/settings rule intact. If names cannot be kept truthful with those protections,
   stop activation or retain full qualification, never remove requirements. Synchronize operative testing/PR guidance
   with implementation; do not rewrite accepted S1/equivalence rules or other assignments. Take normal authoritative
   qualification. Keep draft deferral inactive until compatibility is established and activation is explicitly approved.
3. **Natural hosted pilot, separately approved:** after explicit activation and pilot approval, observe one natural same-repository
   preview and human/authorized promotion without a push. Require the actual complete applicable run, including genuine
   JUnit, normal coverage and authentic hosted Sonar where required. Inspect actual event, run/attempt, live identities,
   executed producer steps, check names/Apps/source, Sonar decoration/metrics and pre-merge state.
   Observe the next natural ready push and metadata edit; keep concurrency/redraft/error permutations as local fixture
   controls unless a hosted anomaly requires a bounded authorized follow-up. Measure actual duration and avoided work,
   including duplicate runs, routing/setup overhead and full master cost. No speculative savings or hosted sampling now.

Preserve D2: a PR-controlled workflow cannot authenticate itself; base-tooling checkout and Actions App identity are not
workflow authentication. Draft deferral does not reduce the ready minimum or require general S2–S6 implementation.
Investigate the smallest safe activation under existing Hive/maintainer trust, exact-identity final confirmation and
genuine required-check/source enforcement. If candidate-controlled routing could falsely satisfy authority or another
concrete enforcement gap remains, return its failure mode and minimum sufficient prerequisite before activation.
Do not assume a trusted producer exists, blanket-require full S2, or invent protection/privilege/external-service or
speculative-infrastructure workarounds. Bootstrap/old tooling falls back to actual full work or failure. The activation
mechanism is unqualified by this prose-only change; no concrete decision conflict is established here.

The [operational rollback](issue-1127-draft-ready-timing.md#next-activation-natural-pilot-and-rollback) restores full
qualification for drafts while retaining promotion handling. Preserve metadata-only omission, all full producers, check-source requirements,
protection and release contracts. Preserve historical preview/failure/cancellation conclusions. No synthetic success,
manual status repair or settings bypass. Unexpected promotion gaps, stale/false admission, authoritative skipped success,
Sonar interference or excessive preview cost stop rollout.

For this **documentation-only policy refinement**, use `git diff --check` and the standard committed-revision prose command
against the exact base above, plus ordinary exact-head hosted prose qualification after publication. No product/Groovy
lanes, full builds, hosted dispatch or Sonar uploads are warranted. Future workflow implementation must follow the testing
risk matrix (including root `check` for CI topology), plus the focused controls above; this plan does not waive it.
No issue state, curation, settings or release fact changes in this policy refinement. Tracker impact:
related #1127, curation impact none. Keep policy local to KlumAST's existing qualification contracts; no peer dispatch or
Baseline change is included. Policy PR merge, separate implementation, activation and pilot approvals remain external work.
