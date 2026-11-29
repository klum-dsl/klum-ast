# #1033: keyed owned-Map compact producers

Date: 2026-11-28. Status: **Accepted product contract; proposed implementation slices; no implementation authorized.**

Decision: [ADR 0032 extension](../adr/0032-builder-oriented-structured-input.md#keyed-owned-map-compact-producers--1033).
Authority: maintainer-confirmed PLAN-1033 brief, including the accepted owner, admission, overlay, failure target,
compiled-artifact, public annotation, Template, schema and planning-horizon decisions. The concrete need is the
[ScHelm adopter comment](https://github.com/klum-dsl/klum-ast/issues/1033#issuecomment-7238951935).
That comment reports a parent-helper cost; it does not establish current Struct support or qualify private adopter code.

## Classification, scope and evidence boundary

**Category B: bounded extension of ADR 0032, with this dedicated plan.** ADR 0032 already owns exact compiler admission,
positional keys, Factory/Builder application, ordered failure and shared interpreter/projector resolution. The new
producer result still uses ordinary Builder ownership and attachment. [ADR 0034](../adr/0034-bounded-structured-authoring.md)
keeps parsing, output and reconstruction separate; [ADR 0031](../adr/0031-structured-schema-input-artifacts.md) keeps
source-free inspection and schema authority. No evidence requires a successor, new construction engine or competing
contract owner. The existing conditional producer discussion becomes definite only within the keyed slice described here.

Fresh isolated worktree: `/private/tmp/klum-plan-1033`; branch `codex/1033-keyed-producer-plan`.
Exact fetched origin/master base: **`233116689536f079d205d56de91e144ce0b504ad`**. Source/tests below were inspected at
that base. No new runtime probe, test execution, schema generation or consumer qualification was performed in this
design assignment. These source observations must not be reported as delivered behavior of the proposed feature.

The authoritative local triage report and unposted comment draft under `/private/tmp/klum-1033-adopter-triage/` were read.
Their prior neutral G3 source-snapshot probe (pinned `dea80156d212ebe2231e5f4a48290832df650be1`) observed ordinary
keyed producer success, some overlay controls, nested-body Struct success and compact rejection, plus a body-only emitted
schema. Its eight independent schema assertions describe that existing schema. It did not prove failed compact-replacement
survivorship, the full successful overlay matrix, G4/G5, binary/JPMS or the proposed annotation. Reinspection here confirms
the owning seams; it does not promote that dated evidence to current-base execution. Temporary evidence is contextual;
the durable contract and acceptance criteria are fully recorded here and in the ADR.

Read-only GitHub refresh on 2026-11-28: #1033/#952/#1113/#1114/#1132/#981/#971/#957/#1085 are open;
#1129 and #1137 are closed. #1033's body still describes the original unkeyed F1 investigation, with one keyed adopter
comment; this accepted separate keyed slice does not broaden F1's evidence. #1137's repair landed on the maintenance
branch in PR #1138 and is present in this base through upmerge PR #1139. Its reported failure is a regression control,
not an outstanding prerequisite or a repair assigned here. These are dated tracker observations, not release facts.

This assignment changes only the ADR and this plan. No implementation, generated API, dependency, user-guide, CHANGES,
issue/label/dependency edge, milestone or release change is made. A reviewed docs-only draft PR may use **Related: #1033**;
the issue remains open. Hive owns later tracker/acceptance reconciliation. Implementation needs separate authorization.

## Product contract to preserve

The immediate use case is reusable child-owned parsing for `secretEnv: [ODL_KEY: 'platform#encryptionKey']` instead of
repeating a parent `secretRefs(Map<String, String>)` helper. The existing nested body and parent helper are viable
workarounds. The ADR's future Groovy Schema/Model example is the documentary seed; it is not an executable example today.

| Concern | Accepted v1 boundary |
| --- | --- |
| Relationship | Concrete, nongeneric owned `Map<String, T>`, ordinary String `@Key`, literal String keys. Exclude keyMapping, specialized container extensions, Lists/Sets, direct keyed children, polymorphic aliases and generalized scalar-owned relations. |
| Public opt-in | Child-local source-visible factory marked `@Struct.KeyedProducer`; exactly `(String outerKey, String compactPayload)`, no positional attributes. The compiler validates one exact eligible Builder projection. Distinct from `@Struct.Operation`; no signature inference, default/varargs spreading or overload retry. |
| Source/binary | Establish one authoritative child-owned producer fact from source-visible validation. Resolve it with existing relationship/type/key facts, including separate API/schema layers, without source at consumption. New readers preserve historical body-only behavior and reject incomplete/inconsistent new contracts; matched new artifacts support compact input. New producer-aware Schemas on old runtime/projector artifacts are unsupported, with no rejection guarantee. |
| Result identity | Invoke the exact generated operation, require an eligible same-session unsealed child Builder and actual key equality before attachment. Do not rewrite keys, attach under the returned key, or invoke a completed-Model factory. |
| Entry points | Ordinary Create.FromStruct and active same-thread unsealed ordinary Builder applyStruct. Compact Template roots/definition/capture/replay/shorthand are deferred; applyStruct cannot bypass the guard. Existing body Templates stay independent. |
| Values and order | Mixed body/String entries; omission preserves state, empty population Map makes zero calls. Process supplied Map order, stop at first reached failure; no whole-document payload preflight or rollback. Null, Number, Boolean, List, GString, arbitrary CharSequence and objects are not compact Strings. |
| Overlay | body→body and compact→body reuse/configure; body→compact and compact→compact create/replace. Failed compact production preserves attached entry/child and earlier entries, subject to K0 ordinary characterization. No unchanged-state or no-effects promise. |
| JSON Schema | Same compiled fact gives keyless body-or-String under additionalProperties. Producer prose/examples may annotate String. No storage-field constraints, inferred grammar assertions, reusable parameter-constraint transport or runtime schema gate. |
| Output and horizon | No shorthand formatter, source recovery or Model round trip; #1113 owns projection/reconstruction. 4.3 QoL planning candidate, with separate implementation/release decisions. |

The marker is an opt-in for the child producer, not a new parent operation namespace or a field-level overload selector.
Retain ordinary field naming/profile, exclusions, identity-name rejection and collision rules at the relationship.
If explicit marked declarations compete, reject rather than choose by method name/order or specificity. Resolve exact
declaring/overriding source and target identity; inherited facts cannot authorize changed descendant code. Broader
producer-inheritance/selection forms without that proof remain ineligible, not inferred convenience features.

## Source-confirmed behavior and module seams

Paths here identify actual classes under each module's `src/main/java`; package prefixes are explicit to avoid relying
on stale paths in the [architecture map](issue-curation/architecture-map.md). Test paths below are relative to each module's
`src/test/groovy`. Read [Builder-first migration](../user/Builder-First-Migration.md) alongside the parent construction ADRs.

| Module and exact class seam | Current source observation; planned responsibility |
| --- | --- |
| `klum-ast-annotations`, `com/blackbuild/klum/ast/Struct.java` | KeyedProducer is absent. Add the method marker and its exact fixed-shape Javadoc; no Operation or Builder.Method merger. |
| `klum-ast`, `com/blackbuild/klum/ast/compiler/internal/ast/BuilderMethodProjection.java` | builderProducerFor/ensureProjectedMethods establish source-visible active-session twins. Opaque/precompiled Model-returning bodies have no AST-linked twin. Validate at producer compilation and freeze an explicit reusable fact; binary reuse must not rerun opaque-body analysis or infer from a two-String method. |
| Same compiler package, `ConverterBuilder.java#createBuilderConverterMethod` | Existing ordinary parent method directly calls the projected producer, then addElementToMap with a null key (derived from the child). It already attaches before returning. This cannot be Struct's validate-before-attachment operation. Preserve ordinary Groovy behavior; expose only a bounded exact generated producer-result operation for Struct. |
| Same compiler package, `StructuredInputAdmissionPlan.java#classifyOwnedMap` and `GeneratedDslSupport.java` | Owned Maps are KEYED_OWNED_MAP field relationships; literal String identity and no keyMapping are enforced. Field classification precedes non-DSL PROPERTY converters. Reuse the existing field/child/key relationship facts with the child-owned capability; add parent facts only for a demonstrated requirement, without general converter selection. |
| Runtime `com/blackbuild/klum/ast/runtime/generated/GeneratedInput.java` | Current Schema version and Field/Selection, converterCount/alternativeCount carry explicit authority/completeness for existing families. K1 must establish the smallest sufficient authoritative child producer fact and integrity evidence, deriving fixed invariants and reusing existing facts. Existing count patterns do not mandate a new count/association layout. |
| Runtime `com/blackbuild/klum/ast/runtime/internal/BuilderContractReader.java` | Selective exact class-byte reading validates protocol 1, literal presence/counts and reflected public signatures without initialization. Extend its closed facts and corruption checks; absent producer facts must not mean a guessed route. |
| Same runtime package, `InputContractResolver.java` and `CompiledBuilderSchema.java` | One immutable resolved Entry supplies interpreter and projector. KEYED_OWNED_MAP validates generic target, ordinary child key and field association, with no dispatch method today. Add a closed optional compact-producer result, not a generic overload list. |
| Same runtime package, `StructuredInputSupport.java#Traversal.executeChildren` | Every owned Map value becomes a Domain requiring a Map; MAP_VALUE forbids inner identity. Split only reached Map versus exact String values after contract resolution. Use a per-entry pointer and common ordinary construction guards; retain body route unchanged. |
| Same runtime package, `InternalKlumBuilder.java#addNewDslElementToMapWithConfiguration` | A body reuses a same-key existing child; a new child prepares before insertion. This is the body route, not compact replacement. |
| Same runtime package, `InternalKlumBuilder.java#doAddElementToMap` and `FactoryHelper.java#prepareBuilder` | Ordinary attachment normalizes/claims ownership before Map put; preparation runs defaults/template copying, PostCreate, configuration and PostApply. Source ordering suggests producer throws before insertion, but is not failed-replacement execution proof. Reuse these mechanics after result/key validation; do not promise rollback of claims/callbacks. |
| Plugin `com/blackbuild/klum/ast/runtime/internal/JsonSchemaProjection.java#property` | Wraps the existing keyless child payload in a Map schema. Add the compiled-fact-controlled union at the value position, retaining outer field metadata and all-or-nothing generation. Keep constraint catalog/SelectedConverterParameterReader outside the new String branch. |
| Plugin `com/blackbuild/klum/ast/gradle/GenerateKlumJsonSchema.java` | Resolves the consumer artifacts in the private projection loader. Qualify the actual packaged generator on the same Schema JARs used at runtime; no new public generator interface or dependency. |

Existing executable specifications, inspected rather than run in this assignment:

- `klum-ast/.../com/blackbuild/klum/ast/ConverterSpec.groovy`, feature `converter factory for keyed dsl map`, proves an
  ordinary keyed `(String, long)` producer fixture; it is not compact Struct admission or failed-replacement proof.
- `klum-ast/.../com/blackbuild/klum/ast/runtime/internal/StructuredOwnedRelationTest.groovy` covers source-free relationship
  facts without sibling creator methods, body identity reuse, owner/callbacks, failure and escaped pointers.
- `StructuredMapConverterTest.groovy` in that same package covers ordered non-DSL String Map converters. Do not treat
  its converterCount/parameter facts as owned-producer authority. `StructuredInputKeyBoundaryTest.groovy` and
  `StructuredInputKeyMappingBoundaryTest.groovy` retain identity exclusions.
- `klum-ast/.../com/blackbuild/klum/ast/GeneratedSchemaProvenanceConsumerTest.groovy` and `RootRecipeConsumerTest.groovy`
  provide isolated Java/static/dynamic artifact patterns; provenance is not a runtime compatibility decision.
- `klum-ast-gradle-plugin/.../com/blackbuild/klum/ast/gradle/StructuredScalarAlternativeConsumerTest.groovy` provides
  separate JAR builds, historical artifacts, missing-resource/damaged-byte controls, same-JAR generation and classpath/
  G4/G5 module-path launches. Reuse the pattern, not its Integer/String admission or parameter-constraint machinery.
- `klum-ast/.../com/blackbuild/klum/ast/JpmsPackageBoundaryTest.groovy` now includes ordinary property and numeric converter
  regression controls from #1137. Retain its generated-bytecode guard against runtime.internal linkage.

## Proposed implementation mechanics

These internal details are recommendations for the separately authorized worker. They do not reopen the fixed product
contract, freeze new member spellings, mandate a protocol bump or claim that a bridge already exists.

### Compile and carry one complete producer fact

Validate the explicit marker on the child factory: public eligible source-visible implementation, two exact nondefault
nonvarargs String parameters, concrete exact target and one safely projected Builder result. Reject wrong placement,
missing projection, completed-only/opaque paths, incompatible return, competing marks and unsupported generics. Do not
silently omit a malformed opt-in. An unmarked two-String helper is not a producer. Annotation retention/placement and
compiler diagnostics must be tested as part of the public marker, without adding transitive annotation composition
merely because RawData supports it.

Recommended shape: a child-owned generated-only typed operation linked directly to the exact producer twin, returning
the public child Builder **without relationship attachment**. A narrow generated Factory capability is one suitable
placement; do not reflect on private/synthetic twins or call the already-attaching parent convenience method. Guard the
operation for active ordinary construction and retain ordinary projection of the same authored factory outside Struct.
No new general Client API, producer registry or Builder-construction SPI is proposed. Any generated linkage may name
only approved Schema/public/runtime.generated types, following the implemented boundary discussed in
[ADR 0015](../adr/0015-generated-schema-runtime-linkage.md); that ADR's overall status remains Proposed.

Establish **one authoritative compiled producer fact owned by the child capability**. It must permit exact resolution of
the compiler-validated source/projection and eligible generated operation, with optional producer documentary facts.
Resolve this fact together with the existing owned-Map relationship contract, which already identifies the child type
and ordinary key semantics. Reuse public signature/type information and existing key facts wherever sufficient.
Do not duplicate the producer description across consuming parents. A runtime Entry may hold the resolved child
capability for execution/projection without requiring another generated parent association.

The fixed parameter roles follow from the closed two-String signature: key at 0, payload at 1. Derive them rather than
transporting indexes unless a concrete existing linkage requirement demonstrates that transport is necessary. Additional
parent association or completeness facts likewise require a demonstrated correctness or linkage need. Do not prescribe
paired records, zero/one counts or another metadata layout in advance. K1 must establish the smallest sufficient
representation through source-free executable and corruption evidence, including ambiguity rejection and detection of
incomplete/inconsistent new contracts in supported configurations. Source-visible producer validation remains compiler
authority; separately compiled API and parent Schema cannot rely on AST node metadata surviving in memory.

### Artifact compatibility

Use the established [#1129 matched-artifact policy](issue-1129-struct-scalar-alternatives.md#metadata-and-compatibility-proposal):

| Artifact condition | Required result |
| --- | --- |
| Historical body-only Schema with new readers | Retain existing supported body input, selection, schema and failure behavior; add no retroactive producer-completeness requirement. No compact producer is inferred. |
| Incomplete or inconsistent new producer contract with new readers | Fail closed with actionable recompile/upgrade guidance; do not silently publish a weaker body-only schema for an intended but incomplete new capability. |
| Matched new compiler/runtime/plugin artifacts and complete participating contracts | Support the complete compact-producer contract for both runtime and schema, including separately compiled API/schema layers. |
| New producer-aware Schema with old runtime/projector artifacts | Unsupported. Old readers may retain body-only interpretation; no rejection guarantee or mandatory old-reader rejection demonstration applies. Require matched artifacts in documentation. |

Do not introduce redundant metadata, protocol bumps, runtime-floor negotiation, compatibility decoders or additional
generated machinery solely to force rejection by unsupported old readers. Retain **protocol 1** unless executable
evidence demonstrates a concrete correctness problem within a supported configuration. Return such a conflict to Hive
before broadening the protocol. Compiler provenance does not negotiate a minimum runtime. Unsupported combinations
must be documented honestly; their behavior is not a qualification gate for this feature.

### Invoke, validate, then attach

Resolve/check reachable static contract integrity before execution, without initializing Schema code. Per reached Map
entry, preserve exact String keys and cycle fences. Body values keep the existing Domain/MAP_VALUE and body reuse path.
Exact String values with a complete eligible producer fact invoke one exact generated operation with outer key then
payload. For unsupported kinds, or a String without an eligible fact, reject at that entry without trying another route.

Check result type, active ordinary session, mutability/ownership eligibility and key equality before ordinary attachment.
No result-key repair, completed-Model import, existing-child merge, callback replay or nested root lifecycle is allowed.
The producer may already have allocated/configured a fresh Builder and run callbacks before failure; keep that ordinary
behavior. Parent attachment occurs only after successful production and identity checking. Any guard/ownership failure
must preserve the existing entry before insertion; K0/K2 distinguish this from later lifecycle failure after successful
attachment, which retains ordinary partial-state semantics. Do not wrap the whole document in a transaction.

Report source label, escaped entry pointer (for example `/secretEnv/a~1b~0c`), external relationship and exact producer
identity, preserving the original cause. Supplier-specific malformed `role#entry` is checked by the fixture producer,
not framework grammar code. Missing required child fields fail through ordinary completed-Model validation; no automatic
raw presence rule. Later lifecycle errors keep ordinary attribution rather than a fabricated last-leaf pointer.

### Project a truthful value union

Use the same immutable compact fact in JsonSchemaProjection. Put the existing keyless body and `type: string` under
`additionalProperties.anyOf`; no unrelated scalar/null/array alternatives. Body identity remains forbidden even when
equal to the outer key. Producer Javadoc/Struct.Examples may describe only the String branch using inert compiler
transport; ordinary field prose/deprecation/examples stay at the Map use site. Do not infer regex/minLength/requiredness
from storage fields, runtime Required, arbitrary parser code or producer parameter constraints. Producer prose is not
a grammar assertion. General parameter-constraint transport remains future work even though #1129 has qualified sites.

Generate without executing constructors, factories, initializers, defaults, callbacks or validators. Validate actual
emitted Draft 2020-12 output independently; syntax/schema validity cannot promise producer or lifecycle success.
Retain deterministic output, consumer classpath tracking and all-or-nothing output replacement on contract failure.

## Tracer bullets and reasoned commit boundaries

K0–K3 are logical reasoning and qualification stages, not mandatory separate PRs. Implementation requires explicit Hive
assignment, which may cover multiple stages. K0 was the initial hard proof gate and is now satisfied. Hive may combine
K1 and K2 into one behavioral delivery with distinct reviewable commits to reduce intermediate qualification and
documentation overhead. Do not publish an otherwise unusable public annotation solely to meet a stage boundary.
Keep green tests with the code they justify; no failing-contract commit, speculative PendingFeature,
private adopter fixture or new fixture framework is needed. New executable classes end in Test and carry `@Issue('1033')`.
Retain existing Spock/shared-fixture seams; use `src/test/scenarios` only if an actual scenario adds coverage beyond them.
Extend one neutral fixture and artifact matrix across K0–K3; later slices add missing consumer dimensions to that shared
work. Size the slices as incremental development and qualification of this fixture.
Apply required checks and documentation gates at actual publication boundaries. Reuse earlier results only where
repository policy permits; repeat specialized qualification for a concrete change, failure or unresolved concern.

### K0 — neutral ordinary parity and failed-replacement research result

**Satisfied evidence gate.** Production behavior and Struct admission remain unchanged. The complete, deliberately
research-only characterization is preserved at
[`d67e99d20015e4756ecab75520ae8117ceefc50a`](https://github.com/klum-dsl/klum-ast/commit/d67e99d20015e4756ecab75520ae8117ceefc50a)
in `KeyedProducerCharacterizationTest`; it remains retrievable from the reviewed PR #1146 history rather than a
permanent member of the final suite. It used a neutral child-local two-String factory and ordinary generated parent
calls at base `8029c6b9fc538a89b219271c900c66be914dce76`. The original executable implementation and its recorded
qualification remain available through [PR #1146](https://github.com/klum-dsl/klum-ast/pull/1146).

The ordinary reference behavior matched the accepted compact-input target. body→body and compact→body reuse the
attached Builder; body→compact and compact→compact allocate and attach a replacement. Before a producer returns, a
failure leaves the prior entry and Builder attached and retains earlier entries/order. Allocations and callbacks already
reached by that attempted producer are not rolled back. If that failure is caught, the retained child still completes its
ordinary owner/default/PostTree/materialization/validation lifecycle. This is intentionally different from partial body
reconfiguration, which reuses and can mutate the attached child before throwing, and from late completed-Model
validation, where a successfully returned replacement has already attached before validation records the failure.

The 25 characterization cases passed in the focused Groovy 3 run and in the affected module's Groovy 3/4/5 suites:
3,565 baseline tests with 16 existing skips, and 3,569 tests with 15 existing skips in each compatibility lane, with no
failures or errors. `licenseTest` and `verifyTestLaneIsolation` also passed. These results qualify the retained research
revision, not this later documentation-only removal.

The full matrix is not itself durable regression coverage. K1 must retain compiler-contract authority, invalid/ambiguous
declaration rejection and compatible-artifact facts; K2 must retain compact Struct parity for the four overlays,
pre-return failed replacement/earlier-entry preservation, and Struct-specific attachment/key/session guards. Existing
ordinary converter, ownership, lifecycle and late-validation tests—including
`BuilderRelationshipHelpersDocumentaryTest`, `OwnerProvidedDefaultsRuntimeTest`,
`RelationshipConstraintContainersTest` and `BuilderInputResultProjectionTest`—continue to cover their independent
framework contracts. No additional standalone ordinary-construction regression has been identified from K0.

### K1 — explicit source and binary producer authority, retaining rejection

Dependency: successful K0. Size: **main implementation work**, concentrated on exact generated authority and binary reuse.

1. Form a reviewable producer-contract commit: annotation/Javadoc, exact source validation, generated unattached typed
   operation, the smallest sufficient authoritative child fact, reader validation and focused compiler/bytecode tests
   together. Invalid signatures/roles/returns and competing opt-ins reject; unmarked helpers and ordinary Groovy routes
   retain behavior. Derive fixed roles and reuse existing facts; new metadata needs executable justification.
2. Form a reviewable resolution commit: compile parent Maps against same-compilation and separate child/API JAR facts,
   resolve the existing relationship/type/key facts with the authoritative child capability in the shared immutable
   result, and include source-free integrity/negative artifact tests. Demonstrate whether any additional parent fact
   is necessary before adding it. Compact input remains rejected until the K2 code is present; this logical checkpoint
   need not be published independently of K2.

Acceptance: inspect facts with throwing static initializers; no body invocation. Confirm independent source-free child
then parent compilation and two parents reusing one child capability without duplicated producer records. Validate the
fixed two-String roles without separately transported indexes unless justified by an existing linkage requirement.
Corrupt the selected representation's required facts/descriptors and referenced relationship/type/key facts, strip
required records/resources and duplicate marks; supported new readers must reject incomplete/inconsistent contracts.
Exercise opaque/unmatched producer dependencies with actionable guidance, without asserting old-reader rejection.
Exercise inherited ordinary key and parent field associations without authorizing unqualified producer overrides.
Demonstrate new no-producer and retained historical body-only controls under new readers. Qualify complete compact input
with matched new artifacts; document new producer-aware Schemas on old readers as unsupported. Return a concrete
protocol-1 correctness conflict in a supported configuration to Hive before broadening the protocol. No new constraint
transport or #957 repair is hidden in this step. If an independent binary-body defect blocks the bounded fixture, return
it as a separate owner conflict rather than treating #957's whole scope as assigned.

### K2 — one vertical runtime/schema increment

Dependency: K1 exact authority and artifact gate. Size: **bounded extension** of existing entry execution and projection.

1. Commit reached compact execution, pre-attachment result/key validation and body-or-String schema generation together
   with integration/projector tests. This keeps runtime and schema on one admitted fact and prevents a schema-only union
   or undocumented wider runtime language. Both source and binary producer facts must work in this increment.
2. Commit the complete neutral documentary/edge matrix and corresponding current user guidance, migration links and
   unreleased CHANGES entry before any behavioral PR is published. Keep behavioral fixes with their tests if the matrix
   exposes defects; distinguish implemented grammar from pending K3 qualification in every delivery claim.

Acceptance: both ordinary Create.FromStruct overload families and active applyStruct, mixed/empty/omitted entries,
literal empty/punctuated/Unicode keys under ordinary key rules, equal/conflicting inner key rejection, all four overlays
and failed replacement with prior entries retained/later entries unexecuted. Test wrong/absent returned key, null,
completed/sealed/foreign-session/already-owned result and incorrect concrete type before insertion. Preserve mutation/
same-thread guards and qualified default/owner/lifecycle/validation order against ordinary controls.

Reject Number/Boolean/null/List/GString/CharSequence/object payloads; non-String keys, keyMapping, raw/wildcard/generic/
abstract Map targets, Lists/Sets, direct keyed child and polymorphic aliases gain no compact admission. Unmarked/ambiguous/
opaque producers reject; exact invocation never retries after a producer exception. Cover malformed supplier strings and
escaped source pointer/cause. Run compact negative controls for Template.FromStruct and definition/capture/replay, including
attempted applyStruct bypass; retain body-only Template/default/copy controls without delivering deferred shorthand.

The independent schema oracle must consume actual generated artifacts for matched source/binary/no-producer fixtures:
accept body/String/mixed values, reject unsupported kinds/inner identity, preserve outer metadata and body Required
semantics, and prove storage constraints do not enter String. A malformed supplier String may be structurally schema-valid
and fail the producer: make this expected distinction executable. Test inert producer prose/examples, no code execution,
failed-output retention and deterministic regeneration.

### K3 — packaged qualification and honest delivery documentation

Dependency: K2. Size: **incremental qualification** using the fixtures and artifact matrix established in K1/K2.

1. Extend packaged qualification: use the existing artifact-consumer pattern for Java, CompileStatic Groovy
   and dynamic Groovy G3/G4/G5 clients; child/API → parent Schema → consumer builds with only JARs and no sources, mirrors,
   Javadocs, compiler or plugin on application classpaths. Generate and validate schemas from those same JARs. Retain
   historical body-only binaries on new readers, complete matched new producers, and incomplete/inconsistent new
   producer artifacts as distinct controls. Reuse K1/K2 coverage and add missing artifact/consumer dimensions; old-reader
   rejection of new producer-aware Schemas is not required.
2. Commit final evidence, migration/navigation/release-note reconciliation after the contract matrix passes. Include
   exact SHAs, artifact hashes, commands/results, hosted checks/Sonar and remaining external-adoption limits.

G4 and G5 must launch the same built Schema/consumer JARs on classpath and module path with actual descriptors and
ordinary approved opens only. No add-exports/add-opens/add-reads/patch flags, internal helper promotion or compiler runtime
dependency. Inspect generated call sites for exact linkage and no runtime.internal references; retain #1137 ordinary
setter/converter controls rather than repairing unrelated sites. G3 stays classpath-only under ADR 0014.

Bounded compatibility coverage: retain generated callable signatures and historical body-only runtime behavior; prove
new producer contracts require matched supported artifacts and recompiled producer/API and participating parent Schema
hierarchies (including inherited declarations). Refresh source mirrors for IDEs without packaging them. Runtime-only
replacement cannot add facts absent from old Schema bytecode. New producer-aware Schemas on old runtime/projector
artifacts are unsupported under the compatibility table above. No historical stream, mixed-toolchain adaptation, global
runtime-floor system, arbitrary helper projection or broad #957 closure is promised. Test same-version completed-Model
serialization after compact construction; the new feature serializes no Builder/input execution state. Existing body
Template serialization remains a regression control, not compact Template delivery.

K3 supplies a neutral adopter-shaped acceptance result; actual Supplier/ScHelm migration and private model qualification
remain consumer-owned. Record whether downstream acceptance was obtained or remains external; never relabel a KlumAST
fixture pass as private adopter delivery. Hive reconciles #1033's separate keyed criteria and retained unkeyed F1 work.

## Validation and documentation obligations

K0's recorded G3/G4/G5 evidence above is the immutable ordinary reference; do not rerun it merely to revise this plan.
K1/K2 change
compiler/generated/shared contracts: focused compiler/runtime/projector/consumer regressions, affected module suites,
both compatibility lanes and applicable binary/JPMS/TestKit tests are required. Before feature publication, run standard
root `./gradlew check` and applicable artifact/module/schema-oracle checks; shared-contract work falls in the full-check
tier. Apply these gates to the actual delivery selected by Hive, including a combined K1/K2 PR; preserve distinct
reviewable commits without mandating intermediate publication or repeating specialized runs without a concrete reason.
Hosted CI and Sonar must be inspected on the actual final PR revision. Fix reliability/security findings; address
maintainability findings or explain scoped suppressions. Focused/local success is not full hosted qualification.

Typical commands after test classes exist (names below are planned, not runnable tests in this docs PR):

```shell
./gradlew :klum-ast:test --tests '*StructuredKeyedProducerTest'
./gradlew :klum-ast:groovy4Tests :klum-ast:groovy5Tests
./gradlew :klum-ast-gradle-plugin:test --tests '*StructuredKeyedProducerConsumerTest'
./gradlew check
```

The implementation must include `StructuredKeyedProducerDocumentaryTest` (class tag `documentary`, `@Issue('1033')`),
with a readable child-local producer/mixed-value happy path and reciprocal `@See` link to a stable section in
`docs/user/Structured-Input.md`. Seed it from the ADR example; the fixture may add Required, Owner/default and event
observations in focused tests. User docs must name the documentary feature immediately before its example. Later tracker
reconciliation must link the actual test/feature, ADR and user section from #1033; no tracker update is performed now.

Alongside K2/K3 implementation, update `docs/user/Structured-Input.md`, `docs/user/Json-Schema.md`, relevant ordinary
converter guidance in `docs/user/Converters.md`, and `docs/user/Builder-First-Migration.md` as needed. Explain replacement
versus reuse, partial failure, compiler/runtime/plugin alignment, old/opaque recompilation guidance, Template exclusions
and schema's grammar limits. Add migration guidance/navigation in `docs/user/Migration.md`; if pages are added/renamed,
update `docs/user/_Sidebar.md`. Put the user-visible change in the next unreleased `CHANGES.md` section, without assigning
4.3 merely from candidacy. Update annotation Javadoc, ADR/plan implementation status and PR summary as evidence changes.
Do not add current guidance to historical wiki or claim output/YAML parity.

For this docs-only plan: self Standards and Specification review without subagents, `git diff --check`, then the
repository's exact-revision architecture Markdown/link check after committing:

```shell
node .github/scripts/pr-qualification.cjs local origin/master HEAD
```

Groovy lanes are omitted because no compilation/test/runtime input changes. This check establishes documentation
qualification only; final-head hosted checks remain separate. A draft PR's tracker impact is Related: #1033, no issue
state/body/comment/label/milestone/dependency changes and no release acceptance. Historic issue-curation checkpoints
remain dated; this plan neither declares the candidate delivered nor changes a release gate.

## Requirement mapping, risks and release horizon

| Requirement / issue | Slice and decisive acceptance |
| --- | --- |
| #1033 separate keyed ownership, unkeyed F1 unchanged | ADR boundary; K0 immutable ordinary research evidence and K2 rejection controls for direct/unkeyed extensions. |
| Annotation/fixed roles/exact projection, no inference | K1 smallest sufficient child-owned fact, derived 0/1 roles, existing relationship/key reuse, justified additions only, and exact descriptor/ambiguity corruption tests. |
| Matching source/binary artifacts and separate API/schema | K1 independent child/parent compile and new-reader integrity; K3 matched Java/static/dynamic JAR consumers, historical body-only/new-reader controls and incomplete-new-contract failures. Old readers with new producer-aware Schemas remain unsupported. |
| Actual key before attachment and ordinary ownership/lifecycle | K0 reference events; K2 result/key/session guard tests and observed attached identity before insertion. |
| Four overlays and failed replacement/partial effects | K0 immutable ordinary reference; K2 Struct parity matrix, original cause/source/pointer and earlier/later operation assertions. |
| FromStruct/applyStruct only, Template deferral | K2 both positive entry points and negative compact definition/capture/replay/bypass controls; K3 body Template regressions. |
| Shared body/String schema fact, branch prose/no storage constraints | K2 real generated-schema oracle and no-execution tests; K3 same-JAR TestKit generation/integrity/output controls. |
| Documentary/user/migration/CHANGES/quality qualification | K2 executable example/current docs; K3 reciprocal tracker handoff, final docs/evidence and required hosted checks/Sonar. |
| #952 / #957 / #1085 | Grammar coordination / binary-body boundary / active-child FromStruct projection remain separate. Existing With-based producer needs no new FromStruct helper projection; do not add dependencies by adjacency. |
| #1129 / #1132 | Apply #1129's matched-artifact compatibility policy; preserve separate scalar-alternative/raw-tree admission boundaries, with no new parameter-fact reuse, raw Object escape or merging of families. |
| #981 / #971 | C1 selected scalar constraints and future executable enforcement remain separate; no new parameter-constraint transport, supplier regex guarantee or automatic enforcement. |
| #1113 / #1114 / #1137 | Output/reconstruction and YAML outside scope; #1137 closed repair retained as current-base JPMS regression coverage. |

Risks are moderate and concentrated: the exact pre-attachment generated operation, source-to-binary completeness,
new-reader integrity for new producer contracts, callback effects during failed production, Template guard coverage and
separate module linkage. The architecture map contains old package examples, so implementation must follow actual
owning source.
K0 supplied the first stop condition and found no contradiction; K1 encoding/artifact contradictions and unsupported
projection/linkage are further evidence gates. Report a concrete conflict to Hive instead of broadening grammar,
exporting internals or weakening contract completeness. No known product decision is reopened by this plan; wire/member
details remain engineering choices constrained by those gates, not delivered facts.

Provisional total: **roughly 2–4 focused engineering days**, excluding hosted queue time, review and consumer coordination,
assuming the now-satisfied K0 evidence and the bounded generated operation/contract fit the existing seams. This is an
unmeasured planning estimate; reassess at K1. The range assumes shared fixture/matrix development and incremental
qualification, retaining all required checks. Artifact/linkage conflicts require reassessment and, where the accepted
contract conflicts, a maintainer decision before continuing.
Source-only admission is not the accepted final v1; both artifact routes and the full gate
matrix are required. Stage completion, an open PR, merge, release qualification and downstream adoption
must be reported separately. **4.3 QoL candidate** is defensible given immediate reuse value, viable workarounds and
cross-module cost; it is not a quick win, release blocker, assigned milestone or shipment commitment.
