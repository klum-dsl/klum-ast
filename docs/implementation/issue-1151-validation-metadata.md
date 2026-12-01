# #1151 implementation plan: stored validation metadata

Status: **V1 result context, V2 core origins and V3 provider-known Bean facts implemented locally following separate maintainer approval; V4 remains a future slice**.
V1 exposes `KlumValidationResult.getModelType(): Optional<Class<?>>` and
`getOwningRelationship(): Optional<KlumSchemaRelationship>`. Lifecycle capture uses an internal result subtype, retaining
only serializable Model Class and declaration facts; the relationship read view is resolved on demand.
V2 adds `KlumValidationIssue.getOrigins(): Set<KlumValidationOrigin>` and an additive six-argument issue constructor.
Origins have a Kind and Optional declaring Class/member, relationship annotation Class, or reporter target selection.
Typed field/method factories snapshot declaration facts without retaining reflection handles. The legacy constructor
contributes `UNAVAILABLE`. Comparator-equivalent acceptance merges distinct values into the first representative;
`getIssues()` and `getOrigins()` are unmodifiable live views. Each issue belongs to one result by Javadoc contract.
These two deliberate legacy-use restrictions were approved on 2026-11-30; see the ADR insertion refinement.
V3 adds `Kind.BEAN_CONSTRAINT` and `beanConstraint(Class<? extends Annotation>, String, String)` on the existing
immutable origin, with Optional `getBeanConstraintType()`, `getViolationMessageTemplate()` and
`getDescriptorMessageTemplate()` readers. All three provider facts are required by the factory; non-Bean origins expose
empty readers. It stores only Class/String values and reuses V2 aggregation. Declaring Class/member remain absent.
V3 captures facts in the existing adapter mapping pass; no second validation or result-owner change occurs.
V4 names, producer seams and encoding choices below remain proposals; this document does not authorize later implementation. The [ADR 0006 extension](../adr/0006-completed-object-support.md#stored-validation-metadata-extension--1151)
is the decision source. Related [#1151](https://github.com/klum-dsl/klum-ast/issues/1151); future delivery uses `Related #1151`,
without automatic closure. There is no 4.3 release commitment.

Source inspection base: `860cf0a2d6608a460521b11f2c9befbd43d369a5`, verified against live master on 2026-11-29.
This plan supersedes the exploratory alternatives with the approved contract. V2 starts at verified V1 merge/master
`42576f2719715ba9db32895836f4e9cc87aa0e3e`. The insertion preflight compiled actual result/issue sources with Java 17 and
confirmed comparator/equals divergence, first-representative retention, mutable insertion bypass, cross-result shared
identity and same-version serialization. The maintainer then accepted read-only collection access and documented
single-result issue ownership. This records local implementation; publication and later-slice qualification remain separate.

## Current behavior and source seams

Paths below are relative to the repository root. The existing result model is in `klum-ast-runtime`, package
`com.blackbuild.klum.ast.runtime.validation`; the optional Bean producer is in `klum-ast-bean-validation`.

| Source seam | Current behavior and bounded change |
| --- | --- |
| `KlumValidationResult`, `KlumValidationIssue` | Serializable public types with legacy constructors. TreeSet comparison uses breadcrumb, level, member and message; equality additionally uses exception. Add supplemental context/origin readers and merge contributing origins on comparator equivalence, preserving the first representative and legacy diagnostics; direct collection mutation is now unsupported. |
| `internal/InternalKlumObjectSupport.getOrCreateValidationResult`, `InternalKlumBuilder.ModelState`, `KlumModelProxy` | Results can start on Builders and transfer through metadata. Finalize completed Model context at the existing transfer/validation boundary, including early-only findings. Never persist the Builder runtime class as completed type. |
| `KlumObjectSupport.Validation`, `internal/validation/SingleObjectValidationHandler` | Reads and verification consume stored results; SPI execution is memoized per Model/validator class. Context/origins must survive beyond callbacks, not require an observer during validation or change these execution rules. |
| `KlumSchemaRelationship`, `internal/SchemaRelationshipDeclaration` | Incoming owning declaration already has Class/member identity independently of Owner values and occurrences. Snapshot authoritative facts under ADR 0027; preserve missing authority, original LINK target declarations and copy semantics. The public relationship facade is not itself Serializable. |
| `internal/validation/KlumFieldAnnotationsValidator`, `KlumLayeredAnnotationsValidator` | Hold actual Fields while visiting declaring layers. Field/closure failures can retain the declaration. Relationship constraints also know their annotation/rule and report under the source owner Model, including LINK constraints. Incoming owner declaration and failing source field remain separate facts. |
| `KlumMethodAnnotationsValidator`, `KlumInnerClassValidator` | Hold discovered Methods but invoke dynamically by name. Retain annotated rule declaration, not a claim about the executed override. Inner rules can declare on validation classes; do not relabel these as Schema fields. |
| `KlumValidationReporter`, `internal/process/PhaseDriver.Context`, `EarlyValidationPhase` | Reporter knows explicit/current target and free-form/default member text; context lacks a declaration handle. Reports stay explicit. Early built-ins may hold a Builder storage Field via `internal/layer3/ClusterModel.getField`, not the original Schema Field. Keep declaration absent unless authoritative mapping is separately established. |
| `validation/bean/internal/JSR380Validator` in the Bean module | Reads descriptor payload for severity, then retains only property-path String and interpolated message. Capture provider-known constraint/template facts during that same execution, without parsing paths or moving a cascaded finding to a fabricated leaf result. |

Existing test seams to extend are `KlumValidationResultTest` in runtime; `ValidationDocumentaryTest`,
`KlumValidationReporterTest`, `LifecycleParticipantValidationDocumentaryTest`, `OwningSchemaRelationshipTest` and completed
Object support tests in the compiler module; `TransformedBeanValidationTest` and `RelationshipConstraintBeanValidationTest`
in the Bean module. These were inspected, not executed for this design.

## Proposed representation and remaining implementation choices

Use framework-created read-only values in the existing exported runtime validation package. A result context can carry a
concrete Model Class and optional incoming Class/member identity; an issue can expose contributing origins with optional
declaration/target facts. Class identity, including classloader identity, is the proposed representation consistent with
ADR 0027. Prefer reusing its relationship read view rather than making it a universal member descriptor. A small separate
field/method identity may describe actual issue declarations. No generated Builder/Factory method is planned.

A useful consumer case is a stored result for concrete `SpecialWorker`, incoming declaration `Supplier#workers` and failing
inherited field `WorkerBase#orphanCleanupCron`. Those are independently known facts, not a reconstructed ownership chain.
The consumer can label this immediate context without reading a Model value or parsing any message. Missing incoming
metadata remains unknown. Explicit reports with member `orphanCleanupCron` must still be labelled explicit reports.

For Bean facts, V3 uses a JDK-only snapshot of constraint annotation type and separately named violation and descriptor
message templates. Jakarta Validation 3.0.2 provides both; custom violation templates may differ from descriptor defaults.
Its standard descriptor supplies no universal Java declaring-member handle. Keep declaration absent when unavailable,
including ambiguous inherited/getter/composed/repeated cases. Do not retain a live descriptor/violation, annotation proxy,
invalid value, root/leaf object, arbitrary attributes or provider-specific unwrapping handle. Do not synthesize exceptions.
The concrete factory and reader names are listed above.

Before the first implementation slice, review the exact reader signatures and additive producer factory/overload against
Java/static Groovy consumers. Preserve old constructors and the `InstanceValidator` SPI without new abstract methods.
V2 represents unknown contributions with a distinct UNAVAILABLE origin and deduplicates immutable known origin values.
Read-only live views and single-result ownership settle how insertion aggregates facts while retaining the first issue object/legacy fields. Do not equate a count of contributions
with unique constraint occurrences or silently discard a known origin. Metadata stays outside legacy comparison,
equality/hashCode, rendering and suppression semantics. These are implementation choices within the approved contract;
return any conflict with its preservation requirements to Hive before expanding scope.

Persist small nullable serializable records and create Optional readers on access; do not serialize Optional, reflection
Field/Method, the public relationship facade or construction state. Audit computed serialVersionUID changes. Qualification
is same-version only with compatible available Schema definitions, not historical streams or Schema evolution. No Jackson
wire metadata, new Jakarta dependency in runtime, broad JPMS export/open or public Template inspection is proposed.

## Separately reviewable slices

Each slice is a vertical change with its meaningful tests in the same reasoned commit. Keep publication separate from
execution; later authorization and normal checks remain required. Do not add pending tests in this documentation task.

### V1 — Stored result context and reader contract

Implement the approved reader shape and context capture through the existing early-result transfer/completed validation
seams. Retain only the immediate authoritative incoming declaration. Commit context, transfer and focused tests together;
include proposed producer API signatures only after their review.

Acceptance: nested and inherited fields distinguish concrete Model and declaring Schema; list/map entries share the
containing declaration without key/index. No/multiple Owner values do not change it. Roots, copied aliases without claims
and legacy manually constructed results have honest absence. Early-only reporter findings retain final Model context
after lifecycle completion. LINK attachment never substitutes the importing field for the target's original declaration.
Reading a saved result after capture is sufficient; no observer or live session is needed.

### V2 — Core origins and comparator-equivalent contributions

Capture field, relationship-constraint and discovered method-rule declarations at their producers. Preserve explicit
report identity and unavailable/custom controls. Aggregate known contributions without comparator changes, keeping visible
issue count/order/message and the first representative/cause. Commit insertion semantics and producer coverage together
so no intermediate release silently attributes only the first of several known origins.

Acceptance: field truth/closure failures, inherited rule, validation-class rule, and overridden method confirm declaration
identity with unchanged dispatch counts. Relationship constraints stay on their source owner's result, including LINK;
source failing field is distinct from that Model's incoming relationship. Explicit current/other target and arbitrary
`issueAt` text do not become annotation failures. Early Builder Fields never appear as declaring Schema types. Old custom
SPI constructor use yields unavailable/custom origin. Equal legacy findings with distinct known origins, duplicates and
known-plus-unknown contributions exercise the reviewed encoding; order, first issue/cause, suppression and level stay intact.

### V3 — Provider-known Bean constraint facts

Implemented locally on the existing immutable origin, using the three readers and typed factory listed above. The
optional adapter snapshots `descriptor.getAnnotation().annotationType()`, `violation.getMessageTemplate()` and
`descriptor.getMessageTemplate()` in its existing mapping pass. No provider path is interpreted. Payload severity,
interpolated message, null exception and result insertion remain unchanged. `KlumValidationOrigin` retains its explicit
`serialVersionUID = 1L`; issue/result serialized fields are unchanged. Qualification remains same-version only.

Regression coverage extends existing Bean fixtures for ordinary/inherited, class, cascaded container, repeated/composed
constraints and custom violation templates; the runtime fixture protects distinct/duplicate contributions, suppression,
first representative/cause and same-version serialization. Existing Java/static/dynamic Groovy JAR and named-module
reader probes exercise the additive JDK-only public surface. These are V3 controls, not the V4 adopter integration bundle.

Acceptance: ordinary and inherited property constraints, class constraints, cascaded/container violations, multiple and
composed/repeated constraints, and a custom violation message template. Assert known annotation/template facts, including
violation/descriptor differences, while unknown declaration/constraint occurrence remains absent. Do not parse provider
paths, infer a Schema field or replace result-owner context with a leaf type. Include unavailable/custom controls and
comparator collisions between Bean origins. Original message/exception access remains compatible.

### V4 — Consumer, persistence and documentation qualification

Qualify the combined contract, then align future user guidance in one final coherent commit, or separate consumer and
user-documentation commits if that makes review clearer. No broader domain or failure framework is part of this slice.

Actual adopter control: a ScHelm-shaped CLI/importer captures the normal validation exception/results, then reads the
stored result after capture ends and renders immediate declaration context and origin without parsing `getMessage()` or
construction/provider paths. Use Java first, then static/dynamic Groovy; final public names must be reviewed before turning
this scenario into a documentary example. Explicit-report and absent/custom controls must prevent annotation attribution.
No full ownership chain or output/disclosure policy is supplied by this feature.

Qualification: Java 17 and separately compiled static/dynamic Groovy 3/4/5 consumers assert exact Class/member facts,
including inheritance and classloader identity. Exercise applicable Groovy 4/5 JPMS named modules without new broad opens.
Same-version Model/result/issue serialization retains context, contributions and first exception/cause without live
Builder/provider objects. Stored read/verify repetitions preserve result/issue identity, validator counters, severity and
suppression. Clean and absent result controls preserve existing support semantics; Templates remain rejected.

Future documentation belongs in `docs/user/Validation.md` with relevant navigation in `docs/user/Completed-Object-Support.md`
and `docs/user/Builder-First-Migration.md`; update `CHANGES.md` only for delivered behavior. Include unavailable/custom and
explicit-report examples, one-edge ownership limits and same-version persistence limits. New executable classes use `Test`
names and `@Issue("1151")`; mark documentary examples with `@Tag("documentary")` and `@See` linked to the user guide.
The feature issue and guide must reference the final documentary example. Keep linked issue acceptance and Sonar findings
synchronized during authorized delivery, without automatic issue closure.

## Validation and requirement map

For future executable work, start with focused Groovy 3 tests, then affected runtime/compiler/Bean suites and Groovy 4/5.
This is a shared public cross-module contract: root `check` plus applicable binary/API and JPMS consumer checks is the
minimum before publication under the testing risk matrix. Preserve normal baseline coverage and hosted Sonar; focused
success is not whole-product qualification. Reassess inputs and O1 overlap at integration. Local evidence does not establish hosted qualification or delivery.

| Accepted requirement | Slice |
| --- | --- |
| Concrete completed Model versus declaring member; immediate known incoming relationship; stored lifetime | V1, V4 |
| Field/method/explicit/Bean/unavailable origin independent of optional declaration/target | V2, V3, V4 |
| Annotated declaration identity with unchanged method dispatch | V2 |
| Comparator-equivalent count/order/message and first representative/cause, with known contributors retained | V2, V3, V4 |
| Provider constraint/template facts with honest absence and no path parsing | V3 |
| Legacy constructors/access, severity, suppression, memoization, serialization and consumer compatibility | V1–V4 |
| Useful ScHelm-shaped consumer without parsing or Model value inspection; future user documentation | V4 |

[#1115](https://github.com/klum-dsl/klum-ast/issues/1115) Schema requirements and
[#1152](https://github.com/klum-dsl/klum-ast/issues/1152) construction/conversion failures remain separate, not prerequisites.
No occurrence tracking, path reconstruction, second validation, general diagnostic framework, lifecycle-provenance
expansion or disclosure policy is authorized. New evidence requiring those capabilities returns to Hive.
