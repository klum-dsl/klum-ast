# Pull requests and release-facing documentation

Use this checklist for any pull request that changes public behavior, compatibility, or generated APIs.

## Worker draft-pull-request authorization

A worker may push an assigned dedicated branch and open a draft PR without renewed permission for either a small,
localized change following an established pattern or a bounded implementation slice assigned by Hive or its delegated
driver under an [approved feature plan](short-term-backlog.md#execute-approved-features). The small/localized limitation
does not apply to that planned slice, even in an architecturally significant feature. In both cases:

- The issue or approved plan settles the intended behavior; no material product or maintainer decision remains.
- The work does not require an unresolved cross-cutting architecture, compatibility, public or generated API, migration,
  or release-policy decision. A localized user-visible fix may still qualify when its expected behavior is already settled.
- Local review, commit-history review, applicable tests, and required documentation are complete, and any validation gap
  is stated accurately in the draft pull request.
- The branch and pull request contain only the assigned work and preserved pre-existing changes are excluded.

If a condition cannot be met within scope, stop at the safe local boundary and escalate the specific blocker to Hive.
Draft publication includes the assigned branch and, for an assigned native stack slice, registering that draft in its
stack. It does not by itself authorize promotion, merge, or scope expansion. Reviewed-slice promotion follows the
[approved-feature mandate](short-term-backlog.md#execute-approved-features). Follow the [commit policy](commits.md#preserve-reviewed-history)
and verify each remote channel below. Work relying on AFK authority is still subject to the [local-only AFK rules](short-term-backlog.md#afk-adv-dec-local-overlay).

## Overlap and proportionate qualification proposal

Before PR creation, include a proportionate [S1 overlap assessment](../implementation/issue-1127-s1-manual-admission.md#before-pr-creation-o1-overlap-and-d2-validation-proposal)
in the review brief; a compact paragraph suffices for straightforward independent changes. Hive or its assigned driver
coordinates composable overlap within the approved feature. Bring shared-contract uncertainty and cross-feature overlap
to Hive before publication. Exceptional evidence reuse requires the separate mandatory
[S1 D1 checklist](../implementation/issue-1127-s1-manual-admission.md#d1-manual-admission-record); workers cannot self-certify it.

## Delivery authorization audit

Before a remote delivery action, verify authorization for each channel that will perform it. A connected GitHub App
installation and an authenticated `gh` CLI session are separate authorities: success, token presence, or a denial on one
does not establish the other's repository capability. Record only the channel/category and safe outcome (`authorized`,
`denied`, or `unavailable`); never store or report credentials, token scopes, or raw authentication errors.

If an intended channel is denied, report the safe outcome. Use another already-authorized channel only when it performs
the same user-authorized action; that fallback does not authorize a broader mutation. Otherwise stop at the delivery
boundary and ask for direction.

## Pull request scope and issue links

- Every ready-for-PR handoff declares its tracker impact. The Hive selects the pull-request relationship before remote
  delivery: `Closes #123`, `Related: #123`, or no issue reference.
- Use a closing keyword only when merging the pull request completes every accepted issue criterion and leaves no
  post-merge human-action, external-evidence, review, release, or follow-up condition. Assigned code completion alone
  is insufficient.
- Use `Related: #123` for a partial slice, parent, release gate, deferred follow-up, or any issue deliberately left open.
  Workers do not select closing syntax or close an issue autonomously; the Hive reconciles delivery and acceptance.
- When a change materially alters a release gate, dependency, owner, acceptance status, or published release fact, the
  Hive decides whether the feature pull request updates curation, a bounded reconciliation follow-up owns it, or no
  curation update is needed. Ordinary localized work needs only the declared no-impact result.
- Treat GitHub closing keywords as mechanical syntax, not prose. In pull-request titles and bodies, never place `close`,
  `closes`, `closed`, `fix`, `fixes`, `fixed`, `resolve`, `resolves`, or `resolved` before an issue reference unless the
  pull request is intended to close that issue automatically. Negation, quotation, code formatting, and explanatory
  context do not make the pattern safe. For non-closing relationships, use neutral wording such as `Related: #123`,
  `Issue #123 remains open`, or `This pull request leaves the issue state unchanged`.
- Reference related issues that remain intentionally deferred, and say what the pull request does not implement.
- Keep the pull request summary, compatibility breaks, and test evidence current as commits are added.
- Do not rewrite the PR body for transient CI snapshots. Report meaningful CI changes in one consolidated follow-up
  comment and the Hive callback, with exact head/run links and pending or failed conditions. Update the body when the
  implementation or durable validation evidence changes, batching related corrections into one edit.

## Quality checks

- Review changed source against [the coding-style guide](coding-style.md); unnecessary fully qualified names should be
  fixed unless a documented exception applies. Before opening a PR, inspect changed production code for avoidable nesting,
  duplicate semantic literals, and unclear branches using [Sonar hygiene](coding-style.md#sonar-hygiene).
- Inspect all required CI checks, including SonarCloud, against the current pull request revision.
- Fix reliability and security findings before handoff. Address maintainability findings or retain them only with a localized suppression and a concrete reason.
- Do not use broad suppressions to hide unrelated findings. A suppression is documentation of an intentional exception and must explain the invariant or compatibility constraint.
- Follow the risk-tiered local validation matrix in [testing.md](testing.md#local-validation-before-push), and report
  the checks run, their scope and any omissions. Documentation-only pull requests must report applicable documentation
  and diff checks and the omission of Groovy lanes. Hosted PR CI supplies complete-build qualification on the final head, except for the explicitly admitted
  [D1 prose lane](../implementation/issue-1127-docs-qualification.md), which supplies documentation qualification only.
- Verify that every new test carries its driving `@Issue` number, using a class-level annotation while one issue owns the
  complete specification. Add or amend `@Issue` on changed existing tests only for significant behavioral changes. A new
  user-visible DSL feature must also have a documentary test marked with `@Tag("documentary")` and linked to its
  documentation through `@See`. The feature issue, test, and documentation must reference one another as defined in
  `docs/agents/testing.md`.
- Verify that new executable test classes use the `Test` suffix and that dedicated documentary classes use
  `<Theme>DocumentaryTest`. Existing `*Spec` classes need not be renamed unless a scoped rename improves the change.

## Draft readiness and qualification

Draft preview is advisory. Follow the [D3 operational runbook](../implementation/issue-1127-draft-ready-timing.md):
verify that promotion requests genuine current qualification, and verify authoritative results before merge under existing Hive authority.

Within an approved-feature assignment, the slice worker may cancel a demonstrably superseded run on its assigned PR.
The driver may coordinate through the worker and needs a specific grant to cancel directly. Verify channel authority and
check the assigned PR, old head, run, and attempt against live state. Establish that the run is no longer needed for
current qualification or retained evidence, including potential admissible D1 proof, and that cancellation affects only
assigned work. Preserve consequential failure and qualification evidence before cancelling. A newer head, a replacement
run, or expected finish order alone does not establish supersession. Leave current, unverified, or unrelated runs alone.
Record cancellation as the actual outcome. Hive retains any
[D1 evidence disposition](../implementation/issue-1127-s1-manual-admission.md#d1-manual-admission-record), including whether an
obsolete cancellation can be retired. Required checks still apply.

## Architecture prose qualification authority

The maintainer-approved [D1 prose policy](../implementation/issue-1127-docs-qualification.md) allows a successful prose
qualification to replace product checks only for its complete positive-admission change set. Maintainers/Hive retain
merge authority. Immediately before accepting a prose-qualified PR, verify the final head, live base tip and merge
identity against its qualification evidence. On movement, reassess under the [prose runbook](../implementation/issue-1127-docs-qualification.md#accepted-trust-and-qualification-policy);
an old green check alone is insufficient. Existing required contexts remain binding; prose cannot satisfy required
build, JUnit or Sonar checks.

GitHub settings enforce only their configured merge rules. This policy does not add enforcement or change settings.
A PR-controlled workflow requires maintainer review; an Actions App-bound check does not attest to a particular trusted
workflow definition. The tooling guards accidental stale/incomplete qualification, not a deliberately malicious workflow.

## Review feedback follow-up

- Follow the canonical [review-traceability and rebase rules](commits.md#preserve-reviewed-history) when addressing feedback.
- A request to address pull-request review feedback also authorizes one consolidated follow-up comment on that pull
  request after the resulting changes have been pushed. Do not wait for a separate request to post it.
- Account for every review observation: identify addressed items and the relevant change or commit; identify intentionally
  unchanged items and explain the scope, correctness, or design reason.
- Distinguish positive or informational observations from requested changes, and record why they require no action.
- Include the focused tests, compatibility lanes, CI checks, and static-analysis results that support the final state. Report
  pending or failing checks accurately rather than implying success.
- Keep the follow-up consolidated to avoid comment noise. This authorization does not include resolving review threads,
  dismissing reviews, or submitting a review unless the user explicitly requests those actions.

## Changelog and migration documentation

- Add user-visible features, fixes, deprecations, and compatibility breaks to the next release section in `CHANGES.md`.
- The current 4.x user documentation is authored in `docs/user/`. Tagged historical `wiki/` trees are renderer input only, not a second current authoring location. Update every affected feature page as part of the behavioral change.
- Demonstrate new user-visible DSL features with concise examples aligned with their documentary tests, and identify the
  corresponding documentary test file and feature method on the affected user-documentation page.
- Put current migration guides in `docs/user/`. A substantial migration may use a dedicated page, but it must be linked from `docs/user/Migration.md`.
- Whenever a current user page is added, renamed, or removed, update `docs/user/_Sidebar.md` so the page remains discoverable.
- Keep provisional policies explicitly labelled and linked to the issue that will finalize them.
