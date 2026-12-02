# Completed DSL Object support facade

Date: 2026-07-14

Status: Accepted

Tracking issue: [#390 — Stable Entry object for internal methods](https://github.com/klum-dsl/klum-ast/issues/390)

Implementation status: OS-1 construction-path and structure support is implemented in [#435](https://github.com/klum-dsl/klum-ast/issues/435).
OS-2 validation support and companion lockdown are implemented. OS-3 construction-path terminology and compatibility
closure are implemented. See the [implementation plan](../implementation/adr-0006-completed-object-support.md).
The #1151 stored-validation metadata extension below has an accepted semantic contract. V1 implements stored result
context through `KlumValidationResult.getModelType()` and `getOwningRelationship()`. V2 implements distinct core origins
through `KlumValidationIssue.getOrigins()` with read-only collections and documented single-result issue ownership.
V3 implements provider-known Bean facts on the existing immutable origin through `Kind.BEAN_CONSTRAINT`,
`beanConstraint(Class<? extends Annotation>, String, String)` and Optional readers `getBeanConstraintType()`,
`getViolationMessageTemplate()` and `getDescriptorMessageTemplate()`. Declaring member/occurrence remain unknown;
the adapter captures only Class/String values in its existing mapping pass. V4 exercises the combined contract in the
packaged Java and Groovy consumer fixture after capture. See the [#1151 slice plan](../implementation/issue-1151-validation-metadata.md).

Parent decision: [ADR 0003 — Builder-first materialization of DSL Objects](0003-builder-first-materialization.md)

## Context

Completed DSL Objects need supported access to construction paths, validation, and composition structure without exposing their
internal companion. `KlumModelProxy` currently contains raw technical metadata and mutable implementation operations. Its
name also implies a whole root model even though the entry operation can sensibly target any completed DSL Object subtree.

The primary consumer is Java code. A Groovy-property-only facade or a bag of static helpers would make the supported
boundary harder to discover and would keep internal companion state effectively public.

## Decision

Provide the Java-first facade `KlumObjectSupport<T>.of(T dslObject)`. It accepts any completed DSL Object, including a
subtree. The facade stores only the target object. The object's generated private field retains the companion, so the facade
has a de facto transitive reference but does not expose, serialize, or cache the companion separately.

The direct facade operations are:

```text
getObject()
getConstructionPath()
getModelPath()
getStructure()
getValidation()
```

`getConstructionPath()` is the immutable DSL invocation path through which an object was constructed, while
`getModelPath()` is its structural location in owned composition. A traversal path is contextual traversal output; an import
source and validation location are separate diagnostics. These direct methods do not promise provenance or lineage: a
richer generation/event record remains #402 work.

`getConstructionPath()` is the sole public construction-string getter on the facade; it has no breadcrumb alias.
`BreadcrumbCollector` remains internal generated/runtime terminology. Existing exception and helper descriptors retain
their current JVM names under their separate compatibility policy.

`getStructure()` returns the public nested helper `KlumObjectSupport.Structure<T>`. Its contract is composition-only and
cycle-safe: direct owners and optional single owner, owner hierarchy/ancestors, typed visit and find-all operations, and
relative structural paths. Its public traversal surface is `visit(Class<R>, BiConsumer<String,R>)` and typed `findAll`;
the four-argument `ModelVisitor` remains an internal traversal implementation detail. Client examples use explicit Java access such as
`support.getStructure().getDirectOwners()`. Existing `StructureUtil` methods may delegate and be deprecated; internal
Builder traversal remains separate.

`getValidation()` returns a helper that reads stored completed-model validation only. `getResult()` returns the target's
result; `getSubtreeResults()` returns the target's result together with results from its owned subtree. `verify()` /
`verify(level)` inspect those results and throw as appropriate. These operations never rerun validators and never mutate
lifecycle issue state.

`KlumModelProxy` is strictly internal. Raw metadata read/write is removed from the supported surface as an intentional 4.0
break because arbitrary keys and serializable values create an unsafe extension protocol. Needed features must later expose
explicit operations behind a designed plugin mechanism; speculative `extension(Class<?>)` is not part of this ADR.

The facade initially has no model-class-specific generated methods. If annotated model methods later justify such a
surface, that is a separate design decision.

## Consequences

- Java callers get one discoverable support object for any completed DSL Object or subtree.
- Construction paths, structure, and validation are supported without leaking companion identity or metadata.
- Static structure utilities can migrate gradually without mixing Builder and completed-model traversal.
- Existing direct `KlumModelProxy` and metadata clients receive a deliberate 4.0 migration break.
- Template recipe state and construction operations remain inaccessible.

## Rejected alternatives

`KlumModel` is rejected because the target may be a subtree. `KlumInstance` is rejected because the facade is a framework
support object, not the domain instance. `KlumObjectSupport` is distinct from generated `Foo_DSL` build-time contracts.
Exposing the companion or a generic metadata Map is rejected because it freezes internal storage and invites accidental
protocols. Promoting every structure operation onto the root facade is rejected because it pollutes the core surface.
`getProvenance()` is rejected because the retained String carries neither source lineage nor event history.

## Stored-validation metadata extension — #1151

Date: 2026-11-29. Authority: maintainer decisions relayed through KlumAST Hive on this date.
Related: [#1151 — truthful completed-validation metadata](https://github.com/klum-dsl/klum-ast/issues/1151).
This extension also follows [ADR 0010](0010-framework-public-interface-conventions.md),
[ADR 0023](0023-schema-owned-constraint-annotations.md), [ADR 0027](0027-owning-relationship-metadata.md)
and [ADR 0028](0028-annotation-driven-lifecycle-participants.md).

### Context

Stored results currently retain messages, members, severity and exceptions but lose the producing declaration and Bean
constraint facts. An importer or CLI cannot distinguish an inherited field from a method rule or explicit report by
reading that text. ScHelm's consumer assessment confirms that separate result context and issue origin suffice when they
remain available on stored results after validation/capture. No keys, indices or complete ownership path are needed.

### Decision

Add typed, read-only metadata to stored completed validation, preserving the existing result/exception access and lifecycle.
Result context distinguishes the concrete completed Model type from its already-known immediate incoming owning
relationship declaration: original declaring Schema and member. Retain that declaration under ADR 0027's authority and
absence rules; do not reconstruct an edge or occurrence. A missing declaration does not establish that the object is a root.
Early Builder findings must transfer with truthful completed Model context, without publishing a Builder runtime type.
Context remains available on stored results after the producing callback/capture ends.

Issue origins distinguish field validation, discovered annotated method rule, explicit report, provider-known Bean
constraint, and unavailable/custom origin. Origin is distinct from optional declaration/target and from the legacy member,
message and cause. Retain actual declaration facts only. An explicit report remains an explicit report even when its target
or member text matches a Schema field or annotated rule. Method origin identifies the discovered annotated declaration,
including a rule-class declaration when applicable; it does not claim the body reached by dynamic dispatch. Dispatch is
unchanged and method rules remain `methodName()` rules rather than invented fields.

Retain provider-supplied Bean constraint annotation/type and message-template facts separately from interpolated messages.
A known Bean origin need not identify a declaring Schema member or unique constraint occurrence. Do not infer either from
provider paths, annotation names or message text. A null exception is not a trust classifier. Metadata grants no automatic
right to present messages, causes or paths; output/disclosure policy is outside this decision.

Comparator-equivalent findings retain the existing visible issue count, order, message and first representative/cause.
Retain their known contributing origins on that issue without changing the comparator or implying a unique constraint
occurrence. The implementation plan must resolve duplicate/unknown contribution encoding without losing that distinction.
Exact public names, producer construction seam and storage encoding are not approved by this decision.

### V2 insertion refinement — 2026-11-30

The maintainer explicitly accepted removing mutable collection insertion and excluding cross-result issue reuse after
source/Java-17 preflight demonstrated both legacy behaviors. `getIssues()` becomes an unmodifiable live view; all
contributions use `addIssue()` and its existing suppression rules. Direct collection mutation is an intentional
compatibility change and must be documented. Each issue instance belongs to one result, documented in issue and insertion
Javadoc; no cross-result ownership registry or detection machinery is required.

The retained issue owns an unmodifiable live set of distinct origin values. Repeated known values deduplicate; an explicit
`UNAVAILABLE` value remains when any accepted contributor lacks attribution. Suppressed contributions never enter this
set. Keep the first representative and cause and exclude metadata from comparison/equality/hash code/rendering. No cause
is attached to every origin. V2 captures core producer facts only; Bean snapshots remain V3.

### Consequences and limits

Readers continue to use stored results without rerunning validation, inspecting Model values or mutating lifecycle state.
Preserve severity, suppression, validator memoization, completed-object/Template boundaries and generated DSL signatures.
Serialization follows ADR 0027's same-version limit with compatible available Schema classes; audit changed serial UIDs
without inventing historical-stream support. Qualify exact facts through Java, static/dynamic Groovy 3/4/5 and applicable
JPMS consumers before delivery. The consumer fixture reads the result and origins after exception capture, verifies repeated
access and exercises same-version serialization. Persisted metadata excludes live provider objects, reflection handles and
Builder/session state.

[#1115](https://github.com/klum-dsl/klum-ast/issues/1115) owns Schema requirements;
[#1152](https://github.com/klum-dsl/klum-ast/issues/1152) owns construction/conversion failures. No graph/path reconstruction,
second validation, general diagnostic framework, lifecycle-provenance expansion or release commitment follows here.

### Rejected alternatives

Parsing breadcrumbs, Bean paths or messages fabricates declaration certainty. Inferring annotation failure from reporter
member text conflates location and origin. Adding metadata to the comparator changes visible findings. Retaining a live
provider descriptor or exposing companion metadata widens persistence and extension contracts beyond this use case.
