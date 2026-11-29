# Test and artifact engineering-value audit

Date: 2026-11-29
Audit revision: `bb8f9f2f3455739bb14099fdda0b9fbaf4efdda1`
Scope: evidence-only review of the current repository and selective history. No production source, test, workflow,
issue, or release state changed.

## Outcome

There is **no high-confidence broad test-removal candidate**. The largest recurring work is mainly intentional:
three independent Groovy lanes, compiler/runtime/JSON-Schema agreement, and source-free or published-consumer
contracts. Reducing it solely because fixtures look similar would remove meaningful evidence.

One immediate correction is already independently owned by [PR #1146](https://github.com/klum-dsl/klum-ast/pull/1146):
its `KeyedProducerCharacterizationTest` is research evidence for #1033 K0, not final feature coverage. The PR must
retain the immutable characterization commit in history, remove that test from its final diff, and preserve concise
findings in the #1033 plan. That is an evidence-retention decision, not a precedent for deleting delivered
regressions called “characterization”.

The practical near-term opportunities are small and separately reviewable:

1. finish the #1146 evidence-only conversion;
2. review the small set of explicitly ignored, superseded expectations one issue at a time, retaining a rejection
   test where that is the supported contract.

None changes the complete G3 baseline, normal coverage, hosted Sonar, compatibility lanes, master-push CI, or
release qualification. Qualification-routing changes remain owned by #1127 and ADR 0035.

## What actually executes

The audit used `./gradlew check --dry-run` at the audit revision, current Gradle convention sources, the maintained
CI workflows, and retained JUnit XML from the #1033 K0 qualification. It did not start a full build merely to obtain
timings.

| Layer | Actual path | Why it is independent |
| --- | --- | --- |
| Baseline | each applicable module's `test` task, Groovy 3 | normal coverage and Sonar's Jacoco input |
| Compatibility | `groovy4Tests` and `groovy5Tests` source sets and reports | each compiles Groovy tests and fixtures against a distinct Groovy/Spock runtime; `verifyTestLaneIsolation` rejects cross-lane output/classpath reuse |
| Artifact qualification | separate annotation-propagation tasks for G3/G4/G5 | deliberately excluded from the ordinary suite because they consume real packaged artifacts, not source-only classes |
| Plugin/consumer | Gradle TestKit and JAR-only consumers in `klum-ast-gradle-plugin` and test support | tests published/plugin/binary/module-path contracts that source-level unit tests cannot establish |
| Hosted | PR and push workflows run `check`, then the three annotation-artifact tasks, publish JUnit/compatibility evidence, verify landing routes, and authenticate Sonar | required result and exact hosted environment evidence |

The dry run shows every multi-Groovy module's baseline and compatibility tasks in root `check`. This is intentional
source reuse: Groovy test sources are compiled separately for G3/G4/G5. The three lanes are not three executions of
one compiled test binary. `buildSrc/src/main/groovy/klum-ast.multigroovy-conventions.gradle` and
`VerifyTestLaneIsolationTask` make that boundary explicit.

The retained #1033 K0 JUnit tree is a useful representative snapshot, not a new benchmark: G3/G4/G5 each reported
3,565/3,569/3,569 cases across 228 `klum-ast` suite XML files. The source-scope aggregate therefore has real cost,
but a raw three-lane count does not measure redundant coverage.

## Measured and observed cost drivers

| Driver | Evidence | Interpretation and disposition |
| --- | --- | --- |
| Full hosted product qualification | #1127's dated architecture-PR sample records successful jobs from 50m28s to 78m24s, median 58m10s; this is opportunity evidence, not measured savings. | Retain. ADR 0035 permits only carefully qualified routing/equivalence work; the current audit does not propose another selector. |
| `LifecycleParticipantConsumerTest` | Retained G3 JUnit XML recorded 68.04 seconds; it creates real separately compiled domain, annotation, Schema, and consumer artifacts. | Retain. It protects Java/Groovy authoring, binary replacement defenses, static/dynamic consumers, and distinct module contracts. |
| Lifecycle consumer setup | #895 measured 36 fewer subprocess launches per lane and mean focused-suite reductions of 15.0%/6.5%/10.3% after lane-local immutable domain archives. | Retain the test and current reuse. This is evidence that a prior consolidation preserved scenarios rather than deleting coverage. |
| Scalar-alternative consumer fixture | `StructuredScalarAlternativeConsumerTest` compiles and strips fresh JAR-only parent/child/consumer artifacts, runs classpath and named-module consumers, projects JSON Schema, and corrupts contracts. Six historical JARs total about 491 KiB. | Retain. The fixed old binaries prove mixed historical/new reader behavior; regenerating them in the normal test would destroy that boundary. |
| Annotation-propagation artifact tasks | Explicitly excluded from ordinary G3/G4/G5 and run as three dedicated CI tasks. | Retain. This avoids conflating source test compilation with actual artifact propagation; it is not a duplicate task. |

`TemplateScopePublishedConsumerTest` previously exposed an active-root nested-publication seam. The current source
captures an isolated source archive and rebuilds from `isolatedPublicationProject`; #895's later delivery established
that correction. The test remains a distinct published-consumer contract, not an open consolidation candidate.

## Candidate decisions

| Candidate | Current purpose and evidence | Classification | Confidence / minimal next verification |
| --- | --- | --- | --- |
| #1033 K0 `KeyedProducerCharacterizationTest` in PR #1146, commit `d67e99d20015e4756ecab75520ae8117ceefc50a` | 25-case ordinary keyed-producer research established overlay identity, pre-return failure survivorship, reachable callbacks, and late-validation distinctions before the feature exists. | **Archive as research evidence** after PR #1146's additive documentation rework. | High. Preserve the immutable commit and original G3/G4/G5 proof; identify any unprotected accepted feature regression for K1/K2 rather than keeping the entire matrix. |
| `docs/implementation/evidence/issue-829/probes/RootRecipeCharacterizationTest.groovy` and `issue-890/probes/*` | Evidence-tree probes, outside Gradle test source sets and absent from the dry-run task graph. | **Retain as research evidence**. | High for non-recurring status; no cleanup needed. Keep only while linked evidence/reproduction instructions remain useful; do not move into `src/test` without a supported regression purpose. |
| `StructuredDerivedMapCharacterizationTest` (#1028) | Its name reflects its origin, but current evidence says it covers delivered Struct admission, order/replacement, failures, Templates, inheritance, corruption controls, and the linked documentary example. | **Retain**. | High. Removing or flattening it would lose admitted behavior and a documentary link. |
| `CopyCompositionCharacterizationTest` (#856) | 45 cases cover accepted copy/claim/alias/LINK/OPTIONAL_LINK contract combinations; #856 evidence maps it to delivered acceptance plus a separate documentary consumer. | **Retain**. | High. Similar-looking copy cases are lifecycle/ownership/claim dimensions, not a duplicate matrix. |
| `RawInputConstraintCharacterizationTest` (#959) | Current evidence calls it retained runtime characterization for an unfinished authoring-profile decision; it separates raw admission from final validation/default/lifecycle behavior. | **Investigate further**. | Medium. Revisit only when #959 chooses or rejects raw authoring-constraint projection; then retain a minimal failure-mode regression set or archive the remaining research rows. |
| `FieldPhaseTraversalCharacterizationTest` (#867) | Two tests protect delivered parent-before-child traversal and same-phase late creation; ADR 0028 and LP evidence name them as regressions. | **Retain**. | High. Small cost and distinct lifecycle ordering contract. |
| `StructuredInput*ProbeTest` cohort in the Jackson module (#932/#529) | Each probes a different integration boundary: managed/ordinary dispatch, edge naming/key/order cases, schema projection, and tree qualification. | **Retain**. | Medium-high. A future #1113/#1114 delivery may consolidate shared fixtures, but no same-failure-mode replacement was demonstrated. |
| Superseded `@Ignore` expectations in `TransformSpec`, `DefaultValuesSpec`, `TemplatesSpec`, `BoundTemplatesSpec`, `ValidationSpec`, `OwnerReferencesSpec`, `LifecycleSpec`, and `MutatorsSpec` | Reasons name removed or intentionally unsupported behavior; several live beside the corresponding rejection control. They are skipped but still compiled in all applicable lanes. | **Investigate further** (low priority). | Medium. For each one, verify its neighboring active rejection catches the original historical failure, then either remove the stale positive expectation or rewrite it into a clear rejection test. Do not bulk-delete ignores. |
| `ValidationSpec`'s `@PendingFeature` for #406 | It records an unimplemented, still-open lifecycle-only validation API boundary, rather than superseded behavior. | **Retain pending #406**. | High. It needs no cleanup decision until #406 resolves; do not fold it into an ignored-expectation review. |
| `TemplateScopePublishedConsumerTest` (#658/#895) | Publishes an isolated fixture and runs consumers on G3/G4/G5; it uniquely verifies Maven metadata, BOM constraints, and published consumer resolution. | **Retain**. | High. Current source-capture isolation is already delivered; no publication-topology follow-up is proposed here. |
| `scalar-alternative-artifacts/historical*-g[345].jar` (#1129) | Fixed historical artifacts are hash-checked and not regenerated during ordinary test execution. They exercise old producer/new reader and fail-closed mixed hierarchy behavior under JAR-only clients. | **Retain**. | High. Deleting them would reduce historical binary compatibility to source-level imitation. |

### Candidate evidence ledger

This is the evidence needed to make the above limited dispositions reviewable, not a permanent test inventory.

| Candidate | Origin and actual consumption | Overlap, cost, and loss risk |
| --- | --- | --- |
| #1033 K0 | Created by `d67e99d2` as an ordinary-construction gate before any compact-producer delivery. It is a normal `klum-ast` test only on PR #1146's branch, where it ran as 25 cases in each G3/G4/G5 lane. | No delivered keyed-producer regression can replace it yet. Its matrix cost is temporary; retaining only the immutable commit/evidence risks no supported runtime regression, while deleting the commit would lose the accepted overlay/failure basis. |
| #829/#890 evidence probes | Added as issue-specific source/research artifacts under `docs/implementation/evidence`; dry-run task discovery has no source-set or task input path for them. | No runtime overlap claim is needed because they have no recurring execution cost. Removing their linked reproduction source would risk losing decision provenance; archive only once the linked evidence no longer needs it. |
| Derived Map | `b9a2edd2` began the #1028 characterization; later #1028 delivery made the class an ordinary `klum-ast` G3/G4/G5 contract, including the documentary path. | The separate binary consumer covers JAR-only inheritance, not the same order/mapping/failure paths. The retained G3 XML has 35 cases; no isolated current timing was measured. Removing it risks unprotected admitted Struct behavior. |
| Copy composition | #856's `0fd554da` characterization became delivered copy/claim coverage in later #856 evidence; it is an ordinary `klum-ast` G3/G4/G5 source test. | The documentary consumer is only a happy path, not a replacement for alias/claim/partial-copy cases. The retained G3 XML shows 45 cases/6.474 seconds; loss risk is high for ownership and mutation guarantees. |
| Raw input constraints | #959 introduced the test at `e062727d`; it remains an ordinary bean-validation module test while the raw authoring-profile decision is unfinished. | No accepted projection contract yet supplies equivalent coverage. Its isolated recurring time was not measured; early pruning risks treating runtime validation behavior as an accepted authoring contract. |
| Field phase traversal | `4a7f473d` established #867's parent/child traversal question; it now executes in normal `klum-ast` lanes. | `LifecycleParticipantPhaseTest` and `LifecycleParticipantRoutesTest` overlap the feature area but not the same late-created-child ordering. It has two cases and 0.085 G3 seconds; removal risk outweighs negligible cost. |
| Jackson probes | `934d131f` introduced #932/#529 probe fixtures; they execute through the Jackson module's ordinary lane wiring. | Managed/ordinary dispatch, key/order edges, schema projection, and tree qualification use shared fixtures but assert different input paths. No isolated current time was available; consolidation must first prove same failure modes. |
| Superseded ignored expectations | Current `@Ignore` reasons identify removed/unsupported behavior; these methods remain compiled wherever their containing `*Spec` is compiled, but are skipped at execution. | Several appear near active rejection controls, but that was not proven per method in this audit. Cost is unmeasured and probably small; the risk is erasing the only historic contrast, so take them one issue at a time. |
| #406 pending feature | The one `@PendingFeature` is a current unfinished contract, not a stale ignored expectation. It executes as a pending test under its normal `ValidationSpec` path. | There is no replacement until #406 is decided; cost was not isolated. Removing it risks silently dropping the unresolved boundary. |
| Published TemplateScope consumer | Added for #658 (`6b4eb44f`) and source-capture hardened in #895 (`4064bc1a`); executes only in G3 because TestKit embeds G3, then its one test launches fresh G3/G4/G5 consumer builds. | No source-level test proves POM/BOM/published resolution. Its JUnit cost was not remeasured; the current isolated-source path is the delivered correction, and removal would weaken publication coverage. |
| #1129 historical JARs | `2a2326d4` supplied six hash-checked pre-extension artifacts; one plugin consumer test copies them rather than rebuilding them. | Current-source fixture rebuilds cannot prove old-producer/new-reader behavior. Storage is about 491 KiB; ordinary execution does not regenerate them. Deletion loses a distinct binary compatibility boundary. |

## Important non-candidates

- Do not merge G3/G4/G5 test source sets or omit lane execution because the same Groovy file appears three times.
  Each lane has distinct dependency resolution, compilation and JUnit output, and is checked for isolation.
- Do not replace JAR-only/TestKit/JPMS tests with ordinary `AbstractDSLSpec` tests. Their artifact packaging, module
  descriptor, Java/static/dynamic consumer, and historical-binary assertions are the contract.
- Do not remove the annotation-propagation tasks from CI because their source class is excluded from ordinary lanes.
  That separation prevents an artifact claim from being mistaken for an in-process test.
- Do not turn every evidence probe under `docs/implementation/evidence` into a cleanup target: those files have
  storage/maintenance cost but no normal execution cost. Remove only after their linked decision/reproduction value
  has actually ended.

## Recommended next actions

1. Let #1146 complete its already-authorized research-to-documentation rework. K1/K2 should select only the accepted
   keyed-producer regressions not already covered by converter, ownership, and lifecycle tests.
2. Open no bulk cleanup. At most, take one superseded `@Ignore` expectation with a proven neighboring rejection as a small review
   candidate; verify the original historical failure before removal.
   Keep #406's pending feature outside that review until #406 resolves.
3. Use naturally occurring CI artifacts and #1127's implementation work for later topology/cost measurement. The
   GitHub API was unavailable during this audit, so no current hosted timing/attempt claim is made beyond retained
   repository evidence.

## Method and limits

Read sources: Gradle settings and multi-Groovy/Jacoco conventions; root and PR CI workflows; module build files;
current test and fixture sources; #1028, #856, #867, #895, #932, #959, #1127, and #1129 evidence; selective file
history; and retained K0 JUnit XML. `./gradlew check --dry-run` succeeded with Java 17 and recorded the task graph.
No full build, test execution, hosted sampling run, issue mutation, or test deletion was performed.

This is a prioritized decision aid, not a permanent inventory or a test-count-reduction plan. Any implementation must
be a small PR that names the retained contract, the replaced coverage (if any), independent dimensions preserved, and
the applicable qualification under the existing testing policy and ADR 0035.
