# Builder-First Construction Migration

For the current release upgrade checklist, see [Upgrade to 4.2](Migration.md#to-42).

KlumAST 4.0 changes how model creation works internally: it configures Builders first and then materializes one completed,
structurally immutable model graph. Most schemas and model scripts that already use generated factories should continue to
work without changes:

```groovy
def config = Config.Create.With {
    project("api") {
        url "https://example.invalid/api"
    }
}
```

Do not rewrite working schemas preemptively. Compile the schema, run a representative model, and follow the targeted
diagnostics if KlumAST finds a construct that crosses the new Builder lifecycle boundary.

## `@Mutator` to `@Builder.Method`

KlumAST 4.1 names Builder-only schema behavior through the `Builder` annotation namespace. Migrate the deprecated
`@Mutator` spelling to `@Builder.Method` when a Schema is next edited:

(See: `SharedCapabilitiesDocumentaryTest#'declares Builder-only behavior with Builder Method'`.)

```groovy
import com.blackbuild.klum.ast.Builder

// Existing 4.x source remains accepted, but this spelling is deprecated.
@Mutator
void normalizeHost() { host = host.toLowerCase() }

// Canonical spelling for new and migrated source.
@Builder.Method
void normalizeHost() { host = host.toLowerCase() }
```

This is a spelling-only source migration. During semantic analysis, KlumAST replaces `@Mutator` with `@Builder.Method`,
so validation, field retargeting, method movement, generated public contracts, and emitted runtime annotation metadata all
use the canonical marker. Replacing the source spelling does not change receiver state, method visibility, the generated
`Foo_DSL.Builder` signature, or lifecycle timing. Existing source does not require a bulk rewrite, and already generated
Builder APIs remain compatible. Code reflecting on a newly compiled legacy declaration sees `@Builder.Method`, not
`@Mutator`. Do not put both annotations on one method; KlumAST rejects that ambiguous declaration. The outer
`com.blackbuild.klum.ast.Builder` type is only a namespace for schema annotations and is unrelated to each Schema's
generated `Foo_DSL.Builder` interface.

## Migration Checklist

### 1. Compile the Schema

Run the build or compilation task that normally compiles your `@DSL` classes. Fix ordinary compilation errors first, then
use this guide for Builder-first diagnostics:

| Problem | What it means | What to do |
| --- | --- | --- |
| A DSL Object is constructed directly | Completed model instances are now created by the generated lifecycle. | Replace constructors and direct allocation with `Foo.Create.With`, `One`, `FromMap`, or another generated root factory. |
| A client-facing signature refers to `$_RW`, `KlumRwObject`, or an RW delegate | Those types are generated implementation details. | Use the generated `Foo_DSL.Builder` interface and `@DelegatesToBuilder`, or let the generated relationship method supply the delegate type. |
| A model collection declaration is rejected | Completed collections are read-only snapshots and require a supported declaration. | Declare `List`, `Set`, `SortedSet`/`NavigableSet`, `Map`, `SortedMap`/`NavigableMap`, or `EnumSet`; remove unsupported concrete/custom declarations. |
| A `KlumBuilder` result is raw, wildcarded, or unresolved | KlumAST cannot determine which public Builder interface to expose. | Declare the concrete model type, for example `KlumBuilder<Child>` or `List<KlumBuilder<Child>>`. |
| A manual configurator shadows a field in a factory map | Map keys intentionally call the same-named Builder method before considering storage. A non-void override can be mistaken for an ordinary helper. | A `void` `@Builder.Method` remains silent. The deprecated `@Mutator` spelling behaves identically. A return of the field value or its Builder receives a warning; rename the helper if that is not intended. Use `setX` in the map for direct field assignment. An incompatible non-void return is a compilation error. |
| A statically checked Builder lifecycle method sees an ordinary collection or map value as `Object` | An earlier 4.0 release candidate emitted a raw Builder accessor for simple collection and map fields. | Recompile the Schema with the correction. Declared element and map value types are preserved, so a compensating local generic cast is no longer needed. |
| A polymorphic relationship closure cannot see members of the selected subtype under static compilation | A dynamic `ChildType` Class selector retains the declared base Builder delegate. | Pass the generated factory, for example `child(ConcreteChild.Create) { concreteProperty 'value' }`, to select the exact public `ConcreteChild_DSL.Builder<ConcreteChild>` delegate. |
| `instanceof SomeDslModel` is rejected in a Builder-phase callback | The relationship value is a Builder before materialization, not the completed DSL Object. The diagnostic names the inferred Builder type when available. | Use `SomeDslModel.Create.isBuilder(value)` and `narrowBuilder(value)` for Builder-only subtype behavior, or `isModelOrBuilder(value)` when a pure shared query deliberately accepts either state. Move a completed-model-only invariant to `@Validate`. |
| `Child.Create.With`, `One`, or `From` is rejected in Builder-phase code | That call starts an independent root lifecycle and returns a completed model, which cannot become owned composition in the active Builder graph. | Use `Child.Create.AsBuilder().With`, `One`, or `From`, then attach the returned Builder to an owned relationship. Root factories remain valid in `@Validate` and ordinary static source factory methods. |
| A public static method declared on a custom `Factory` is rejected | Public `Factory` methods become root operations on `Create`, which delegates to a Factory instance. | Remove `static`. Move model-level static converters out of `Factory`; they remain model methods. Non-public static Factory helpers remain valid. |
| A member beginning with `$klum$` is rejected | The namespace is reserved for generated implementation members. | Rename the source member. |
| A custom creator or converter is absent from `Foo_DSL` or its IDE mirror | Its model-producing path is opaque or precompiled, so KlumAST cannot safely adapt it to the active session. Source-visible recursive calls, including unqualified static calls to same-source converters, are projected. | Use the generated child method, return an explicit `KlumBuilder<Foo>`, or compile the producer source together with the schema. |
| Pure query logic is duplicated between a Model method and a Builder helper | Ordinary Model methods are intentionally unavailable during Builder phases. | Keep one side-effect-free Model method, annotate it with `@Builder.Query`, and recompile the Schema. Its scalar or other non-DSL result is projected onto `Foo_DSL.Builder`; mutating, construction-only, and DSL-bearing behavior remains rejected. |
| A helper needs a DSL Object parameter or owned result during Builder execution | Unmarked Model positions retain completed-Model semantics and cannot be used as owned Builder composition. | On a static helper, mark only the required parameter with `@Builder.Input` and the owned result with `@Builder.Result`. On an instance method, also classify it as `@Builder.Query` or `@Builder.Method`; a query cannot produce an owned Builder result. Recompile the declaring Schema and use concrete DSL Object types or supported Collection/Map shapes rather than casting around the diagnostic. |
| An explicitly selected precompiled helper has no Builder twin | The dependency was compiled without the emitted `@Builder.Input`/`@Builder.Result` contract or its body was not safely projectable. | Recompile the declaring Schema with the current KlumAST version, or replace the call with an explicit generated relationship/Builder operation. KlumAST does not infer or rehydrate a completed Model result. |

### Public Builder Contracts

Generated accessors and relationship creators always expose `Foo_DSL.Builder<Foo>`, never the hidden `Foo$Builder`
implementation. This also applies when a forward relationship target is unresolved during transformation, whether the
models share a source file or compile from separate source files. (See:
`GeneratedDslSupportSpec#'projects same-source forward relationship Builders into the public namespace'`.)

This includes literal alternatives in generated CollectionFactory interfaces: the selected subtype owns the public
Builder return and closure delegate, and closure-free calls remain available to static consumers. Recompile Schemas and
their consumers when replacing artifacts produced with the earlier hidden-type or incomplete-overload projection. See
[public collection factory contracts](Alternatives-Syntax.md#public-collection-factory-contract).

For same-project IntelliJ source completion, refresh the IDEA-only `Foo_DSL` mirrors through the Schema plugin and reload
the Gradle project. The refresh materializes one root-owned GDSL resource directory and registers it with every Schema
module; the packaged contributor then supplies source-level static `Foo.Create` as `Foo_DSL.Factory` and `Foo.Template`
as `Foo_DSL.TemplateScope`, without exposing hidden implementation classes. The capitalized members use the version-sensitive
internal GDSL bridge described in [Gradle Onboarding](Gradle-Onboarding.md#intellij-and-generated-dsl-support); it does
not add bytecode or independent read-only semantics. This is IDE metadata only: neither the GDSL root nor mirrors become
compiler, package, or downstream inputs.

For bare Builder calls in `DelegatingScript` recipes, the additive 4.1
[Schema-owned suffix mapping](Portable-GDSL.md) supplies IntelliJ context through that same public Builder.
Source consumers refresh mirrors; binary consumers use compiled Builders and the explicit metadata materializer.
The mapping does not alter Construction sessions, key derivation, or runtime receivers, and qualification excludes
nested DSL Models pending [#826](https://github.com/klum-dsl/klum-ast/issues/826).

```groovy
// Schema.groovy
@DSL
class Parent {
    Child child
}

@DSL
class Child {}
```

In generated signatures and IDE source mirrors, `Parent_DSL.Builder` uses `Child_DSL.Builder<Child>` for `child`.

#### Relationship creator overloads

Generated owned-relationship creators accept their named-value map without a configuration closure. This applies when a
Schema Developer or Builder-first extension statically types the receiver as the public `Foo_DSL.Builder` contract; the
same overloads appear in IDEA-only source mirrors. Keyed, dynamic-`Class`, typed-`Create` Factory, collection, and map
relationship creators retain their established return types and type metadata.

(See: `BuilderProjectionDocumentaryTest#'configures an owned relationship through a public Builder without an empty closure'`.)

```groovy
@CompileStatic
static void configure(Workspace_DSL.Builder<Workspace> workspace) {
    workspace.repository([url: 'ssh://git@example.test/catalog.git'])
}
```

Use the closure-taking form only when further child configuration is needed; omitting it is equivalent to passing an
empty configuration closure.

### Builder-phase Type Checks

Relationships are Builders until the graph materializes. A completed-model `instanceof` check therefore belongs in a
completed-model validation callback rather than in construction-time code. (See:
`BuilderFirstMigrationDocumentaryTest#'keeps completed-model type checks in validation'`.)

```groovy
@Validate
void validateCompletedService() {
    assert service instanceof Service
}
```

### Builder-phase Factories

`Create.With`, `Create.One`, and `Create.From` are root factories: they return a completed model and own a complete
Construction session. In a Builder-only method, mutating lifecycle method, or Builder-retargeted annotation closure,
create the owned child in the active session instead:

```groovy
@Builder.Method
void supplySource() {
    source = ProductSource.Create.AsBuilder().With(name: 'default source')
}
```

The returned Builder must be attached to an owned relationship. Do not use `Create.AsBuilder()` for an independent root
model; use the ordinary root factory outside Builder-phase code instead.

### Factory Methods Exposed Through `Create`

Public methods declared on a custom `Factory` are exposed through `Create`, so they must be instance methods. Keep
`Factory` itself `static`; this rule applies only to its public methods. Private, protected, and package-private static
helpers remain internal to the Factory. Model-level static converters remain outside the Factory contract.

(See: `BuilderFirstMigrationDocumentaryTest#'exposes an instance Factory method through Create'`.)

```groovy
@DSL
class ServicePlan {
    String name

    static class Factory extends KlumFactory.Unkeyed<ServicePlan> {
        protected Factory() { super(ServicePlan) }

        ServicePlan standard(String name) {
            Create.With(name: name)
        }
    }
}

assert ServicePlan.Create.standard('catalog').name == 'catalog'
```

### Map Configurator Overrides

Factory maps preserve method-first configuration. When a Builder has both a writable `outboxUrl` field and an explicit
`outboxUrl(String)` Builder method, `Create.With(outboxUrl: value)` calls the method. This makes intentional overrides work
consistently across `Create.With`, `Create.AsBuilder().With`, Templates, and automatic creation.

```groovy
@DSL
class Mailbox {
    String outboxUrl

    @Builder.Method
    String outboxUrl(String value) {
        // Normalize, validate, or coordinate related Builder state.
        value
    }
}

Mailbox.Create.With(outboxUrl: 'https://example.invalid')
Mailbox.Create.With(setOutboxUrl: 'https://example.invalid') // explicit direct field assignment
```

KlumAST warns when this exact one-argument `@Builder.Method` override returns the field value or its Builder, because map
configuration will choose the method. The deprecated `@Mutator` spelling receives the same diagnostic. A `void` Builder
method is unambiguous and remains silent. A non-void return unrelated to the field or its Builder is rejected at the method
declaration; rename it or make it setter-like. Methods without a
same-named writable field retain their existing map-method fallback without a diagnostic.

### Explicit assignment strategies

This experimental API is tracked in [#1195](https://github.com/klum-dsl/klum-ast/issues/1195).

An authored whole-value Map setter can opt into a strategy-first overload with `@Builder.Assignment` on a public
`void @Builder.Method` with one typed Map parameter and no default argument or declared exceptions.

(See: `BuilderAssignmentDocumentaryTest#'an explicit assignment strategy controls an existing typed Map replacement setter'`.)

```groovy
import com.blackbuild.klum.ast.AssignmentStrategy
import com.blackbuild.klum.ast.Builder
import com.blackbuild.klum.ast.DSL

@DSL
class Metadata {
    Map<String, String> stored

    @Builder.Method
    @Builder.Assignment
    void annotations(Map<String, String> value) {
        setStored(value)
    }
}

Metadata.Create.With {
    annotations([existing: 'value'])
    annotations(AssignmentStrategy.SKIP_NULL_OR_NEUTRAL, [:]) // preserves the existing entries
    annotations(AssignmentStrategy.SET, [:])                // passes an empty Map to the setter
}
```

The two-argument overload checks that the Builder is active and mutable, then requires a non-null strategy.
`SKIP_NULL` skips a null argument and forwards an empty Map. `SKIP_NULL_OR_NEUTRAL` skips a null or empty Map.
`SET` forwards every input, including null. The existing setter determines how accepted input is validated and stored.

The neutral incoming values for this strategy are the empty Map and the zero-length String for their respective
setters. Whitespace-only Strings still reach the setter. The strategy adds no automatic skipping for numeric zero
or `false`. A bare `@Builder.Assignment` is an opt-in that uses the Schema default or falls back to `SET`.
See [migration from 4.3.0-m.3](Migration.md#assignment-strategy-name-after-430-m3).

The compiler rejects an opt-in if another Builder operation with the same name can accept two null arguments.
For example, an existing `annotations(Integer, Map)` makes `annotations(null, map)` ambiguous with the strategy
overload. The check includes inherited operations, signatures shortened by Groovy default arguments, and varargs.
It also applies when a descendant adds a conflicting operation to a Builder that already inherits a strategy overload.

Declare a default on an individual setter by supplying the strategy to `@Builder.Assignment`. When several setters
share the same convention, declare it on a method-targeted domain annotation instead:

(See: `BuilderAssignmentDocumentaryTest#'a separately compiled domain annotation selects the ordinary Map assignment policy'`.)

```groovy
import com.blackbuild.klum.ast.AssignmentStrategy
import com.blackbuild.klum.ast.Builder
import com.blackbuild.klum.ast.DSL

import java.lang.annotation.ElementType
import java.lang.annotation.Retention
import java.lang.annotation.RetentionPolicy
import java.lang.annotation.Target

@Builder.Assignment(AssignmentStrategy.SKIP_NULL_OR_NEUTRAL)
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
@interface OptionalMetadata {}

@DSL
class Metadata {
    Map<String, String> stored

    @Builder.Method
    @OptionalMetadata
    void annotations(Map<String, String> value) {
        setStored(value)
    }
}

Metadata.Create.With {
    annotations([existing: 'value'])
    annotations([:])                         // uses the default and preserves the entries
    annotations(AssignmentStrategy.SET, [:]) // bypasses the default and replaces the Map
}
```

With a `SKIP_NULL_OR_NEUTRAL` default, `annotations(null)` skips the setter, just as a source expression that evaluates to
null does. A `SKIP_NULL` default also skips null, and `annotations([:])` forwards the empty Map.
To run the original setter's null handling, call `annotations(AssignmentStrategy.SET, null)`. If the setter rejects
null, that call still reports its original error.

Use one direct or domain assignment declaration on a setter. A bare `@Builder.Assignment` uses the
[Schema-wide default](#schema-wide-assignment-defaults) when declared and otherwise uses ordinary assignment.
The inherited explicit overload dispatches to the child's ordinary setter, including an unannotated override whose
one-argument form Groovy generates from a trailing default argument. A child can declare its own assignment default
on an eligible override. Recompile affected child Schemas to update their generated dispatch.

Explicit strategies apply to the selected call. If its body makes a separate ordinary setter call, that call uses
its own policy. An admitted Struct operation validates input before dispatching the ordinary call.

Opted-in Map setters support Groovy's `@CompileStatic`, `@CompileDynamic`, and `@TypeChecked` with any declaration
default. Setters whose declaration resolves to `SET` also support `@Synchronized`, `@WithReadLock`, `@WithWriteLock`,
`@ThreadInterrupt`, `@ConditionalInterrupt`, `@NullCheck`, and `@Newify`. Those transforms apply to the accepted
setter body. For other local method transforms, put the transformed behavior in a separate helper and call it from
the setter.

#### Generated String setters

Put a bare `@Builder.Assignment` on a Schema field with an ordinary public generated `String` setter.
The strategy overload returns the supplied String when it skips assignment.

(See: `StringAssignmentTest#'a generated String setter returns a skipped input and preserves a seeded description'`.)

```groovy
import com.blackbuild.klum.ast.AssignmentStrategy
import com.blackbuild.klum.ast.Builder
import com.blackbuild.klum.ast.DSL

@DSL
class Service {
    @Builder.Assignment String description
}

def service = Service.Create.With {
    description 'seeded'
    assert description(AssignmentStrategy.SKIP_NULL, null) == null
    assert description(AssignmentStrategy.SKIP_NULL_OR_NEUTRAL, '') == ''
}
assert service.description == 'seeded'
```

`SKIP_NULL` forwards an empty String. `SKIP_NULL_OR_NEUTRAL` skips a zero-length String and forwards whitespace-only
Strings. `SET` forwards every input. An accepted input returns the setter's assignment result. The same overload
collision checks apply to Strings.

##### String field defaults

Use `@Builder.Assignment(AssignmentStrategy.SKIP_NULL)` or `@Builder.Assignment(AssignmentStrategy.SKIP_NULL_OR_NEUTRAL)`
to apply the selected strategy to ordinary calls. A field annotation can carry the strategy for several declarations.
Choose one direct or domain assignment annotation per field. An explicit strategy on a call takes precedence, so
`SET` reaches the existing assignment behavior even for null or an empty String.

(See: `StringAssignmentTest#'a String field domain annotation supplies a default that explicit SET bypasses'`.)

```groovy
@Target(ElementType.FIELD)
@Retention(RetentionPolicy.RUNTIME)
@Builder.Assignment(AssignmentStrategy.SKIP_NULL_OR_NEUTRAL)
@interface KeepDescription {}

@DSL
class Service {
    @KeepDescription String description = 'seeded'
}

def retained = Service.Create.With {
    assert description(null) == null
    assert description('') == ''
}
assert retained.description == 'seeded'

def cleared = Service.Create.With {
    description(AssignmentStrategy.SET, null)
}
assert cleared.description == null
```

An inherited generated setter keeps the policy resolved for its field. An authored override can explicitly call
`super.description(value)` to use the inherited ordinary setter and its policy. If a parent Schema enables assignment
policies on a previously unannotated field, recompile descendant Schemas that override its setter so explicit
strategy calls can reach their overrides.

Named-map calls and admitted Struct or YAML values apply the policy when dispatched to the ordinary String setter.
Struct and YAML still check the input before calling the setter, and JSON Schema still exposes the same scalar shape.
Managed Jackson continues to bind the field directly.

#### Schema-wide assignment defaults

Put `@Builder.Assignment(strategy)` on a Schema class to give its opted-in String fields and authored typed Map setters
a shared default for ordinary calls. A class-targeted domain annotation carrying `@Builder.Assignment` works the same
way. Use one direct or domain declaration per class, field, or method. Declare participation on each eligible field or
method. A class annotation by itself adds no overload and leaves ordinary calls to unannotated operations as they were.

Outside a [policy block](#receiver-local-assignment-policy), an explicit strategy on the call takes precedence,
followed by an explicit strategy on the field or method and then the default on the Schema that declares it.
A bare member declaration inherits the Schema default, including when a domain annotation's meta-annotation
omits the strategy. An explicit member `SET` overrides the Schema convention.
With a bare class annotation or no class default, bare members use `SET`.

(See: `SchemaAssignmentTest#'a Schema convention applies to opted-in setters unless a member selects SET'`.)

```groovy
import com.blackbuild.klum.ast.AssignmentStrategy
import com.blackbuild.klum.ast.Builder
import com.blackbuild.klum.ast.DSL

@DSL
@Builder.Assignment(AssignmentStrategy.SKIP_NULL)
class Service {
    @Builder.Assignment String description = 'seeded'
    @Builder.Assignment(AssignmentStrategy.SET) String label = 'seeded'
}

String supplied = null
def service = Service.Create.With {
    description(supplied)
    label(supplied)
}
assert service.description == 'seeded'
assert service.label == null
```

A child Schema's default applies to the eligible, opted-in operations it declares. An inherited setter keeps the
policy resolved on its declaring Schema. A separate ordinary `super` call uses that parent's policy.

#### Receiver-local assignment policy

Use `withAssignmentPolicy(strategy) { ... }` when several assignments on the same Builder share a policy for a
particular source. The closure uses that Builder as its typed delegate.
If the compiler reports a competing Schema operation named `withAssignmentPolicy`, rename the reported operation.

(See: `AssignmentPolicyScopeTest#'a source-specific policy block skips absent metadata and permits deliberate clearing'`.)

```groovy
def service = Service.Create.With {
    metadata {
        withAssignmentPolicy(AssignmentStrategy.SKIP_NULL_OR_NEUTRAL) {
            description summary
            annotations sourceAnnotations
            labels(AssignmentStrategy.SET, sourceLabels)
        }
    }
}
```

In this example, the opted-in `description` and `annotations` keep their seeded values for empty input. The explicit
`SET` forwards an empty `sourceLabels` Map to clear the labels.

The order is explicit call strategy, innermost active block on the receiver, explicit member strategy, declaring
Schema strategy, then `SET`. A participating member declared with `SET` can still be skipped inside a block. Use
`SET` on the call itself to forward every value. An authored override participates in ordinary scoped assignment
only when it has its own eligible opt-in. A separate ordinary call from an authored body, including a `super` call,
applies that call's policy.

A nested block on the same Builder restores the previous policy on exit, including when it throws. Child and
captured Builders use their own policies. Closures scheduled for later run with the policy active when they execute.
Inputs are evaluated normally even if the operation skips assignment.

The helper is a Groovy Builder operation. Struct and YAML validate the input before dispatching admitted operations,
and their input grammar and JSON Schema have no policy selector. Jackson bindings that write fields directly keep
that behavior.

### 2. Compile and Run a Representative Model

Compile and execute at least one real root configuration. A unit test that calls `Config.Create.With` is usually the
simplest repeatable migration check; an existing root script is equally suitable. A small, trusted project-less Model can
also obtain its separately published Schema through the documented [standalone `@Grab` workflow](Grab-Model-Scripts.md);
use the Gradle route for the Schema and for any repeatable Model build.

Build owned children through the generated method on that root Builder, so the entire configuration shares one lifecycle.
(See: `BuilderFirstMigrationDocumentaryTest#'builds a representative deployment through one Builder lifecycle'`.)

```groovy
def deployment = Deployment.Create.With {
    environment 'production'
    service {
        image 'catalog:1.0'
    }
}

assert deployment.service.image == 'catalog:1.0'
```

| Runtime failure | What to do |
| --- | --- |
| An independent factory cannot start while construction is active | A nested `Child.Create.With` would start a second lifecycle, which is forbidden. Call the generated child method on the parent Builder. Framework extensions can use `Child.Create.AsBuilder()` and attach the result in the same session. |
| A completed DSL Object cannot be adopted as composition | Build a fresh child through the owning Builder. Pass an existing completed object only to a `FieldType.LINK` relationship. |
| A sealed Builder cannot be configured, or its Construction session has completed | Configure through the active owning Builder. Framework collection/Map additions and child, converter, producer, Template, and script factories reject before normalization, child lookup/creation, configuration callbacks, or attachment, including empty bulk inputs. A Builder wrapping a completed `LINK` target remains sealed; its domain-property reads still expose the completed Model. |
| `Create.AsBuilder()` reports no active session, a different session, or a completed session | Use it only inside the active root construction and attach the returned Builder before that construction finishes. |
| An omitted Builder-producing projection is reported | Replace the call with the generated relationship method, return an explicit `KlumBuilder<Foo>`, or make the recognizable factory path source-visible to schema compilation. |
| `Create.AsBuilder().From` rejects a regular `Script` | Use a `DelegatingScript` as the nested configuration recipe, or run the materializing Script as a root with `Create.From`. |
| A Template is rejected as a relationship value | Do not assign a marked Template, including to `LINK`. Rehydrate it through `Template.With`, `copyFrom`, or another Template/copy API. |
| `copyFrom` rejects a sealed or cross-session Builder | Use a completed Model to copy its current state, a marked Template to replay recipe actions, or an unsealed `Create.AsBuilder()` result from the same active Construction session. |
| `applyLater` rejects phase 40 or later | Schedule Builder mutation below `INSTANTIATE`, or move completed-model work into a `ModelVisitingPhaseAction`. |
| Jackson rejects a marked Template | Materialize a fresh ordinary model through a Template/copy API and serialize that model. JSON cannot preserve Template recipe actions. |
| Jackson rejects a `LINK` value or inline object | For import, configure identity/reference handling, a converter, or lifecycle resolution; inline input never becomes owned composition. For export, choose an explicit id, omission, scalar, custom, or deliberate inline projection. |
| A generated `apply` method is missing on a completed model | Move the changes into the original `Create.With` callback, a Template, or another factory input. |
| A Builder owning-declaration query reports an inactive session or premature phase | Acquire Structure freely, but query it only in the current active Construction session strictly after OWNER(15). Normal sealing permits metadata reads while that session remains active. Use [completed Object Structure](Completed-Object-Support.md#owning-schema-declarations) after factory return. |
| Completed-model proxy access fails | Stop calling `KlumInstanceProxy.getProxyFor(model)`; use `KlumObjectSupport.of(model)` and its supported completed-object utilities. Use `getConstructionPath()` for the Builder/factory invocation path and `getModelPath()` for the object's structural location. |
| `SomeDslModel.Create.narrowBuilder(value)` rejects a value | The value is a completed Model, a Builder for an incompatible Model hierarchy, `null`, or a non-DSL value. Test with `isBuilder` first and narrow only an existing matching Builder; `narrowBuilder` never creates, adopts, or reopens one. |

The generated `Foo_DSL.Builder<Foo>` interface now types `copyFrom` for an active Builder of the same model. In a
`@Default`, `@AutoCreate`, or `Create.AsBuilder().With` callback, use that public Builder type instead of suppressing
static checking. Runtime still rejects sealed and cross-session Builder sources.

### 3. Run the Full Model Test Suite

Pay particular attention to lifecycle callbacks, validation, ownership and construction paths, sorted collection comparators,
Templates, serialization, and Jackson inputs. These areas intentionally distinguish between the construction-time Builder
graph and the completed model graph.

## Optional Mechanical Starting Point

The [**best-effort convenience script**](assets/migrate-3x-to-4x-builder-first.sh) performs only a small set of mechanical
3.x-to-4.0 edits. It is not a
KlumAST migration tool: it does not promise a compiling project, understand application semantics, or replace the
checklist below. Run it only from the **schema module directory**—the Gradle subproject containing the Schema's
`src/main` and `src/test` sources—not from a multi-module project's top-level directory. That module must be in a
**clean, disposable Git worktree**. Review its diff immediately, then compile, run a representative model, and fix the
remaining compiler errors with this guide.

Use this order: update the schema module to the target KlumAST version, run the script, inspect the diff, then commit it
as a deliberate migration starting point or revert it. Continue with the [Template migration guidance](Migration.md#template-creation-and-scoped-application), this checklist, and compilation. The
canonical creation/application example is executable in
[`TemplatesDocumentaryTest#'applies one scoped template to multiple service configurations'`](../../klum-ast/src/test/groovy/com/blackbuild/klum/ast/TemplatesDocumentaryTest.groovy).

It rewrites public schema-annotation imports, changes the deprecated `@DelegatesToRW` spelling to
`@DelegatesToBuilder`, migrates Layer 3 annotation imports such as `@AutoCreate`, copy annotations such as `@Overwrite`,
and `KlumModelException`/`KlumValidationException` imports. It also converts only current-target Groovy `Validator`
reporting/suppression calls and direct type-qualified Template creation calls:

| Established spelling | Mechanical starting point |
| --- | --- |
| `Foo.Create.Template(...)` | `Foo.Create.Template.With(...)` |
| `Foo.Create.TemplateFrom(source)` | `Foo.Create.Template.From(source)` |
| `Foo.Template.Create(...)` | `Foo.Create.Template.With(...)` |
| `Foo.Template.CreateFrom(source)` | `Foo.Create.Template.From(source)` |

The Template rewrites are intentionally narrow. The script leaves `Foo.Template.With` and `WithAll` scoped application,
variables such as `type.Template.Create`, dynamic/custom calls such as `holder.Service.Template.Create`, method
references, comments, and quoted/script content unchanged. It recognizes imported direct model names (and direct nested
model names), not fully qualified types or expression/property chains. It preserves the argument text of a recognized
direct call, but does not promise that the result compiles.

It intentionally does **not** rewrite internal packages, `ValidatorBase`, validation result readers, explicit-target
`Validator` calls, fully qualified type references, Builders, factories, relationships, lifecycle structure, or any other
semantic migration.

Do not broaden this script by guessing package destinations or rewriting unresolved compiler errors. The compilation and
model checks are the handoff from mechanical edits to the actual migration.

## Reading completed validation context

Use the Optional `KlumValidationResult.getModelType()` and `getOwningRelationship()` readers when attributing a saved
completed-validation result. Early findings acquire completed context during materialization; a Builder runtime class is
never published as that Model type. Legacy manually constructed results retain empty context, and an absent incoming
declaration means unknown. See [stored result context](Validation.md#stored-result-context).

`KlumValidationIssue.getOrigins()` adds distinct known producer origins and explicit unavailable contributors. It is
independent of member text and the result's incoming declaration. `KlumValidationResult.getIssues()` is now an
unmodifiable live view: replace direct collection insertion with `addIssue()`, and remove collection mutation from
consumers. Do not share issue instances between results; combined origins belong to one result. See
[stored issue origins](Validation.md#stored-issue-origins). The optional Bean adapter now records `BEAN_CONSTRAINT`
with annotation Class, actual violation template and descriptor default template; these facts do not establish a declaring
Schema member or unique constraint occurrence. See [stored Bean constraint facts](Validation.md#stored-bean-constraint-facts)
and the [captured result example](Validation.md#reading-a-captured-validation-result) for clients replacing text-based attribution.

## External lifecycle type participants

Schema type annotations may now select external mutating lifecycle participants; creators remain field-only.
Type handlers receive the visited Builder, with null containing Builder/name at root. See
[Lifecycle Participants](Lifecycle-Participants.md#type-mutation) for ordering and inherited annotation lookup.

## Builder Lifecycle Field Types

Builder lifecycle code preserves ordinary declared collection and map element types. A statically checked `@Default` or
`@AutoCreate` method can use the inferred type directly; no source-side cast is required:

(See: `ModelPhasesDocumentaryTest#'preserves simple collection types in Builder lifecycle code'`.)

```groovy
@DSL
class CustomerRoster {
    List<String> customers = ['central:primary']
    String primaryCustomer

    @Default
    @CompileStatic
    void selectPrimaryCustomer() {
        customers.each { String customer ->
            primaryCustomer = customer.split(':', 2)[0]
        }
    }
}
```

## Detailed Migration Rules

- Replace direct construction with generated factories. Completed DSL Objects are not client-constructed.
- Move post-construction `model.apply { ... }` calls into the original `Create.With { ... }` callback, a Template, or another
  factory input. Completed models expose no generated `apply` method.
- Stop calling `KlumInstanceProxy.getProxyFor(model)`. The deprecated compatibility adapter accepts Builders only. Completed
  model technical state belongs to the Model companion and supported public utilities.
- `KlumRwObject` and `$_RW` are removed in 4.0. Name generated `Foo_DSL.Builder<Foo>` interfaces and use
  `@DelegatesToBuilder`; an inherited `Child_DSL.Builder<Child>` remains a `Parent_DSL.Builder<Child>` and has the one
  `KlumBuilder<Child>` capability required by Builder-producing APIs. The legacy `@DelegatesToRW` annotation remains a
  deprecated source alias. Builders do not expose
  the former `getDSLInstance()` or `getRwInstance()` identity aliases.
- Build all owned children through the parent Builder lifecycle. Do not call `Child.Create.With` directly from inside a
  parent construction callback: that would start a second lifecycle, which is forbidden. Use the generated child method on
  the parent Builder. For polymorphic relationships, `child(ConcreteChild)` remains the dynamic Class-selection form;
  `child(ConcreteChild.Create)` provides an exact static Builder delegate. Passing `Create` here is contextual selection in
  the current session, not a root factory invocation.
- Pass an existing completed DSL Object only to a `FieldType.LINK` relationship. Completed objects cannot become newly owned
  composition. Use a Template when an existing object is intended as a reusable recipe; applying it rehydrates fresh
  Builders.
- A completed Model contributes values and can supply [enum field metadata](Copy-Strategies.md#enum-field-metadata)
  on eligible replacements. Maps supply values. Marked Templates add immutable recipe replay, and same-session unsealed
  Builders add an ephemeral snapshot of pending actions. Never use a sealed or cross-session Builder as a live recipe.
- Keep deferred Builder actions below phase 40. `applyLater` and `scheduleApplyLater` now fail immediately at
  `INSTANTIATE` or later, including during Template replay.

## Implementation Details

The migration checklist above is sufficient for ordinary Schema and Model work. For the Builder/materialization boundary,
generated producer projection, lifecycle state, and the public-versus-synthetic generated API, see
[Behind the Curtain#builder-first-materialization](Behind-the-Curtain.md#builder-first-materialization).

## Opt-in structured Builder input

Input failure stops ordered traversal and can leave earlier effects and partial Builder state. Callers must no longer
rely on whole-document preflight. See [ordered structured-input failures](Migration.md#ordered-structured-input-failures).

For caller-parsed Map/List/scalar data that should invoke admitted domain Builder operations, see
[Structured Input](Structured-Input.md). Recompile and package Schema-generated metadata for this route. It adds no
parser and leaves named-parameter/Jackson behavior unchanged. Use an already-prepared active Builder when early
callbacks require Schema-specific dependencies; later LINK assignment does not supply earlier callbacks.

Self-contained keyed structured documents require the actual external key member. Supplied
caller-key direct children now require their key before allocation; optional absent children remain legal. Explicit
rootKey, active Builders, fixed/derived/Cluster keys and outer keyed Map entries retain authority and forbid inner
identity. Default keyed-root JSON Schema now requires its key and describes self-contained documents rather than
external-key payloads. Align compiler/runtime/plugin versions and recompile Schemas, including binary parents.
See [explicit structured construction keys](Migration.md#explicit-structured-construction-keys) for migration details.
Caller-pre-keyed bodies can explicitly select `klumSchema.jsonSchema.bodyRootTypes`; the separately named body artifact
omits root identity and preserves child positions. See
[Builder-body schema selection](Migration.md#caller-pre-keyed-builder-body-schemas).

Concrete virtual-field mappings now enter their existing child configuration interval before `PostApply` and the sink.
Use the bounded [virtual-scope contract](Structured-Input.md#concrete-virtual-builder-scopes), with matched/recompiled
artifacts; a returned Builder is already past that interval. See [migration](Migration.md#concrete-virtual-structured-scopes).

## Templates, Serialization, and Jackson

Templates remain client-facing DSL Object recipes. Every owned node created in Template mode has persistent Template
identity, while pre-existing ordinary `LINK` targets retain their identity. Every application copies the recipe into a
fresh ordinary Builder graph, so ownership, paths, lifecycle callbacks, and validation belong to the recipient construction.

A Template `applyLater` recipe must address the fresh Builder through its closure delegate. Capturing a Builder in a local
variable or holder is rejected because a completed recipe must not retain construction state. The complete graph of other
captured recipe values must be serializable so the detached recipe remains serializable. Java serialization preserves the
Template companion and immutable recipe state, but never Builders, Construction sessions, scopes, or mutable recipe
collections. Ordinary completed models retain no deferred actions.

Owning-declaration metadata is recaptured from accepted recipient claims when applying Templates or copying single
children; the source declaration never adopts an old owner. Templates retain accepted definition declarations internally
and remain rejected by public Object support. Java persistence is qualified only within the same KlumAST version with
compatible available Schema definitions. Regenerate old serialized Models/Templates from source configuration/recipes
on upgrade; no historical stream or Schema-evolution compatibility is promised. Direct copied-container placements
establish no authoritative claim, so their metadata remains empty while aliases and copy semantics stay intact. Empty
metadata does not identify a root; see
[Completed Object Support](Completed-Object-Support.md#templates-copies-and-imports).

The internal generated `$proxy` field uses a sealed common Model/Template companion solely for cross-package generated
linkage. It is not client API. Use `KlumObjectSupport.of(object)` for supported completed-object paths, structure, and
stored validation; do not build integrations on companion classes or raw metadata. The supported construction-string
getter is `getConstructionPath()`; see [#390](https://github.com/klum-dsl/klum-ast/issues/390) and
[ADR 0006](https://github.com/klum-dsl/klum-ast/blob/master/docs/adr/0006-completed-object-support.md).

`getValidation().getSubtreeResults()` returns every stored validation result for the target and its owned composition
subtree, including clean results with no issues. Objects without a stored result are omitted.
Use `KlumObjectSupport.getValidation()` directly; the preliminary `Validator` result readers are removed in 4.0 rather
than retained as deprecated adapters.

Jackson import now binds externally owned data to public Builder configuration through resolved property metadata. Missing input preserves source
initializers and later defaults; present values, `null`, and containers replace current Builder state authoritatively between
`PostCreate` and `PostApply`. Derived output can be exposed as Jackson read-only output and is recomputed by the single
normal lifecycle rather than rebound.

Rename migrated JSON with `@JsonAlias` while keeping the new `@JsonProperty` name canonical. Configured naming strategies,
mixins, ignore/access rules, and unknown-property policy are resolved by Jackson. Ambient Templates, `@Overwrite`, and
`copyFrom` no longer affect JSON input. See [Jackson Integration](Jackson-Integration.md) and
[ADR 0009](https://github.com/klum-dsl/klum-ast/blob/master/docs/adr/0009-jackson-interoperability.md).

`LINK` import requires an explicit reference schema, property conversion, or lifecycle resolution. Put
`@JsonIdentityInfo` on the target type and `@JsonIdentityReference(alwaysAsId = true)` on each `LINK` for standard Jackson
identity handling. Backward and forward ids resolve against completed targets or Builders allocated in the same import
session. Inline objects are not accepted as `LINK` input. Output must choose its own explicit representation and may use a
custom deliberate inline serializer when the external format requires it.

Marked Templates are rejected as JSON values so recipe actions cannot be silently lost; rehydrate a fresh ordinary model
before serialization. Jackson views, formats, inclusion, Simple Value codecs, mixins, and polymorphic owned types remain
supported, but creator, model-setter, foreign Jackson Builder, owned completed-model deserializer, and managed/back-reference
annotations cannot replace the Klum Builder lifecycle.

Do not treat JSON/YAML output as a Klum persistence or round-trip format. Completed models serialize through ordinary
Jackson APIs, KlumAST adds no wire metadata, and external version properties remain Schema-controlled data.
Each importer operation accepts one input and owns one lifecycle; YAML documents and exported projections never establish
Jackson-owned composition or cross-input overwrite semantics.

### Structured String converter projections

Field closures, same-compilation non-DSL values and external adapters can supply structured input through an exact
public String or CharSequence Builder projection consuming a String scalar. This does not change DSL-object producer ownership or admit a missing/colliding
projection. C1-qualified compiled domain parameters retain their constraint authority; other origins supply structural
String schemas. Recompile matched artifacts; see [migration](Migration.md#charsequence-scalar-routes) and
[converter authoring](Converters.md#structured-string-input).

## Structured application during construction

Generated Builder contracts inherit the two void `KlumBuilder.applyStruct(Map<?, ?> body[, String sourceName])` forms.
Use them inside an active ordinary construction session; completed Models expose neither method. Each successful call
runs one PostApply without completing construction or replaying PostCreate. See
[active structured Builders](Structured-Input.md#apply-to-an-active-builder) for examples and session/key restrictions.
