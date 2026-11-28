# S1 — Overlap assessment and manual evidence admission

Related: [#1127](https://github.com/klum-dsl/klum-ast/issues/1127),
[ADR 0035 O1/D1/D2](../adr/0035-proportionate-pr-qualification.md),
[implementation plan](issue-1127-qualification-policy-proposal.md).

This is operative repository guidance for workers and Hive/maintainer review. S1 supplies bounded offline fixtures
and a manual record shape; it does not activate automated equivalence admission, trusted selection or reduced checks.
The existing qualification scripts, workflows and required contexts remain binding. The older **D1 prose lane** and
ADR 0035 **D1 exact-tree equivalence** are distinct policies; neither supplies the other's missing evidence.

## Before PR creation: O1 overlap and D2 validation proposal

Record this assessment in the review/change brief before creating a PR. Refresh after relevant neighboring work changes.
Use exact commits, not only branch names. A worker manifest is a proposal; it never authorizes fewer checks.

| Field | Required content |
| --- | --- |
| Identity | Repository, issue/PR if present, isolated worktree/branch, exact base and head SHA |
| Complete scope | All changed paths/statuses, affected concepts, generated/runtime/test seams, consumers and shared harnesses |
| Neighbor assessment | Known active PRs with pinned heads; matching paths and shared concepts/consumers; uncertainty and owner |
| Integration | Pinned live base/head, recomputed integration SHA/tree or explicit unavailable/conflict result; no untested resolution |
| Validation proposal | Tasks, filters, lanes, omissions, coverage scope and reasons; independent minimum and disagreements |
| Disposition | Independent, composable, conflicting or uncertain; Hive coordination/resolution and reassessment trigger |

Disjoint **concepts** with reviewed independent consumers retain independent commits when master advances. Composable
edits in the same file need Hive-coordinated stack/integration timing. Incompatible ownership semantics in different
files are conflicting even when Git merges cleanly. Shared generated linkage between compiler and runtime files is
uncertain until reviewed; send it to Hive before PR creation. Resolve actual conflicts and qualify the integration.
Preserve reviewed commits under [commits.md](../agents/commits.md); additive integration is appropriate where sound.
Rewriting reviewed history still requires explicit maintainer instruction. Master movement alone is not a rebase order.

Until S2 independently computes a trusted conservative minimum, existing full/prose selection remains in force. Hive
reviews the proposal against complete diff/topology facts; unmodelled seams or disagreements require full qualification
or Hive resolution. Selection/workflow/coverage tooling cannot reduce its own rigor. S1 implements no topology map.

Every executable PR retains the normal **complete fresh G3 baseline, normal coverage and hosted full-source Sonar**.
S1 narrows no additional lanes. Focused results remain diagnostic. D1 can admit only an already complete proof of its
original scope under the separate checklist below; it cannot reduce that proof. Every master push stays full. Release
verification remains unconditional exact-head full CI under [ADR 0030](../adr/0030-exact-sha-ci-proof-reuse.md).

## D1 manual admission record

A worker may prepare evidence, but cannot self-certify admission. An independent reviewer recomputes the evidence;
Hive/maintainer explicitly attests the decision. Missing or ambiguous fields mean **stop or obtain fresh verification**.
The following record belongs in a reviewable evidence page/PR brief using safe locators, without credentials or raw logs.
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

An attestation disposition is `admitted` or `refused`, with reason and evidence; it is never `build success`. A fixture's
`candidate-for-attestation` is deliberately short of admission. No live #1136 admission is made retrospectively here.

## Bounded fixtures and local validation

Run:

```shell
node --test docs/implementation/fixtures/issue-1127-s1/manual-admission.test.cjs
node --test .github/scripts/pr-qualification.test.cjs
git diff --check
```

The [executable fixture](fixtures/issue-1127-s1/manual-admission.test.cjs) creates a disposable Git repository to show
byte-equal patches with unequal trees, actual integration checkout versus event head, recomputed integration tree and
same-tree/different-commit identity. It invokes no GitHub API and changes no repository workflow.

The [manual input/result fixtures](fixtures/issue-1127-s1/manual-cases.json) use symbolic identities and invented outcomes.
These are checklist excerpts, not complete admission records. They cover conflicting/composable/disjoint concepts,
missing checkout, changed context, later prose qualification,
product failure versus policy-only hold, newer failure/cancellation, attempt mixing, required contexts and worker proposals.
Their executable assertions check fixture structure and unchanged conclusions; they **do not** implement an admission
algorithm, authenticate hosted evidence, prove completeness of GitHub enumeration or exercise branch protections.
Human review of their inputs/reasons/results is the manual acceptance surface. No hosted validation or savings is claimed.

S1 changes no public DSL/API, generated output, user pages or release notes. Groovy/product suites and root `check` are
omitted: the added tests run only as explicit offline fixtures, with no build/CI wiring or production consumer. Existing
routing regressions must remain green. Documentation validation uses the maintained CommonMark/link checker against
committed changed Markdown; this mixed guidance/fixture change is outside automated prose admission.

## Scope and remaining work

S1 reconciles operative agent/testing/PR guidance only. S2 trusted selection, S3 topology/coverage, S4 capstones,
S5 prechecks and S6 measured follow-ups remain separately authorized work. No workflows, protection, required checks,
Sonar configuration, coverage topology, queues, scheduling, hooks or release behavior change.

This policy stays local because it operationalizes KlumAST's accepted ADR 0035, existing prose route and exact release
proof contract. Reusable orchestration proposals remain with engineering-baseline #2; no upstream mutation is included.
Issue #1127 remains open. Independent PR review, genuine hosted qualification and maintainer merge remain external
conditions; the worker requests Hive delivery/archive reconciliation after its handoff.
