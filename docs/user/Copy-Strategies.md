# Copy strategies

Copy strategies control how `copyFrom` applies a donor recipe to the current mutable Builder. This is mainly used for
[Templates](Templates.md), but can also merge multiple recipe sources in a Helm-like way. In the descriptions below, **target** always
means the Builder being configured; a completed DSL Object is never mutated.

## Copy source protocol

The donor's identity determines whether deferred recipe actions are replayed:

- an ordinary completed Model contributes its current values and can supply [enum field metadata](#enum-field-metadata);
  actions that built it have already run and are not retained by its companion;
- a marked Template contributes values plus its immutable recipe actions;
- an unsealed Builder in the same active Construction session contributes current values plus an ephemeral, dehydrated
  snapshot of actions that have not run yet. Copying does not mark or convert the source Builder or either completed model
  into a Template. The generated `Foo_DSL.Builder<Foo>` contract accepts that same-model Builder source directly, so
  `copyFrom source` remains statically checked in Builder lifecycle code and `Create.AsBuilder().With` callbacks. Because
  this snapshot never leaves the active session, captured values do not need to be serializable;
- a sealed Builder or a Builder from another Construction session is rejected. Use the sealed Builder's completed Model
  to copy its current state, or a marked Template when actions must replay;
- Maps and other data sources remain value-only.

Each replay clones and schedules its actions against the recipient Builder. Already executed live-Builder actions are not
copied, and action order is preserved. Fresh owned children run one ordinary lifecycle and receive their final ownership
and model paths when the recipient graph is materialized.

[`@OwnerProvidedDefaults`](Default-Values.md#owner-provided-defaults) uses a separate value-only path. It reads only the
shared contract's properties, applies one fixed conservative absence policy, never replays Template or live-Builder
actions, and does not consult the overwrite strategies described below. Its owned DSL values are still rehydrated as fresh
composition, while completed `LINK` values retain identity.

Rehydration also preserves donor identity within one owner-default application; it does not fan one donor node out into
independent copies. If multiple contract properties would attach that node through owned recipient relationships, normal
composition ownership rejects the second claim rather than producing a multiply-owned graph. Model intentional secondary
references as `LINK` or `OPTIONAL_LINK` relationships so the composition graph remains a single-rooted tree.

When copying an object to another, there are three distinct types of strategies: single object, collections and maps. The strategy can
be configured on a class for all matching fields at once, or on a per-field basis.

Fields are marked with one of the following annotations, depending on the type:

- `@Overwrite.Single` for single object fields
- `@Overwrite.Collection` for collection fields
- `@Overwrite.Map` for map fields

Also, fields, the class or the package can be annotated with `@Overwrite` to apply the strategy to all fields in the class or package.

## Enum field metadata

`ALWAYS_REPLACE` transfers the effective metadata of an opted-in field after successfully replacing its payload
from an ordinary completed Model of the same Schema into an ordinary Builder. This includes a `null` scalar or
an empty List or Map. A `null` List or Map is skipped and keeps the recipient's marker. Other strategies copy
payloads according to their usual rules and leave the recipient marker in place. See the
[enum field metadata example](Advanced-Techniques.md#copying-enum-field-metadata).

## Nested standard value containers

Ordinary copy paths recursively copy nested container values produced by `List.of`/`List.copyOf`,
`Map.of`/`Map.ofEntries`/`Map.copyOf`, `Set.of`/`Set.copyOf`, and the `Collections` empty/singleton List, Map and Set
factories. Copies use mutable `ArrayList`, `LinkedHashMap` or `LinkedHashSet` storage, preserving the donor's encounter
order and copying nested values independently. An unordered factory does not gain a stable order across executions.
Normal Model materialization still applies its existing read-only field snapshots.

Exact `TreeMap` and `TreeSet` values retain their comparator, including natural ordering. Other constructible containers
retain the existing runtime-class constructor path. General `Collections.unmodifiable*` wrappers, fixed-size
`Arrays.asList` values, and arbitrary custom containers without a usable no-argument constructor remain unsupported as
nested values. In particular, an unmodifiable Map or Set can hide identity or comparator semantics; KlumAST does not
silently replace those semantics with ordinary equality. Unsupported construction reports the container class and the
constructor requirement. This also excludes a Map/List stored in a scalar `Object` field once ordinary materialization
has replaced its outer container with an unmodifiable wrapper; use declared Map/List fields for the qualified nested-value path.

These rules concern nested value allocation. Declared Map/Collection fields still populate the recipient's existing
container according to its overwrite strategy; null donors retain the existing skip behavior. Map keys and ordinary
non-container values keep their existing identity semantics. This repair adds no general object-graph cloning contract.
Regression examples are in `StandardContainerCopyTest` and `StandardContainerCopyIntegrationTest`
([#1117](https://github.com/klum-dsl/klum-ast/issues/1117)).

## Owning declarations during copying

[Owning Schema metadata](Completed-Object-Support.md#templates-copies-and-imports) reports accepted composition claims.
Single-field adoption and merges into an already claimed child retain the recipient declaration. Direct copied-container
insertions establish no authoritative claim, even for a unique placement, so their metadata remains empty. Aliases within
or across fields preserve existing identity; a copied alias of an already claimed child reads that accepted declaration.
Empty metadata does not prove that a child is a root.

Normal OPTIONAL_LINK attachment preserves completed aggregation targets, while OPTIONAL_LINK recipe copying follows its
existing rehydration/materialization behavior, including possible `null` entries for unclaimed copied container values.
The metadata capability changes neither route; see the linked copy boundary before choosing an aggregation operation.

## Single Object

Single object strategies handle how a single object field is copied from a donor recipe. The behaviour differs for DSL
Objects and ordinary values. Ordinary non-container values are retained, so donor and completed model share the same value instance.
Nested containers follow the [standard value container rules](#nested-standard-value-containers).
For owned composition, a DSL Object donor is treated as a recipe: its state is rehydrated into a fresh child Builder and
copied using that DSL Object type's overwrite strategies. The completed donor object itself is never adopted as owned composition.
A completed aggregation target assigned to a `FieldType.LINK` field retains its exact identity.

The strategy is determined by checking in the following order and using the first match:

- an `@Overwrite.Single` annotation on the field itself
- a nested annotation on the field (i.e. an annotation that itself is annotated with `@Overwrite.Single`)
- an `@Overwrite` annotation (or nested annotation) on the class with the member `single` set to something other than `INHERIT`
- an `@Overwrite` annotation (or nested annotation) on the package of the class 
- in turn an `@Overwrite` annotation (or nested annotation) on the class or package of the class' superclass (and up through the hierarchy)

The strategy can be one of the following:

(See: `CopyStrategiesDocumentaryTest#'merges a nested service configuration from a template'`.)

```groovy
given: // Schema
@DSL
class Endpoint {
    String host
    Integer port
}

@DSL
class Service {
    @Overwrite.Single(OverwriteStrategy.Single.MERGE)
    Endpoint endpoint
}

when: // Model
def baseline = Service.Create.Template.With {
    endpoint { host 'catalog.example.test' }
}
def service = Service.Create.With {
    endpoint { port 8443 }
    copyFrom baseline
}

then:
assert service.endpoint.host == 'catalog.example.test'
assert service.endpoint.port == 8443
```

### INHERIT

Not a strategy in itself, should no be used directly.

### REPLACE

If the donor's field is not null, the field of the target is completely replaced by the donor's field (or a copy of the 
donor's field in case of a DSL object).

### ALWAYS_REPLACE

The target's field is replaced with the donor's field, even if the donor's field is null. This can be used to clear a field with a default value using a template. This strategy should be used only sparingly, and almost always only on specific fields as opposed to classes or packages.

### SET_IF_NULL

The target field is on set if it was null before. This can be used to set default values in the target object if they are not already set. This can be especially useful outside of templates, for example in the Default Phase.

### MERGE

Merge is the default strategy. For non-DSL fields, this behaves exactly as `REPLACE`. For DSL fields, the donor's value is copied into the targets value (or a newly created object if the target's value is null). The nested fields are copied over using the overwrite strategies of the target's field's type.

For a scalar `FieldType.LINK` already holding a completed aggregation target, a non-null ordinary completed donor replaces
that target by exact identity; a null donor preserves the existing target. This applies to both default and explicit
`MERGE`, whether the containing donor is a Model, a Template, or a Map. Neither completed referent is recursively
configured, rehydrated, or subjected to lifecycle or validation again. A nested Template or Map recipe cannot be merged
into the sealed target; use an ordinary completed LINK value. Live same-session Builder aliases, `OPTIONAL_LINK`, and
Collection/Map strategies retain their existing behavior. Regression coverage is in `ScalarLinkCopyTest` ([#917](https://github.com/klum-dsl/klum-ast/issues/917)).

## Collections

Collection strategies handle how a collection field is copied from a donor recipe. The donor collection is never linked
into the Builder. The Builder's mutable construction collection is reused and may be cleared depending on the strategy;
materialization later publishes an independent read-only snapshot.

If the collection contains DSL Objects, each donor value is rehydrated into a fresh child Builder. Simple Values are
retained. Collections of collections are not supported schema declarations.

The strategy is determined in exactly the same way as for single object fields, but using the `@Overwrite.Collection` annotation instead.

The default strategy is `REPLACE`.

The strategy can be one of the following:

(See: `CopyStrategiesDocumentaryTest#'adds template roles to a service configuration'`.)

```groovy
given: // Schema
@DSL
class Service {
    @Overwrite.Collection(OverwriteStrategy.Collection.ADD)
    List<String> roles
}

when: // Model
def baseline = Service.Create.Template.With {
    roles 'observer'
}
def service = Service.Create.With {
    roles 'operator'
    copyFrom baseline
}

then:
assert service.roles == ['operator', 'observer']
```

### INHERIT

Not a strategy in itself, should no be used directly.

### ADD

The donor's collection is added to the target's collection. The order is determined by the collection type (e.g. List preserves order, Set does not).

### REPLACE

The target's collection is replaced by the donor's collection's elements, but only if the donor's collection is not empty.

### SET_IF_EMPTY

The donor's collection is added to the target's collection, but only if the target's collection is empty.

### ALWAYS_REPLACE

The target's collection is replaced by the donor's collection's elements, even if the donor's collection is empty. This can be used to clear a collection with a default value using a template. This strategy should be used only sparingly, and almost always only on specific fields as opposed to classes or packages.

Note that if the collection field of the donor is `null` instead of an empty collection, the target's collection is always left untouched. Also note that in order to set a collection to null, the setter syntax must be used instead of the usual methods.

```groovy
MyObject.Create.With {
    elements = null  // "element null" would add null to the collection 
}
```

## Maps

Map strategies handle how a map field is copied from a donor recipe. The donor map is never linked into the Builder. The
Builder's mutable map is reused and may be cleared depending on the strategy; materialization later publishes an
independent read-only snapshot. Maps whose values are maps or collections are not supported schema declarations.

As with collections, DSL Object values are rehydrated into fresh child Builders and Simple Values are retained.

The strategies are as follows:

(See: `CopyStrategiesDocumentaryTest#'merges environment map values from a template'`.)

```groovy
given: // Schema
@DSL
class Environment {
    @Key String name
    String region
    Integer replicas
}

@DSL
class Deployment {
    @Overwrite.Map(OverwriteStrategy.Map.MERGE_VALUES)
    Map<String, Environment> environments
}

when: // Model
def baseline = Deployment.Create.Template.With {
    environment('production') { region 'eu-central' }
}
def deployment = Deployment.Create.With {
    environment('production') { replicas 3 }
    copyFrom baseline
}

then:
assert deployment.environments.production.region == 'eu-central'
assert deployment.environments.production.replicas == 3
```

### INHERIT

Not a strategy in itself, should no be used directly.

### FULL_REPLACE

The target's map is replaced by the donor's map (if not empty). This is the default strategy.

### ALWAYS_REPLACE

The target's map is replaced by the donor's map, even if the donor's map is empty. This can be used to clear a map with a default value using a template. This strategy should be used only sparingly, and almost always only on specific fields as opposed to classes or packages.

### SET_IF_EMPTY

The target's map is replaced by the donor's map, but only if the target's map is empty.

### MERGE_KEYS

The donor's map is added to the target's, replacing existing values with matching keys. 

### MERGE_VALUES

The donor's map is merged with the target's. New keys are added, but the values of existing keys are merged with the target's values. The merge strategy is determined by the target's field's type's overwrite strategy.

For non-DSL values, this behaves exactly as 'MERGE_KEYS', i.e. the values are replaced.

### ADD_MISSING

All entries in the donor's map whose keys are not present in the target's map are added to the target's map.

## Nested Annotations

Nested Annotations can be used to give meaningful names to a couple of strategies. For example, the `HelmOverwrite` annotation is a nested annotation that sets the strategy to `MERGE` for single object fields, `ALWAYS_REPLACE` for collections and `MERGE_VALUES` for maps, resembling the way helm merges value files.

(See: `CopyStrategiesDocumentaryTest#'applies the packaged Helm copy policy to a deployment'`.)

```groovy
import com.blackbuild.klum.ast.copy.HelmOverwrite

given: // Schema
@DSL
class Service {
    @Key String name
    String host
    String port
}

@HelmOverwrite
@DSL
class Deployment {
    String image
    List<String> arguments
    Map<String, Service> services
}

when: // Model
def baseline = Deployment.Create.Template.With {
    image 'catalog:2.0'
    arguments = []
    service('web') { port '8443' }
    service('metrics') { host 'metrics.example.test' }
}
def deployment = Deployment.Create.With {
    image 'catalog:1.0'
    arguments '--verbose'
    service('web') { host 'catalog.example.test' }
    copyFrom baseline
}

then:
assert deployment.image == 'catalog:2.0'
assert deployment.arguments == []
assert deployment.services.web.host == 'catalog.example.test'
assert deployment.services.web.port == '8443'
assert deployment.services.metrics.host == 'metrics.example.test'
```

It is defined as follows:

```java
@Target({ElementType.FIELD, ElementType.TYPE, ElementType.PACKAGE})
@Retention(RetentionPolicy.RUNTIME)
@Overwrite(
        singles = @Overwrite.Single(OverwriteStrategy.Single.MERGE),
        collections = @Overwrite.Collection(OverwriteStrategy.Collection.ALWAYS_REPLACE),
        maps = @Overwrite.Map(OverwriteStrategy.Map.MERGE_VALUES)
)
public @interface HelmOverwrite {
}
```

Note that only one level of nesting is supported, i.e. you cannot nest annotations inside nested annotations.

## Builder input

Map donors configure state held by the recipient Builder, including construction-only `FieldType.BUILDER` fields.
A later Builder or lifecycle callback can use that staging input to configure ordinary Model state. Builder-only fields
remain absent from the completed DSL Object. Existing overwrite strategies also apply to staging fields. Supplied
Model-only properties, such as a computed getter or static Schema
field with no Builder storage, are ignored. Genuinely unknown names follow the [missing-field strategy](#missing-field-handling).

(See: `CopyBuilderInputTest#'copied staging input drives a later Builder lifecycle callback'`.)

```groovy
@DSL
class Service {
    String name
    String endpoint
    @Field(FieldType.BUILDER) String host

    @PostTree
    void configureEndpoint() {
        endpoint = "https://$host"
    }
}

def service = Service.Create.With {
    copyFrom([host: 'catalog.example', name: 'catalog'])
}
assert service.name == 'catalog'
assert service.endpoint == 'https://catalog.example'
```

## Missing field handling

The `@Overwrite` annotation as well as nested annotations can configure the `missing` member with
`@Overwrite.Missing(OverwriteStrategy.Missing.IGNORE)` to ignore fields in the donor that are not present in the target
object. The default is `OverwriteStrategy.Missing.FAIL`. The `missing` member can be configured on its own, without
setting `singles`, `collections`, or `maps`.

Note that `Overwrite.Missing` itself can only be used on annotation types. Since the missing-strategy is checked on the target class, it is resolved from the target class (including its `@Overwrite`, package and superclasses), not from a field.

## Map-copy diagnostics

For `copyFrom(Map)`, unknown-member and framework type-check failures identify the target Schema type, its key when
available, and the relative input member. Locations start at the supplied Map, include enclosing Map keys and supplied
collection indices, and escape `~` as `~0` and `/` as `~1`. Indices describe input iteration order, even when an overwrite
strategy appends to an existing collection. Default generated Builder identities are omitted from these diagnostics.

For example, copying `services: ['eu/west~blue': [endpoints: [[name: 'edge', port: [443]]]]]` into a deployment with keyed
services and endpoints reports the endpoint Schema, key `edge`, and input member
`/services/eu~1west~0blue/endpoints/0/port` when `port` expects an Integer.
Executable examples are in `MapCopyDiagnosticsTest` ([#992](https://github.com/klum-dsl/klum-ast/issues/992)).

The exception's construction-path getter and retained object paths keep their existing meaning, including public
Factory and relationship steps already recorded. These relative input locations add no file, URI or parser position.
User converter exceptions keep their existing types and cause chains. [Structured Input](Structured-Input.md) and
managed Jackson imports retain their own source and path diagnostics.
