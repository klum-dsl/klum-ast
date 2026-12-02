# #1127 — Draft preview and ready qualification

Authority: [ADR 0035 D3 amendment](../adr/0035-proportionate-pr-qualification.md#d3-amendment--draft-preview-and-ready-qualification);
[implementation scope and sequencing](issue-1127-qualification-policy-proposal.md#draftready-timing-amendment).
Related: [#1127](https://github.com/klum-dsl/klum-ast/issues/1127). S2–S6 remain separate. This internal CI change needs no
public API, DSL, user-page, migration or CHANGES update.

## Activation boundary and routing

`DRAFT_PREVIEW_ENABLED` in committed base [tooling](../../.github/scripts/pr-qualification.cjs) is the only activation
switch. With `false`, drafts retain actual full/prose qualification. The reviewed activation change takes that
authoritative path against the inactive base; candidate-head code cannot enable preview for its own PR. Once `true` is
installed on `master`, it applies to all eligible same-repository drafts. Old/missing/broken base tooling retains
normal actual qualification or fails; it cannot admit preview.

After activation, the base-tooling event gate preserves positive metadata omission without API reads. Preview requires
an exact, open, mergeable, same-repository draft into master at the live base/head/synthetic merge and matching base tooling.
If preview is not admitted, a draft **fails closed at ready admission before expensive product work**. This includes a
valid current draft with temporarily unknown mergeability; it does not execute full fallback. Unknown readiness and stale
or ambiguous identities also fail closed. Current ready inputs retain ordinary full qualification, or complete positive
prose admission when eligible; forks and retargets cannot obtain a new preview exemption. Unavailable credentials/tooling
never supply qualification success. JUnit reporting and compatibility evidence upload require a successful or failed
product build step. Final confirmation still runs after a pre-build refusal.

The event gate records an `Admission notice` in the classification job log and step summary when live admission is
declined. The notice uses a fixed policy reason or a generic message when live identity checks are unavailable.

The [workflow](../../.github/workflows/pr-qualification.yml) subscribes to `ready_for_review`, including promotion without
a push, and recomputes the complete PR diff. It does **not** subscribe to `converted_to_draft`: re-draft changes no product
input and requires no new qualification job. Existing live start/final checks reject a ready request that sees re-draft;
each subsequent promotion requests fresh qualification in the initial pilot. Same-head cycles entirely between reads
remain a snapshot limitation; native promotion/run evidence and final Hive review must identify the applicable cycle.

## Preview execution, names and concurrency

Positive live admission occurs once in the event gate, before authoritative work can be deferred. One three-minute
preview job then checks out the candidate merge and installed base without persisted credentials. Its single token-free
`preview` command verifies event-snapshot identity, actual checkout/parents and installed-base revision, runs whole
merge-base-to-head `git diff --check`, and executes the existing **base** Node qualification regressions. Git calls retain
their bounds; Node work has a 90-second bound inside the overall budget. Candidate executable tooling is never run.

There is no persisted preview evidence, command-phase protocol or second live identity loop. Extra live reads cannot turn
an advisory result into current merge proof. Logs show each completed check; a successful summary identifies the snapshot,
checkout/tooling revisions, passed checks and omissions. Failure/timeout remains advisory failure. Only event-gate identity
reads receive the read token; preview commands receive none. No Gradle, JUnit, coverage, Sonar or merge qualification is
claimed or produced. Base regressions protect installed policy, not candidate workflow/selector changes.

Names remain `KlumAST draft preview (advisory)`, `Draft deferred (no qualification)` and `Metadata edit (no qualification)`
for advisory/omitted work. Only selected real execution can succeed as `PR qualification`; selected missing/skipped/failed
outcomes reject confirmation. [GitHub skipped-job semantics](https://docs.github.com/en/actions/how-tos/write-workflows/choose-when-workflows-run/control-jobs-with-conditions)
make this separation necessary. Local expression controls check intended predicates; the natural pilot must verify actual
GitHub names and execution.

Preview, ready and metadata use separate `klum-pr-qualification-preview-*`, `-ready-*` and `-metadata-*` namespaces.
Positively current ready events share their PR group; stale/ambiguous requests use per-run isolation. Draft arrivals never
enter the ready group, and metadata remains per-run/attempt. All use `cancel-in-progress: false`. Pending-slot replacement
and arrival order still cannot prove revision order: live ready admission and final confirmation reject stale proof, and
missing current proof needs genuine qualification. Duplicate full runs are allowed; no reuse, deduplication or scheduler
is added. Push/release scoping and full producers, including baseline coverage, JUnit, landing and authentic Sonar, remain
unchanged.

## Observed enforcement and accepted operational boundary

Read-only inspection on 2026-12-01 at master `db6b42ee247dc34bfdbc52aeb8487521aceaf6e9` found:

- Classic `branches/master/protection`: **Branch not protected** (404).
- Effective `rules/branches/master`: ruleset `7156445` (`protected main`), with deletion, non-fast-forward and PR rules;
  zero required approvals and no required-status-check or expected check App/workflow-source rule. The other active
  repository ruleset protects the gh-pages ledger. No settings were changed.
- Documented producers: `PR qualification`/`JUnit Test Report` from GitHub Actions and `SonarCloud Code Analysis` from
  Sonar App 12526. Actions App identity does not authenticate a particular invoking workflow definition.

These are **existing operational limitations**, not regressions from preview. GitHub settings do not mechanically require
successful qualification, and a deliberately modified PR workflow can manufacture an Actions-named success. Base tooling
and the source switch guard the reviewed operational path; they are not independent workflow security enforcement.

**Maintainer acceptance (2026-12-01, through Hive):** use the existing Hive-controlled trust model, with independent
review of candidate workflow/routing changes and Hive/maintainer verification of the genuine applicable run/attempt,
actual integration checkout, live base/head/merge/readiness and all selected executed outcomes immediately before merge.
Advisory, skipped, stale, fabricated or incomplete success supplies no proof. This acceptance allows preparation of
the reviewed activation; it does not itself activate preview, merge the activation change or establish pilot evidence.

S2 or broader independent workflow authentication is **not a blanket prerequisite**. A concrete newly discovered
requirement must be returned for a separate decision while deferral stays inactive. No protections, required contexts,
privileged workflow, `pull_request_target`, OIDC, service or trust infrastructure is introduced.

Retained limitations: conflicts can prevent workflow creation; fork/Dependabot credentials or approval can block full
proof; `GITHUB_TOKEN` promotion may not create a run. Verify a human/separately authorized ordinary promotion against
[native event semantics](https://docs.github.com/en/actions/reference/workflows-and-actions/events-that-trigger-workflows#pull_request).
Existing Sonar App/head/latest-result/current-build-start matching cannot directly join an analysis to an Actions run.
Preview never uploads Sonar or contaminates that heuristic. Metadata alone cannot invalidate or repair proof.

## Next activation, natural pilot and rollback

The first hosted observation is planned for #1151 V3 after the activation change lands. Use the exact active base
before opening the draft. The pilot is separate from activating the switch; this runbook records no hosted pilot result.

1. Observe one natural same-repository draft receiving advisory preview only, with distinct names and the initial budget.
2. Promote without a source push. Verify a genuine current full or positively admitted prose run/attempt completes;
   executable scope needs all existing full producers, normal coverage, JUnit and authentic Sonar.
3. Observe the next natural ready push and metadata-only edit. Inspect actual check names, steps, Sonar behavior and
   pre-merge evidence. Record preview/routing cost, duplicates and avoided work opportunistically, including full master
   cost. Keep remaining race/error permutations local unless an anomaly warrants a bounded follow-up.

No hosted event matrix, sampling or savings claim precedes observations. Rollback restores the source switch to `false`
while retaining promotion handling, metadata omission and full producers. Preserve historical outcomes. Missing promotion
work, false/stale admission, authoritative skipped success, Sonar interference or excessive preview cost stops rollout.

## Maintained controls

[Node fixtures](../../.github/scripts/pr-qualification.test.cjs) cover inactive/activated routing, explicit pre-work draft
rejection, stale/fork/retarget inputs, promotion and live re-draft, namespace isolation, complete-diff whitespace, installed
base tests and credential-free preview without evidence files. Existing Sonar controls remain.
[ReleaseCiWorkflowTest](../../klum-ast-gradle-plugin/src/test/groovy/com/blackbuild/klum/ast/gradle/ReleaseCiWorkflowTest.groovy)
parses actual YAML and evaluates the representative naming/omission cases in one Node invocation; it preserves full,
metadata, push/release and unconditional outcome contracts. Apply the CI-topology root-check risk tier plus genuine
final-head hosted qualification. Historical evidence remains attached to its actual revision.

Tracker: related #1127; curation impact none. No closure or release-gate acceptance follows. Policy reflection stays local
to KlumAST's qualification contract; no Baseline dispatch or additional policy document is needed.
