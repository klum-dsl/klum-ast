# S1 — Overlap assessment and manual evidence admission

Related: [#1127](https://github.com/klum-dsl/klum-ast/issues/1127),
[ADR 0035 O1/D1/D2](../adr/0035-proportionate-pr-qualification.md),
[implementation plan](issue-1127-qualification-policy-proposal.md).

This is operative repository guidance for workers and Hive/maintainer review. S1 supplies one offline Git regression
and a manual procedure; it does not activate automated equivalence admission, trusted selection or reduced checks.
The existing qualification scripts, workflows and required contexts remain binding. The older **D1 prose lane** and
ADR 0035 **D1 exact-tree equivalence** are distinct policies; neither supplies the other's missing evidence.

## Before PR creation: O1 overlap and D2 validation proposal

Include the necessary overlap facts in the existing review brief before PR creation; refresh after relevant neighboring
changes. For straightforward independent changes, a compact paragraph suffices: exact base/head (already present in the
brief or PR metadata), changed scope, affected concepts/consumers and generated/runtime/test seams, known active-PR
interaction, disposition and applicable validation. Do not require six sections, a separate evidence document, a duplicate
PR description or mechanically populated fields when these facts are already available.

For example (identities illustrative; use full SHAs in actual evidence):

> Base abc123; head def456 (PR metadata); changes limited to ADR documentation; no shared generated/runtime/test seams;
> active PR #XYZ affects unrelated compiler code. Independent changes, retain commits. Standard prose qualification applies.

Add detail only for actual overlap, shared-contract uncertainty, complex consumers or a nonstandard validation proposal:
identify the interacting revisions/paths/contracts, integration evidence, affected consumers, proposed checks/omissions
and unresolved questions needed for Hive's decision. Follow the [PR overlap guidance](../agents/pull-requests.md#overlap-and-proportionate-qualification-proposal)
for composable edits and shared-contract uncertainty. Resolve actual conflicts and qualify the integration. A clean merge
or disjoint paths alone does not establish semantic independence.

Under [ADR 0035 O1/D2](../adr/0035-proportionate-pr-qualification.md), retain independent commits where no relevant overlap
is demonstrated; master movement alone is not a rebase order. Preserve [reviewed history](../agents/commits.md#preserve-reviewed-history).
Workers propose validation, never a reduction of the independent minimum. Disagreements or unmodelled seams require full
qualification or Hive resolution. Existing full/prose selection remains binding; S1 adds no selector or lane narrowing.
The baseline/coverage/Sonar, master-push and release boundaries remain those of ADR 0035 D3/D5 and
[ADR 0030](../adr/0030-exact-sha-ci-proof-reuse.md).

Routine overlap assessment is distinct from exceptional D1 reuse. **When reuse is requested, every step below is mandatory**;
a compact overlap paragraph cannot replace the admission evidence.

## D1 manual admission record

A worker may prepare evidence, but cannot self-certify admission. An independent reviewer recomputes the evidence;
Hive/maintainer explicitly attests the decision. Missing or ambiguous fields mean **stop or obtain fresh verification**.
Use the existing reviewable evidence/PR brief with safe locators, without credentials or raw logs; no duplicate document is needed.
It is not a release-proof registry or a new GitHub check.

1. **Candidate and actual checkout.** Pin repository/PR, live base/head, tested checkout SHA/tree and proposed integration
   SHA/tree. Link the checkout evidence and Git objects; Actions event `headSha` alone is insufficient. Independently
   recompute `git merge-tree --write-tree <base> <head>` and compare `git rev-parse '<checkout>^{tree}'` with the whole
   integration tree. Stop on conflicts, missing objects or untested resolutions. Compare modes, binaries, fixtures and
   configuration through tree identity; equal patches, ancestry and clean merges do not prove equivalence.
2. **One complete proof.** Record run, latest applicable attempt, workflow/profile and native evidence locators for all
   successful product/artifact/report steps and authentic Sonar. Record overall conclusion separately from step outcomes
   and identify the isolated policy hold/cancellation. Never describe a failed run as successful.
3. **Context review.** Name toolchain and dependency resolutions, external inputs, workflow/event context, test topology
   and approved profile/policy assumptions, plus commit/parent/branch/tag/dirty-tree-derived versions/resources. Record
   comparison evidence and reviewer reasoning. Equal trees do not imply reproducible binaries. Unknown or material changed
   context requires fresh verification, not a checkbox inferred from tree equality.
4. **Later deltas.** Enumerate every tested-tree-to-final delta with exact endpoints, paths and its own qualification.
   For later prose, run complete-delta documentation checks and review preserved product inputs. The whole executable PR
   remains executable; a prose final commit cannot erase earlier code. If the delta is outside the prose allowlist, use
   its applicable checks. Do not claim final-tree equality when only the pre-delta integration tree matched.
5. **Newer attempts.** Enumerate all relevant newer attempts and actual outcomes before selecting proof. An actual product
   failure blocks reuse. Pending, cancelled, timed-out, missing or ambiguous evidence blocks by default. Only Hive/maintainer
   may retire an independently isolated obsolete policy hold/cancellation. An interrupted duplicate remains incomplete and
   supplies no positive proof. Keep the earlier complete exact-tree proof as its own record; never combine attempts.
6. **Decision and checks.** Name independent reviewer, Hive/maintainer attestor, reason, exact identities, retired hold and
   unchanged run conclusions. Inspect all genuinely required contexts. If they prohibit this route, obtain genuine checks
   or stop. Do not manufacture a status, JUnit, build or Sonar success, waive a context, bypass protection or relabel a run.
7. **Merge boundary.** Immediately before merge, recheck live identities, context, later deltas, newer attempts and required
   contexts. After merge, compare the actual resulting tree with the admitted final integration tree. Changed results
   invalidate reuse and require reassessment/fresh verification. This record grants no worker merge authority.

An attestation disposition is `admitted` or `refused`, with reason and evidence; it is never `build success`.
No live #1136 admission is made retrospectively here.

## Manual decision table

These examples guide human judgment; they are not an admission algorithm or hosted validation. A reuse candidate still
requires every D1 step and independent reviewer/Hive or maintainer attestation above.

| Situation | Decision and reason |
| --- | --- |
| Incompatible semantics, even across different paths | Resolve the conflict and qualify integration; a clean textual merge is insufficient. |
| Composable edits in the same file | Coordinate integration timing and consumer validation under the [PR overlap guidance](../agents/pull-requests.md#overlap-and-proportionate-qualification-proposal). Follow the [review-traceability rules](../agents/commits.md#preserve-reviewed-history). |
| Disjoint paths sharing a generated/runtime contract, or uncertain consumers | Refer to Hive before PR creation; path separation does not prove independence. |
| Independent concepts and consumers; master moved | Retain independent commits; refresh overlap and pinned integration facts. |
| Stale event head or missing actual checkout evidence | Event identity alone is insufficient. An evidenced checkout whose tree matches recomputed integration is a D1 candidate; missing checkout proof blocks reuse. |
| Equal patches but unequal whole trees | Refuse reuse; patch equality cannot substitute for the full tree. |
| Equal trees but changed or unknown context | Material or unknown toolchain, dependency, external or identity-derived inputs require fresh verification. |
| Later prose or other delta | Qualify the complete delta separately and establish preserved product inputs; missing delta evidence blocks reuse. A prose final commit does not reclassify the whole code PR. |
| Actual product failure in selected or relevant newer attempt | Refuse reuse; an earlier success cannot override a product failure. |
| Complete successful product/report/Sonar proof with policy-only hold; or interrupted obsolete policy duplicate | Candidate only after independent isolation and D1 review. Retain failed/cancelled conclusions and unfinished steps; the earlier complete proof stays a separate record. |
| Pending, timed-out, missing or ambiguous newer evidence/cancellation | Block by default; cancellation alone does not establish an isolated policy hold. |
| Product and Sonar success split across incomplete attempts | Refuse reuse; combining attempts manufactures proof. |
| Required contexts prohibit admission | Obtain genuine checks or stop; never waive, relabel or fabricate success. |
| Worker proposes checks below the independent minimum | Reject the reduction; apply existing qualification or refer disagreements to Hive. |

## Local validation

Run:

```shell
node --test docs/implementation/fixtures/issue-1127-s1/manual-admission.test.cjs
node --test .github/scripts/pr-qualification.test.cjs
git diff --check
```

The [executable fixture](fixtures/issue-1127-s1/manual-admission.test.cjs) creates a disposable Git repository to show
byte-equal patches with unequal trees, actual integration checkout versus event head, recomputed integration tree and
same-tree/different-commit identity. It invokes no GitHub API and changes no repository workflow.

There is **one executable S1 test**, plus the existing routing suite. The manual decision table adds no tests and makes
no hosted-validation or savings claim.

S1 changes no public DSL/API, generated output, user pages or release notes. Groovy/product suites and root `check` are
omitted: the Git regression runs only as an explicit offline test, with no build/CI wiring or production consumer. Existing
routing regressions must remain green. Documentation validation uses the maintained CommonMark/link checker against
committed changed Markdown; this mixed guidance/test change is outside automated prose admission.

## Scope and remaining work

S1 reconciles operative agent/testing/PR guidance only. S2 trusted selection, S3 topology/coverage, S4 capstones,
S5 prechecks and S6 measured follow-ups remain separately authorized work. No workflows, protection, required checks,
Sonar configuration, coverage topology, queues, scheduling, hooks or release behavior change.

This policy stays local because it operationalizes KlumAST's accepted ADR 0035, existing prose route and exact release
proof contract. Reusable orchestration proposals remain with engineering-baseline #2; no upstream mutation is included.
Issue #1127 remains open. Independent PR review, genuine hosted qualification and maintainer merge remain external
conditions; the worker requests Hive delivery/archive reconciliation after its handoff.
