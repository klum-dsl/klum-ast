# Basics

KlumAST consists of a number of Annotations: 

- `@DSL` annotates all domain classes, i.e. classes of objects to be generated via the DSL.
- `@Key` annotates the optional key field of a dsl object (see below).
- `@Owner` annotates one or more framework-managed owner fields of a DSL Object. They provide backlinks for navigation; they are not ordinary configuration values.
- `@Field` is an optional field to further configure the handling of specific fields (esp. naming).
- `@Validate` provides automatic validation of model values.
- The optional `klum-ast-bean-validation` module is the currently available pluggable validation provider; it adds Jakarta Bean Validation checks during the validation phase.
- `@PostCreate` and `@PostApply` are examples of lifecycle annotations. [Model Phases](Model-Phases.md) defines the complete lifecycle contract.

## `@DSL`
DSL is used to designate a DSL/Model object, which is enriched using the AST transformation.

The DSL annotation leads to the creation of a couple of useful methods.

Start a Schema source file with the canonical KlumAST annotation imports. These imports apply to ordinary Schema
annotations regardless of whether the project later adopts a separate Domain API.

```groovy
import com.blackbuild.klum.ast.DSL
import com.blackbuild.klum.ast.Key
import com.blackbuild.klum.ast.Validate
```

## Factory construction

Each instantiable DSL class gets a static field `Create` of either a subclass of `KlumFactory.Keyed` or
`KlumFactory.Unkeyed`, which provides methods to create instances of the class; abstract classed get an
implementation of `KlumFactory` instead.

```groovy
given: // Schema
import com.blackbuild.klum.ast.DSL
import com.blackbuild.klum.ast.Key
import com.blackbuild.klum.ast.Validate

@DSL
class Config {
}

@DSL
class ConfigWithKey {
    @Key String name
}
```
        
allows to create instances with the following calls:
    
```groovy
when: // Model
Config.Create.One()
Config.Create.With(a: 1, b: 2)
Config.Create.With(a: 1, b: 2) { c 3 }
Config.Create.With { c 3 }

ConfigWithKey.Create.One('Dieter')
ConfigWithKey.Create.With('Dieter', a: 1, b: 2)
ConfigWithKey.Create.With('Dieter', a: 1, b: 2) { c 3 }
ConfigWithKey.Create.With('Dieter') { c 3 }
```
The optional closure to the `With` method configures the generated Builder. The `One` method is a shortcut for
`With` without any given values, which makes a nicer syntax (`Config.Create.With()` seems a bit strange, 
`Config.Create.One()` looks better). The factory materializes the completed DSL Object graph before returning it.

If the class contains an static inner class named 'Factory' of the appropriate type or the member `factory` points
to such a class, this class is used as a base
for the generated factory instead. This allows adding additional methods to the factory.

`Create.With` supports named parameters, allowing values to be set concisely. Every map element of
the method call is converted in a setter call (actually, any method named like the key with a single argument will be called):


```groovy
when: // Model
Config.Create.With {
    name "Dieter"
    age 15
}
```

Could also be written as:
```groovy
when: // Model
Config.Create.With(name: 'Dieter', age: 15)
```

Of course, named parameters and regular calls inside the closure can be combined ad lib.

### Named-map Builder calls

A named map is a sequence of ordinary one-argument calls on the generated Builder, not field or property assignment.
Consequently, its keys include the complete public Builder vocabulary: generated field configurators and `setX` methods,
relationship creators and adders, converters, `copyFrom`, inherited operations, and explicit one-argument
`@Builder.Method`s. When a method-first operation has the same name as a field configurator, normal Groovy method
selection still decides which operation runs; `setX` remains the direct-storage spelling.

For statically compiled Groovy, KlumAST publishes this vocabulary as native named-parameter metadata on plain literal maps
passed to `Create.With` and fixed-target single, collection, map, and Cluster relationship creators. Unknown literal keys
and incompatible values therefore fail where the literal is compiled. Overloaded keys use a type broad enough to retain
every existing runtime-valid overload, up to `Object`; the metadata does not change runtime dispatch, lifecycle,
ownership, or materialization.

(See: `NamedMapBuilderOperationsDocumentaryTest#'uses literal map entries as ordinary Builder operation calls'`.)

