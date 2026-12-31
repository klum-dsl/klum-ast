# Jackson Integration

The 4.0 Jackson integration is an interoperability boundary, not a persistence format. Its explicit importer API is
available through [`KlumJacksonImporter`](https://github.com/klum-dsl/klum-ast/blob/master/klum-ast-jackson/src/main/java/com/blackbuild/klum/ast/jackson/KlumJacksonImporter.java);
[issue #464](https://github.com/klum-dsl/klum-ast/issues/464) supplies the executable asymmetric YAML tracer.

KlumAST provides optional Jackson integration in the `klum-ast-jackson` module. Its purpose is interoperability with
externally owned JSON/YAML formats:

- import foreign structured data into the Klum Builder lifecycle so linkage, defaults, validation, and other phases can
  enrich it;
- serialize a completed DSL Object as the ordinary Jackson POJO projection required by another tool.

Import and export are intentionally asymmetric. KlumAST does not define a JSON/YAML persistence format, does not promise
that exported data can be imported again, and does not add format or producer metadata. A Groovy model script remains the
native durable representation of a Klum model.

[ADR 0009](https://github.com/klum-dsl/klum-ast/blob/master/docs/adr/0009-jackson-interoperability.md) defines the
interoperability contract and supersedes ADR 0007's persistence framing. [Issues #439](https://github.com/klum-dsl/klum-ast/issues/439) and [#440](https://github.com/klum-dsl/klum-ast/issues/440) provide the existing
resolved-property, Builder, identity, and customization groundwork.

For data authored against the Schema's admitted Builder language, [Struct input](Structured-Input.md#relate-groovy-and-yaml)
offers generated Factory/Builder entry points taking caller-parsed Maps. It does not invoke this managed importer or
inherit its codecs, reference binding, mapper coercion or export behavior. Applications can choose the separate
[bounded YAML codec](Yaml-Parsing.md) to decode a tree for Structured Input. YAML parsing remains caller-owned in either
workflow; sharing a literal property spelling does not make the two input contracts interchangeable.

## Responsibilities by Role

- A **Client Developer** supplies a configured mapper, invokes managed import, and writes completed models through normal
  Jackson APIs.
- A **Schema Developer** adapts foreign formats with Jackson annotations, converters, LINK projections, and lifecycle
  behavior.
- A **Model Writer** can combine Groovy-authored and YAML-authored model parts without knowing Jackson or Builder internals.
- In Layer 3, the **Domain API Developer** defines the consumer-facing model contract independently of the concrete Schema.

See [Terms](Terms.md) for the project-wide role definitions.

## Setup

### Gradle with the Schema Plugin (Preferred)

The Schema plugin imports the matching KlumAST BOM. Add the optional Jackson integration without repeating the version:

```groovy
dependencies {
    implementation 'com.blackbuild.klum.ast:klum-ast-jackson'
}
```

See [Usage#gradle-setup-supported](Usage.md#gradle-setup-supported) for the supported plugin and BOM setup.

### Manual Gradle Dependency

For a custom build that does not use the plugin, keep the Jackson module on the same KlumAST version as the other modules:

```groovy
dependencies {
    implementation 'com.blackbuild.klum.ast:klum-ast-jackson:<klum-version>'
}
```

### Maven (Auxiliary)

```xml
<dependencies>
 <dependency>
  <groupId>com.blackbuild.klum.ast</groupId>
  <artifactId>klum-ast-jackson</artifactId>
  <version>...</version>
 </dependency>
</dependencies>
```

### Jackson Version

The optional adapter brings in Jackson Databind 2.23.0 by default. Databind brings in Jackson Core 2.23.0 and Jackson
Annotations 2.23 according to the [Jackson 2.23.0 BOM](https://repo.maven.apache.org/maven2/com/fasterxml/jackson/jackson-bom/2.23.0/jackson-bom-2.23.0.pom).
If your application supplies its own Jackson 2 dependencies, keep them aligned with the corresponding Jackson BOM. Add a
format module such as `jackson-dataformat-yaml` explicitly when your mapper uses it.

When building KlumAST itself, use `-PjacksonVersion=<version>` to select the Databind and test YAML module versions.

### Module Registration

Register the module through discovery or explicitly:

```java
ObjectMapper discovered = new ObjectMapper().findAndRegisterModules();
ObjectMapper explicit = new ObjectMapper().registerModule(new KlumAstModule());
```

The mapper remains caller-owned. Naming strategies, mixins, views, root wrapping, unknown-property policy, formats,
modules, and data-format factories stay under the integration's control.

## Managed Import

`KlumJacksonImporter` resolves Jackson properties and binds them to generated Builders rather than partially initialized
DSL Objects. Configure the caller-owned mapper with `KlumAstModule`, then capture one importer and provide one input per
operation:

(See: `JacksonImporterDocumentaryTest#'imports a completed release through the managed importer'`.)

```java
KlumJacksonImporter importer = KlumJacksonImporter.using(mapper);
Order order = importer.readRoot(Order.class, KlumJacksonInput.parser(parser));
Order recipe = importer.readTemplate(Order.class, KlumJacksonInput.tree(tree));
Child_DSL.Builder child = importer.readBuilder(Child.Create.AsBuilder(), KlumJacksonInput.map(values));
Child_DSL.Builder sameChild = importer.applyToBuilder(child, KlumJacksonInput.map(overrides));
```

Groovy uses the same `Child.Create.AsBuilder()` operation. The four operations are explicit:

1. read a root and run one complete lifecycle;
2. read a value-only Template without running lifecycle processing;
3. create an imported Builder inside an active Construction session;
4. apply an input to an existing unsealed Builder.

The importer does not register modules or change mapper configuration. Parsers remain open and caller-owned;
`named("config.yaml")` adds a diagnostic source name. Missing properties retain the current Builder value, while present
values follow the caller's Jackson null, merge, and replacement configuration. Each operation applies one
`KlumJacksonInput`; arrays, Maps, and YAML multi-document streams do not create a shared Klum lifecycle.

For the importer snapshot, binding order, and Builder-state mechanics, see
[Behind the Curtain#managed-jackson-import-mechanics](Behind-the-Curtain.md#managed-jackson-import-mechanics). Raw `ObjectMapper.readValue(DslType)` remains a discouraged
standalone-root compatibility path; do not use it to start a DSL root inside an active Construction session.

Managed Jackson roots use their own replay path. The
[lexical root initializer](Convenience-Factories.md#initialize-a-root-before-postcreate) applies to ordinary Factory
roots. During initialization, `applyToBuilder` on that receiver is rejected before opening or consuming input.
Jackson Apply is available for eligible Builders during ordinary configuration after root `@PostCreate`.

## One Foreign YAML Input, One Enriched Output

This is the deliberately asymmetric workflow. A Client Developer owns the YAML mapper and provides exactly one input;
the Schema Developer owns foreign names, aliases, relationships, lifecycle enrichment, and the output projection.

```groovy
def mapper = new ObjectMapper(new YAMLFactory()).findAndRegisterModules()
def deployment = KlumJacksonImporter.using(mapper).readRoot(
        Deployment,
        KlumJacksonInput.parser(mapper.factory.createParser('''
legacy_deployment: storefront
services: [{ id: api }]
primary: api
''')).named("foreign-deployment.yaml"))

mapper.writeValue(output, deployment) // lifecycle-derived output is an intentional addition
```

The output is not input for another lifecycle and it need not retain `legacy_deployment`; it is an ordinary Jackson
projection of the completed model. This exact contract is exercised by
`JacksonYamlInteroperabilityDocumentaryTest#imports one foreign YAML document through one Builder lifecycle and exports an enriched YAML projection`.
YAML streams, repeated importer calls, and combinations of inputs do not define layering or overwrite policy; the
source-neutral coordinator remains [#304](https://github.com/klum-dsl/klum-ast/issues/304).

## Mapping a Foreign Schema

Use ordinary Jackson annotations and configuration to adapt an externally controlled format:

```groovy
import com.fasterxml.jackson.annotation.JsonAlias
import com.fasterxml.jackson.annotation.JsonProperty

@DSL
class Policy {
    @JsonProperty("public")
    boolean publiclyVisible

    @JsonAlias("legacy_name")
    String name

    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    String normalizedName

    @PostApply
    void normalize() {
        normalizedName = name?.trim()
    }
}
```

Managed import honors property names and aliases, naming strategies, access/ignore rules, mixins, views,
unknown-property policy, formats, Simple Value codecs, null/content policies, merge configuration, and polymorphic owned
DSL subtypes.

KlumAST still owns construction. `@JsonCreator`, direct completed-model mutation, and
`@JsonDeserialize(builder = ...)` cannot replace generated Builder allocation and must fail clearly. An explicit
type-level custom deserializer is a full opt-out; it receives no additional Klum lifecycle. Prefer a converter or a
`FieldType.BUILDER` staging field populated into real fields during `PostApply` or a later Builder phase.

## `LINK` Values

`FieldType.LINK` is aggregation rather than owned composition. Import never interprets an inline object at a `LINK` field
as an owned child. Use Jackson identity/reference metadata, a property converter, or lifecycle resolution; otherwise the
input fails.

The standard identity form is:

```groovy
import com.fasterxml.jackson.annotation.JsonIdentityInfo
import com.fasterxml.jackson.annotation.JsonIdentityReference
import com.fasterxml.jackson.annotation.ObjectIdGenerators

@JsonIdentityInfo(generator = ObjectIdGenerators.PropertyGenerator, property = "id")
@DSL
class Service {
    @Key String id
}

@DSL
class Deployment {
    List<Service> services

    @Field(FieldType.LINK)
    @JsonIdentityReference(alwaysAsId = true)
    Service primary
}
```

For export, the Schema Developer must choose a representation for every non-null LINK: identity/reference id, omission,
scalar projection, custom structure, or deliberate inline projection. A custom serializer may therefore inline a value if
the external format requires it, but owns recursion and cycle safety. Without an explicit choice, KlumAST fails rather than
inventing a universal representation.

## Templates

Managed Template import is value-only and deliberately skips lifecycle processing. Applying that Template later copies its
values and owned Template composition into fresh Builders and then follows normal Template behavior.

Normal Jackson serialization rejects a marked Template because values cannot preserve executable recipe actions.
Materialize a fresh ordinary model through `Template.With`, `copyFrom`, or another Template/copy API before serialization.
An explicit type-level serializer is a deliberate opt-out and owns its output.

## Export

There is no Klum export facade. Serialize a completed model through ordinary Jackson APIs:

```java
mapper.writeValue(outputStream, completedModel);
```

Lifecycle-derived and Jackson read-only values may appear even though they were not import inputs. Owner, Role, Builder
state, and synthetic members remain omitted in 4.0. Explicit type-level serializers may project public model data and
`KlumObjectSupport`; internal companion state is not a supported extension seam.

### In-memory effective-value projection

Ordinary Jackson can project a completed Model without encoding JSON text. Keep the mapper, its modules, codecs,
naming, inclusion and ordering under caller control. For an already configured and qualified mapper (Java first):

(See: `YamlArtifactDocumentaryTest#'separately packaged Java and Groovy #generation YAML consumers preserve construction boundaries'`.)

```java
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.LinkedHashMap;
import java.util.Map;

Map<String, Object> values = configuredMapper.convertValue(
        completedModel, new TypeReference<LinkedHashMap<String, Object>>() {});
JsonNode node = configuredMapper.valueToTree(completedModel);
```

To write the selected projection as a single YAML 1.2 Core document, pass `values` to
[`KlumYaml.emit`](Yaml-Parsing.md#emit-an-ordered-tree). Configure and check the mapper's projection before emission.
When the same values also form valid Struct input for a named Schema, the caller can separately pass the decoded map to
its Factory. Verify the selected fields, scalar types, nested map and list order, and any ownership restored during
construction.

The same existing APIs in Groovy:

```groovy
def values = configuredMapper.convertValue(completedModel, Map)
def node = configuredMapper.valueToTree(completedModel)
```

These calls still execute Jackson serializers and Model getters. They are not a strict shared-tree validator: successful
conversion can retain nonfinite numbers, and a custom codec can lose decimal precision. Repeated acyclic values can
become repeated structural values without shared identity. Arbitrary cycles, reference identity, custom Number classes
and custom codecs need their own qualification. Exact decimal/integer preservation must be checked on actual values;
preexisting Float/Double values do not recover an originally intended decimal. See the
[bounded qualification evidence](../implementation/evidence/issue-1113-jackson-tree-qualification.md).

Output describes **effective completed values**. A present null in the chosen output differs from an absent member,
but getter nullness does not recover whether the author omitted or explicitly cleared that field. `NON_NULL` is a caller
inclusion policy; it does not add retained configured presence. Current `FromStruct` rejects supplied nulls at every depth.

Reconstruction through `FromStruct` needs a separately named subset. The illustrative `ReleaseDescriptor` fixture qualifies
String fields, a String List, a concrete unkeyed owned declaration and one closed enum, with matching external names,
caller-owned enum tokens, explicit property order and null omission. It checks every selected effective field, fresh
ownership, List order and repeated reconstruction. It is not qualification of every Package descriptor or Model.

(See: `StructuredModelTreeQualificationTest#'a named descriptor subset reconstructs effective values through caller projection: #route #kind #note'`.)

```groovy
// This fixture's caller mapper maps APPLICATION to 'application', omits the null
// note and orders both the descriptor and its nested declaration explicitly.
def values = configuredMapper.convertValue(completedDescriptor, Map)
def rebuilt = ReleaseDescriptor.Create.FromStruct(values)
assert rebuilt.jars == ['lib/z.jar', 'lib/a.jar']
assert rebuilt.root.owner.is(rebuilt)
```

Struct is an authored operation language. Struct-only names/enum tokens are not Jackson output directives. A keyed Map's
outer key can make an exported child's inner key illegal input; seeded Lists can accumulate twice; derived/read-only
fields, noninvertible converters and non-idempotent lifecycle can prevent reconstruction. LINK IDs and Jackson subtype
IDs do not become Struct reference or type-selection instructions. Normal marked-Template rejection still applies.

Mapping iteration order needs an explicit assertion independently of Map equality. The qualifier checks caller-selected
property order and literal Map order without sorting semantic Lists. This adds no global property-order or byte-stability
guarantee. Generated input JSON Schema remains explicit editor/consumer validation and is never an automatic projection
or `FromStruct` gate. [ADR 0034](../adr/0034-bounded-structured-authoring.md) separates these responsibilities.

## Errors and Compatibility

The 4.0 importer wraps syntax, mapping, and source-I/O failures in `KlumModelException`, preserving the original exception
as the cause and contributing an import source plus Jackson property/index information to the construction path. Raw
non-DSL Jackson operations retain their normal error behavior.

KlumAST commits to the public importer API and managed Builder/lifecycle/customization semantics across 4.x. It does not
commit to byte-for-byte output, property ordering, a universal wire schema, or round trips. External version fields are
ordinary Schema data; any adapters for old or future variants belong in Schema-owned converters, staging DTOs/Builders, or
custom deserializers.

`Create.FromMap` remains a separate value-copy convenience. It does not resolve Jackson property metadata and is not a
substitute for managed import of a foreign format.

## Extend

`KlumAstModule` can be subclassed to customize module registration. Its Builder-backed deserializer remains an internal
implementation detail. Supported extension seams are normal Jackson property/value configuration, explicit type-level
serializer/deserializer opt-outs, converters, and the public importer.
