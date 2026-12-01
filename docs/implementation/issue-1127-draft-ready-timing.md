# #1127 — Inactive draft preview and ready qualification

Governing contract: [ADR 0035 D3 amendment](../adr/0035-proportionate-pr-qualification.md#d3-amendment--draft-preview-and-ready-qualification),
[implementation plan](issue-1127-qualification-policy-proposal.md#draftready-timing-amendment).
Related: [#1127](https://github.com/klum-dsl/klum-ast/issues/1127). This bounded implementation leaves S2–S6 unchanged.
No public API, DSL, user-page, migration or CHANGES update applies.

## Implementation and inactive boundary

`DRAFT_PREVIEW_ENABLED = false` in committed base [qualification tooling](../../.github/scripts/pr-qualification.cjs)
is the only activation seam. It is not a label, environment input, repository variable, manifest or candidate switch.
Changing it requires a separate reviewed change, explicit maintainer activation and pilot approval. Until then drafts
retain genuine full/prose qualification. The implementation itself takes that existing authoritative route; previews
cannot qualify their own implementation. Old/missing/broken base tooling retains full work or failure.

The [workflow](../../.github/workflows/pr-qualification.yml) subscribes to promotion and re-draft activities even while
inactive. `ready_for_review` is admitted by the complete-diff prose classifier; earlier executable changes still select
full. Master-push CI, full merge-group fallback, release eligibility, landing checks, G3/normal coverage, independent
compatibility evidence and authentic Sonar producers are unchanged. No check/protection migration or broader workflow permission ceiling
is introduced: the event job gains pull-request reads, and new identity jobs use only contents/pull-request reads.

After separate activation, the base-tooling event gate first preserves the existing positive metadata predicate without
API reads. Only an exact, open, mergeable, same-repository draft into master at the live base/head/synthetic merge and
matching base tooling can request preview. Edited/retargeted/ambiguous, fork, missing/unknown readiness, stale identity,
unavailable tooling and API errors retain actual full fallback or fail closed. No skipped authoritative success is used.

The deferred authoritative job is named `Draft deferred (no qualification)` **before** being skipped. Metadata retains
`Metadata edit (no qualification)`. The separate job is always named `KlumAST draft preview (advisory)`, including when
skipped. Only actual selected execution can succeed as `PR qualification`. No preview creates build/JUnit/Sonar checks.
GitHub documents that [a skipped job reports success](https://docs.github.com/en/actions/how-tos/write-workflows/choose-when-workflows-run/control-jobs-with-conditions);
these distinct names therefore carry no authoritative meaning.

## Preview and readiness controls

One preview job has a three-minute timeout covering checkout, identity work and checks. It checks out candidate merge
and base tooling without persisted credentials, pins actual checkout/parents and live identity, runs whole
merge-base-to-head `git diff --check` and the existing **base** Node qualification regressions, then rereads live identity.
The whitespace check includes earlier code beneath a final prose commit and does not apply the prose allowlist. Node work
has a 90-second subprocess bound; existing Git/API reads retain their bounds. Job timeout remains the overall limit.
Only identity steps receive a read token; preview commands receive no token. No Gradle/JUnit/coverage/Sonar, analysis upload,
publication or external service is added. Successful summaries record exact checkout/base/head/tooling, executed commands,
outcomes and omissions. Failure/timeout remains advisory failure and supplies no merge proof. Base Node checks protect the
installed policy; they do not certify candidate workflow/tooling changes.

Ready requests perform a live ready/identity/actual-checkout check before product work when activation is enabled. Both
prose and full final confirmation require exact current identity and ready state, with literal success for all selected
outcomes. Re-draft while queued or running withholds qualification; the next promotion requests fresh work even without a
push. No preview/proof reuse, run registry, scheduler, selector or cross-attempt outcome mixing is added. Duplicate full
runs are allowed. Existing Sonar current-attempt build-start/newest-result guards remain intact.

Concurrency uses separate `klum-pr-qualification-preview-*`, `-ready-*` and `-metadata-*` namespaces. Identified preview
and ready requests retain PR scoping; metadata remains unique per run/attempt. During activation, only a positively
current ready event enters the shared ready PR group. Stale/ambiguous full requests use a ready run/attempt group;
draft/re-draft requests always stay in preview scope even if they fall back to full. Thus a draft event delivered after
promotion cannot replace pending ready work. All groups use `cancel-in-progress: false`; push/release groups are unchanged.
[GitHub concurrency](https://docs.github.com/en/actions/how-tos/write-workflows/choose-when-workflows-run/control-workflow-concurrency)
still permits replacement of a pending request and does not establish revision order. A state change after gate admission
can still obsolete a pending full request: start/final checks reject stale proof, and missing current proof requires a
new genuine qualification. Running valid ready proof is not cancelled by preview/metadata arrivals. Local controls assert
names and namespace isolation; they do not claim a hosted scheduler/race experiment.

## Actual trust findings and minimum activation prerequisite

Read-only GitHub inspection on 2026-12-01 at master `db6b42ee247dc34bfdbc52aeb8487521aceaf6e9` found:

- Classic `branches/master/protection` returned **Branch not protected** (404).
- Effective `rules/branches/master` applies ruleset `7156445` (`protected main`): deletion, non-fast-forward and
  pull-request rules, zero required approvals. No required-status-check rule or expected check App/workflow source was
  returned. The other active repository ruleset protects the gh-pages ledger. No settings were changed.
- Existing documented producer identities remain `PR qualification`/`JUnit Test Report` from GitHub Actions and
  `SonarCloud Code Analysis` from Sonar App 12526. This assignment did not produce new hosted checks or attest a new source.

Consequently GitHub settings currently do **not** prevent a ready PR with missing, failed, stale or merely advisory
qualification from merging. A PR can also edit its invoking workflow to manufacture a successful Actions-named job;
base tooling and Actions App identity do not authenticate the workflow definition. The source switch is a reviewed
operational boundary, not a defense against deliberately modified workflows. These are concrete enforcement gaps.

The smallest prerequisite is explicit maintainer acceptance of the existing policy trust boundary, plus independent
review of candidate workflow/routing changes and a recorded pre-merge review of the actual current run/attempt, checkout,
selected executed outcomes and base/head/merge/readiness. A native fresh run must be observed for every pilot readiness
cycle; same-head readiness cycles that occur entirely between API reads are not detectable by this snapshot mechanism.
Metadata alone cannot invalidate or repair proof. Final human review must distinguish the relevant promotion from an older
same-head success. If mechanically enforced check/source authentication is required, **retain full draft qualification**
and return that concrete requirement for a separately authorized decision. No protections, required contexts, privileges,
`pull_request_target`, external service or speculative trust infrastructure is changed to work around it. Full S2 is
not assumed to be a blanket prerequisite.

Other retained limits: conflicts can prevent a PR workflow from starting; unavailable fork/Dependabot credentials or
approval can block genuine full proof. Promotion with `GITHUB_TOKEN` may not create a run. Native
[PR event semantics](https://docs.github.com/en/actions/reference/workflows-and-actions/events-that-trigger-workflows#pull_request)
and a human or separately authorized ordinary promotion must be checked in the pilot. Existing Sonar matching cannot join
an analysis to an Actions run directly; current-attempt build-start/time/App/head checks remain a heuristic, not a new
analysis-to-run attestation. No preview Sonar upload can interfere with that heuristic.

## Proposed minimal natural pilot and rollback

Activation and hosted pilot are **not authorized or performed** by this implementation. After separate approval:

1. Observe one natural same-repository draft: exact-identity advisory preview, distinct skipped name, no product/Sonar
   execution, within the initial budget. Count event-gate/setup overhead separately.
2. Have a human or separately authorized ordinary CLI promotion without a push. Observe a new real run/attempt and
   current identities. Executable scope must execute all existing full producers, genuine JUnit, normal coverage and
   authentic Sonar; eligible prose must execute real complete positive prose checks. Preview is never reused.
3. Observe the next natural ready push and title/body-only edit. Verify readiness, native check names/App/source and
   actual steps, Sonar decoration/metrics, retained full master push and final pre-merge evidence. Record duplicates,
   cancellations, fallback and combined routing/ready/master cost. Keep remaining race/error permutations local unless
   a hosted anomaly justifies a bounded authorized follow-up. No sampling or hosted race matrix is needed.

Rollback is a reviewed change restoring the source switch to `false` in base tooling. Promotion/re-draft triggers,
metadata omission and all full producers remain. In-flight runs retain their factual outcomes; do not relabel or repair
statuses. Stop rollout for missing promotion work, stale/false admission, authoritative skipped success, Sonar interference
or excessive preview cost. Local timings are not hosted savings.

## Maintained validation seams

[Node fixtures](../../.github/scripts/pr-qualification.test.cjs) protect activation-off behavior, exact preview admission,
unknown/fork/retarget fallbacks, namespace/pending isolation, promotion with and without earlier code, live re-draft and
actual checkout/whitespace checks. Existing Sonar newest-result/current-attempt controls remain.
[ReleaseCiWorkflowTest](../../klum-ast-gradle-plugin/src/test/groovy/com/blackbuild/klum/ast/gradle/ReleaseCiWorkflowTest.groovy)
parses real YAML, evaluates actual naming/omission predicates, verifies credential/budget boundaries and preserves full,
metadata, push/release and unconditional outcome contracts. CI topology requires local root `check` and later ordinary
full hosted qualification; focused controls alone do not supply those outcomes. No hosted execution/savings is claimed.

Tracker impact: related #1127; no closure, release-gate acceptance, curation or release-fact change. Activation and pilot
remain explicit external conditions. Shared policy reflection is local only: this is KlumAST's existing qualification
route, not a portable process or a separate Baseline dispatch.