```groovy
given: // Schema
@DSL
class Library {
    String name
    Publication featured

    @Field(members = 'publication')
    List<Publication> publications
}

@DSL
class Publication {
    String title

    @Field(converters = [{ String value -> URI.create(value) }])
    URI source
    List<String> tags

    @Builder.Method
    String title(Integer edition) {
        title = "Edition $edition"
    }
}

when: // statically compiled Model
def baseline = Publication.Create.With(title: 'Baseline')
def library = Library.Create.With(name: 'City Library') {
    featured(copyFrom: baseline, setTitle: 'Featured') {
        tag 'spotlight'
    }
    publication(
            title: 2,
            source: 'https://example.test/guide',
            tag: 'guide')
}

then:
library.featured.title == 'Featured'
library.publications*.title == ['Edition 2']
```

The static metadata intentionally covers only plain literals at those fixed-target entry points. Map variables keep their
ordinary `Map` contract, while computed-key and spread-map expressions are unsupported on annotated calls under static
compilation. `Create.AsBuilder`, Templates, generic or custom Factory map methods, polymorphic `Class` or typed-Factory
selection, and `FromMap`/import paths are outside this contract. Dynamic Groovy and Java callers retain their existing
runtime and `Map` behavior.

### Explicit null relationship values

Named maps keep normal Builder-method dispatch. An explicit null for a direct `LINK`, `OPTIONAL_LINK`, or composition
relationship (including `setX` keys) can fail overload selection. The `KlumModelException` identifies the Model, Builder
operation/key, and construction path, with the original `MethodSelectionException` as its direct cause.

Omit the key to preserve the Builder's existing configuration. For deliberate clearing, use an explicitly typed setter
inside a Builder closure. Custom mutators that accept null retain their normal behavior. Custom MetaClasses retain
their own dispatch and exceptions; ordinary method lookup is not used to preflight those handlers.

(See: `NamedMapNullRelationshipTest#'omission preserves configuration and typed setters deliberately clear it'`.)

```groovy
import com.blackbuild.klum.ast.DSL
import com.blackbuild.klum.ast.Field
import com.blackbuild.klum.ast.FieldType

@DSL class Graph {
    @Field(FieldType.LINK) Node linked
}
@DSL class Node { String name }

def existing = Node.Create.With { name 'existing' }
def preserved = Graph.Create.With {
    linked existing
    apply([:]) // linked omitted: preserve existing configuration
}
def cleared = Graph.Create.With {
    linked existing
    apply([:]) { setLinked((Node) null) } // deliberate clearing
}
assert preserved.linked.is(existing)
assert cleared.linked == null
```

`Graph.Create.With(linked: null)` still fails; it neither clears the relationship nor silently omits the key.

For example, a keyed deployment and its owned service can be configured together:

```groovy
given: // Schema
@DSL
class Deployment {
    @Key String name
    String environment
    Service service
}

@DSL
class Service {
    String image
}

when: // Model
def deployment = Deployment.Create.With('catalog') {
    environment 'production'
    service {
        image 'catalog:1.0'
    }
}
```

`deployment` is the completed DSL Object.

(See: `FactoryConstructionTest#'builds a completed deployment configuration with Create.With'`.)

