# ADR 0012 public release-record ordering

Status: implemented plan for the 2026-08-07 amendment to [ADR 0012](../adr/0012-shared-prerelease-channel-policy.md)

Amended: 2026-11-29 (local availability proof, published-pending REL-1 handoff and approved read-only recovery)

KlumAST adapter revision: hosted initial availability proof and explicitly approved direct patch finals

Issues: [#488](https://github.com/klum-dsl/klum-ast/issues/488) and [#456](https://github.com/klum-dsl/klum-ast/issues/456)

## Decision and trust boundary

On a workflow revision carrying this adapter change, REL-1 starts the first RC/final observation after retaining the
publication receipt. One unprivileged job takes the receipt by artifact ID from its successful producer in the same
run. It uses the approved workflow revision's existing verifier and the exact published source's committed wrapper
and consumer fixtures. The existing two-hour observer bound includes preparation and polling. The job summary and
attempt-scoped artifact record success or available failure evidence, with job conclusion as the fallback when the
runner cannot upload. Only complete retained proof permits manual record creation. The first-attempt guards prevent
Actions reruns from re-publishing or allocating a new observation window. The existing local verifier and bounded
recovery below remain available. Legacy workflows ending at the receipt still start observation locally.

The direct-patch input binds the exact final version and source SHA to the existing protected final approval on its
maintenance line. The reviewer owns bugfix scope and the history audit. Before pending Pages and again after approval,
REL-1 checks for RC tags and public/pending/rejected Pages entries for the same final version. These checks cover
current workflow publication prerequisites even when a failed or rejected RC leaves no tag. The release audit covers
historical or external operations and conflicting in-flight release plans. The workflow retains the ordinary
version/SHA checks and all protected and public final gates. See [direct patch finals](../../RELEASING.md#direct-patch-finals).

`release.yml` publishes an exact candidate/final only after the #456 pending documentation handoff and the
[ADR 0030](../adr/0030-exact-sha-ci-proof-reuse.md) exact-SHA CI/Sonar preflight/recheck. Protected publication
always hands off a `published; public availability proof pending` receipt for these two stages. The original
2026-08-07 implementation ran two post-publish jobs. The 2026-11-29 revision moved both checks to the local
verifier described below, which the new hosted job reuses.

A credential-free foreground local command, documented in [RELEASING.md](../../RELEASING.md#local-public-availability-proof),
uses the exact committed wrapper/fixtures: `release/plugin-consumer` resolves the three Portal markers once, then
`release/maven-consumer` polls Maven Central for the [complete Maven product](../../RELEASING.md#product-and-trust-map).
Explicit stage/version/SHA must match the successful REL-1 receipt and clean checkout. Local prerequisite checks verify
the effective JDK 17 before any registry attempt. The unchanged wrapper prepares its exact configured distribution
once with `--version` in an isolated project/home. Only its `wrapper/dists`
cache is linked into each fresh attempt home; dependency caches, properties, init state and outputs are never
shared. The consumer remains the complete-product authority. One finite deadline covers preflight, preparation,
execution and waits, kills stuck consumer process groups, and produces a local success or phase-specific failure
record with logs/evidence. An identity-bound incomplete record and absolute deadline are retained before preparation. No local credential, GitHub write or publication operation is added.

The maintainer-approved observation-recovery policy distinguishes immutable publication/product failures (burned
version) from local prerequisite/toolchain, process/host or temporary-connectivity failures (no automatic burn).
An authorized agent or maintainer uses the **existing command interface** for a controlled read-only restart: identical
successful REL-1 receipt/stage/version/full SHA, exact committed fixtures, retained old records/logs, new output and
fresh public-resolution state for both channels. The first identity-bound record's original `deadlineAt` includes
preflight/preparation; argument/receipt rejection creates no new window and erases no earlier window. Set a positive
relative timeout below the original remaining time with launch margin, then verify the new recorded deadline and
successful completion do not exceed the authorized absolute deadline. An expired, exhausted or unprovable window
requires explicit maintainer/Hive reject-or-specified-additional-bounded-window disposition before further observation.
Record the reason, operator/authorization, deadlines and old/new evidence paths in the release audit. Policy approval
alone grants no additional time. No automatic resume engine, publication retry, registry repair, artifact overwrite or
identity change is added. An unexplained failure remains blocked; no tag/release without complete successful proof
inside its authorized window. See [controlled proof recovery](../../RELEASING.md#controlled-read-only-proof-recovery)
for the operational procedure; REL-2/Pages and independent external-consumer qualification remain unchanged.

After those checks succeed, the maintainer explicitly creates the annotated `v<version>` tag at the authorized SHA and a
matching non-draft GitHub release (`prerelease` for a candidate). This is intentionally not an environment gate inside a
running workflow: approvals remain approvals, and the separately visible release-record action cannot be forgotten while
a job is waiting.

`verify-public-release.yml` is the normal manual post-publication entry point. It accepts only stage, version, and SHA;
it first validates the existing annotated tag and exact release record, rejecting lightweight tags, wrong targets, drafts,
and wrong prerelease flags. Its credential-free clean-cache proof retains an immutable run/attempt identity and passes it
internally to the proof-gated #456 documentation promotion. The Pages writer remains the only protected documentation
credential boundary and receives no publishing or release-record credentials.

The exceptional `recover-public-release-record.yml` is read-only. It accepts a failed historical verification run only
when its proof, promotion, deployment, and immutable ledger evidence match exactly, then validates the manually created
annotated tag and release. It has no release-record environment and no repository-write authority.

## Unqualified experimental milestones (2026-11-30)

Related: #488. The maintainer's final policy supersedes the former exact-SHA CI reuse and full-check fallback.
Milestones are fast immutable, best-effort downstream distributions, not RCs. They may contain failing tests or unusable
functionality. No CI/PR/Sonar evidence, product-quality task, availability proof, consumer qualification or Pages gate
is required. The [ADR](../adr/0012-shared-prerelease-channel-policy.md#klumast-experimental-milestones) owns durable
semantics; [RELEASING.md](../../RELEASING.md#experimental-43-milestones) owns operator instructions.

Implementation remains in the existing REL-1 path:

- Explicit milestone stage, positive monotonic `X.Y.Z-m.N`, protected approval and exact selected merged-master
  workflow/source identity. The first intended version is `4.3.0-m.1`. Immutable allocation/incident auditing is manual;
  no persistent orchestration evidence stream is introduced.
- Skip CI preflight, immediate CI recheck and pending Pages for milestones. Remove the milestone verifier, invocation
  context machinery, token/evidence handoff into Gradle and their abandoned tests. Restore RC/final CI/proof readers
  to their unchanged contracts; ordinary PR/master CI is unchanged.
- Every actual protected operation retains version authorization and sole complete-product-entry ancestry. Milestones
  omit `check`, tests, compatibility matrices, coverage and renderer validation. RC/final retain these dependencies.
  Actual compilation/generated files, metadata, JARs and applicable classified artifacts remain production prerequisites.
- Reuse complete signed Central stage/close/release followed by all three Portal markers. A successful existing receipt
  records `published; experimental and unqualified`; RC/final retain published-pending semantics. Publish failure blocks
  the receipt. Milestone annotated tag/non-draft experimental, unqualified prerelease may follow acknowledgment directly
  under explicit maintainer authority. No proof polling, site promotion, aliases or artifact promotion is added.
- Consumer resolution/integration failures are consumer-owned and do not invoke producer observation recovery or repair
  immutable versions. Failed/partial/inconsistent producer publication still burns its identity.

The existing graph probe inspects actual complete-product ancestry and all protected operations. Milestone assertions
reject `Test`, coverage, root/module `check`, compatibility-lane and renderer tasks; production assembly/version-marker,
publication and classified-JAR dependencies remain. Baseline test-fixture compilation is legitimate artifact production
for existing classified JARs and is not test execution. The existing controlled publication fixture proves qualification
failures cannot block milestones while version/authorization/entry and publication ordering remain mandatory. Workflow
controls cover source identity, intentional CI bypass, failure containment and both receipt outcomes. Remove obsolete
CI-binding/availability cases instead of retaining a second matrix, per #1147.

PR #1162 itself still requires the full CI-topology risk tier, focused controls, graph/syntax/docs checks and authentic
hosted final-head Sonar under ADR 0035. The relaxed artifact policy grants no qualification exception to this implementation.
Preserve reviewed commits and use additive changes. No real signing/upload, protected dispatch, settings change, merge,
issue closure/milestone/curation update or ScHelm change is authorized by this preparation.

### Version-derivation rehearsal

A bounded disposable clone of `ca0660cd6ba7a7682a1f2b336f222e3ecd18a378` used the actual pinned Nebula Release 19.0.6,
real unsigned annotated tags and empty development commits. No production refs or versioning implementation changed.
`candidate`/`final` inference used `--dry-run`, so no lifecycle actions executed.

| Disposable state | Actual result |
| --- | --- |
| One commit after `v4.3.0-m.1` | `4.3.0-dev.1+<sha>` |
| One commit after `v4.3.0-m.2` | `4.3.0-dev.1+<sha>`; candidate infers `4.3.0-rc.1` |
| Final inference after annotated `v4.3.0-rc.1` | `4.3.0` |
| One commit after annotated `v4.3.0` | `4.4.0-dev.1+<sha>`; nearest normal is `4.3.0` |
| Existing `release/4.2.x` at its stable `v4.2.1` baseline | `4.2.2-dev.0+<sha>`; nearest normal remains `4.2.1` |

**Reported limitation — documented, non-blocking for m.1:** Nebula's `DescribeHeadWithTagWithExclude` excludes only `*-rc.*`.
When an `m.N` tag becomes nearest, its `NearestVersionLocator` returns `normal=0.0.0` rather than walking back to stable
`4.2.1`. Milestones are not classified as stable, and the supported master development/RC/final sequence above works.
A synthetic `release/4.2.x` branch descending from that milestone-tagged master history rejects the unknown normal
baseline. The same commit without milestone refs infers `4.2.2-dev.144+<sha>` with normal `4.2.1`; a maintenance branch
rooted at its actual stable tag remains unaffected. This was reported to Hive before pipeline implementation expanded;
no custom resolver, plugin upgrade or versioning matrix has been introduced. Hive confirmed that the real
`release/4.2.x` does not contain this milestone source and retains its stable `v4.2.1` baseline. Keep milestones
master-only and cut maintenance branches from their own final release line, never from newer milestone-bearing
master. The lookup correction belongs to existing [#1081](https://github.com/klum-dsl/klum-ast/issues/1081), the Nebula
replacement work; it does not block #1162 or m.1. Reopen the blocker only if a supported branch or the normal
RC/final sequence fails. No tracker mutation or versioning change is part of this preparation.

Reproduction uses a disposable shared clone, the committed wrapper/JDK 17 and an init script registering a task that
prints `rootProject.version`. Create `git -c tag.gpgSign=false tag -a v4.3.0-m.1 -m rehearsal`, then an empty commit;
run the report task, `candidate --dry-run` and `final --dry-run`. Repeat with `m.2`, then RC/final tags. For the normal
baseline diagnostic, call the installed plugin's own `NearestVersionLocator` with `release.gitReadCommands` and
`release.tagStrategy`; this is introspection, not an alternative resolver. The rc-only exclusion and unknown-normal
fallback are confirmed in the installed 19.0.6 sources. Retained local scripts/logs: `/private/tmp/milestone-version-1162.init.gradle`,
`/private/tmp/klum-milestone-version-1162` and `/private/tmp/milestone-version-1162-*.log`. These are research evidence,
not permanent recurring tests or a production release proof.

## RC.14 recovery

For the prior finalizer failure, first create the exact annotated `v4.0.0-rc.14` tag at
`9bfd5100233149c83d30ef6027528f4fd60a76ec` and the matching non-draft prerelease. Then dispatch **Recover incomplete
public release record** with `candidate`, `4.0.0-rc.14`, that SHA, verification run `31175000628`, and proof attempt `1`.
The workflow verifies the retained successful proof and already-promoted documentation but does not mutate GitHub state.

## Validation

The original 2026-08-07 implementation used renderer/workflow checks. For the 2026-11-29 executable tooling
and release topology change, follow the current release-risk tier: full root `./gradlew check`, focused
`ReleaseCiWorkflowTest`, `node --test .github/scripts/prove-public-availability.test.cjs`, workflow YAML/shell
checks and `git diff --check`. These use harmless fixtures only; never rehearse or dispatch a real release.
