# #1132 R1: bounded RawData vertical

Date: 2026-11-28. Base: `ea61e53c70514580c5f8063b673095ec9a28de21` (current origin/master at assignment).
Scope: [R1](issue-1132-bounded-raw-data.md#r1--minimal-compilerruntimeschema-vertical) only.
Issue #1132 remains open for R2/R3; no release, milestone, issue-state or adopter mutation is part of this slice.

## Implementation

`@Struct.RawData` folds direct/transitive annotation use onto exact `Map<String, Object>` fields and exact one-payload
public Builder methods. Builder projection remains independent of Struct.Operation. Compiler validation occurs before
ordinary collection generation, so invalid explicit targets report the required form. Unmarked fields/methods retain
rejection and ordinary Builder/typed-Map controls retain their behavior.

Protocol 1 gains positive inert `rawData` capability facts paired with `RAW_DATA_PROPERTY` field selections or
`RAW_DATA_OPERATION` authored roles. The source-free reader/resolver cross-checks the capability, exact generic signature,
role and field/accessor association. Stripping either half rejects before use. Existing old typed contracts need no new
fact. No parallel descriptor or Model-field admission reflection is added.

One normalized RAW_DATA kind drives interpretation and projection. Field execution records one invocation and uses
existing guarded internal attribute assignment; it never calls generated Map population. Authored operations retain the
exact public signature. Argument checking/copy completes before either operation. Empty Maps replace, omission preserves,
and earlier operations survive failure. Copying uses recursion with try/finally cleanup of the existing ancestry identity set,
rejecting cycles while making every repeated acyclic container occurrence independent. Numeric wrappers are admitted by
exact class: integral wrappers become BigInteger; BigInteger/BigDecimal retain their values; finite Float/Double become
BigDecimal from their represented binary value. Arbitrary Number implementations are not executed for conversion.

Projection emits object-rooted members and one deterministic collision-safe `klum::RawDataValue` recursive definition.
The definition uses object/array/string/boolean/number/null under anyOf. Outer prose, deprecation, examples and
field Required remain local; hard RawData constraints, including Size, are not lowered. Projection fixtures throw on
Schema initialization/operation execution and pass without executing either.

## Focused and independent checks

- `:klum-ast:test --tests '*RawDataTest'`: **40 tests passed**, covering direct/transitive field/method admission,
  documentary usage, exact targets, replacement/omission, fresh aliases, mixed values, exact numeric canonicalization,
  invalid leaves/keys/root shapes, self/mutual/enclosing cycles, earlier effects, and stripped paired facts.
- Existing `StructuredOperationSelectionTest` and `StructuredScalarAlternativeTest` controls passed with the initial vertical.
- `:klum-ast-gradle-plugin:test --tests '*KlumJsonSchemaGenerationTest.projects one recursive RawData*'`:
  **3 tests passed**, one source-free producer/consumer per Groovy generation (3/4/5), including packaged plugin loading
  in the existing Groovy-5 fixture. Two members retain different outer metadata and one shared recursive definition.
- Independent oracle (`jsonschema==4.23.0`):
  `python klum-ast-gradle-plugin/src/test/resources/validate_raw_data_schema.py klum-ast-gradle-plugin/build/schema-validation`.
  **3 actual generated Draft 2020-12 schemas; 9 accepted and 24 rejected documents.** Decimal values are decoded exactly;
  nested integers remain valid through the number branch. Missing Required, root Lists/scalars/null and unknown
  outer members reject. No production validator or handwritten replacement schema is used.

## Minimal real mixed-artifact evidence

A detached baseline checkout at the exact base above built actual pre-change runtime and plugin JARs with
`./gradlew :klum-ast-runtime:jar :klum-ast-gradle-plugin:jar`. A separately compiled neutral binary fixture contains
`RawField` (one marked field), `RawMethod` (one marked Builder.Method, no Operation), and `TypedControl`
(`Map<String, String>`). Fresh JVMs invoke public Factory FromStruct or the private projector through its existing
BiFunction boundary. Neither old implementation is simulated by a test-only grammar.

| Consumer combination | RawField | RawMethod | TypedControl |
| --- | --- | --- | --- |
| Matched new runtime / compiler-produced Schema | pass | pass | pass |
| Actual baseline runtime / new Schema | reject | reject | pass |
| Matched new projector / new runtime / new Schema | pass | pass | pass |
| Actual baseline projector / new runtime / new Schema | reject | reject | pass |

The old runtime rejects `Unknown field fact rawData` / `Unknown operation fact rawData` through the existing
“recompile and package the Schema” diagnostic. The old projector cannot switch on the new RAW_DATA kind; its existing
LinkageError handler wraps IncompatibleClassChangeError with root, complete-classpath and recompile guidance. It publishes
no weaker document. The remedy is upgrading to matched artifacts and recompiling participating Schemas.

Baseline runtime SHA-256: `a28219d1a5e71e95e73fb22ed6417f26bdaffedb5dee70d35916d609d955b453`.
Baseline plugin SHA-256: `945e2e2f9b6ec024c0caabe89092bb39290f4a8593a4a71dd408b39eadf255b6`.
Local reproduction assets/logs are `/private/tmp/RawEvidence.groovy`, `/private/tmp/MixedRawDataProbe.java`,
`/private/tmp/r1-evidence.init.gradle`, `/private/tmp/r1-mismatch.py`, `/private/tmp/klum-1132-mismatch.log`;
compiled fixtures are `/private/tmp/r1-raw-binary`. Baseline checkout: `/private/tmp/klum-1132-r1-baseline`.
These are minimal R1 mixed-artifact checks, not R3's full packaging, JPMS, historical-hierarchy or adopter corpus.

## Review, documentation and boundaries

Standards and Specification self-reviews were performed against the fixed base and accepted R1 plan, without subagents
or an independent-review claim. Standards review flattened a nested conditional, removed an unreachable ignored-field
branch, added branch braces and expanded annotation Javadoc. Specification review confirms whole-field replacement,
shared admission/projection, exact numbers, nested null and paired fail-closed facts; no remaining R1 finding.

`RawDataDocumentaryTest#'carries an external configuration tree through one explicit operation'` carries Issue 1132, the documentary
tag and a See link to [Structured Input](../user/Structured-Input.md#bounded-raw-data). That page, annotation Javadoc,
[JSON Schema](../user/Json-Schema.md#bounded-raw-data), [migration navigation](../user/Migration.md#bounded-raw-data-opt-in)
and CHANGES describe the implemented slice and pending qualification. Existing sidebar entries already expose these pages.

No parser/codec, YAML, Jackson, general Object admission, custom schema fragments, runtime JSON Schema validation,
resource quotas, Model output/reconstruction or Template/copy/default expansion is included. R2 owns the broader marker,
active-Builder, inheritance/override, Template/copy and rejection corpus. R3 owns complete artifacts/packaging/JPMS/adopter
qualification. Minimal direct/transitive markers and mixed-artifact fail-closed proof are present here as required by R1.

Overlap assessment: live master remained the exact assignment base at review. Open PR #1142 at
`f80922e587aadaaed15766611d3e9d5b7c0d38fd` changes only ADR 0032 and its keyed-producer plan. R1 changes no ADR or keyed
producer contract; there is no shared production/test edit or generated-contract uncertainty. Retain independent commits.
A final refresh also found qualification-policy PR #1143 at `eaf369ed4167ccc552102f5c0e909ecdc53865d0`:
workflow/classifier/policy changes and ReleaseCiWorkflowTest, with no R1 production/test or generated-contract overlap.
It is unmerged; this branch uses the base's existing full qualification. Retain independent commits.
The validation proposal is the full cross-module tier, with no D1 reuse or reduced qualification.

## Full qualification and handoff

`./gradlew check --max-workers=2 --console=plain` **passed in 21m 8s** at committed snapshot
`e96e3a4efff47167214a637abf163f03511ab7c9` (141 tasks; 77 executed, 64 up-to-date). This includes affected module
suites, all Groovy compatibility lanes, plugin/TestKit, existing binary/JPMS consumer and descriptor checks, lane isolation,
licenses, documentation-renderer checks and coverage aggregation. Core totals: Groovy 3 **3580 / 0 failures / 16 skipped**;
Groovy 4 **3584 / 0 / 15**; Groovy 5 **3584 / 0 / 15**. All **40 new RawData cases pass without skips in each lane**.
The plugin suite reports **721 tests, no failures or skips**. Existing skipped tests retain their existing reasons;
this slice adds no suppression. No applicable R1 risk-tier check was omitted. The new broader R2/R3 corpus remains deferred
as stated above; existing root JPMS regressions do not establish R3's new RawData packaging/adopter qualification.

An earlier full run was invalidated and cancelled: self-review edits overlapped a nested TestKit publication build, which
rewrote open annotation/runtime/compiler JARs. That produced ZIP/missing-class failures in existing consumer tests. It is
not qualification evidence. The successful run above kept the committed source fixed throughout and has no such failure.
The complete stable-run log is `/private/tmp/klum-1132-final-check.log`.

The mixed-artifact fixtures were rebuilt and all 12 combinations replayed successfully against that committed snapshot;
`/private/tmp/klum-1132-final-mismatch.log` records the result. The matched projector SHA-256 is
`e3a43c6beec6266512e1f8b64b9223defd9bd95a71d8adc1bb1e2d456a3a9fd5`.
The independent 3-schema / 9-positive / 24-negative oracle also passed again on the full-run outputs.

The maintained CommonMark parser/renderer and link checker passed the changed planning/evidence/feature pages and
added/incoming links (`/private/tmp/r1-docs.py`, `/private/tmp/klum-1132-docs.log`). The established multi-release CHANGES
heading structure and historical extensionless Migration link are outside that architecture checker's whole-file rules;
those pages were rendered and their added links checked without reformatting unrelated history. `git diff --check` passes.

The final evidence-only follow-up changes no production or executable test input, so only documentation/diff checks are
repeated for it. The history remains implementation/behavioral tests, user documentation, then observed qualification;
no history rewrite is needed. Standards and Specification self-reviews have no remaining finding.

Delivery authorization: CLI draft-PR channel **authorized**; connected GitHub App channel unused. Branch-push outcome,
draft PR identity and live CI/Sonar status are reported in the worker's final handoff. Local qualification is not hosted
CI or release proof. Tracker relationship is Related #1132, with no curation/release-gate change. The explicitly prohibited
issue traceability mutation remains with Hive. Maintainer review/merge and Hive delivery/archive reconciliation remain
external; this worker neither merges nor archives.

## SonarCloud follow-up — 2026-11-29

The first hosted analysis failed only the new-code reliability gate (C rather than A). Coverage was 89.9%, duplication
0.0%, and security/maintainability/hotspot gate conditions passed. Its 13 open findings are addressed in one additive
follow-up; the reviewed commits remain unchanged.

- **S2111:** retain `new BigDecimal(double)` with a method-local suppression and the exact-binary-value invariant.
  `BigDecimal.valueOf` would use the shortest decimal spelling instead of the represented binary value and violate #1132.
  `RawDataTest#'canonicalizes only exact supported finite numeric representations'` already checks 0.1d/0.1f against their
  exact binary values, as well as endpoints and signed zero. No numeric behavior or accepted contract is changed.
- **Three S3776 findings:** extract typed RawData capability reading, compiler operation eligibility and runtime operation
  payload selection into cohesive helpers. Preserve duplicate/type checks, rejection precedence, exact signatures and
  legacy CharSequence admission.
- **S107:** derive the field name from the already validated field literal, removing a redundant eighth helper parameter.
- **Three S1192 findings:** name the stable JSON Schema array, items and boolean vocabulary once.
- **Five S8306 findings:** add the requested Groovy braces in the schema fixture and RawData tests.

Focused validation passed with runtime module tests, RawData/compiler-admission/reader/operation-selection/scalar-family
regressions and all three source-free RawData schema-generation cases. `git diff --check` passes. No new tests are needed
for literal naming, helper extraction or braces; the existing contract tests exercise the affected behavior. No new
suppression besides the one intentional numeric-constructor rule is added.

Full local and genuine hosted follow-up results, the final head and finding disposition are recorded in the consolidated
PR follow-up comment. The new CI/Sonar result must be checked separately; the original failed quality gate is not reused
as success. No merge, issue change, or R2/R3 expansion is authorized by this maintenance follow-up.

### Observed hosted repair and base refresh

At `a0a1cd1069ea7a0b570716365ad41a72d9602dd9`, full local `check` passed in 18m 13s. Hosted run
`46203964464` passed build, annotation artifacts, JUnit, compatibility, landing and trusted Sonar verification. Sonar's gate
passed with A reliability/security/maintainability, 90.5% coverage, 0% duplication and all hotspots reviewed. The original
13 findings are resolved. One new S1192 finding requested the existing FIELD_MEMBER constant in the extracted helper;
the follow-up replaces only that identical String literal with the constant.

Final qualification of that run rejected `Live base tip differs from PR merge evidence`: master advanced from the
assignment base to `bb8f9f2f3455739bb14099fdda0b9fbaf4efdda1` while qualification was running. The base delta consists of
merged planning PR #1142 and qualification-policy PR #1143, as inspected above; it changes no R1 compiler/runtime/projector
implementation or its tests. Retain the independent reviewed commits and request fresh merge qualification. No stale run
is claimed as a successful final qualification, and no gate or policy is bypassed.

The constant-only follow-up passed the full runtime Groovy-3 suite and focused RawData/compiled-reader/compiler consumer
regressions in 54s, plus diff/documentation checks. A second root run and compatibility lanes are unnecessary for this
identical constant substitution; the preceding full local and hosted product checks remain separately dated evidence.
Fresh full hosted qualification on the new head/current base remains required. Final results are recorded in the same
consolidated PR follow-up comment rather than producing transient PR-body edits.


## Focused R1 refinement — 2026-11-29

Refinement review point: `85b4713f653f32caea899a5601bf478f7cc87210`; integrated master base:
`bb8f9f2f3455739bb14099fdda0b9fbaf4efdda1`. Earlier qualification above records the original implementation and Sonar
follow-ups; the refinement adds commits and preserves that reviewed history.

The RawData copier now uses ordinary recursive Map/List iteration, fresh LinkedHashMap/ArrayList containers and the
existing ancestry identity set with try/finally cleanup. RawStep, callback sinks, the work deque, exit steps, temporary
child lists and duplicate ancestry bookkeeping are removed. A 64-level alternating Map/List fixture exercises 128 nested
containers; a 1,000-element LinkedList fixture throws on indexed access and proves sequential iteration. Existing alias,
literal-key/order, enclosing-domain back-edge, numeric and invalid-path regressions remain. This is realistic-depth
qualification, with no unlimited-depth promise or quota subsystem. Exact binary-value BigDecimal normalization and its
localized `java:S2111` suppression remain unchanged.

`RawDataFieldAssignmentTest` exercises an active Builder with a renamed RawData field and a decoy field matching the
external name. It compares ordinary property assignment and RawData storage, checks canonical numeric values, observes
exactly one field attribution event through the existing BreadcrumbCollector for empty and nonempty replacement,
inspects the same live field value after a caught deep-invalid argument, and checks expired/current-session sealed
Builders and ordinary lifecycle counts. The fixture also authors a legal Builder helper named `setInstanceAttribute`.

Independent Specification review identified that this helper could intercept the new virtual public-writer call. The
first distinguishing run compiled the fixture and failed **3 of 6** field-seam cases: the helper ran and the old field
value remained (`/private/tmp/klum-1132-field-collision-red.log`). The correction shares the existing guarded
normalization/storage body through the existing-named protected `$setInstanceAttribute` hook; RawData uses that hook.
GeneratedKlumBuilder retains its declared final bridge and bytecode owner, preserving ordinary assignment and JPMS
linkage. No public setter, arbitrary-write API, second mutation engine or attribution subsystem is introduced.

The recursive schema now has six branches: object, array, string, boolean, number and null. JSON Schema number admits
integers without a redundant integer branch; runtime BigInteger/BigDecimal canonicalization is unchanged. Assertions,
existing schema prose and the independent Python oracle agree. The oracle exercises nested positive/negative integers,
a nested large integer, a top-level large leaf and exact Decimal values against actual emitted documents.

The independently readable `RawDataDocumentaryTest` now owns the example, Issue 1132, documentary tag and See link;
Structured Input links reciprocally to its source. CHANGES already describes the same accepted feature contract and
needs no release-note change. No additional design document is created.

Independent Standards and Specification reviews of the refinement found no remaining issue after the helper-collision
correction and a minor oracle-comment typo. These were independent source reviews by two review agents; neither ran
Gradle, and their verdicts do not substitute for execution or hosted qualification. The implementation also received
Standards/Specification self-review. The focused field tests bring forward only the basic R1 writer seam; broader
inheritance, marker composition, Template/copy and active-Builder behavior remain R2. Complete new artifact/adopter
qualification remains R3; the prior minimal real mismatch evidence is retained without repeating its matrix.

Focused refinement validation: `:klum-ast:test` with RawData, structured-input, operation-selection, scalar-alternative,
Builder-dispatch, sealed/lifecycle, breadcrumb and JPMS package-boundary filters passed **501 tests, no failures/skips**;
`:klum-ast-runtime:test` passed **116 tests, no failures, one pre-existing skip**. This includes all **48 RawData cases**
and all **7 existing JPMS package-boundary cases**. The three source-free schema fixtures passed (Groovy 3/4/5);
the independent actual-output oracle passed **3 schemas, 9 accepted and 24 rejected documents**. Logs:
`/private/tmp/klum-1132-refine-regressions-final.log` and `/private/tmp/klum-1132-refine-regressions.log`.

The first full-tier run at `c9876d646076289ff259120a09b28078ff3db53a` exposed a genuine Groovy-4 direct-linkage
regression in existing `JpmsPackageBoundaryTest` (line 496), despite the focused Groovy-3 pass. Adding the internal hook
gave inherited method lookup two matching signatures; preserved fixture bytecode showed `Parent$Builder.setCount`
using invokedynamic instead of the required declared GeneratedKlumBuilder bridge. The failed run was stopped before
source edits; it is not qualification evidence (`/private/tmp/klum-1132-refine-full-check.log`). No assertion was weakened.

The compiler now selects declared methods only inside its existing recognized generated-hook branch, using the existing
best-match/overload matcher. Every recognized hook is declared on GeneratedKlumBuilder. General method/hierarchy
resolution is unchanged. This keeps the established exported bytecode owner explicit; it adds no compatibility layer.
Independent Standards and Specification reviewers approved this focused correction. The distinguishing follow-up
`test`, `groovy4Tests` and `groovy5Tests`, each filtered to RawData and existing JPMS package-boundary tests, passed
**55 cases per generation, no failures/skips**, including direct linkage, relationship/property assignment, converter
arguments and guard scenarios (`/private/tmp/klum-1132-refine-hook-compat.log`).


### Final stable local qualification

`./gradlew check --max-workers=2 --console=plain` **passed in 20m 34s** at
`de344b1ca513e22083995eceb418bf28c5d67de1` with source inputs fixed throughout (141 tasks; 67 executed, 74 up-to-date).
This is the refinement's successful full-tier run; `/private/tmp/klum-1132-refine-final-check.log` is its complete log.

| Suite | Tests | Failures/errors | Existing skips |
| --- | ---: | ---: | ---: |
| Core Groovy 3 | 3588 | 0 | 16 |
| Core Groovy 4 | 3592 | 0 | 15 |
| Core Groovy 5 | 3592 | 0 | 15 |
| Runtime, each of Groovy 3/4/5 | 116 | 0 | 1 |
| Gradle plugin/TestKit | 722 | 0 | 0 |

All **48 RawData cases pass in each Groovy lane with no skips**, including the collision fixture. Existing skipped tests
retain their existing reasons. Root qualification includes affected suites, all applicable compatibility lanes, existing
binary/JPMS and direct-hook regressions, schema-generation/TestKit, licenses, documentation checks and lane isolation.
The independent pinned Python oracle passed again on the full run's actual outputs: **3 schemas, 9 accepted and 24
rejected documents**. Changed-doc CommonMark rendering and added/incoming links, plus `git diff --check`, pass.

No applicable R1 publication-tier check is omitted. The previously qualified minimal mixed-artifact matrix is retained
without replay or expansion, as requested; complete new R3 qualification is not claimed. The final evidence-only commit
changes no production or executable test source and requires only the documentation/diff checks. The live master tip
still equals the integrated base `bb8f9f2f3455739bb14099fdda0b9fbaf4efdda1`. CLI delivery is authorized; the connected
GitHub App channel is unused. Final-head hosted CI/authentic Sonar are separately inspected and reported in the PR
follow-up and Hive handoff; this local result does not substitute for them. No merge or issue/release mutation is made.


### Authentic Sonar inspection and localized test follow-up

After local qualification, master advanced through documentation-only PR #1146 to
`be172be5b1396b3ccca3302a13bfd57e10092df9`. The issue-branch refresh preserved reviewed history at
`ecba7dcf35cf3da2a6894db47b3a17f56e9bb244`. Its only differences from the full-tested source were this evidence record
and `docs/implementation/issue-1033-keyed-map-compact-producers.md`; integrated CommonMark/link/diff checks passed.
The stale-base run 46240247255 was canceled and supplies no final-head qualification.

Fresh hosted run [46242385727](https://github.com/klum-dsl/klum-ast/actions/runs/46242385727) passed at that integrated
revision, including the full product build, annotation-artifact compatibility and trusted Sonar checks. The authentic
SonarQube Cloud App check also passed on that exact head. Direct Sonar APIs reported gate OK, A ratings, 90.1% new-code
coverage, 0% duplication and 100% reviewed hotspots. However, the issue list still contained one new maintainability
finding tolerated by the green gate: `groovydre:S1121`, key `AaImsRByXWQgD9NALOEd`, on the test-local declaration
`def sealed = FactoryHelper.createBuilder(...)` in RawDataFieldAssignmentTest.

The follow-up renames only that local identifier and its references to `sealedBuilder`. Assertions, lifecycle expectations,
production behavior and all existing justified suppressions remain unchanged; no new suppression is added. Independent
Standards and Specification reviewers checked this final localized diff and reported no findings.

Validation for this localized test repair: full core Groovy-3 suite plus focused Groovy-4/5 field cases passed, followed
by `:klum-ast:licenseTest :klum-ast:verifyTestLaneIsolation`. Lane isolation also executed the complete core compatibility
lanes. Final core results are **3588 / 3592 / 3592 tests**, **zero failures/errors**, with the same **16 / 15 / 15 existing
skips**. All 48 RawData cases pass without skips in every lane. Logs are
`/private/tmp/klum-1132-refine-sonar-test-check.log` and `/private/tmp/klum-1132-refine-sonar-static.log`.
Documentation/diff checks are repeated after committing this record. Root product suites, the schema oracle and the
mixed-artifact matrix are not repeated locally for an identifier-only test repair; their inputs and semantic assumptions
are unchanged. Fresh complete hosted qualification and authentic issue inspection are still required on the follow-up
head and are reported in the consolidated review response and Hive handoff. No prior green result is relabeled as proof
for that new head.