For a first YAML configuration, follow the [Groovy/YAML adoption recipe](Structured-Input.md#adopt-yaml-for-a-schema).
For caller-parsed YAML/JSON data, use [Struct Factory creation](Structured-Input.md#factory-roots) or
[active-Builder application](Structured-Input.md#apply-to-an-active-builder). The
[Groovy/YAML guide](Structured-Input.md#relate-groovy-and-yaml) links the admitted nested, keyed, operation and collection
forms. Ordinary named-map calls and `Create.FromMap` keep their separate contracts; a Map accepted by one route is not
automatically a Struct document.

There are also a couple of [Convenience Factories](Convenience-Factories.md) to load a model into client code.

## Lifecycle Methods

Lifecycle methods are methods annotated with lifecycle annotations. For example, `@PostCreate` runs after Builder
creation (**after templates have been applied**) and `@PostApply` runs after explicit Builder configuration. See
[Model Phases](Model-Phases.md) for the complete lifecycle contract.

Other lifecycle methods will be executed in the corresponding phase.

Lifecycle methods must not be `private`. They are moved to the generated Builder. Mutating lifecycle work through
`POST_TREE` receives Builders; validation receives completed DSL Objects after `INSTANTIATE`.

## `copyFrom()` Method

Each Builder gets a `copyFrom()` DSL method. This method copies fields from a DSL Object recipe into the current Builder,
excluding key, owner and `@Role` fields, as well as fields marked `FieldType.TRANSIENT`
or `FieldType.IGNORED`. Copying is further governed by `@Overwrite` / the configured `OverwriteStrategy`. This is done
recursively: nested Template composition is rehydrated into fresh Builders. Completed ordinary models are not adopted as
owned composition. [Copy Strategies](Copy-Strategies.md) describes the available merge behavior.

Map donors can also configure construction-only `FieldType.BUILDER` fields for later Builder/lifecycle work. Model-only
properties with no Builder storage are ignored; genuinely unknown names follow the configured missing-field strategy.
See the [Builder input example](Copy-Strategies.md#builder-input).

## `equals()` Method

If not yet present, the `equals()` method is generated using the default `@EqualsAndHashCode` ASTTransformations. You
can customize it by using Groovy's `@EqualsAndHashCode`. KlumAST leaves your annotation and equality semantics unchanged.

A compiler warning identifies owner, transient, or `$` implementation fields that your generated equality or hash code
actually selects. Groovy’s default generated equality can include properties that KlumAST treats as owner or transient
state. Private fields require `includeFields`, and `$` names require `allNames`. Use `excludes` to remove unwanted state,
or deliberate `includes` to own the selection
(explicit includes, including an empty list, always remain silent). Handwritten equality methods remain unchanged.

Place `@EqualsAndHashCode` before `@DSL` when selecting source properties. If it runs after `@DSL`, ordinary properties
have already become read-only getters; transient properties remain, and `includeFields` / `allProperties` may select
additional state. The warning follows the methods Groovy actually generates, including annotation order.

(See: `CustomEqualityDiagnosticTest#'chooses equality state explicitly while ignoring ownership and transient metadata'`.)

```groovy
@EqualsAndHashCode(excludes = ['parent', 'metadata'])
@DSL
class Document {
    String name
    @Owner Object parent
    @Field(FieldType.TRANSIENT) String metadata
}

// Alternatively: @EqualsAndHashCode(includes = ['name'])
```

## `hashCode()`
A barebone hashCode is created, with a constant 0 for non-keyed objects, and the hashcode of
the key for keyed objects. While this is correct and works with changing objects after
adding them to a HashSet / HashMap, the performance for Sets of non-Keyed objects is severely
reduced.

## Field setter
### Field setter for simple fields

For each Simple Value field, the Builder gets an accessor named like the field and taking the field type as parameter.
These methods are available only during factory, Template, or lifecycle configuration. Completed DSL Objects expose
read-only accessors.

```groovy
given: // Schema
@DSL
class Config {
 String name
}
```

creates the following method:

```groovy
def name(String value)
```

Used by:
```groovy
when: // Model
Config.Create.With {
   name "Hallo"
}
```

### Setter for simple collections
    
for each simple collection, two/three methods are generated:

-   two methods with the collection name and a Iterable/Vararg argument for Collections or a Map argument for maps. These methods
    *add* the given parameters to the collection 

-   an adder method named like the element name of the collection and containing the element type 


```groovy
given: // Schema
@DSL
class Config {
    List<String> roles
    Map<String, Integer> levels
}
```
    
creates the following methods:

```groovy
def roles(String... values)
def roles(Iterable<String> values)
def role(String value)
def levels(Map levels)
def level(String key, Integer value)
```

Usage:
```groovy
when: // Model
Config.Create.With {
    roles "a", "b"
    role "another"
    levels a:5, b:10
    level "high", 8
}
```

If the collection has no initial value, it is automatically initialized. `SortedSet` and `NavigableSet`
use natural-order sorted storage by default, as do `SortedMap` and `NavigableMap`. Supply an explicit
`TreeSet` or `TreeMap` initializer when the Schema needs a custom comparator; the completed model keeps
that ordering in its read-only collection view.

### `keyMapping` for Simple Maps

Instead of directly providing the key in the adder call, it can also be derived
from the value itself. This is done by using the `keyMapping` attribute of the `@Field` annotation.

This attribute accepts a closure that gets a single parameter of the value type and must return a value
of the key type.

If a keyMapping is set for a simple type, adder methods only have a value parameter (instead of key and value),
and the map adder is replaced with a collection adder.

(See: `BasicsKeyMappingDocumentaryTest#'derives simple map keys from configured values'`.)

```groovy
given: // Schema
@DSL class Foo {

    @Field(keyMapping = { it.toLowerCase() })
    Map<String, String> values
}

when: // Model
Foo.Create.With {
    value "bla"
    value "BLUB"
    values "bla", "blub"
    values(["bli", "blu"])
} 
```

The native scalar/enum value-only `keyMapping` form above accepts a Struct/YAML value sequence such as
`values: [BLUE]`. The exact ordinary Builder adder derives each stored key at runtime. See
[derived-key Map values](Structured-Input.md#derived-key-map-values) for its executable example and boundaries.

### Setters and closures for DSL-Object Fields
    
For each DSL Object composition field, a Builder closure method is generated. If the field is keyed, this method has an
additional key parameter. The relationship field holds a child Builder during construction; the closure method returns
that Builder so further construction-time configuration can be composed.
  
```groovy
given: // Schema
@DSL
class Config {
    UnKeyed unkeyed
    Keyed keyed
}

@DSL
class UnKeyed {
    String name
}

@DSL
class Keyed {
    @Key String name
    String value
}
```
    
conceptually creates the following Builder methods (the concrete generated Builder type and location are not public API):

```groovy
def unkeyed(@DelegatesTo(/* UnKeyed Builder */) Closure closure)
def keyed(String key, @DelegatesTo(/* Keyed Builder */) Closure closure)
```

Usage:
```groovy
when: // Model
Config.Create.With {
    unkeyed {
        name "other"
    }
    keyed("klaus") {
        value "a Value"
    }
}
```

The closure methods return the child Builder during construction:

```groovy
when: // Model
Config.Create.With {
    def childBuilder = unkeyed {
        name "other"
    }
    childBuilder.name "final"
}
```

An already completed DSL Object cannot be adopted as owned composition. Existing completed objects are accepted only by
`FieldType.LINK` fields, where they remain aggregation targets and are not re-owned or mutated.

#### Polymorphic DSL members

To create subclasses of the requested element (the field is of type `Element`, but we want the value to be of
type `SubElement`), there are several options:

##### Dynamic Class selection

For non final field types, a polymorphic setter is created that takes the requested type as first parameter:

```groovy
when: // Model
Config.Create.With {
  main(SubElement) {
    ...
  }
}
```

This dynamic form remains supported and keeps the subclass in the parent's Builder lifecycle. Because the implementation
is supplied as a `Class` value, static compilation types the configuration closure against the relationship's declared
base Builder.

##### Typed Factory selection

Under static compilation, pass the selected type's generated `Create` factory instead:

(See: `BasicsStaticPolymorphismDocumentaryTest#'selects a polymorphic child with its generated factory under static compilation'`.)

```groovy
when: // Model
Config.Create.With {
  main(SubElement.Create) {
    subElementOnlyProperty 'value'
  }
}
```

`SubElement.Create` implements the public generated factory-provider contract, so the method returns
`SubElement_DSL.Builder<SubElement>` and delegates the closure to that exact public Builder. The provider only selects the
implementation for this relationship; child creation still belongs to the current parent Construction session and never
starts a root lifecycle. The same form is available for collection and map relationships, including named parameters and
keys. Use the `Class` form when selection is intentionally dynamic and the `Create` form when static Builder precision is
needed.

##### Existing completed values

Starting `SubElement.Create.With` inside an active parent factory starts an independent lifecycle and cannot produce a
newly owned child. Passing `SubElement.Create` to the parent's relationship method is contextual selection, not a nested
factory call, and therefore remains in the parent's lifecycle. If the relationship is
aggregation rather than composition, annotate it with `@Field(LINK)` and pass the independently completed object as its
existing target.

### Virtual Fields

In addition to fields, setter like methods (i.e. methods with a single parameter) can also be annotated with `@Field`,
making them 'virtual fields'. For virtual fields, the same dsl methods are generated as for actual fields. The name
of the methods is the same as the method name.

The annotated method is automatically converted into a Mutator method.

(See: `VirtualFieldsDocumentaryTest#'configures a virtual field with a concrete article type'`.)

```groovy
given: // Schema
@DSL class Feed {
    String headline

    @Field
    void article(Article article) {
        headline = article.headline
    }
}

@DSL abstract class Article {
    String headline
}

@DSL class ReleaseNote extends Article {
}

when: // Model
def feed = Feed.Create.With {
    article(ReleaseNote) {
        headline 'KlumAST 4.0 is available'
    }
}

then: // Assertions
assert feed.headline == 'KlumAST 4.0 is available'
```

Note that, as in the above example, this behaviour, while working with non dsl arguments as well, makes the most sense for actual DSL arguments.

### Default Implementation

Using the `defaultImpl` attribute of the `Field` annotation, you can specify a default implementation for a field. That way,
dsl methods are created as if the field were of the specified type. This is especially useful for interface as field type.

(See: `BasicsDefaultImplementationDocumentaryTest#'configures a default implementation through an interface field'`.)

```groovy
given: // Schema
@DSL
class Foo {
    @Field(defaultImpl = BarImpl)
    Bar bar
}

interface Bar {
    String getValue()
}

@DSL
class BarImpl implements Bar {
    String value
} 
```

Although the field is not of an DSL type, normal DSL methods are created for it:

```groovy
when: // Model
Foo.Create.With {
    bar(value: "Dieter")
}
```

This allows models to use interfaces defined elsewhere, by providing a dslified implementation.

The defaultImplementation can also be set on a DSL class, providing the default implementation for all fields of that type:

```groovy
given: // Schema
@DSL
class Foo {
    Bar bar
}

@DSL(defaultImpl = BarImpl)
interface Bar {
    String getValue()
}

when: // Model
Foo.Create.With {
    bar(value: "Dieter")
}
```

Usually, default implementation is only used on interfaces or abstract classes, but this is not enforced, since there
might be some corner cases where it is useful.

`defaultImpl` can also be used on collections, maps and virtual fields.

It selects the concrete type used for implicit creation. An explicit Class selector can choose another compatible
subtype; its creator returns the declared relationship's public Builder type rather than the default implementation's
Builder. Use the subtype's generated `Create` Factory selector when static code needs its exact Builder type.
The default does not narrow Builder storage for a field declared as a DSL Object.
Such a field, including collection and map values, retains its declared polymorphic Builder type for ownership and other
Builder-time relationship handling.


### Collections of DSL Objects

Collections of DSL-Objects are created using a nested closure. The name of the (optional) outer closure is the field name, the
name of the inner closures the element name (which defaults to field name minus a trailing 's'). The syntax for adding
keyed members to a list and to a map is identical.

Inner creators produce child Builders in the same lifecycle as the owning Builder. They return the created Builder so
construction can be delegated or composed without materializing an intermediate DSL Object. Completed DSL Objects cannot
be inserted into owned composition collections; a collection of existing aggregation targets must be marked `LINK`.

```groovy
given: // Schema
@DSL
class Config {
    List<UnKeyed> elements
    List<Keyed> keyedElements
    Map<String, Keyed> mapElements
}

@DSL
class UnKeyed {
    String name
}

@DSL
class Keyed {
    @Owner owner
    @Key String name
    String value
}

when: // Model
Config.Create.With {
    elements { // optional, but provides grouping and additional convenience features
        element {
            name "an element"
        }
        element {
            name "another element"
        }
    }
    keyedElements {
        def keyedBuilder = keyedElement("klaus") {
            value "a Value"
        }
        keyedBuilder.value "final Value"
    }
    mapElements {
        mapElement("dieter") {
            value "another"
        }
    }
}

when: // Alternative flat Model syntax
Config.Create.With {
    element {
        name "an element"
    }
    element {
        name "another element"
    }
    keyedElement("klaus") {
        value "a Value"
    }
    mapElement("dieter") {
        value "another"
    }
}
```

#### Automatic Key determination for DSL-Map entries
In case of a keyed Map-Element, the key is automatically used as key for the map entry.
This can be overridden using `@Field.keyMapping`, which also allows using unkeyed elements in Maps.

That derived-key override remains a Groovy capability. Struct's [keyed owned Maps](Structured-Input.md#construction-keys)
accept literal outer construction keys and exclude custom `keyMapping`; neither a literal Map nor a sequence enables it.

(See: `BasicsKeyMappingDocumentaryTest#'uses default and configured keys for DSL map entries'`.)

```groovy
given: // Schema
@DSL class Foo {
    @Field(keyMapping = { it.secondary })
    Map<String, Bar> bars
    @Field(keyMapping = { it.secondary })
    Map<String, TwoBar> twobars
}

@DSL class Bar {
    String secondary
}

@DSL class TwoBar {
    @Key String key
    String secondary
}

when: // Model
def instance = Foo.Create.With {
    bar {
        secondary "blub"
    }
    bar {
        secondary "bli"
    }
    twobar("boink") {
        secondary "blub"
    }
    twobar("bunk") {
        secondary "bli"
    }
}

then: // Assertions
assert instance.bars.blub
assert instance.bars.bli

assert instance.twobars.blub.key == "boink"
assert instance.twobars.bli.key == "bunk"
```


#### Polymorphic collection members

As with [Polymorphic DSL members](#polymorphic-dsl-members), members of collections can also be of subclasses of the declared types. The
same mechanisms for single members can be used for collections, too (with the same caveats as above).

Also, a more powerful approach is available using the [Alternatives Syntax](Alternatives-Syntax.md).

## On collections

Collection declarations must use one of the snapshot-safe supported types: `List`, `Set`,
`SortedSet`/`NavigableSet`, `Map`, `SortedMap`/`NavigableMap`, or `EnumSet`. Every custom Collection interface or class,
and every other concrete Collection type, is rejected during schema compilation.

Builders keep mutable construction collections. Materialization publishes independent read-only snapshots, so neither a
Builder collection nor an input collection can mutate the completed model afterward. Sorted collections preserve their
comparator. `EnumSet` getters return defensive copies.

For caller-parsed Struct/YAML input, ordinary owned `List<T>`, `Set<T>`, `SortedSet<T>` and `NavigableSet<T>` fields
accept [child-body sequences](Structured-Input.md#owned-child-sequences) when `T` is a concrete, nongeneric DSL type.
If `T` is keyed, each item mapping supplies its own [construction key](Structured-Input.md#keyed-child-sequences).
Supplied mappings run in input order. The declared collection retains its ordinary equality, comparator and final
iteration behavior. The input schema makes no uniqueness or completed-order promise.

**Be careful when using a simple `Set`.** Since Klum creates barebone hashcode implementations
 (constant zero for non-keyed objects, hashCode of key for keyed objects), a (non Sorted)`Set` of
 non-Keyed model objects might result in a severe degradation of performance of that Set.

## The `@Key` Annotation

The key annotation is used to designate a special key field, making the annotated class a keyed class. This has the
following consequences:

- no setter method is generated for the key field
- the generated Builder receives the key during internal construction (currently, only String is allowed)
- factory methods get an additional key parameter
- only keyed classes are allowed as values in a Map

## Ownership and `@Owner`

Owned DSL Object relationships form one single-rooted composition tree. `@Owner` may annotate multiple fields or
methods on an object; matching owner fields are framework-managed backlinks for navigating upward through that tree,
not values configured by a Model Writer. [`LINK`](#link) relationships add non-owning side connections.
[`OPTIONAL_LINK`](#optional_link) can contribute either an owned edge or a non-owning connection, depending on the target.
See [Static Models](Static-Models.md#relationship-graph) for the same graph boundary in the static-model overview.
To document these distinctions in your own Schema, use the [Schema diagram recipe](Tips-and-Tricks.md#draw-a-schema-diagram-from-source).

![Completed model relationships: solid arrows form the owned composition tree; dashed arrows are framework-managed Owner backlinks; a dotted LINK arrow reaches an existing object outside the tree; the lifecycle runs from Builder configuration to Owner establishment to materialization.](img/composition-owner-link-boundaries.svg)

The visual shows one composition tree rooted at `Deployment`: `Service`, `Endpoint`, and `Database` receive their
structural paths only through solid owned-composition edges. `Endpoint` declares two Owner fields: a direct
`@Owner Service service` backlink and a root `@Owner(root = true) Deployment deployment` backlink. The dashed arrows
are framework-managed navigation relationships, not additional ownership; a type may declare more than one matching
Owner field.

The dotted `LINK` from `Service` to an existing completed `Policy` is a non-owning side connection. The `Policy`
remains outside the `Deployment` composition tree: `LINK` does not adopt it, change either root identity, or
contribute to structural model paths. The timeline is deliberate: Builder configuration creates the owned graph, the
Owner phase establishes matching backlinks, and `INSTANTIATE` then materializes the completed model. Owner assignment is
therefore not an immediate side effect of a relationship configuration call.

For each owned child Builder, the Owner phase establishes every matching owner field when both of these conditions hold
(independently for each field):

- The field is unset, i.e. has the value null
- The field can legally hold the owner object

(See: `OwnerRelationshipDocumentaryTest#'assigns each matching owner field for an owned service'`.)

```groovy
given: // Schema
@DSL
class Foo {
    Bar bar
}

@DSL
class Bar {
    @Owner Foo outer
}

when: // Model
def c = Foo.Create.With {
    bar {}
}

then: // Assertions
assert c.bar.outer === c
```

Owned relationships are constructed as Builders, not completed DSL Objects. The framework establishes their Owner
relationships during the Owner phase before materialization; an owner relationship is therefore not an immediate side
effect of calling a relationship method and is unavailable during the inner Builder's initial configuration closure.

If configuration needs the owner, move that code to an Owner or later Builder lifecycle method or closure. Owner methods
and closures run after owner fields have been assigned.

__Because `owner` is a property of `Closure`, it is not advisable to name the Owner field (or any other field) actually `owner`,
because it would be overshadowed in configuration closures.__

## Owner methods

Setter like methods (single parameter methods) can also be annotated with `@Owner. In that case,
all matching Owner methods are called if the object is added to another DSL object (i.e. if
the Container object ist assignable to the method parameter type). Owner methods are
mutator methods and thus moved into the Builder.

(See: `OwnerRelationshipDocumentaryTest#'derives service metadata in an owner method'`.)

```groovy
given: // Schema
@DSL
class Deployment {
    String name
    Service service
}

@DSL
class Service {
    String deploymentName

    @Owner
    void recordDeployment(Deployment deployment) {
        deploymentName = deployment.name
    }
}

when: // Model
def deployment = Deployment.Create.With {
    name 'catalog'
    service {}
}

then: // Assertions
assert deployment.service.deploymentName == 'catalog'
```

## Transitive owners

With the field `transitive` of the `@Owner` annotation, the annotated field will be set to the first matching instance
in the owner chain (for owner fields and owner methods). 

(See: `OwnerRelationshipDocumentaryTest#'finds the first matching transitive owner in a deployment path'`.)

```groovy
given: // Schema
@DSL class Parent {
    Child child
    String name
}

@DSL class Child {
    @Owner Parent parent
    GrandChild child
    String name
}

@DSL class GrandChild {
    @Owner Child parent
    @Owner(transitive = true) Parent grandParent
    String name
}

when: // Model
def instance = Parent.Create.With {
    name "Klaus"
    child {
        name "Child Level 1"
        child {
            name "Child Level 2"
        }
    }
}

then: // Assertions
assert instance.child.child.grandParent.is(instance)
```
Transitive owner fields are ignored when determining the owner hierarchy, i.e. they are not considered actual parent objects.

## Root owners

With the field `root` of the `@Owner` annotation, the annotated field will be set to the root object of the model (if the type matches). This is useful if an object needs to access the root object, but has not direct backlink chain to it.

This can most conveniently be done using a common baseclass for interested objects:

(See: `OwnerRelationshipDocumentaryTest#'makes the root deployment available without a direct owner path'`.)

```groovy
given: // Schema
@DSL
abstract class ModelElement {
    @Owner(root = true)
    MyModel root
}

@DSL
class MyModel {
    SomeElement someElement
}

@DSL
class SomeElement extends ModelElement {
}

@DSL
class AnotherElement extends ModelElement {
}

when: // Model
def model = MyModel.Create.With {
    someElement {}
}

then: // Assertions
assert model.someElement.root.is(model)
```

## Owner converters

Owner converter can be used to convert the owner object to another type before setting the field. In that case, the parameter of the converter closure is used whe determining whether the potential owner object matches (instead of the field type or the method parameter).

(See: `OwnerRelationshipDocumentaryTest#'converts an owner into readable service metadata'`.)

```groovy
given: // Schema
@DSL
class Parent {
    Child child
    String name
}

@DSL
class Child {
    @Owner Parent parent
    @Owner(converter = { Parent parent -> parent.name }) 
    String parentName
    
    String name
    String upperCaseParentName
    
    @Owner(converter = { Parent parent -> parent.name.toUpperCase() })
    void setUCParentName(String name) {
        upperCaseParentName = name.toUpperCase()
    }
}

when: // Model
def instance = Parent.Create.With {
    name "Klaus"
    child {
        name "Child"
    }
}

then: // Assertions
assert instance.child.parent.is(instance)
assert instance.child.parentName == "Klaus"
assert instance.child.upperCaseParentName == "KLAUS"
```

Converting owner fields are ignored when determining the owner hierarchy, i.e. they are not considered actual parent objects.


## Field Types
The `@Field` annotation has a value of type `FieldType` where special handling of the field
can be configured. It currently supports the following values:

## PROTECTED
Fields marked as `PROTECTED` are not externally writable, all dsl methods as well as the dsl methods
are created as protected. This essentially means that they cannot be changed directly by a user of
the DSL. They can only be changed via custom mutator (or lifecycle) methods or other setters.

## BUILDER
`BUILDER` fields exist only on the generated Builder. Their DSL methods are public, but no corresponding field or getter
is generated on the completed DSL Object. They are intended for construction-only state consumed by a later Builder phase.

## TRANSIENT
`TRANSIENT` fields are similar in that they don't get dsl methods either. However, in contrast
to all other fields, they retain a public setter in the completed model, taking them effectively
out of the [Static Models](Static-Models.md) concept. They can be used to add transient data that is not
part of the model itself. Transient fields are ignored when checking for equality.

## IGNORED
`IGNORED` fields get not DSL accessors at all. Their setters are still moved to the
Builder. As with PROTECTED this means that these fields can effectively only be set
from inside lifecycle or mutator methods.

## LINK
`LINK` fields model aggregation only. They can reference an already owned Builder in the same construction session or
a completed DSL Object through a sealed Builder wrapper. The target keeps its existing ownership.

## OPTIONAL_LINK
`OPTIONAL_LINK` determines ownership for each relationship entry. It claims a fresh child Builder in the same
construction session as owned composition. An already owned Builder in that session or a completed DSL Object is an
aggregation target, as with `LINK`. Ordinary DSL Object relationships are composition-only and create or claim
children within the owner's Builder lifecycle.

`@LinkTo` selects `OPTIONAL_LINK` by default. Use `@Field(FieldType.LINK) @LinkTo` for aggregation-only relationships. See
[Behind the Curtain](Behind-the-Curtain.md#builder-backed-linkto-providers) for provider reads through active Builders
and sealed wrappers, including the boundary between dynamic reads and generated typed getters.

## DSL Interfaces
Interfaces can be marked with `@DSL`. No transformation will be done for these interfaces; however, a field with an
annotated interface type gets its
dsl methods generated:

(See: `BasicsDslInterfacesDocumentaryTest#'configures a DSL interface through a concrete implementation'`.)

```groovy
given: // Schema
@DSL class Outer {
    Foo foo
}

@DSL class FooImpl implements Foo {
    String value
}

@DSL interface Foo {
    String getValue()
}

when: // Model
Outer.Create.With {
    foo(FooImpl) {
        value "name"
    }
}
```

Note that the usage of non-DSL classes implementing DSL interfaces might lead to runtime errors when instantiating a model.

## Fixed keys

Using the `key` member of `@Field` the key of a keyed member can be set
by to a fixed or derived value. This removes the key parameter from all 
creation methods.

`key` is either a closure on the owning instance or the special class
`Field.FieldName` which uses the name of the member as fixed key.

For a group of direct keyed relationships selected by an API-level `@Cluster`, prefer
`@Cluster(fixedKeys = true)` instead of repeating `@Field(key = Field.FieldName)` on every concrete Schema field. See
[Fixed Cluster keys](Layer3.md#fixed-cluster-keys) for its selection and validation rules.

This is useful if the member is derived from some value of the owner.

For example, consider the following classes:

(See: `FixedKeysDocumentaryTest#'derives a keyed database name from its server'`.)

```groovy
given: // Schema
@DSL
class Database {
    @Key String name
    //... more values
}

@DSL
class Server {
    @Key String name
    @Field(key = { name })
    Database database
}
```

This allows creating the server like: 

```groovy
when: // Model
Server.Create.With("INT") {
    database {  // instead of database("INT") {
       //...
    }
}
```

The `key`-member is only valid for single keyed fields.
