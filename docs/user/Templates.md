# Templates

Templates are completed DSL Objects marked as reusable construction recipes. Applying a Template copies its non-null and
non-empty values into a fresh Builder graph. Nested DSL Objects are rehydrated recursively, Collections are copied, and
Simple Values are retained. A Template is never adopted directly as owned composition.

Template identity is persistent and graph-wide. Every owned node created by `Create.Template.With` is marked as a Template and
keeps its breadcrumb and model path; a completed object supplied to a `FieldType.LINK` field remains the same ordinary
model. Templates cannot be assigned directly to any relationship, including `LINK`: apply them through `Template.With`,
`copyFrom`, or another Template/copy API so KlumAST can build a fresh owned graph.

When `copyFrom` applies a Template to an already populated scalar `LINK` with default or explicit `MERGE`, an ordinary
completed LINK value in the Template replaces the recipient's completed target by identity. A null LINK value preserves
the recipient's target. Neither referent replays lifecycle or validation; the containing Template's recipe still replays
on the recipient. See [scalar copy strategies](Copy-Strategies.md#merge).

Deferred `applyLater` actions live only in immutable Template recipe state, never in ordinary completed models. Recipe
closures are detached and their captured graph is checked when the Template materializes. Captured Builders and
non-serializable values are rejected. Template identity and recipe state survive Java serialization; Builders,
Construction sessions, active Template scopes, and mutable recipe collections are not serialized.

Accepted Template-definition relationship declarations are retained internally. Applying a Template or copying a single
child captures the recipient's owning field afresh; public `KlumObjectSupport` still rejects the Template and its owned
nodes. See [owning declarations for Templates/copies](Completed-Object-Support.md#templates-copies-and-imports), including
the authoritative-claim versus absent copied-container metadata policy. Java-serialized Template identity, recipes and
accepted declarations are qualified within the same KlumAST version with compatible available Schema definitions. Historical
serialized forms are not promised; regenerate serialized Templates from source recipes when upgrading.

## Creating Templates

Ignorable fields of the template (key, owner, role, transient, or marked as `FieldType.IGNORED`) are never copied over.
Map donors can supply [Builder-only construction input](Copy-Strategies.md#builder-input) to `copyFrom`. Root
creation lives below `Create`: use `Create.Template.With` for a map and/or configuration closure, and
`Create.Template.From` for a DelegatingScript file or URL. Classpath loading through `Create.Template.FromClasspath`
accepts both delegating and ordinary scripts, as described [below](#loading-templates-from-the-classpath). Direct Template
definition behaves like a normal factory result with these
differences:
 
 - the result is always unkeyed (setting the key to null in case of a keyed class)
 - Lifecycle methods (`@PostApply`, `@PostCreate`) are not called
 - The template does not participate in KlumPhases (especially: no validation is performed)
 - provides a non-abstract implementation for abstract classes, implementing all possible methods empty or returning null
 
(See: `TemplatesDocumentaryTest#'creates an unkeyed reusable template without lifecycle callbacks'`.)

```groovy
@DSL
class ServiceConfiguration {
    @Key String name
    String region
}

def template = ServiceConfiguration.Create.Template.With {
    region 'eu-central'
}

assert template.name == null
```

Templates are also correctly applied when using inheritance: a template defined for a parent class is applied when
creating child-class instances, and child template values can override parent templates. The focused regression coverage
is in `BoundTemplatesSpec.groovy`.

Template-specific methods are pooled in the static `Template` field of each DSL class. Its public generated contract is
`Foo_DSL.TemplateScope`. `Template` is the scoped-application handler: `Template.With` and `Template.WithAll` apply one or
more recipes while the supplied body creates ordinary models. The deprecated 4.x compatibility aliases `Template.Create`
and `Template.CreateFrom` still forward to the canonical creation operations, but new code must use
`Create.Template.With` and `Create.Template.From`.

For final 4.0 RC users that explicitly declared the generated handler type, rename `Foo_DSL.Template` to
`Foo_DSL.TemplateScope` and recompile. There is intentionally no compatibility alias; `Foo_DSL.Factory.Template` remains
the separate type of the `Foo.Create.Template` root-creation field.

When a Spock test needs existing materialized Templates through `setup`, a feature, and `cleanup`, use the separately
published `TemplateScope` test-support API rather than a callback wrapper. The Schema or Model plugin provides it automatically on
the test classpath; only direct Java/Groovy consumers that apply neither plugin declare its coordinate explicitly. The
concise lifecycle pattern and both dependency paths are in
[Testing Models and Schemas](Testing-Models-and-Schemas.md#reuse-templates-across-a-spock-feature).

(See: `TemplatesDocumentaryTest#'creates a template from a DelegatingScript file'`.)

```groovy
def template = ServiceConfiguration.Create.Template.From(new File('service-template.groovy'))
```

## Templates in a class hierarchy

Ordinary Groovy property syntax selects the receiver's generated `Create` factory and `Template` scope, including
when an abstract DSL superclass also has a Template implementation. Use the same syntax for dynamic Groovy, static
Groovy, and Java callers. Unrelated user-defined static properties keep their ordinary inheritance behavior.

(See: `StaticEntryPointInheritanceTest#'applies child Templates below an abstract application'`.)

```groovy
@DSL
abstract class Application {
    String name
}

@DSL
class OrderApplication extends Application {
    String orderQueue
}

def parentTemplate = Application.Create.Template.With { name 'shared' }
def childTemplate = OrderApplication.Create.Template.With { orderQueue 'orders' }

def application = Application.Template.With(parentTemplate) {
    OrderApplication.Template.With(childTemplate) {
        OrderApplication.Create.One()
    }
}

assert application.name == 'shared'
assert application.orderQueue == 'orders'
```


## Loading Templates from the classpath

`Create.Template.FromClasspath()` loads the same conventional configuration as `Create.FromClasspath()`:
`META-INF/klum-model/<fully-qualified-model-type>.properties` must contain a `model-class` entry naming the compiled
Groovy script class. For example, `META-INF/klum-model/recipes.Environment.properties` contains:

```properties
model-class=recipes.DefaultEnvironment
```

The no-argument overload uses the current thread context class loader. The `ClassLoader` overload uses the supplied
loader for both the marker and script class. Missing markers, missing `model-class` entries, unavailable script classes,
and script failures retain the ordinary classpath factory's diagnostics and causes.

Java clients can name the generated public Template factory contract:

```java
Environment_DSL.Factory.Template factory = Environment.Create.Template;
Environment defaults = factory.FromClasspath();
Environment loadedWith = factory.FromClasspath(loader);
```

Groovy uses the same operations, including under `@CompileStatic`:

```groovy
def defaults = Environment.Create.Template.FromClasspath()
def loadedWith = Environment.Create.Template.FromClasspath(loader)
```

The script form determines how the Template is created:

| Script result/form | Behavior |
| --- | --- |
| `DelegatingScript` | Configures a Template directly, without ordinary lifecycle callbacks, graph phases, or validation. Deferred actions remain recipes for replay. |
| Ordinary script returning a marked Template | Executes the script and returns that Template unchanged, including its recipe state. |
| Ordinary script returning an ordinary Model | Executes the script normally, then copies its completed Model into a fresh value-only Template snapshot. |

For a delegating script, the following abbreviated example defines `recipes.DefaultEnvironment`. The Schema's
`Environment` has a keyed `name`, `region`, and `identifier`.

(See: `ClasspathTemplateTest#'loads a classpath recipe and replays it into fresh environments'`.)

```groovy
// Compiled classpath script: recipes.DefaultEnvironment
package recipes

import groovy.transform.BaseScript
@BaseScript(DelegatingScript) import groovy.util.DelegatingScript
region 'eu-central'
applyLater { identifier name.toUpperCase() }
```

Consumer code:

```groovy
def defaults = Environment.Create.Template.FromClasspath()
def catalog = Environment.Template.With(defaults) {
    Environment.Create.With('catalog') { }
}
assert catalog.identifier == 'CATALOG'
```

### Ordinary scripts produce value snapshots

An ordinary script can return a Model created with `Create.With`, `Create.One`, or another ordinary factory. Its normal
lifecycle, phases, deferred actions, and validation run before snapshot conversion. If the script or validation fails,
loading fails with the existing classpath factory diagnostic; conversion does not bypass that failure.

The snapshot uses the existing `copyFrom` rules: it copies eligible values and owned composition into fresh graph-wide
Template nodes, ignores the original root key and other excluded fields, preserves the concrete Model subtype, and
retains ordinary `LINK` targets by identity. Copy strategies, Schema field initializers, and active Template defaults
still apply, as with `Create.Template.With { copyFrom model }`. Value-only describes the ordinary source: an active
Template scope can independently contribute its own deferred recipes to the new Template. The original Model remains
an ordinary Model.

Completed deferred actions cannot be recovered as recipes. Their resulting values may be copied, but those actions do
not replay for recipients. Lifecycle-derived values may also be copied; each recipient then runs its own normal lifecycle.
For example, the identifier computed from `seed` stays `SEED` when a recipient is named `catalog`:

(See: `ClasspathTemplateTest#'snapshots an ordinary script after its lifecycle without retaining deferred actions'`.)

```groovy
// Ordinary compiled classpath script: recipes.DefaultEnvironment
package recipes

Environment.Create.With('seed') {
    region 'eu-central'
    applyLater { identifier name.toUpperCase() }
}
```

Consumer code:

```groovy
def defaults = Environment.Create.Template.FromClasspath(loader)
def catalog = Environment.Template.With(defaults) {
    Environment.Create.With('catalog') { }
}
assert defaults.name == null
assert catalog.identifier == 'SEED'
```

When the ordinary script should retain deferred recipes, explicitly return `Environment.Create.Template.With { ... }`
instead. That returned Template is preserved unchanged. Classpath loading does not change `Template.With`/`WithAll`
application scope or the behavior of `Create.Template.From(File|URL)`.

## Nested Builder composition

Defining a Template is its own nested composition scope. A source-visible converter may therefore use a normal
`Child.Create.With(...)` implementation while the generated Builder converter twin creates a Template-owned child.
Those children carry Template identity and run no lifecycle or validation until the Template is rehydrated into an
ordinary root creation. This scope takes precedence when a Template is defined inside an active Construction session;
after it exits, ordinary `Create.AsBuilder` calls continue in that original session. `Template.With` and
`Template.WithAll` only apply recipes and do not open Template-definition composition.

(See: `TemplatesDocumentaryTest#'defines a Template through a fluent child converter'`.)

```groovy
@DSL
class Parent {
    Child child
}

@DSL
class Child {
    String value

    static Child fromString(String value) {
        Child.Create.With(value: value)
    }
}

def template = Parent.Create.Template.With {
    child 'template-child'
}

Parent.Template.With(template) {
    def registry = Parent.Create.One()
    assert registry.child.value == 'template-child'
}
```

There are currently four options to apply templates; all examples use the following class and template:

```groovy
@DSL
class Config {
    String url
    List<String> roles
}

def template = Config.Create.Template.With {
    url "http://x.y"
    roles "developer", "guest"
}
```
 
## `copyFrom()`

The effective Builder signature `copyFrom(Object)` is reserved for framework copying. Schema-authored Builder
operations that collide with it, including inherited, erased generic and default-argument-generated forms, fail
compilation. Rename the operation and recompile the affected Schemas. Distinct overloads such as `copyFrom(String)`
remain allowed. Already compiled conflicting Schemas retain their old behavior; this compiler check provides no runtime
repair. See the [migration boundary](Migration.md#reserved-builder-copy-signature).

Using `copyFrom`, one can explicitly apply a template to a single Object to be created:

(See: `TemplatesDocumentaryTest#'copies a template into one completed service configuration'`.)

```groovy
def c = Config.Create.With {
    copyFrom template
    url "z"
}

// more convenient using the named parameters syntax
def c2 = Config.Create.With(copyFrom: template) {
    url "z"
}
```

In both notations, the `copyFrom` entry should be the first, otherwise it might override values set before it. A marked
Template contributes both values and recipe actions. An ordinary completed Model contributes values and can transfer
[enum field metadata](Copy-Strategies.md#enum-field-metadata) on eligible replacements. See
[Copy Strategies#copy-source-protocol](Copy-Strategies.md#copy-source-protocol) for the complete copy-source rules.

## Template.With()
 
`Template.With()` provides scoped templates. It takes a template and a closure, and the template is automatically 
applied to all instance creations within that closure.
 
Usage:

(See: `TemplatesDocumentaryTest#'applies one scoped template to multiple service configurations'`.)

```groovy
def template = Config.Create.Template.With {
    url "http://x.y"
    roles "developer", "guest"
}

def c, d
Config.Template.With(template) {
    c = Config.Create.With {
        roles "productowner"
    }
    d = Config.Create.With {
        roles "scrummaster"
    }
}

assert c.url == "http://x.y"
assert c.roles == [ "developer", "guest", "productowner" ]
assert d.roles == [ "developer", "guest", "scrummaster" ]
```

## With an Anonymous Template
`Template.With` can also be called using only named parameters, creating a temporary, anonymous template:

```groovy
Config.Template.With(Config.Create.Template.With(url: "http://x.y")) {
    c = Config.Create.With {
        roles "productowner"
    }
}
```

could be written as:

(See: `TemplatesDocumentaryTest#'applies named values through an anonymous scoped template'`.)

```groovy
Config.Template.With(url: "http://x.y") {
    c = Config.Create.With {
        roles "productowner"
    }
}
```

## Templates for Collection Factories

When using the optional collection factory (see [Basics#collections-of-dsl-objects](Basics.md#collections-of-dsl-objects)), a template can directly be
specified, either explicitly or as an anonymous template. This template is automatically valid for all elements
that are created inside this collection factory:

(See: `TemplatesDocumentaryTest#'applies one collection-factory template to every created server'`.)

```groovy
Config.Create.With {
    servers(isCluster: true) { // factory with template
        server("x") {}
        server("y") {}
    }
}
```

Since the collection factory can be called multiple times, this allows a very concise syntax:

```groovy
Config.Create.With {
    servers(isCluster: true) { // template is only valid in this block
        server("x") {}
        server("y") {}
    }
    servers(isCluster: false) { // use different template
        server("a") {}
        server("b") {}
    }
    servers(myServerTemplate) { // use yet another template
        server("i") {}
        server("j") {}
    }
}
```

## Expanding Template lists into one relationship

Use `withTemplates` inside a collection factory when several existing Templates should become separate values of that
one relationship. It accepts an `Iterable` and a required trailing configuration closure. Each Template is rehydrated
immediately as exactly one fresh owned child in the current Construction session; the closure configures that child once,
and the Template object itself is never inserted into the relationship. Use an empty closure for pure expansion.

(See: `TemplatesDocumentaryTest#'expands reusable member Templates into one relationship'`.)

```groovy
@DSL
class Team {
    List<Member> members
}

@DSL
class Member {
    String name
    String role
    boolean active
}

def admin = Member.Create.Template.With(name: 'admin', role: 'administrator')
def reader = Member.Create.Template.With(name: 'reader', role: 'reader')

def team = Team.Create.With {
    members {
        withTemplates([admin, reader]) {
            active true
        }
    }
}

assert team.members*.name == ['admin', 'reader']
assert team.members*.active == [true, true]
```

`withTemplates` accepts only an `Iterable` of marked Templates plus the trailing child-Builder closure. Repeated calls
append fresh children in invocation and iteration order. The complete input is checked before any closure invocation or
child attachment, so an ordinary completed DSL Object in the batch fails without partially changing the relationship.
The same closure runs once for every fresh child after its recipe has been replayed and before its normal `@PostApply`
lifecycle callback. It receives no Template argument; its `DELEGATE_ONLY` delegate is the fresh child Builder.

This is direct, field-local recipe expansion: it installs no temporary Template default, and a later child creator in the
same collection factory is unaffected. Use `Template.WithAll` instead when the goal is to establish type-wide defaults
while a body creates objects. `withTemplates` is not generated for `LINK` collections because Templates cannot be link
targets; `OPTIONAL_LINK` collections may own the freshly rehydrated children.

For map relationships, normal key derivation and duplicate handling remain in effect. A keyed Template remains unkeyed by
definition, so a map of keyed elements still needs a key source available during creation; an existing `keyMapping` on
the relationship can derive it from another copied Template value. If two expanded children derive the same map key, the
later child replaces the earlier value just as with the existing collection-factory operations.

## Template.WithAll()

`Template.WithAll` is a convenient way of applying multiple templates at one. It takes one of the following arguments:

- a List of template objects, which are applied to their respective classes (templates for abstract classes are applied
to the real class)
- a Map of classes to a Map. Uses the convenience syntax to create anonymous templates on the fly

Instead of writing something like this:

```groovy
Environment.Template.With(defaultEnvironment) {
    Server.Template.With(defaultServer) {
        Host.Template.With(defaultHost) {
            Config.Create.With {
                // ...                    
            }
        }
    }
}
```

One can also write:

(See: `TemplatesDocumentaryTest#'applies templates for multiple configuration types in one scope'`.)

```groovy
Config.Template.WithAll([defaultEnvironment, defaultServer, defaultHost]) {
    Config.Create.With {
        // ...                    
    }
}
```

or, using anonymous templates:
```groovy
Config.Template.WithAll((Environment) : [status: 'valid'], (Server) : [os: 'linux', arch: 'x64'], (Host) : [user: 'deploy']) {
    Config.Create.With {
        // ...                    
    }
}
```

Note that Groovy requires the key object to be in parentheses if it is not a String.

## Templates for Abstract Classes

For abstract classes, the compiler generates an internal concrete Template Model and a separate concrete
Template-only Builder. Abstract completed-Model methods retain placeholder implementations; validation does not run
during Template definition. Ordinary construction of an abstract Model remains unavailable.

Parent field recipes work through map/closure creation, scoped application, and `copyFrom`. Abstract
[`@Builder.Method` operations](Inheritance.md#abstract-builder-operations) remain Builder-only and never appear on the
Template Model. Invoking one during Template definition throws a precise error asking you to define the Template on a
concrete subtype which implements the operation. Concrete-subtype Templates execute their actual Builder behavior.

(See: `AbstractBuilderTemplateTest#'abstract parent field recipes support creation scope and copyFrom with abstract operation #operation'`
and `AbstractBuilderTemplateTest#'unrealized Template operations throw precisely for direct and inherited concrete calls: #indirect'`.)

(See: `TemplatesDocumentaryTest#'creates a template implementation for an abstract configuration type'`.)

```groovy
@DSL
abstract class RetryPolicy {
    String name
    abstract int retries()
}

def template = RetryPolicy.Create.Template.With {
    name 'resilient'
}
```


## Order of precedence

A [lexical root initializer](Convenience-Factories.md#initialize-a-root-before-postcreate) receives the ordinary
root Builder after its active Templates have been copied. Template creation skips initialization. If an ordinary
script creates a matching root before its result is snapshotted as a Template, that ordinary root is eligible.

The order of precedence is

- initialization / constructor values
- values in a custom create method
- templates of parent classes
- own templates
- explicit setter methods

The following example shows a child template overriding parent defaults, with an explicit configuration value taking
highest precedence.

(See: `TemplatesDocumentaryTest#'lets child templates and explicit configuration override parent defaults'`.)

```groovy
@DSL
class Parent {
    String name = "default"
}

@DSL
class Child extends Parent {
}

def parentTemplate = Parent.Create.Template.With {
    name "parent-template" // overrides default value
}

def childTemplate = Child.Create.Template.With {
    name "child-template" // overrides parent template value
}

Child.Template.WithAll([parentTemplate, childTemplate]) {
  def c = Child.Create.One()

  assert c.name == "child-template"
 
  def d = Child.Create.With {
     name "explicit" // overrides template value
  }
 
  assert d.name == "explicit"

}

```

Collection values from Templates and DSL adder methods are added in declaration order. To replace inherited collection
values, assign the collection directly; `Copy Strategies` can also alter the behavior.

(See: `TemplatesDocumentaryTest#'lets explicit collection assignment replace inherited template values'`.)

```groovy
@DSL
class Parent {
    List<String> names = ["default"]
}

@DSL
class Child extends Parent {
}

def parentTemplate = Parent.Create.Template.With {
    names "parent" // replaces default value
}

def childTemplate = Child.Create.Template.With {
    names = ["child"] // replaces parent template values
}

Child.Template.WithAll([parentTemplate, childTemplate]) {
  def c = Child.Create.With {
    names = ["explicit"] // replaces template values
  }

  assert c.names == ["explicit"]
}
```

## `applyLater` and Templates

As stated in [Model Phases](Model-Phases.md), Templates can contain `applyLater` closures. These actions are not executed on the Template;
they are detached as recipe state and cloned into every fresh recipient Builder. The closure must address that fresh
Builder through its delegate. Capturing any Builder, even through a serializable holder, is rejected. Other captured values
must be serializable so the Template recipe remains serializable with its companion state.

(See: `TemplatesDocumentaryTest#'replays a template applyLater recipe for each completed configuration'`.)

```groovy
def template = ServiceConfiguration.Create.Template.With {
    applyLater {
        identifier name.toUpperCase()
    }
}

def catalog, billing
ServiceConfiguration.Template.With(template) {
    catalog = ServiceConfiguration.Create.With { name 'catalog' }
    billing = ServiceConfiguration.Create.With { name 'billing' }
}

assert catalog.identifier == 'CATALOG'
assert billing.identifier == 'BILLING'
```

## Structured input Templates

A caller that has already parsed a document can define a Template from its keyless body. The source name is an opaque
identity for diagnostics; KlumAST does not open it. Omit it to use a generated diagnostic label. For a keyed root, omit its key: each recipient supplies its own.
Nested direct children retain their own key rules, and the outer entry supplies the identity of a keyed Map child.

(See: `StructuredInputTemplateDocumentaryTest#'parsed keyless bodies define ordinary reusable Template recipes'`.)

```java
Deployment template = Deployment.Create.Template.FromStruct(parsed, "deployment.yaml");
```

(See: `StructuredInputTemplateDocumentaryTest#'parsed keyless bodies define ordinary reusable Template recipes'`.)

```groovy
// Relevant Schema members (as in the documentary fixture):
@DSL class Deployment {
    @Key String name
    String region
    Service primary
    Map<String, Service> services
    @Builder.Method void locate(String value) { region = value }
}
@DSL class Service { @Key String name; String image }

def ordinary = Deployment.Create.Template.With {
    locate 'eu'
    primary('api') { image 'api:1' }
    service('worker') { image 'worker:1' }
}
def parsed = [locate: 'eu', primary: [name: 'api', image: 'api:1'],
              services: [worker: [image: 'worker:1']]]
def template = Deployment.Create.Template.FromStruct(parsed, 'deployment.yaml')
Deployment.Template.With(template) {
    def production = Deployment.Create.With('production')
}
```

For the same keyless root recipe, caller-parsed YAML supplies:

(See: `StructuredYamlDocumentaryTest#'caller parsed keyless YAML defines a reusable Template recipe'`.)

```yaml
locate: eu
primary:
  name: api
  image: api:1
services:
  worker:
    image: worker:1
```

The direct child `primary` carries its own key; the Map child gets `worker` from the outer entry. The root key belongs
to the eventual recipient. Selecting the Template and entering `Template.With` remain caller code, with no YAML keyword.

Definition executes admitted operations and converters to configure the recipe, but runs no lifecycle callbacks or
phases. Applying it creates fresh recipient Builders and runs the normal lifecycle. Input is processed in order; a failure
returns no Template, but earlier configuration side effects are not rolled back. The ordinary Builder application route still requires an active ordinary Builder. See [structured input](Structured-Input.md) for admitted forms and
[construction keys](Structured-Input.md#construction-keys) for nested identity.

See [`StructuredInputTemplateDocumentaryTest`](../../klum-ast/src/test/groovy/com/blackbuild/klum/ast/runtime/internal/StructuredInputTemplateDocumentaryTest.groovy),
“parsed keyless bodies define ordinary reusable Template recipes” ([#953](https://github.com/klum-dsl/klum-ast/issues/953)).

The inline YAML path is exercised by
[`StructuredYamlDocumentaryTest`](../../klum-ast/src/test/groovy/com/blackbuild/klum/ast/runtime/internal/StructuredYamlDocumentaryTest.groovy),
“caller parsed keyless YAML defines a reusable Template recipe” ([#1015](https://github.com/klum-dsl/klum-ast/issues/1015)).

### Owned child sequences in structured Templates

[Owned child sequences](Structured-Input.md#owned-child-sequences) use ordinary Template definition and recipient copying.
Definition runs no ordinary child lifecycle. Equal entries may collapse in a Template's destination Set; application
copies the retained recipe into fresh recipient Builders with normal ownership and lifecycle, without replaying discarded
input operations. List and comparator-backed SortedSet/NavigableSet retain their ordinary supported recipe behavior.
