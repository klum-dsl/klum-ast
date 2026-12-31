# AsBuilder composition and Builder-producing factory projections

Date: 2026-07-13

Status: Accepted

Tracking issue: [#431 — Implement ADR 0004: add AsBuilder composition protocol](https://github.com/klum-dsl/klum-ast/issues/431)

Implementation status: Implemented. AB-1 (#436), AB-2 (#437), and AB-3 (#438) delivered active-session composition,
generated Builder projections, Template companion/copy-source separation, and the materialization scheduling boundary.
AB-4 (#431) reconciles the compatibility evidence, migration guidance, and release documentation; the
[implementation context](../implementation/adr-0004-asbuilder-composition.md) records the executable coverage and the
intentional opaque-producer boundary.

Root recipe overlay extension, 2026-11-06: [#829](https://github.com/klum-dsl/klum-ast/issues/829) has an accepted
closure-only design with recipe → overlay → one root `PostApply`. RCP-1 implements the direct-class slice; classpath and full consumer qualification remain pending. See the
[bounded implementation plan](../implementation/issue-829-root-recipe-overlays.md).

Parent decisions:

- [ADR 0003 — Builder-first materialization of DSL Objects](0003-builder-first-materialization.md)
- [ADR 0005 — Generated DSL support namespace and public Builder capabilities](0005-generated-dsl-support-api.md)

## Context

ADR 0003 requires every owned DSL Object to be built in one Builder lifecycle and materialized with its complete
composition graph. Root factories truthfully return completed DSL Objects. Calling one during another lifecycle would
either start nested materialization or return a completed object that cannot become owned composition.

Established collection factories, converters, direct script inputs, and custom factories nevertheless need to create
owned children. Templates additionally need to retain a replayable recipe after their defining Builder is gone. The
framework therefore needs a truthful active-session Builder protocol, a distinct Template companion, and a strict boundary
between deferred Builder actions and materialization.

## Decision

### Separate root creation from active-session composition

`Create.With`, `Create.One`, and `Create.From` own a complete Construction session and return completed DSL Objects.
`Create.AsBuilder()` instead creates an unsealed child Builder in the currently active session. It is invalid without an
active session, never starts a `PhaseDriver`, and never materializes or validates independently.

The runtime return type is the narrow `KlumBuilder<T>` capability. Generated factories covariantly return the concrete
`Foo_DSL.Builder` interface from ADR 0005 and use that type as the configuration delegate. `AsBuilder` applies active
Templates and runs `PostCreate`, explicit configuration, and `PostApply` exactly once; graph phases, materialization, and
validation remain owned by the outer session.

Builders carry an internal opaque `ConstructionSession` identity token. One token exists per root lifecycle, all owned
Builders capture it, and ownership/adoption checks compare it by identity. The token exposes no current phase or current
object and becomes invalid after the lifecycle. It is deliberately narrower than `PhaseDriver.Context`.

`OPTIONAL_LINK` refines the relationship boundary without changing this protocol. It claims a fresh same-session Builder
as composition at one relationship entry, while an already claimed Builder or completed model is an aggregation entry.
Aggregation-only `LINK` rejects fresh Builders. The distinction is per single value, collection element, or map value;
an optional collection or map may therefore mix owned and aggregation targets.

### Root compiled-recipe overlays — #829 extension, 2026-11-06

The maintainer selected closure-only overlays and the order **recipe, overlay, one root `PostApply`**. Add these ordinary
root Factory overloads; this is an extension of the root input contract, not of active-session composition:

```java
T From(Class<? extends DelegatingScript> recipe, Closure<?> overlay);
T FromClasspath(Closure<?> overlay);
T FromClasspath(ClassLoader loader, Closure<?> overlay);
```

Generated Factories return the exact Model type and expose their public generated Builder as the closure delegate with
`DELEGATE_ONLY`. The closure performs ordinary Builder calls:

```groovy
OrderApplication.Create.From(OrderApplicationScript) {
    environment selectedEnvironment
}
OrderApplication.Create.FromClasspath {
    environment selectedEnvironment
}
```

Create one ordinary root Builder, apply current scoped Templates and root `PostCreate` normally, execute a fresh compiled
DelegatingScript instance, execute an invocation-local clone of the overlay, and then run the root's `PostApply` once.
The ordinary graph phases, materialization, validation and verification follow. Never apply the overlay through an
operation that adds another `PostApply`. The context is available from root `PostApply` through the graph phases; it is
not available in root initializers/`PostCreate`, earlier recipe code, or recipe-created children's immediate callbacks.

Later ordinary scalar/LINK setters replace earlier values. Collection operations, custom Builder methods, deferred
actions and later lifecycle callbacks retain their established semantics; the overlay has no permanent priority. A
completed ordinary LINK target retains its identity through the existing sealed-wrapper protocol, without copying,
ownership, lifecycle replay, or a new registry. Templates remain invalid relationship values.

For keyed roots, preserve the script class's simple name as identity; unkeyed roots remain unkeyed. Preserve marker
resolution, loader selection, diagnostic context and causes. Existing no-overlay overloads stay unchanged. A regular
Script remains an opaque completed-root producer: overlay overloads reject it before construction/execution with
guidance to use the ordinary no-overlay route or provide a DelegatingScript. Static direct-class calls additionally
benefit from the narrower generic bound; dynamic/erased and classpath calls require the runtime check.

Fresh Script instances and cloned overlay delegates isolate invocations; captured mutable state remains caller-owned.
Failure invalidates the normal Construction session without promising rollback of user side effects. Preserve nested
independent-root rejection and concurrent ordinary-root isolation. Add no global or ThreadLocal context.

No named-map overlays, File/URL/text extensions, ordered source composition (#304), Builder materialization operation,
synthetic Script-as-closure executor, `Create.AsBuilder`/relationship projection, Template overlay, Spring API, or
structured-input/Jackson/JSON Schema change is accepted here. Adding the same completion interval to `FromStruct` is a
compatible follow-on recommendation recorded in the implementation plan, not an implemented or accepted API expansion.
Ownership, serialization and Model/Builder state boundaries remain unchanged. Implementation must qualify generated
Factory signatures, mirrors, Java/static/dynamic Groovy 3/4/5 and applicable binary/JPMS consumers.

### Lexical ordinary root initialization — #1237

`KlumConstruction.withRootInitializer(factory, initializer, action)` lets a caller supply typed inputs on
each matching ordinary Factory root Builder within a synchronous, same-thread action. The existing generated
`KlumFactory.BuilderFactoryProvider<M, B>` selects the effective Model hierarchy and narrows the live receiver to
the public Builder type. The nearest matching scope wins and an unmatched inner scope falls through. Each scope
restores its enclosing scope on exit. The ordinary Construction session remains responsible for allocation,
lifecycle, materialization, and cleanup.

Ordinary root preparation copies active Templates, invokes the initializer, runs root `PostCreate`, applies authored
configuration and any overlay, and runs its normal root `PostApply`. Child preparation and lifecycle stay in their
existing positions. Template Builders and materialization, active-session `AsBuilder` and owned children, managed
Jackson roots, and serialized-state restoration are outside this interval. An ordinary root evaluated by an opaque
script remains eligible before the script returns its Model.

The active initializer may use typed setters and configure other eligible receivers. Applying lifecycle-running
configuration to the initializing receiver fails before executing the Apply payload and its callbacks. Ordinary
Apply, Struct Apply, aliases reached through single-child or keyed-map operations, and Jackson Apply enforce this
receiver precondition. A generated computed relationship key can evaluate trusted Schema code before runtime alias
resolution. Earlier trusted effects retain ordinary failure semantics. Authored operations and declared overwrite
behavior retain their existing precedence.

Scope and receiver tracking are runtime-internal and thread-confined. Apply checks compare the active receiver by identity.
The facade method requires the existing generated contracts and module exports. See
[implementation and qualification](../implementation/issue-1237-lexical-root-initialization.md).

### Give Template definition a separate composition scope

`Create.Template.With` and `Create.Template.From` establish a lexical Template-definition scope while they configure and
materialize their Template graph. Within that scope, `Create.AsBuilder` creates a Template-mode owned child Builder;
it does not attach to a Construction session, register with `PhaseDriver`, or run `PostCreate`, `PostApply`, graph
phases, Materialization, or validation independently. Every such child carries Template identity when its graph is
materialized.

Template definition has precedence over an active Construction session. After the lexical scope exits, including by an
exception, the original session remains current and normal `Create.AsBuilder` behavior resumes. Nested definition scopes
are stack-safe. Scoped recipe application through `Template.With` or `Template.WithAll` does not establish this
composition scope. Outside both scopes, `Create.AsBuilder` keeps its existing rejection.

### Project adaptable factory methods into Builder-producing methods

Collection and Cluster factories call Builder-producing implementations and return the created Builder. Factory methods
returning Collections or Maps receive projections returning concrete containers of Builders. The outer container type,
iteration order, comparator, duplicate behavior, and map keys are preserved. After validating the session, the whole batch
is attached to the owning relationship and the same result container is returned; no separate owning-sink abstraction is
introduced.

Framework-owned inputs are adaptable when they are recipes or data: configuration closures, `FromMap`,
`DelegatingScript`, and text, File, or URL sources compiled as delegating scripts. A regular or precompiled Script whose
`run()` returns a completed model remains an opaque materializing program.

For source-visible model-returning converters and custom factory methods, the transformation generates a hidden twin named
`$klum$asBuilder$<originalName>`. It preserves parameters and overloads but projects the return recursively from
`KlumBuilder<Foo>` to `Foo_DSL.Builder`, including Collection and Map value types. The twin is public at the JVM level where
cross-package generated callers require it, synthetic, reserved under `$klum$`, and unsupported client API. AST metadata
links the original `MethodNode` to its twin; generated and recursive callers bind directly and never rediscover it by name.
Precompiled methods without that metadata remain opaque.

Concrete projection types are inferred from declared generics. No compiler-hint annotation is added. Raw, wildcard, or
otherwise unresolved Builder element types produce a targeted compilation diagnostic instead of a guessed projection.

An unadaptable method is absent from the public `Foo_DSL` interfaces, source stubs, generated documentation, and static IDE
surface. The hidden implementation retains a catalog of omitted signatures and reasons. A dynamic call matching that
catalog throws a targeted `KlumModelException`; an unknown name remains an ordinary `MissingMethodException`.

Projection documentation describes the active-session behavior rather than copying root-factory text verbatim: it creates
an unsealed Builder, attaches it to the relationship, returns it for configuration, and does not independently materialize
or validate. Applicable parameter and throws documentation is preserved, the return text is truthful, map-key behavior is
noted, and the root method is linked with `@see`. Hidden twins carry no public documentation.

### Give Templates a distinct companion and recipe state

Generated DSL Objects hold a private companion field typed as the sealed internal `KlumObjectCompanion`, implemented by
final `KlumModelProxy` and `KlumTemplateProxy`. The common contract contains only `getObject()`, `getBreadcrumbPath()`, and
`getModelPath()`. It may require JVM-public visibility for generated classes in arbitrary packages, but is internal and not
a supported client interface.

`KlumModelProxy` owns completed-model validation and internal metadata and contains no deferred modifying code.
`KlumTemplateProxy` marks Template identity and owns immutable, serializable `TemplateRecipeState`. Live deferred actions
remain on a Builder; Template materialization dehydrates pending actions into recipe state. Recipe state exposes only the
internal `replayInto(KlumBuilder<?> recipient)` operation, which clones and schedules actions without exposing stored Maps
or Closures.

Every owned node created in Template mode receives a Template companion. A pre-existing `LINK` target retains its ordinary
Model companion. `TemplateManager.isTemplate` tests only this persistent identity. Templates cannot be relationship values,
including `LINK`; a Template/copy operation must rehydrate them into fresh Builders.

Java serialization preserves Template identity and immutable recipe state. The captured closure graph is checked when the
Template is materialized; Builders, sessions, scopes, and mutable recipe collections are never serialized. Ordinary models
serialize no deferred actions. No arbitrary cross-version Java-serialization guarantee is made, and Jackson/value
serializers reject Templates rather than silently discarding recipes.

Template identity is narrow, but the internal copy-source protocol is broader:

- an ordinary completed model contributes values only because its deferred actions already ran;
- a marked Template contributes values and replays its recipe;
- an unsealed Builder from the same session contributes current values plus an ephemeral dehydrated snapshot of pending
  actions without being converted into or marked as a Template;
- a sealed or cross-session Builder is rejected as a live source;
- Maps and other data sources remain value-only.

Future `@Mixin` work may define a separate value-only operation. It does not change Template identity.

### Enforce applyLater before materialization

The lowest common scheduling primitive rejects every phase number greater than or equal to `INSTANTIATE` (40), regardless
of overload, Template replay, or creation path. It throws `KlumModelException` immediately. The diagnostic identifies the
phase and says to use a phase below 40 or a `ModelVisitingPhaseAction` for completed-model work, for example:

```text
Cannot schedule applyLater for phase 'instantiate' (40): deferred Builder actions must run before materialization at phase 40. Use a phase below 40, or a ModelVisitingPhaseAction for completed-model work.
```

Existing overloads remain, but there is no clamp, drop, warning mode, or deferred failure. This is the materialization
boundary, not the general past/current-phase guard tracked by #281.

## Consequences

- Nested composition joins one Construction session and lifecycle callbacks execute once.
- Root factories retain completed-model signatures and behavior.
- Public generated APIs advertise only adaptable composition methods.
- Source converters retain direct-call behavior while generated twins provide truthful Builder results.
- Template definition can use those generated twins without creating a nested lifecycle or contaminating the enclosing
  Construction session.
- Template recipes have persistent identity without contaminating ordinary completed models.
- Existing use of completed models as value-only copy sources remains valid.
- Opaque nested materializing programs and late `applyLater` scheduling are explicit compatibility breaks.

## Rejected alternatives

Globally allowing nested materialization is rejected because it breaks lifecycle ownership, identity, cycles, Templates,
and graph-wide validation. Contextually changing a model-returning JVM method to return a Builder is rejected because its
signature becomes untruthful. Materializing and silently adopting or rehydrating an ordinary result is rejected because
ordinary models are not recipes. Using `PhaseDriver.Context` as the session capability exposes excess authority. A new
owning-sink result API and a separate compiler-hint annotation add surface without improving the inferred contract.
