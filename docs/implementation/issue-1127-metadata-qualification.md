# #1127 — Metadata events and qualification concurrency

Related: [#1127](https://github.com/klum-dsl/klum-ast/issues/1127). Issue remains open; no curation or release change.
This bounded correction is separate from [ADR 0035 S1](issue-1127-s1-manual-admission.md) and S2–S6. It does not activate
topology selection, reduced coverage, proof reuse, trusted workflow infrastructure or protection migration.

## Event contract

Keep `pull_request.edited`: it also signals base retargets. Before qualification, a small job checks out the event's
base SHA and invokes its [event classifier](../../.github/scripts/pr-qualification.cjs). Metadata admission still makes
no API calls or product tasks; the separate [inactive D3 timing seam](issue-1127-draft-ready-timing.md) can read live
identity only for nonmetadata events after activation.
Only an open, identified same-repository PR with complete revision identities and a nonempty `changes` object containing
exclusively `title` and/or `body` is metadata-only. Each change must contain exactly `from`, with a String old value,
valid current text (nullable current body) and different values. Base/head changes, unknown keys, source-update markers, missing identities,
malformed values and ambiguous input retain qualification. Forks also retain qualification.

Missing, old or broken base tooling cannot omit qualification. Outputs are accepted only from a successful classifier
step; failed/unavailable gate jobs also take the normal path. The initial implementation PR therefore runs full using
the old base tooling. Every `edited` event reaching the updated normal classifier selects full, including a malformed
event that otherwise has an architecture-only diff. Other event types retain existing full/prose selection.

## Checks and concurrency

GitHub documents that [skipped jobs report success](https://docs.github.com/en/actions/how-tos/write-workflows/choose-when-workflows-run/control-jobs-with-conditions).
The lightweight job is named `PR event classification`. For a positively admitted metadata event only, the dependent
job is named `Metadata edit (no qualification)` and skipped. It is never named `PR qualification` in this case.
GitHub's [context availability reference](https://docs.github.com/en/actions/reference/workflows-and-actions/contexts#context-availability)
allows `needs` in both job names and job-level concurrency; admission and naming use the same successful gate predicate.
No build, JUnit or Sonar producer executes; no status/check API writes copy or replace their results. This event is
not a qualification lane and creates no qualification manifest. Existing failures/cancellations remain unchanged;
a metadata edit cannot repair a failed or missing qualification.

For meaningful/unproven events the job retains `PR qualification`, including when the gate fails. Its
existing full producers, G3 baseline and normal coverage, Groovy compatibility, authentic fresh hosted Sonar and final
base/head/merge confirmation remain intact. PR Sonar freshness now starts at the successful current-attempt build step,
not workflow start: a prior analysis produced while this job waited is ineligible. The
[per-attempt jobs API](https://docs.github.com/en/rest/actions/workflow-jobs#list-jobs-for-a-workflow-run-attempt)
must identify one in-progress `PR qualification` job at the exact run/attempt/head, with one successful build step and
consistent timestamps. Missing/ambiguous/failed producers fail verification. Existing Sonar App/name/newest-result checks
and the documented residual lack of a Sonar-analysis-to-run join remain unchanged. No product steps are combined across
attempts and no failure override is added. Merge groups retain their existing run-level freshness boundary.

[Job-level concurrency](https://docs.github.com/en/actions/how-tos/write-workflows/choose-when-workflows-run/control-workflow-concurrency)
uses distinct preview, ready and metadata namespaces under the [D3 timing implementation](issue-1127-draft-ready-timing.md),
with PR scoping for meaningful work. Metadata receives a unique run/attempt group as an additional isolation
guard even though its qualification job is skipped. Unidentified events, gate infrastructure failures and merge groups
also receive unique run/attempt groups. There is no workflow-level concurrency and no cross-PR group sharing.
Push and release workflows and their existing groups are unchanged.

`cancel-in-progress: false` preserves running meaningful jobs. GitHub's default single pending slot may replace an
older pending job; that cancellation remains cancellation, not verification. Arrival order is not revision order, so
this correction does not authorize cancelling running proof on a presumed newer event. Retained final identity checks
reject stale source/base/merge qualification. If a current candidate loses its pending slot to an out-of-order event,
obtain fresh qualification; no earlier green is manufactured or promoted. No already-created run was cancelled by
this assignment, and no sampling builds were dispatched.

The [official PR event documentation](https://docs.github.com/en/actions/reference/workflows-and-actions/events-that-trigger-workflows#pull_request)
defines activity selection and synthetic merge checkout identity; the
[official webhook schema](https://github.com/octokit/webhooks/blob/main/payload-schemas/api.github.com/pull_request/edited.schema.json)
defines `changes.title.from`, `changes.body.from` and `changes.base`. These sources were checked on 2026-11-28.

## Observed incident and check producers

Fresh base: `ea61e53c70514580c5f8063b673095ec9a28de21`. Read-only live evidence on 2026-11-28:

- [PR #1141](https://github.com/klum-dsl/klum-ast/pull/1141) was merged, with head
  `e110c802e75e8b7e889c6a733af2ef369ba31d21`.
- Existing runs [46179382656](https://github.com/klum-dsl/klum-ast/actions/runs/46179382656),
  [46179388634](https://github.com/klum-dsl/klum-ast/actions/runs/46179388634) and
  [46179426016](https://github.com/klum-dsl/klum-ast/actions/runs/46179426016) all completed successfully, attempt 1,
  at that head. All have API event `pull_request`; the supplied incident report attributes the first to a source push
  and the latter two to body edits. The run API alone does not establish their webhook action or edited fields.
- Actual check records identify `PR qualification` and `JUnit Test Report` from `github-actions`, and
  `SonarCloud Code Analysis` from `sonarqubecloud`. The distinct `SonarCloud` check from `github-advanced-security`
  is not the product quality gate. Existing check names and App identities are retained.
- The existing run `46179382656`, attempt 1, job `141085260592` confirms the jobs API's exact run/attempt/head fields
  and successful `Build with Gradle` step timestamps (19:07:05–20:00:08 UTC). This is schema/producer evidence, not a
  hosted execution of the new freshness guard.
- The classic protection endpoint reported master unprotected; effective branch rules and the active `protected main`
  ruleset require PRs and block deletion/non-fast-forward updates, with no required-status-check rule. This dated fact
  is not permission to waive repository qualification. No settings were changed and no existing context was renamed.

## Validation and operational guidance

The maintained [Node tests](../../.github/scripts/pr-qualification.test.cjs) exercise title/body edits, base retargets,
source updates, malformed/missing/ambiguous payloads, CLI failure, concurrency isolation and refusal to accept omitted
product outcomes. A queued-workflow regression excludes a prior same-head Sonar result between workflow start and the
current build, and rejects wrong/missing/ambiguous run/attempt/head/producer evidence. The maintained
[workflow tests](../../klum-ast-gradle-plugin/src/test/groovy/com/blackbuild/klum/ast/gradle/ReleaseCiWorkflowTest.groovy)
parse actual YAML to enforce gate trust/fallback wiring, separate metadata naming, PR-only concurrency, unchanged
push/release groups and complete producer contracts. Local tests establish source behavior, not hosted savings or
an observed metadata webhook after activation. No hosted sampling is commissioned.

Follow [PR reporting guidance](../agents/pull-requests.md): batch durable body corrections; report transient CI state
through a consolidated comment and Hive callback. This local operational overlay addresses this workflow's `edited`
trigger and existing Hive protocol; it needs no separate portable-baseline policy change. No user-facing documentation,
migration, CHANGES or DSL example changes apply.
