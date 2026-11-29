# Test and artifact engineering-value audit

Date: 2026-11-29
Audit revision: `bb8f9f2f3455739bb14099fdda0b9fbaf4efdda1`
Scope: evidence-only review of the current repository and selective history. No production source, test, workflow,
issue, or release state changed.

## Outcome

There is **no high-confidence broad test-removal candidate**. The largest recurring work is mainly intentional:
three independent Groovy lanes, compiler/runtime/JSON-Schema agreement, and source-free or published-consumer
contracts. Reducing it solely because fixtures look similar would remove meaningful evidence.

One immediate correction was delivered by [PR #1146](https://github.com/klum-dsl/klum-ast/pull/1146), merged at
`be172be5b1396b3ccca3302a13bfd57e10092df9`: its `KeyedProducerCharacterizationTest` is research evidence for #1033
K0, not final feature coverage. The immutable characterization commit
`d67e99d20015e4756ecab75520ae8117ceefc50a` remains recoverable in reviewed history; the final tree records concise
findings in the #1033 plan without retaining the 25-case matrix. That is an evidence-retention decision, not a
precedent for deleting delivered regressions called “characterization”.

The remaining near-term opportunities are small and separately reviewable:

1. test the bounded publication-preparation reuse hypothesis below without weakening either consumer contract;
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
| Artifact qualification | separate `annotationPropagationArtifactsGroovy3/4/5` tasks select `AnnotationPropagationQualificationTest` | that shipping matrix is deliberately excluded from the ordinary suites; the distinct `AnnotationPropagationArtifactTest` remains in the ordinary lanes |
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
| Annotation-propagation qualification matrix | `AnnotationPropagationQualificationTest` is excluded from ordinary G3/G4/G5 and selected by three dedicated CI tasks. | Retain. This qualifies the shipping artifacts separately from ordinary-lane tests; it is not a duplicate task. |

`TemplateScopePublishedConsumerTest` previously exposed an active-root nested-publication seam. The current source
captures an isolated source archive and rebuilds from `isolatedPublicationProject`; #895's later delivery established
that correction. The published-consumer contract remains distinct; only equivalent publication preparation is a
candidate for the bounded tracer below.

## Cost-driven follow-up

This follow-up used the retained local #1033 K0 qualification XML, associated with immutable evidence commit
`d67e99d20015e4756ecab75520ae8117ceefc50a`, systematically rather than selecting recognizable test names. At audit
time it was available at `/private/tmp/klum-1033-k0/klum-ast/build/test-results/{test,groovy4Tests,groovy5Tests}`:
228 class reports in each lane, 684 reports and 10,703 recorded test cases in total. A temporary XML aggregation script
summed the JUnit `testsuite` times. These ordinary task reports include `AnnotationPropagationArtifactTest`
(2/3/3 cases and 1.973/4.526/4.773 s), not the separate `AnnotationPropagationQualificationTest` shipping matrix,
which is excluded from those tasks. The reported totals therefore need no adjustment. This is **not wall-clock time**:
Gradle tasks, lanes, subprocesses, and nested
builds may overlap, and XML time can include work below a test case. It is a ranked source of where recurring work is
recorded, not a saving estimate or a basis for removing a lane.

| Lane | Recorded cases | Summed JUnit class time |
| --- | ---: | ---: |
| Groovy 3 | 3,565 | 296.486 s |
| Groovy 4 | 3,569 | 346.669 s |
| Groovy 5 | 3,569 | 348.580 s |
| **All reports** | **10,703** | **991.735 s** |

The 20 highest cumulative classes account for 57.04% of that summed time; the top one, three, five, ten, and fifteen
account for 21.03%, 30.29%, 35.25%, 45.21%, and 51.56% respectively. The highest observed G4/G5 rows include
named-module and consumer processes; this does not make the G3 baseline or either compatibility lane redundant.

| Rank | Test class | G3 / G4 / G5 seconds | Total seconds (share) | Why the work is present |
| ---: | --- | ---: | ---: | --- |
| 1 | `LifecycleParticipantConsumerTest` | 68.040 / 70.967 / 69.572 | 208.579 (21.03%) | Separately compiles domain, annotation, Schema, and Java/static/dynamic consumer artifacts. |
| 2 | `JpmsPackageBoundaryTest` | 10.346 / 23.276 / 24.459 | 58.081 (5.86%) | Named-module fixture/JVM linkage, including a 9.920 s G4 and 10.761 s G5 consumer call. |
| 3 | `RootRecipeConsumerTest` | 6.110 / 13.646 / 13.992 | 33.748 (3.40%) | Fresh JAR-only classpath and module-path consumers; individual module calls reach 6.3–7.45 s. |
| 4 | `GeneratedDslSupportSpec` | 7.586 / 8.486 / 8.674 | 24.746 (2.50%) | Generated Builder/DSL contract. |
| 5 | `GeneratedSchemaProvenanceConsumerTest` | 4.863 / 9.289 / 10.326 | 24.478 (2.47%) | Compiled Schema provenance through an external consumer. |
| 6 | `RelationshipMetadataConsumerTest` | 4.082 / 8.777 / 9.053 | 21.912 (2.21%) | Metadata/JAR consumer contract. |
| 7 | `SealedBuilderMutationTest` | 6.961 / 7.394 / 7.208 | 21.563 (2.17%) | Sealed-state mutation guards. |
| 8 | `CopyCompositionCharacterizationTest` | 6.474 / 6.966 / 7.296 | 20.736 (2.09%) | Copy/claim/alias and strategy contract matrix. |
| 9 | `CompiledBuilderSchemaTest` | 7.055 / 6.278 / 6.335 | 19.668 (1.98%) | Compiled contract behavior. |
| 10 | `LiteralAlternativeMetadataTest` | 4.643 / 5.220 / 4.971 | 14.834 (1.50%) | Alternative metadata contract. |
| 11 | `ScalarLinkCopyTest` | 4.465 / 4.542 / 4.842 | 13.849 (1.40%) | Link/copy semantics. |
| 12 | `StructuredInputRuntimeTest` | 3.916 / 4.473 / 4.424 | 12.813 (1.29%) | Struct runtime boundary. |
| 13 | `LifecycleParticipantContainerProbeTest` | 4.129 / 4.180 / 4.040 | 12.349 (1.25%) | Lifecycle-container behavior. |
| 14 | `StructuredOwnedSequenceTest` | 3.767 / 4.471 / 4.047 | 12.285 (1.24%) | Owned sequence admission. |
| 15 | `OverwriteStrategyTest` | 3.781 / 4.040 / 3.828 | 11.649 (1.17%) | Overwrite strategy semantics. |
| 16 | `TransformSpec` | 3.657 / 3.856 / 3.765 | 11.278 (1.14%) | Transformation behavior. |
| 17 | `AnnotationPropagationArtifactTest` | 1.973 / 4.526 / 4.773 | 11.272 (1.14%) | Ordinary-lane propagation regression; not the dedicated shipping matrix. |
| 18 | `StructuredKeyedSequenceTest` | 3.278 / 3.968 / 3.816 | 11.062 (1.12%) | Keyed sequence admission. |
| 19 | `StructuredLiteralAlternativeTest` | 3.405 / 3.475 / 3.641 | 10.521 (1.06%) | Literal alternative admission. |
| 20 | `SchemaReflectionTest` | 3.154 / 3.413 / 3.706 | 10.273 (1.04%) | Schema reflection. |

The aggregate's main cost drivers are therefore the intended consumer, JAR, and JPMS dimensions. Source inspection of
the consumer/artifact tests confirms real compiler, JAR, and JVM processes rather than equivalent in-process fixture
work. It supports setup investigation, but not their removal. Plugin timing is less complete: a current retained
`ReleaseCiWorkflowTest` report records 9 tests / 7.072 s, while a historical #1129 plugin snapshot records
`StructuredScalarAlternativeConsumerTest` at 3 tests / 20.156 s. Those snapshots are different revisions and are not
ranked together. No current hosted timing was available for this pass.

### Feature evolution and semantic overlap

Targeted current-source and history review found no credible semantic-removal candidate in the sampled feature
families. Similar family names conceal materially different failure modes:

- `BuilderFirstMigrationDocumentaryTest` exercises Builder/Factory runtime usage; `BuilderFirstMigrationScriptTest`
  protects selective source rewriting, including comments, strings, method references, and non-target expressions.
- `LifecycleParticipantPhaseTest` protects phase-specific ordering and late-created-child traversal; lifecycle type,
  sealed-state, diagnostic, and consumer tests protect different boundaries.
- `CopyCompositionCharacterizationTest` covers claim/alias/strategy combinations across Map, Template, Model, and
  Builder donors. `CopyBuilderInputTest` and Template-copy tests cover staging input and Template recapture/LINK
  identity instead; neither catches the same defect.
- `CompiledBuilderSchemaReaderTest` checks exact generated contracts, missing enrichment and fresh-JVM
  non-initialization; plugin consumers add packaged projection/JAR/JPMS evidence.
- Structured-input/Jackson probes distinguish managed versus ordinary dispatch, schema/key/order, and tree paths.

This sampled result does not prove that no historic overlap exists; it establishes that the high-risk evolved areas
examined here need actual failure-mode comparison before any consolidation proposal.

### Setup and artifact consolidation

The strongest existing pattern is already delivered in `LifecycleParticipantConsumerTest`: its lane-local immutable
`@Shared` domain archive is compiled once, copied to each scenario, and never shared across Groovy lanes or exposed to
scenario-specific compilers. #895 measured 36 fewer subprocess launches per lane and focused-suite mean reductions of
15.0% (G3), 6.5% (G4), and 10.3% (G5). Those are local focused measurements, not hosted-build savings.

One bounded, lower-confidence setup candidate remains:

| Candidate | Protected contract and current execution | Potential avoided work / constraint | Classification and minimal proof |
| --- | --- | --- | --- |
| `TemplateScopePublishedConsumerTest` and `KlumDslSourceMirrorsIntegrationTest` | Both publish five product modules via comparable temporary-repository/init-script sequences. The former proves isolated source capture, version/POM/BOM and real G3/G4/G5 consumers; the latter proves source-mirror/IDE/project integration. | A copied immutable publication repository or shared preparation could avoid duplicate publication preparation. Sharing mutable outputs, task ordering, or the source-capture control would mask the defect class. Expected saving is **unmeasured**; regression risk is a false pass from shared mutable publication state or source-capture ordering. | **Investigate further.** A narrow tracer must retain independent physical copies, re-demonstrate the original active-root/source-revision failure, and preserve each consumer contract before any consolidation. |
| `KlumJsonSchemaGenerationTest` | Many distinct `@TempDir` producer/consumer fixtures and `GradleRunner` executions protect flag, naming, pattern, composition, presence, failure, up-to-date, cache, and mutation behavior. | A source-template/archive copy might reduce file creation, but cannot safely reuse projects or generated outputs and is unlikely to remove the Gradle work. | **Retain current structure; low-priority hypothesis only** until comparable JUnit timing proves it dominates. |

No reusable cross-lane artifact cache, shared mutable Builder/Model fixture, or source-level substitute for binary/JPMS
qualification is proposed. The #895 result is a local model for immutable, lane-local preparation reuse—not a generic
caching mandate.

## Candidate decisions

| Candidate | Current purpose and evidence | Classification | Confidence / minimal next verification |
| --- | --- | --- | --- |
| #1033 K0 `KeyedProducerCharacterizationTest`, immutable commit `d67e99d20015e4756ecab75520ae8117ceefc50a` | 25-case ordinary keyed-producer research established overlay identity, pre-return failure survivorship, reachable callbacks, and late-validation distinctions before the feature exists. PR #1146 merged the additive documentation rework at `be172be5b1396b3ccca3302a13bfd57e10092df9`. | **Archived as research evidence.** | High. The original G3/G4/G5 proof and commit remain recoverable. K1/K2 retain only feature-specific compiler/binary authority, Struct parity, failed replacement, and attachment/key/session guards; no standalone ordinary-construction regression was identified. |
| `docs/implementation/evidence/issue-829/probes/RootRecipeCharacterizationTest.groovy` and `issue-890/probes/*` | Evidence-tree probes, outside Gradle test source sets and absent from the dry-run task graph. | **Retain as research evidence**. | High for non-recurring status; no cleanup needed. Keep only while linked evidence/reproduction instructions remain useful; do not move into `src/test` without a supported regression purpose. |
| `StructuredDerivedMapCharacterizationTest` (#1028) | Its name reflects its origin, but current evidence says it covers delivered Struct admission, order/replacement, failures, Templates, inheritance, corruption controls, and the linked documentary example. | **Retain**. | High. Removing or flattening it would lose admitted behavior and a documentary link. |
| `CopyCompositionCharacterizationTest` (#856) | 45 cases cover accepted copy/claim/alias/LINK/OPTIONAL_LINK contract combinations; #856 evidence maps it to delivered acceptance plus a separate documentary consumer. | **Retain**. | High. Similar-looking copy cases are lifecycle/ownership/claim dimensions, not a duplicate matrix. |
| `RawInputConstraintCharacterizationTest` (#959) | Current evidence calls it retained runtime characterization for an unfinished authoring-profile decision; it separates raw admission from final validation/default/lifecycle behavior. | **Investigate further**. | Medium. Revisit only when #959 chooses or rejects raw authoring-constraint projection; then retain a minimal failure-mode regression set or archive the remaining research rows. |
| `FieldPhaseTraversalCharacterizationTest` (#867) | Two tests protect delivered parent-before-child traversal and same-phase late creation; ADR 0028 and LP evidence name them as regressions. | **Retain**. | High. Small cost and distinct lifecycle ordering contract. |
| `StructuredInput*ProbeTest` cohort in the Jackson module (#932/#529) | Each probes a different integration boundary: managed/ordinary dispatch, edge naming/key/order cases, schema projection, and tree qualification. | **Retain**. | Medium-high. A future #1113/#1114 delivery may consolidate shared fixtures, but no same-failure-mode replacement was demonstrated. |
| Superseded `@Ignore` expectations in `TransformSpec`, `DefaultValuesSpec`, `TemplatesSpec`, `BoundTemplatesSpec`, `ValidationSpec`, `OwnerReferencesSpec`, `LifecycleSpec`, and `MutatorsSpec` | Reasons name removed or intentionally unsupported behavior; several live beside the corresponding rejection control. They are skipped but still compiled in all applicable lanes. | **Investigate further** (low priority). | Medium. For each one, verify its neighboring active rejection catches the original historical failure, then either remove the stale positive expectation or rewrite it into a clear rejection test. Do not bulk-delete ignores. |
| `ValidationSpec`'s `@PendingFeature` for #406 | It records an unimplemented, still-open lifecycle-only validation API boundary, rather than superseded behavior. | **Retain pending #406**. | High. It needs no cleanup decision until #406 resolves; do not fold it into an ignored-expectation review. |
| `TemplateScopePublishedConsumerTest` (#658/#895) | Publishes an isolated fixture and runs consumers on G3/G4/G5; it uniquely verifies Maven metadata, BOM constraints, and published consumer resolution. | **Retain**. | High for the test contract. The bounded tracer above concerns preparation only and must preserve source-capture isolation. |
| `scalar-alternative-artifacts/historical*-g[345].jar` (#1129) | Fixed historical artifacts are hash-checked and not regenerated during ordinary test execution. They exercise old producer/new reader and fail-closed mixed hierarchy behavior under JAR-only clients. | **Retain**. | High. Deleting them would reduce historical binary compatibility to source-level imitation. |

### Candidate evidence ledger

This is the evidence needed to make the above limited dispositions reviewable, not a permanent test inventory.

| Candidate | Origin and actual consumption | Overlap, cost, and loss risk |
| --- | --- | --- |
| #1033 K0 | Created by `d67e99d2` as an ordinary-construction gate before any compact-producer delivery. It ran as 25 cases in each G3/G4/G5 lane, then PR #1146 removed it from the final source tree while retaining its immutable evidence commit. | The temporary matrix now has no recurring execution cost. Its results inform K1/K2, whose feature-specific regressions will protect the accepted compact-producer contract when implementation begins. |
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

1. Keep #1146's completed research-to-documentation result as the model for separating evidence from delivery, without
   treating its one-off matrix as an invitation to remove delivered regressions. K1/K2 should select only their accepted
   keyed-producer contracts not already covered by converter, ownership, and lifecycle tests.
2. Open no bulk cleanup. At most, take the bounded publication-preparation tracer above, or one superseded `@Ignore`
   expectation with a proven neighboring rejection, as a small review
   candidate; verify the original historical failure before removal.
   Keep #406's pending feature outside that review until #406 resolves.
3. Use naturally occurring CI artifacts and #1127's implementation work for later topology/cost measurement. The
   GitHub API was unavailable during this audit, so no current hosted timing/attempt claim is made beyond retained
   repository evidence.

## Method and limits

Read sources: Gradle settings and multi-Groovy/Jacoco conventions; root and PR CI workflows; module build files;
current test and fixture sources; #1028, #856, #867, #895, #932, #959, #1127, and #1129 evidence; selective file
history; and retained K0 JUnit XML. `./gradlew check --dry-run` succeeded with Java 17 and recorded the task graph.
The follow-up used a disposable Python `xml.etree.ElementTree` aggregation over the three retained K0 XML directories;
it was not committed as profiling infrastructure. Plugin timing was only available from unrelated retained snapshots,
so it is named as a limitation rather than extrapolated to the compiler revision. No full build, test execution,
hosted sampling run, issue mutation, or test deletion was performed.

This is a prioritized decision aid, not a permanent inventory or a test-count-reduction plan. Any implementation must
be a small PR that names the retained contract, the replaced coverage (if any), independent dimensions preserved, and
the applicable qualification under the existing testing policy and ADR 0035.
