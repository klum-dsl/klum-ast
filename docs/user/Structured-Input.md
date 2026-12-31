# Structured Input

Structured input applies caller-parsed Maps, Lists and scalars through a Schema's admitted Builder operations.
The supported public boundary is generated Factory creation and Builder application; the interpreter is framework
internal. Use `Create.FromStruct` for completed roots, inherited `KlumBuilder.applyStruct` for an active Builder,
and [`Create.Template.FromStruct`](Templates.md#structured-input-templates) for reusable keyless Template bodies.

Parsing remains caller-owned. Applications can opt into the [bounded YAML codec](Yaml-Parsing.md#construct-a-model-from-yaml) before calling Struct. An optional source name is opaque
nonempty diagnostic text, never a locator or a model key.

## Bounded raw data

Use `@Struct.RawData` for an external configuration subtree on an exact `Map<String, Object>` field or a
one-payload `@Builder.Method` with that exact parameter type. The marker also composes through domain annotations.
`@Builder.Method` remains the Builder-projection decision; this payload needs no `@Struct.Operation`.

(See: [`RawDataDocumentaryTest#'carries an external configuration tree through one explicit operation'`](../../klum-ast/src/test/groovy/com/blackbuild/klum/ast/runtime/internal/RawDataDocumentaryTest.groovy).)

```groovy
import com.blackbuild.klum.ast.Builder
import com.blackbuild.klum.ast.DSL
import com.blackbuild.klum.ast.Struct

@DSL class Service {
    @Struct.RawData Map<String, Object> configuration = [initial: true]
    @Struct.Ignore Map<String, Object> received
    @Struct.RawData @Builder.Method
    void settings(Map<String, Object> value) { received = value }
}

def data = ['server.port': '8080', enabled: false, retry: 0,
            nested: [values: [null, [:], [], 42G, 1.25G]]]
def model = Service.Create.FromStruct([configuration: data, settings: data])
assert model.configuration == data
assert model.received == data
assert Service.Create.FromStruct([configuration: [:]]).configuration == [:]
assert Service.Create.FromStruct([:]).configuration == [initial: true]
```

The root must be a Map. Descendants may be Maps with exact String keys, Lists, Strings, Booleans, nested null and
finite standard numbers. Keys retain their supplied spelling and encounter order, including dots, `$ref` and `<<`.
Every container occurrence is copied freshly; repeated acyclic containers share no identity. Integral wrappers become
`BigInteger`; `BigInteger` and `BigDecimal` retain their exact values. Finite Float/Double values become `BigDecimal`
representing their actual binary value (so `0.1d` need not become decimal `0.1`). Numeric-looking Strings remain Strings.
Other JVM objects, Classes, unsupported Number implementations, cycles, nonfinite numbers, non-String keys and root
Lists/scalars/null reject with input paths.

Omission preserves the current Builder value. A supplied Map, including an empty Map, is checked/copied completely before
one whole-field replacement or one exact authored method call. The method body owns its effects. An invalid payload
performs no operation of its own; prior operations remain and later operations do not execute. Ordinary Map population,
Groovy Builder calls, copy/Template overwrite strategies and completed-Model mutability retain their existing contracts.

Generated [JSON Schema](Json-Schema.md#bounded-raw-data) uses one recursive data definition and object-rooted outer
members. Field Required, authored prose, examples and deprecation stay outside that definition. RawData adds no hard
constraint projection, parser policy, custom schema fragment or automatic runtime JSON Schema validation. Use matched
compiler/runtime/schema-plugin artifacts and recompile participating Schemas; mismatched or incomplete contracts reject.

The R1/R2 [#1132](https://github.com/klum-dsl/klum-ast/issues/1132) qualification covers the bounded grammar,
declaration identity, active Builder, Template/copy and rejection boundaries. The
[R3 artifact evidence](../implementation/issue-1132-r3-evidence.md) records JAR-only domain annotations and inheritance,
Java/static/dynamic Groovy consumers, root/body projection and applicable Groovy 4/5 JPMS qualification separately from
hosted checks. ScHelm's real loader/CLI and output acceptance remains consumer-owned under its #88. No general Model
output/reconstruction or YAML/Jackson behavior is added.

## Adopt YAML for a Schema

Start with the same Schema used for ordinary Groovy DSL authoring, then decide who owns the root key. That choice
determines the Factory call and the JSON Schema artifact:

| Root shape | Key authority | Factory call | Gradle selector | Editor schema |
| --- | --- | --- | --- | --- |
| Self-contained document | YAML member | `Service.Create.FromStruct(document)` | `rootTypes` | `example.Service.schema.json` |
| Caller-pre-keyed Builder body | Caller or an already allocated Builder | `Service.Create.FromStruct('catalog', body)` or `builder.applyStruct(body)` | `bodyRootTypes` | `example.Service.builder-body.schema.json` |

### Self-contained document

The document carries its external construction key:

```yaml
service-id: catalog
host: api
```

The caller chooses a parser dependency and parses the document into a String-keyed Map. For example, using Groovy's
`YamlSlurper`, `FromStruct` produces the same completed Model:

(See: `StructuredYamlDocumentaryTest#'caller parsed YAML creates keyed roots and configures an active Builder body'`.)

```groovy
package example

import com.blackbuild.klum.ast.DSL
import com.blackbuild.klum.ast.Key
import com.blackbuild.klum.ast.Struct
import groovy.yaml.YamlSlurper

@DSL class Service {
    @Key @Struct.Name('service-id') String name
    String host
}

def ordinary = Service.Create.With('catalog') {
    host 'api'
}
String documentYaml = '''
service-id: catalog
host: api
'''
Map document = new YamlSlurper().parseText(documentYaml)
def configured = Service.Create.FromStruct(document, 'service.yaml')
assert configured.name == ordinary.name
assert configured.host == ordinary.host
```

### Caller-pre-keyed Builder body

When an application owns identity, YAML contains only the Builder body:

```yaml
host: api
```

The caller may derive `'catalog'` from a filename, containing folder, outer Map key, or another application convention,
then supplies it explicitly. KlumAST does not derive it:

(See: `StructuredYamlDocumentaryTest#'caller parsed YAML creates keyed roots and configures an active Builder body'`.)

```groovy
String bodyYaml = 'host: api'
String serviceId = 'catalog' // supplied by caller policy, perhaps from the source path
Map body = new YamlSlurper().parseText(bodyYaml)
def configured = Service.Create.FromStruct(serviceId, body, 'services/catalog.yaml')
assert configured.name == serviceId
assert configured.host == 'api'
```

The optional `sourceName` (`services/catalog.yaml` here) is diagnostic context only. KlumAST never opens it, parses it,
or uses it as the Model key. An already prepared keyed Builder can consume the same body with
[`applyStruct`](#apply-to-an-active-builder).

Generate both editor artifacts when an application supports both root shapes:

```groovy
klumSchema.jsonSchema {
    rootTypes.add('example.Service')
    bodyRootTypes.add('example.Service')
}
```

Run `./gradlew generateKlumJsonSchema`, then associate the matching generated file with each YAML document in the
editor's schema configuration:

- `build/generated/klum-json-schema/example.Service.schema.json` describes the self-contained document and requires
  `service-id`.
- `build/generated/klum-json-schema/example.Service.builder-body.schema.json` describes the caller-pre-keyed body and
  forbids `service-id`.

Selecting `bodyRootTypes` changes only the generated schema artifact. It does not add a different parser or runtime
entry point. The [JSON Schema guide](Json-Schema.md#choose-the-root-shape) covers generation and editor association in
more detail.

Keep parser and execution boundaries explicit:

- **Parsing:** choose and configure the parser, including rejection of duplicate mapping members before they collapse
  into a Map. A later Struct or JSON Schema check cannot recover lost duplicate keys. The example parser choice alone
  is not a duplicate-key rejection policy.
- **Execution:** preserve Map/List traversal order when it matters. Struct validates and invokes each reached operation
  in that order, stops at the first failure and retains earlier effects. There is no whole-document payload preflight
  or rollback; see [order and failures](#order-and-failures).

### From authoring to a completed Model

![Two paths for the keyed Service. The schema plugin projects the compiled Schema to JSON Schema for optional editor feedback or explicit external validation. Separately, FromStruct takes caller-parsed YAML or JSON through admitted Builder operations, normal construction and completed-Model validation.](img/structured-input-validation.svg)

*For the self-contained `catalog` Service, the Schema Gradle plugin generates JSON Schema for optional editor feedback
or an external validator the caller invokes. Independently, `FromStruct` takes the caller's parsed Map, invokes admitted
Builder operations, runs normal construction and validates the completed Model.*

Suppose the same `Service` marks `host` with [`@Struct.Required`](Json-Schema.md#raw-input-field-presence), defaults it to
`'api'`, and has an [`@Validate` method](Validation.md) that rejects `'localhost'` on the completed Model. Both inputs
below still carry `service-id: catalog`.

| Authored `host` | Editor or explicit external validator | `Service.Create.FromStruct(document)` |
| --- | --- | --- |
| `host: localhost` | Accepts the present String member. | Fails completed-Model validation because of the host rule. |
| Omitted | Reports the missing required member. | Uses the default `'api'`, which satisfies the host rule. |

See [testing structured input boundaries](Testing-Models-and-Schemas.md#test-structured-input-boundaries) for checks at
each point in the journey.

## Relate Groovy and YAML

Struct is a data language for the Schema's admitted construction operations. A YAML mapping member names an input
entry; its value supplies that entry's payload. A nested owned body configures a child, while an ordinary typed Map
operation receives one Map argument. A sequence populates an admitted collection. These shapes follow the Schema;
they are not a serialization of arbitrary Groovy calls.

The examples on this page start after parsing. For each YAML block, supply the equivalent String-keyed Map to the
chosen Factory or active Builder. The caller chooses the parser, preserves any required order and rejects duplicate
member names before they collapse into a Map. Run any JSON Schema validation explicitly before constructing the Model.

Representative YAML examples are executable in
[`StructuredYamlDocumentaryTest`](../../klum-ast/src/test/groovy/com/blackbuild/klum/ast/runtime/internal/StructuredYamlDocumentaryTest.groovy).
They parse YAML with caller-owned `YamlSlurper` before calling public Struct entry points.
For the optional KlumAST codec, see [construct a Model from YAML](Yaml-Parsing.md#construct-a-model-from-yaml).

| What you want to configure | Groovy/Struct examples and identity rule |
| --- | --- |
| A completed root | [Factory roots](#factory-roots): `Create.FromStruct(document)`; keyed roots either carry their actual key or receive an explicit key with a keyless body. |
| An existing active Builder | [Builder application](#apply-to-an-active-builder): `applyStruct(body)` configures the receiver; it never returns a replacement or completes construction. |
| Direct children and keyed Maps | [Construction keys](#construction-keys): direct keyed children normally carry their own key; keyed Map entries supply identity outside the child body. |
| Collections | [Owned child sequences](#owned-child-sequences), [converter List elements](#converter-backed-list-elements), [converter Set elements](#converter-backed-set-elements), [converter Map values](#converter-backed-map-values), [CharSequence containers](#charsequence-container-converters), and [derived-key Maps](#derived-key-map-values): each has its own declared target and input restrictions. |
| A domain operation or command | [The endpoint example](#read-a-concrete-root), [String selection](#select-a-string-operation) and [zero-argument commands](#zero-argument-commands): one payload or an empty command mapping, without argument spreading. |
| A reusable Template | [Structured Templates](Templates.md#structured-input-templates): a keyless root recipe; caller code chooses how to apply it. |

Ordinary Groovy remains available for forms outside this language. See [other relationship boundaries](#other-relationship-boundaries)
and [Groovy forms without a Struct equivalent](#groovy-forms-without-a-struct-equivalent) before assuming parity.

For completion and structural diagnostics while authoring YAML, see the
[JSON Schema editor-association recipe](Json-Schema.md#authoring-structured-yaml-in-an-editor).
The generated schema is editor/validator input: `FromStruct` / `applyStruct` do not automatically validate against it.
Validation remains editor/consumer-owned; consumers may explicitly validate parsed input before import.

## Read a concrete root

A Schema can expose domain operations that configure several properties:

(See: `StructuredInputDocumentaryTest#'one structured operation configures several root properties'`.)

```groovy
import com.blackbuild.klum.ast.Builder
import com.blackbuild.klum.ast.DSL

@DSL class Application {
    String host
    int port

    @Builder.Method
    void endpoint(Map<String, String> settings) {
        host = settings.host
        port = Integer.parseInt(settings.port)
    }
}
```

For that Schema, the parsed configuration is a Map such as:

```groovy
def ordinary = Application.Create.With {
    endpoint(host: 'api', port: '8080')
}
def parsed = [endpoint: [host: 'api', port: '8080']]
def application = Application.Create.FromStruct(parsed, 'application.yaml')
assert application.host == 'api'
assert application.port == 8080
```

The corresponding YAML supplies one Map payload to `endpoint`; `port` is quoted because the operation declares
`Map<String, String>`, even though its body produces an integer property:

(See: `StructuredYamlDocumentaryTest#'caller parsed YAML supplies one nested Map payload to an authored operation'`.)

```yaml
endpoint:
  host: api
  port: "8080"
```

The admitted `endpoint` operation sets `host` to `api` and `port` to 8080. Use a Factory selecting a concrete Schema; its ordinary default-implementation selection still applies. Root input must be a Map with String keys. A self-contained
keyed document supplies its actual key member; a caller-pre-keyed body omits it. Supplied direct children retain their
own positional key rules in either form.

Compile Schemas successfully with the current KlumAST compiler and distribute their generated classes together.
Missing or inconsistent generated structured-input metadata reports recompile/package guidance. An in-memory-only
Schema without packaged generated metadata cannot use this route.

## Factory roots

The common Factory signatures are `T FromStruct(Map<?, ?> document)` and
`T FromStruct(Map<?, ?> document, String sourceName)`. Keyed Factories additionally expose
`T FromStruct(String rootKey, Map<?, ?> body)` and the trailing `String sourceName` overload.
All return completed Models after ordinary lifecycle, materialization and validation.

Java callers use the generated Factory directly (for the `Service` Schema below):

```java
Service document = Service.Create.FromStruct(Map.of("service-id", "catalog", "host", "api"));
Service explicit = Service.Create.FromStruct("catalog", Map.of("host", "api"), "request");
```

(See: `StructuredFactoryTest#'Factory documents carry their own root identity'` and
`StructuredFactoryTest#'explicit root keys configure one ordinary lifecycle'`.)

```groovy
@DSL class Identity {
    @Key @Struct.Name('service-id') String name
}
@DSL class Service extends Identity { String host }

def document = Service.Create.FromStruct(['service-id': 'catalog', host: 'api'])
def explicit = Service.Create.FromStruct('catalog', [host: 'api'], 'request')
assert document.name == explicit.name
```

For the self-contained document, YAML includes `service-id: catalog` alongside `host: api`. For the explicit-key
Factory call, YAML contains only `host: api`; caller code supplies `'catalog'`. The same keyless host body can be
applied inside `Service.Create.With('catalog')` using `applyStruct([host: 'api'])`.

(See: `StructuredYamlDocumentaryTest#'caller parsed YAML creates keyed roots and configures an active Builder body'`.)

```yaml
service-id: catalog
host: api
```

The explicit-key body forbids `service-id`, even if its value equals the argument. Both root forms run exactly one
root PostApply, with identity available before PostCreate. `sourceName` is optional, opaque diagnostic text only;
null and empty explicit labels reject. Ordinary calls generate a label identifying the Factory capability.
File-like and URL-like labels are never opened, normalized or used as identity. Factory access initializes its ordinary
`Create` field; the internal contract inspector's no-user-code guarantee is a tooling property, not a promise to suppress
normal class initialization when accessing a Factory.

`FromStruct` does not appear on `AsBuilder()` or relationship factories. `Create.FromMap` remains the separate
copy/type-hint/conversion/custom-Factory route; [managed Jackson](Jackson-Integration.md) retains its independent contract.

For host inputs needed by root `@PostCreate`, use a [lexical root initializer](Convenience-Factories.md#initialize-a-root-before-postcreate)
around `Create.FromStruct`. The admitted Struct body and any overlay apply later, in that order.

## Root Builder overlays

Append an ordinary Builder closure to any existing root `FromStruct` form:

- `FromStruct(document, overlay)` or `FromStruct(document, sourceName, overlay)`;
- keyed `FromStruct(rootKey, body, overlay)` or `FromStruct(rootKey, body, sourceName, overlay)`.

The generated Factory returns the exact Model type and delegates the closure to its public Builder with
`DELEGATE_ONLY`. The overlay runs after successful Struct execution in the same root configuration, before one root
PostApply and the ordinary graph lifecycle, materialization and validation. It can supply completed external LINK
values needed by later lifecycle handling.

(See: `RootStructOverlayTest#'supplies a completed environment after Struct input before the root lifecycle tail'`.)

```groovy
@DSL class Environment { String name }
@DSL class Application {
    String title
    @Field(FieldType.LINK) Environment environment
}
def selectedEnvironment = Environment.Create.With(name: 'production')
def document = [title: 'orders']
def orders = Application.Create.FromStruct(document, 'orders.yaml') {
    environment selectedEnvironment
}
assert orders.title == 'orders'
assert orders.environment.is(selectedEnvironment)
```

Templates and root PostCreate precede Struct input and the overlay. Struct operations and immediate child callbacks
cannot see overlay-supplied state. Ordinary setters, collection operations, deferred actions and later callbacks retain
their usual behavior; the overlay has no permanent priority. External completed LINK targets retain identity and are
excluded from owned lifecycle traversal.

Source/type/root-shape/static-contract and construction-key checks retain their existing allocation boundaries.
[Ordered payload failures](#order-and-failures) retain earlier effects and skip the overlay. The overlay cannot repair a
missing construction key or a failed operation. Overlay and lifecycle failures return no completed root and use normal
session cleanup. Each invocation clones the overlay before changing its delegate; captured mutable state remains
caller-owned. A typed null Closure acts as no overlay.

These overloads belong only to ordinary root Factories. They add no Template, AsBuilder, Builder application,
file/URL/text, parser or context-channel variant. Recompile existing Schemas to expose the generated members.
`FromStruct(document, null)` and keyed `FromStruct(rootKey, body, null)` can become ambiguous between String and Closure;
use an explicit type. See [migration](Migration.md#structured-root-builder-overlays).

### Consumer-owned Environment setup

The caller may construct its Environment from a separate parsed YAML mapping before loading the consuming root. The
same ordinary overlay then supplies the completed Environment as a LINK; parsing and Environment selection remain
caller responsibilities:

(See: `RootRecipeConsumerTest#'JAR-only clients consume recipe and Struct overlays and consumer-owned lifecycle context with named modules=#named'`.)

```groovy
def selectedEnvironment = Environment.Create.FromStruct(environmentDocument, 'environment.yaml')
def orders = Application.Create.FromStruct(applicationDocument, 'orders.yaml') {
    environment selectedEnvironment
    image 'overlay:v2'
}
assert orders.environment.is(selectedEnvironment)
```

The JAR-only documentary qualification uses an Application with owned Services. Each Service's immediate
PostCreate/PostApply runs without that Environment;
its AutoLink callback then obtains the root's Environment through its Owner, and Default derives its endpoint and image.
Validation checks completed root/child identity and one lifecycle tail. Repeated roots share the exact completed
Environment without owning it or revisiting its lifecycle. The fixture starts at already-parsed mappings and does not
qualify a YAML parser or a specific adopter.

If a Schema needs dependencies during earlier callbacks, its own factory/setup must provide them before those callbacks
run. A root overlay does not change their timing or provide context while Struct operations execute.

## Metadata protocol

Structured input and JSON Schema generation require Schemas compiled with a matching supported metadata protocol.
Older or incomplete Builder contracts are rejected; recompile the participating Schema artifacts.

The current compiler explicitly emits `GeneratedInput.Schema.version=1` on every declaring public Builder. Both consumers
require exactly that version and complete naming, exclusion, constraint, projection, source-provenance, key, literal-alternative association/count and inert example-array facts.
The optional field-presence member `rawInputRequired` is true for marked fields; omission and explicit false both mean
false. Its absence is not a fallback for other required facts. Malformed/duplicate/contradictory supplied presence facts
fail before initialization, input mutation or schema output replacement.
`Schema.version` is the sole protocol version; `LiteralAlternative` has no separate version member. Recompile participating
Schemas with matching compiler/runtime/plugin artifacts; removed or unknown members have no compatibility decoder.
The rule also applies to inherited and participating owned contracts across project/JAR boundaries. Missing, older,
future, malformed or incomplete metadata fails before input execution; a version marker alone does not establish
completeness. There is no identity-only mode, annotation reconstruction or partial legacy support. The admitted ownership closure is checked
before execution, including omitted owned inputs; the per-read cache terminates recursive contracts. Excluded targets
and unrelated classpath classes are not scanned.

## Type naming profiles

Select `@Struct.Naming` on a Schema type to use the same exact member tokens in structured input and generated
[JSON Schema](Json-Schema.md#type-naming-profiles). Its required value is `Struct.Naming.Profile.IDENTITY` or
`Struct.Naming.Profile.KEBAB_CASE`; there is no default value or caller/plugin selector.

(See: `InputNamingProfileTest#'choose kebab member names while keeping owned values and data keys independent'`.)

```groovy
import com.blackbuild.klum.ast.DSL
import com.blackbuild.klum.ast.Struct

@DSL class ServiceBase { String displayName }
@Struct.Naming(Struct.Naming.Profile.KEBAB_CASE)
@DSL class Service extends ServiceBase {
    String serviceName
    Map<String, String> labels
    Details serviceDetails
}
@DSL class Details { String nativeName }

def parsed = ['display-name': 'Catalog', 'service-name': 'catalog', labels: ['Team/Blue': 'ops'],
              'service-details': [nativeName: 'own policy']]
// Configures serviceName as 'catalog'; the data key 'Team/Blue' stays literal.
```

An unannotated child inherits an explicit ancestor profile. Repeating that profile is permitted; a different explicit
choice rejects the subtype with both declaring types/artifacts in the diagnostic. An explicit `IDENTITY` also binds
descendants. When every ancestor is unannotated, the first annotated child chooses its complete effective grammar,
including inherited members; the standalone ancestor keeps native spelling. Owned values resolve their own type hierarchy,
as `Details` does above. Ownership does not cascade the owner's profile.

`KEBAB_CASE` inserts a hyphen before ASCII uppercase after ASCII lowercase/digits, and at an uppercase acronym-to-word
boundary, then lowercases only ASCII A-Z. It uses original adjacency: `URLValue` becomes `url-value`, `XML2Parser`
becomes `xml2-parser`, and `version2URL` becomes `version2-url`. Existing separators and non-ASCII characters remain
unchanged: `already_snake` stays as written and `ÅngströmURL` becomes `Ångström-url`. There is no Unicode normalization,
transliteration or locale rule. Malformed UTF-16 in transformed native metadata is rejected.

Profiles affect only eligible field, construction-key and admitted authored-operation member names. They add no native-name
alias. Data Map keys, keyed-instance keys, fixed identity values, [enum value tokens](#enum-value-names) and operation Map-payload keys remain literal.
Existing supported nonempty `@JsonProperty` names remain exact; they are never transformed. Empty `@JsonProperty` falls
back to native/profile spelling. `@JsonIgnore`/`@JsonIgnore(true)` excludes before naming, and `@JsonIgnore(false)` is neutral.
Naming does not admit otherwise unsupported declarations. Use [literal names and exclusion](#literal-names-and-exclusion)
for Klum-owned overrides without a Jackson dependency.

Under a nonidentity profile, collisions between eligible member tokens reject the type with both source declarations,
before input executes. A literal rename can remove the collision. Construction-key collisions still depend on whether the
input position supplies the key as a member; outer instance keys and explicit root keys retain authority. No-profile and
identity collision behavior is unchanged. Match compiler/runtime/plugin versions and recompile a selected type hierarchy;
missing, unknown or malformed required naming facts fail with recompile/package guidance. See
[migration](Migration.md#type-naming-profiles).

## Literal names and exclusion

Use `com.blackbuild.klum.ast.Struct.Name` and `Struct.Ignore` on source fields (including construction keys) or already
admitted authored `@Builder.Method` operations. `@Struct.Name` requires a nonempty exact String; spaces, punctuation and
case are preserved. `@Struct.Ignore` is a marker. Both have runtime retention and FIELD/METHOD targets.

(See: `InputLiteralTest#'choose exact external names and exclude internal configuration'`.)

```groovy
import com.blackbuild.klum.ast.*

@Struct.Naming(Struct.Naming.Profile.KEBAB_CASE)
@DSL class Service {
    @Struct.Name('service.id') String serviceName
    @Struct.Ignore String internalNote
    @Builder.Method @Struct.Name('configure/URL')
    void configureEndpoint(String value) { serviceName = value }
    @Builder.Method @Struct.Ignore
    void configureInternally(String value) { internalNote = value }
}

def parsed = ['service.id': 'catalog'] // Configures serviceName as 'catalog'.
// Ordinary Groovy configuration keeps its authored names, including ignored members.
def configured = Service.Create.With { serviceName 'groovy'; configureInternally 'private' }
assert configured.internalNote == 'private'
```

Eligibility and exclusion come first, then a compatible explicit literal, then the inherited/local type profile, then
identity. Naming cannot admit unsupported types or operations. A literal adds no native/profile alias and can separate
entries that would collide under a nonidentity profile. Unresolved nonidentity collisions fail with both source declarations;
existing identity collision rejection is unchanged.

Supported `@JsonProperty`/`@JsonIgnore` bridging remains available. Equal nonempty `Struct.Name` and `JsonProperty` names
coalesce; different names fail deterministically with both annotation origins, **even when excluded**. Empty `JsonProperty`
falls back; empty `Struct.Name` is invalid. `Struct.Ignore` or true/absent-value `JsonIgnore` excludes; false `JsonIgnore` cannot
undo exclusion. Exclusion and a compatible rename can coexist.

Both consumers use compiler-folded facts on the exact public Builder declarations. Exclusion removes members from
structured input and generated JSON Schema; it changes no ordinary Groovy configuration, runtime validation, defaults or
completed Model API. An ignored child Builder operation also excludes an inherited String field input when Groovy
supplies the overriding one-argument signature from default arguments. Recompile affected child Schemas to
apply the exclusion.

An ignored required construction key still needs an external root key, Schema derivation or keyed-Map identity; it cannot
make an otherwise self-contained key position valid. Data/instance keys remain literal.
Managed Jackson import remains independently configured: use the Jackson literal too when both routes need one spelling.
There is no automatic mapper adapter. Recompile Schemas and align compiler/runtime/plugin versions; see
[migration](Migration.md#literal-names-and-exclusion).

## Fixed values

A class-level [fixed default](Default-Values.md#fixed-values) omits the field's effective external name from the generated
JSON Schema for that Schema class and its descendants. A renamed field is omitted under its renamed spelling. The same
field can still appear in the JSON Schema of the base class or a sibling without the fixed value.

A fixed default on an owning field omits the child property at that relationship's input position. Another field of the
same child type, or a separately generated root for that type, uses its own fixed defaults. Owned collection elements
and map values use the policy of their owning field.

`FromStruct` and active `applyStruct` still accept the member, including in YAML decoded into Struct. At the start of the
Default phase visit, a different value supplied earlier is replaced and reported as a validation warning. Subsequent
defaults can use the fixed value. If a later lifecycle mutation changes the completed value, validation reports an error.
Recompile Schemas with fixed defaults, including those declaring the owning fields, and use matching compiler, runtime,
and schema generator versions.

## Raw-input presence

`@Struct.Required` marks an admitted field for the containing object's generated JSON Schema `required` array.
Direct use and effective domain annotations (including transitive composition) have the same meaning. Inherited fields,
explicit names and type naming profiles retain their normal effective identity. It neither admits excluded fields nor
marks Builder operations; `Struct.Ignore` plus the marker is a compile/contract error.

This policy is separate from construction-key identity, completed-Model `@Required` and Jakarta validation. Ordinary
`Create.FromStruct([:])`, `Create.With { }` and active Builder `applyStruct([:])` still accept omission, subject to the
Schema's existing construction and validation behavior. Defaults, initializers, Templates, lifecycle, null admission and
ordered failures are unchanged. Only an editor or explicitly invoked external JSON Schema validator reports a missing
marked input member. Presence does not test Groovy truth or imply non-nullness, and is independent of constraint
projection policy. An owned child requirement does not require its optional parent relationship.

See [raw-input field presence](Json-Schema.md#raw-input-field-presence) for the direct/domain Schema example, resolved
names, required-key positions and documentary test plus external Draft 2020-12 oracle. Recompile participating Schemas
with matching tools and regenerate schema output as described in [Migration](Migration.md#raw-input-presence-and-the-42-contract).

## Construction keys

Self-contained keyed documents require the actual Schema `@Key String` member. A supplied direct owned keyed child requires its key too, at any depth, unless its
relationship supplies identity through `@Field.key` or a fixed Cluster key. An absent optional child remains absent.
Each item in a [keyed owned sequence](#keyed-child-sequences) supplies its actual `@Key String` member in the item
mapping. Keyed owned Maps take each child's identity from the outer literal Map entry. Unkeyed roots have no synthetic
identity property.

(See: `StructuredInputKeyDocumentaryTest#'self-contained documents carry root and direct-child keys while Maps supply outer keys'`.)

```groovy
import com.blackbuild.klum.ast.DSL
import com.blackbuild.klum.ast.Key
import com.fasterxml.jackson.annotation.JsonProperty

@DSL class Deployment {
    @Key String name
    Service service
    Map<String, Service> services
}
@DSL class Service {
    @Key @JsonProperty('service-id') String name
    String image
}
```

The self-contained parsed document includes root and direct-child identity:

```groovy
def parsed = [name: 'production',
              service: ['service-id': 'catalog', image: 'catalog:1.0'],
              services: [worker: [image: 'worker:1.0']]]
def deployment = Deployment.Create.FromStruct(parsed)
```

Root identity is `production`, direct-child identity is `catalog`, and the literal Map entry supplies `worker`.

This Map could come from YAML such as the following. The caller owns parsing; the source name is only diagnostic text.

(See: `StructuredYamlDocumentaryTest#'caller parsed YAML supplies direct child identity and literal Map entry identity'`.)

```yaml
name: production
service:
  service-id: catalog
  image: catalog:1.0
services:
  worker:
    image: worker:1.0
```

| Object position | Identity authority | Actual key member in that object's payload |
| --- | --- | --- |
| Self-contained keyed root | Input | Required String |
| Caller-pre-keyed root body | Explicit `rootKey` | Forbidden, even if equal |
| Active Builder body | Allocated Builder | Forbidden, even if equal |
| Supplied direct keyed child | Input, unless Schema supplies identity | Required String |
| Fixed/derived-key direct child, including fixed Cluster fields | Schema relationship | Forbidden, even if equal |
| [Keyed owned sequence item](#keyed-child-sequences) | Each item's own mapping | Required String under the effective external key name |
| Keyed owned Map value | Outer literal Map entry | Forbidden, even if equal |

Thus `services.worker` must omit `service-id`: `worker` already supplies its identity. A nested direct child inside
that body still requires its own key when its relationship has no provider. Key names are resolved on the actual
compiler-selected declaration, including binary inherited keys: `@Struct.Ignore` or `@JsonIgnore(true)` excludes it, a compatible nonempty literal
`@Struct.Name` or `@JsonProperty` renames it, then the effective type profile/native name applies. Empty `@JsonProperty` uses that fallback;
`@JsonIgnore(false)` leaves the declaration admitted under its otherwise resolved name. Renames add no alias.
An ordinary unannotated `key` property remains normal input; an independently
admitted operation with an old/native spelling keeps its meaning.

Key values must be exact Strings. Empty Strings are accepted; null, numbers, booleans, GStrings and containers reject
without coercion. An ignored key cannot support a self-contained root or an input-key direct child. An external-name
collision between that required key and an admitted operation rejects before allocation, naming both declarations.
Keyless positions retain their ordinary operation admission. Use an explicit root key, a Schema key provider or a keyed
Map where appropriate for an ignored key. A provider is never evaluated to compare an inner key.

A caller-pre-keyed root body leaves out the root key while retaining the supplied direct child's identity:

```groovy
def body = [service: ['service-id': 'catalog', image: 'catalog:1.0']]
```

The caller supplies root identity separately through the keyed Factory argument or an already prepared Builder.

Compile and ship matching compiler/runtime/plugin versions with current generated key facts. Missing facts produce
recompile/package guidance; the interpreter does not guess key names or derive identity from a filename or URL.
`Create.FromMap` retains its separate copy/type-hint behavior. Schema generation adds no runtime entry point or file/URL loading API.

For editor/validator tooling of caller-pre-keyed bodies, explicitly select the
[Builder-body schema artifact](Json-Schema.md#caller-pre-keyed-builder-bodies). Default root schemas continue to describe
self-contained input; generation never derives identity from source names.

## Apply to an active Builder

The public capability is void `applyStruct(Map<?, ?> body[, String sourceName])` on `KlumBuilder`, inherited
by generated Builder contracts. It configures the existing receiver and does not replace or complete it. The interpreter remains internal. See
[the accepted signature and migration contract](../adr/0032-builder-oriented-structured-input.md#public-factory-creation-and-builder-application--953).

A caller prepares the Builder through ordinary construction before applying a parsed body. The documentary
fixture qualifies the grammar and lifecycle through the public Builder capability:
`StructuredInputDocumentaryTest#'Holder supplies completed LINK context for later phases after applying an already-prepared Builder'`.

During [lexical root initialization](Convenience-Factories.md#initialize-a-root-before-postcreate), `applyStruct` on
the initializing receiver is rejected before admitted operations execute.

### Active Builders

Java helpers can preserve their exact Builder type while calling the void capability:

```java
static <B extends KlumBuilder<?>> B configure(B target, Map<?, ?> body, String sourceName) {
    target.applyStruct(body, sourceName);
    return target;
}
```

(See: `StructuredFactoryTest#'active Builders apply structured bodies without completing construction'`.)

```groovy
def service = Service.Create.With('catalog') {
    applyStruct([host: 'first'])
    applyStruct([host: 'api'], 'request')
}
assert service.host == 'api'
```

Each successful `applyStruct` adds one PostApply; the enclosing `With` performs its own PostApply afterward.
The common Map signatures are framework capabilities, excluded from structured operations and absent from completed Models.
`applyStruct(Map)` and `applyStruct(Map, String)` are reserved: a colliding Schema method, field configurator or
default-argument overload fails compilation. Rename the conflicting declaration; distinct overloads remain legal.

That fixture uses an owned `application` field and a completed `environment` LINK needed only by later phases.
`AsBuilder().One()` has already run PostCreate and PostApply. Dependencies needed by those early callbacks must be
provided by an appropriate Schema-specific construction path before they run; assigning a LINK afterward cannot supply
an earlier callback. Structured input does not inject context or change lifecycle timing.

The target payload cannot carry its actual construction key; the target already owns identity.
Nested direct children continue to follow [construction keys](#construction-keys).

Application requires an active same-thread Construction session and an unsealed ordinary generated Builder.
It adds one PostApply for this application, without replaying PostCreate or completing the Builder. The enclosing
construction still performs its own ordinary application/completion work. Completed, stale, wrong-thread and Template
Builders reject. Root construction cannot start an independent nested root.

## Admitted input

| Schema entry | Parsed payload |
| --- | --- |
| String or boolean property/one-payload operation | String or Boolean of the matching kind |
| Numeric property/one-payload operation | A supported standard Number; integral targets require exact range and no fraction |
| Enum | An exact [enum value token](#enum-value-names) as a String |
| Zero-argument `@Builder.Method` command | An empty Map (`operation: {}` in YAML) |
| Ordinary List/Map operation argument | One List/Map payload, recursively typed; never spread or treated as named arguments |
| Supported scalar/enum/data collection field | A List of declared element payloads, added through ordinary generated population |
| Exact `List<T>` with one admitted String/CharSequence element converter | A List of Strings, each passed to its selected generated element adder |
| Exact `Map<String, T>` with one admitted String/CharSequence value converter | A Map of literal String keys to Strings, each passed to the generated value adder |
| Exact `Set<T>` with one admitted String element converter | A List of Strings, invoking conversion for every item before ordinary Set insertion |
| Native scalar/enum derived-key Map field | A List of native values passed to its exact value-only adder; stored keys are runtime-derived |
| Supported scalar/enum/data map field | A Map of literal String keys to declared value payloads |
| Admitted concrete virtual field | A domain Map configured before the virtual sink consumes the child Builder |
| Ordinary owned `List<T>`, `Set<T>`, `SortedSet<T>`, `NavigableSet<T>` | A List of concrete child-body Maps, executed in supplied order |
| Concrete owned object | A domain Map interpreted against the child's Builder |
| Map of concrete keyed owned objects | A Map whose literal String keys select children, each configured by a domain Map |
| Finite explicit literal CollectionFactory alternatives for an abstract keyed Map value | A closed literal alias mapping, then outer String instance keys, then concrete child bodies |

Concrete owned relationships follow the same rules when their generated Builder contracts come from compatible binary
API/Schema dependencies. Interpretation needs no Schema sources, IDE source mirrors or Javadocs.

Supported field containers are List, Set, SortedSet, NavigableSet, EnumSet, Map, SortedMap and NavigableMap.
Normal Builder mechanics manage the declared container, including set deduplication and sorted storage. Operation
arguments and nested ordinary data containers use List/Map; there is no construction of concrete/custom container
arguments or broad Collection/Iterable arguments. An ordinary non-DSL scalar field also admits an exact, unambiguous
[generated String converter route](Converters.md#structured-string-input), including field closures, same-compilation
values and separately compiled external adapters. This uses an already-generated public Builder projection; it does not
add converter discovery or make omitted/colliding projections callable.

Converter input is a String scalar at the field's effective external name. Quote numeric YAML values; neither numeric
coercion nor null admission is added. An absent optional field remains allowed. C1-qualified separately compiled domain
routes retain their selected-parameter facts and policies. Other origins describe a String plus field prose/examples,
without inferring a grammar by executing conversion or copying destination-field assertions onto the raw String.
Missing/malformed required associations or C1 facts fail during static contract verification, even behind naming exclusion
or OMIT. Recompile participating Schemas after domain contract changes. Pattern projection is an authoring aid;
structured import does not enforce parameter constraints or automatically validate input against JSON Schema (#971).

Numeric targets are primitive/boxed byte, short, int, long, float and double, plus BigInteger and BigDecimal.
Floating targets reject non-finite/overflow values. Standard numeric input values are Byte, Short, Integer, Long,
Float, Double, BigInteger and BigDecimal; custom Number subclasses reject. Numeric/boolean strings are not coerced.
An authored operation can interpret its own admitted String payload, as `endpoint` does above.

### Enum value names

Put `@Struct.Name` on an enum constant to choose its exact token in Structured Input and JSON Schema.
Unannotated constants use their declared names. The Schema naming profile does not transform enum value tokens.

(See: `StructuredEnumNameTest#'renames an enum value for parsed YAML and keeps ordinary Groovy enum calls'`.)

```groovy
import com.blackbuild.klum.ast.DSL
import com.blackbuild.klum.ast.Struct

@DSL class Delivery {
    ShippingTier tier
}

enum ShippingTier {
    @Struct.Name('next-day') NEXT_DAY,
    ECONOMY
}

// A YAML parser supplies the Map for `tier: next-day`.
assert Delivery.Create.FromStruct([tier: 'next-day']).tier == ShippingTier.NEXT_DAY
assert Delivery.Create.With { tier ShippingTier.NEXT_DAY }.tier == ShippingTier.NEXT_DAY
```

Structured Input accepts `next-day` and `ECONOMY` for this enum. It rejects `NEXT_DAY`. Empty tokens and collisions
among effective tokens fail when compiling a Schema that admits the enum, including one supplied by a dependency.
Ordinary Groovy configuration retains its existing typed enum and converter calls. [#1064](https://github.com/klum-dsl/klum-ast/issues/1064)

### Standalone enum lookup

Use `StructScalars.findExact(Class<E>, String)` when a caller needs the same enum token mapping as Structured Input
before invoking an ordinary typed Builder. For example, using the `Delivery` and `ShippingTier` declarations above:

(See: `StructScalarsDocumentaryTest#'looks up a token before calling an ordinary typed Builder'`.)

```groovy
import com.blackbuild.klum.ast.runtime.StructScalars

ShippingTier selected = StructScalars.findExact(ShippingTier, 'next-day').orElseThrow()
def delivery = Delivery.Create.With { tier(selected) }
assert delivery.tier.is(ShippingTier.NEXT_DAY)
```

The lookup returns the canonical constant. Matching is exact, including case, whitespace and punctuation. For the
example enum, `ECONOMY` is a valid token and `NEXT_DAY` returns an empty `Optional`. Other unknown strings, including
the empty string, also return an empty `Optional`. A null argument throws `NullPointerException`. Empty or duplicate
declaration tokens throw `IllegalArgumentException` even when the input would miss.

A lookup miss reads declaration metadata. A match may initialize the enum class and can surface an initialization
failure. The lookup itself performs no Model construction, Builder operation, lifecycle or validation. Java and Groovy
callers can import the facade from the exported runtime package.

### Converter-backed List elements

An exact `List<T>` of non-DSL scalar values admits one compiler-selected, public element converter taking an exact
String. Field closures, ordinary factories, enabled constructors and adapters use their existing generated element
adder. Native scalar Lists retain their declared element grammar. Competing String or String/CharSequence routes,
missing generated methods and descendant overrides reject; converter discovery and overload preferences are unchanged.

(See: `StructuredListConverterTest#'converts duration List elements independently in supplied order'`.)

```groovy
import com.blackbuild.klum.ast.Converters
import com.blackbuild.klum.ast.DSL
import com.blackbuild.klum.ast.Field
import java.time.Duration

@DSL class Schedule {
    @Converters(excludeMethods = ['parse'])
    @Field(converters = [{ String text -> Duration.parse(text) }])
    List<Duration> intervals
}

def schedule = Schedule.Create.FromStruct(
    [intervals: ['PT5S', 'PT2S']], 'schedule.yaml')
assert schedule.intervals == [Duration.ofSeconds(5), Duration.ofSeconds(2)]
```

Ordinary Groovy uses `Schedule.Create.With { interval 'PT5S'; interval 'PT2S' }`. The corresponding YAML is:

```yaml
intervals: [PT5S, PT2S]
```

Each String converts independently in supplied List order and uses ordinary element population. Initializer/default
entries remain, and an empty List performs no element calls. On the first malformed element or converter failure,
earlier work remains and later elements/operations are never invoked. Diagnostics retain the source, indexed pointer
(for example `/intervals/1`) and original converter cause. Null, numeric, boolean, GString, mutable CharSequence,
objects, Maps and nested Lists reject as elements; the container itself must be a List.

Generated JSON Schema emits `type: array` with `items: {type: string}` without running user code. Element converter
parameter constraints are not projected in this slice; C1 scalar-field assertions retain their existing behavior.
A String that the converter cannot interpret is still structurally valid. Import does not automatically validate JSON
Schema. Recompile matched Schema/compiler/runtime/plugin artifacts for the authoritative element association.

Exact String [Set elements](#converter-backed-set-elements) have their own bounded support. Exact CharSequence List/Map routes are described [below](#charsequence-container-converters); other converter-backed collection shapes remain deferred.

### CharSequence container converters

One existing public generated `CharSequence` converter route also admits raw String List elements and literal
String-keyed Map values. For example, `Duration.parse(CharSequence)` needs no String adapter.

(See: `StructuredContainerCharSequenceTest#'natural duration strings populate Lists and literal keyed Maps'`.)

```groovy
@DSL class Schedule {
    List<Duration> timeouts = [Duration.ofSeconds(1)]
    Map<String, Duration> delays = [retry: Duration.ofSeconds(9)]
}
def schedule = Schedule.Create.With {
    timeout 'PT5S'
    delay 'retry', 'PT2S'
}
assert schedule.timeouts == [Duration.ofSeconds(1), Duration.ofSeconds(5)]
assert schedule.delays == [retry: Duration.ofSeconds(2)]
```

Caller-parsed YAML uses the natural forms:

```yaml
timeouts: [PT5S]
delays: { retry: PT2S }
```

Both paths invoke the recorded `CharSequence` converter signature with the original value. Ordinary generated Groovy
calls preserve String and GString argument identity through that signature, including when an unprojected protected
`parse(String)` overload exists. This corrects earlier runtime redispatch to the more-specific String overload; code
relying on that leak changes behavior. Competing public String/CharSequence routes retain rejection for Struct input;
there is no new specificity rule. Struct accepts actual Strings only: GString, numbers, null and caller-supplied mutable
or arbitrary CharSequence values reject. Existing defaults, Map replacement, per-item failure and Template semantics apply.

JSON Schema emits only String array items / String Map values. It makes no converter-success, constraint or coercion
promise. CharSequence Set converters remain excluded. Recompile the Schema hierarchy with matched compiler, runtime
and plugin artifacts; existing generated binaries do not acquire these hooks or admission automatically.

### Converter-backed Set elements

An exact `Set<T>` of non-DSL scalar values admits one compiler-selected public generated element adder taking an
exact String. The input container must be a List, including a caller-parsed YAML sequence. It describes ordered adder
calls; the destination retains ordinary `Set.add` behavior.

(See: `StructuredSetConverterTest#'converts every supplied tag and retains ordinary Set equality semantics'`.)

```groovy
class Tag {
    String name
    static Tag fromString(String raw) { new Tag(name: raw.toLowerCase()) }
    boolean equals(Object other) { other instanceof Tag && other.name == name }
    int hashCode() { name.hashCode() }
}
@DSL class Schedule {
    Set<Tag> tags = [new Tag(name: 'seed')] as LinkedHashSet
}
def schedule = Schedule.Create.FromStruct(
    [tags: ['blue', 'green', 'BLUE', 'seed']], 'tags.yaml')
assert schedule.tags*.name == ['seed', 'blue', 'green']
```

Ordinary Groovy uses `tag 'blue'; tag 'green'; tag 'BLUE'; tag 'seed'` inside `Schedule.Create.With`. Caller-owned YAML:

```yaml
tags: [blue, green, BLUE, seed]
```

Every supplied String invokes its converter in sequence order, even when the converted value equals an existing entry.
Defaults survive population, and an equal value retains the destination Set's ordinary equality behavior. An exact Set
field may use a comparator-backed initializer: its native comparison and final iteration order remain authoritative.
Empty input makes zero adder/converter calls and preserves defaults; it does not invoke a replacement setter.
A converter or insertion failure retains earlier effects and its original cause, with source/index diagnostics such as
`tags.yaml`, `/tags/1`. Later items and operations do not run. Template definition evaluates every supplied converter;
recipients replay ordinary retained recipe values without evaluating those converters again. Lifecycle remains ordinary.

Only raw String items are accepted: null, numbers, booleans, GString, mutable CharSequence, objects, Maps and nested Lists
reject. Passing an input Set also rejects. Exact declared `SortedSet`, `NavigableSet`, `EnumSet`, custom collections,
owned DSL values and CharSequence-only converter routes are outside this converter slice; existing native and owned-body
grammars retain their separate contracts. Recompile matched Schema/compiler/runtime/plugin artifacts.

JSON Schema emits an array with String items without `uniqueItems`, cardinality, comparator, final-order or replacement
claims. It does not execute converter code or project element-parameter constraints. Duplicate input strings are valid.

### Converter-backed Map values

An exact `Map<String, T>` of non-DSL scalar values admits one compiler-selected public value converter taking an exact
String. Each raw String value calls the existing generated adder with its literal String data key. Field closures,
ordinary factories, enabled constructors and adapters follow the same selection rules as
[List elements](#converter-backed-list-elements). Native scalar Maps retain their declared value grammar.

(See: `StructuredMapConverterTest#'converts duration Map values independently under literal String keys'`.)

```groovy
import com.blackbuild.klum.ast.Converters
import com.blackbuild.klum.ast.DSL
import com.blackbuild.klum.ast.Field
import java.time.Duration

@DSL class Schedule {
    @Converters(excludeMethods = ['parse'])
    @Field(converters = [{ String text -> Duration.parse(text) }])
    Map<String, Duration> intervals
}

def schedule = Schedule.Create.FromStruct(
    [intervals: [primary: 'PT5S', retry: 'PT2S']], 'schedule.yaml')
assert schedule.intervals == [primary: Duration.ofSeconds(5), retry: Duration.ofSeconds(2)]
```

Ordinary Groovy uses `Schedule.Create.With { interval 'primary', 'PT5S'; interval 'retry', 'PT2S' }`.
The corresponding YAML keeps those literal data keys:

```yaml
intervals:
  primary: PT5S
  retry: PT2S
```

Traversal follows the supplied Map's iteration order. Ordinary entry population preserves initializer/default entries,
replaces an existing key's value according to ordinary Builder behavior, and performs no calls for an empty Map. It
never calls a whole-container converter or replacement setter. Data keys remain literal even with an external naming
profile or rename. Non-String keys reject without coercion. Custom `@Field.keyMapping`, non-String declared keys,
ambiguous or missing generated routes, descendant overrides and owned DSL values are excluded. See
[CharSequence container converters](#charsequence-container-converters) for exact CharSequence value routes.

Each reached value must be a String: null, numeric, boolean, GString, mutable CharSequence, arbitrary Object, Map and List
values reject. A converter failure retains its original cause, source and escaped key-specific pointer, for example
`/intervals/bad~1~0key` for key `bad/~key`. Earlier entries and operations remain applied; later work is never invoked.

JSON Schema emits `type: object` with `additionalProperties: {type: string}` without initializing the Schema or running
converters. This describes String structure, including arbitrary String contents; successful conversion is a runtime
concern. Value converter parameter assertions are not projected; scalar C1 behavior remains unchanged. Recompile the
Schema hierarchy with matched compiler/runtime/plugin artifacts for authoritative route/completeness metadata.

## Owned child sequences

Ordinary owned relationship fields declared as `List<T>`, `Set<T>`, `SortedSet<T>` or `NavigableSet<T>` admit a supplied
List of child-body Maps when `T` is a concrete, nongeneric DSL type, either unkeyed or keyed. The compiler records the owned field
relationship. Struct uses its normal preparation and attachment path directly, so customized or absent public creator
overloads do not exclude the relationship. Their authored behavior remains available through ordinary Builder calls.
Each mapping creates a fresh child in the parent's Construction session. Normal preparation applies initializers and
child Templates, runs PostCreate, interprets the body, runs PostApply, then attaches through the ordinary collection path.
An empty sequence makes no child calls; existing/default entries remain.

(See: `StructuredOwnedSequenceTest#'creates ordinary owned children from supplied body sequences'`.)

```groovy
@DSL class Service { List<Route> routes }
@DSL class Route { String path }

def ordinary = Service.Create.With {
    routes {
        route { path '/health' }
        route { path '/metrics' }
        route { path '/health' }
    }
}
def service = Service.Create.FromStruct([
    routes: [[path: '/health'], [path: '/metrics'], [path: '/health']]
])
assert service.routes*.path == ['/health', '/metrics', '/health']
```

The corresponding caller-parsed YAML form is:

(See: `StructuredYamlDocumentaryTest#'caller parsed YAML preserves owned sequence order and duplicate child bodies'`.)

```yaml
routes:
  - path: /health
  - path: /metrics
  - path: /health
```

The supplied sequence is an operation stream. Every reached mapping runs in supplied order, including equal mappings.
The destination collection owns insertion, equality, comparator behavior, final cardinality and iteration order. For
example, a Set can collapse equal completed children; a sorted Set can reject a comparator-equivalent Builder after its
PostApply, so only retained children receive later graph lifecycle work. No deduplication, sorting or comparator
preflight is performed by Struct. Ordinary natural-order insertion can fail because generated Builders do not inherit
Model Comparable behavior. A comparator must already work with the ordinary Builder and completed Model stages;
Struct does not repair initializer typing or infer comparator eligibility.

The first reached body, lifecycle or insertion failure stops later entries and operations, retaining earlier effects.
Diagnostics identify the zero-based **supplied input index**, even if a Set has collapsed earlier entries or changes
iteration order. Existing Builder placement paths keep their ordinary size-based behavior and are not input indices.
No rollback occurs: an insertion failure can leave the failed Builder claimed without a placement path, exactly as in
ordinary Groovy. Materialization failures keep their normal lifecycle attribution.

`Create.Template.FromStruct` can define these sequences through ordinary Template construction. Applying a Template
copies its retained recipe into fresh recipients; it does not replay the original supplied sequence or entries already
collapsed while defining that Template. Initial/default/template semantics and recipient ownership remain ordinary.
See `StructuredOwnedSequenceTest#'Template definition and fresh recipients preserve ordinary recipe semantics for #declaration'`.

This route excludes abstract/subtype alternatives, CollectionFactory creators, custom/specialized
collection declarations, EnumSet, LINK/OPTIONAL_LINK and scalar converter elements. Unknown child members, invented keys,
null, scalar and sequence child bodies reject. Nested child members can use their independently admitted grammar; this
adds no arbitrary recursive collection language. The [JSON Schema](Json-Schema.md#owned-child-sequences) describes the
Struct body grammar rather than every expression available in Groovy or the destination collection's final semantics.

### Keyed child sequences

For a keyed child, each item supplies its actual externally named construction key. Struct uses the same key rules as
[self-contained roots and direct children](#construction-keys): `@Struct.Name`, inherited key declarations and the
selected naming profile apply. The key is required as a String before that child is allocated or configured, so
PostCreate sees its identity. Empty Strings are valid; absent, null and non-String keys reject without coercion.
An ignored or externally ambiguous key cannot establish item identity. Renaming does not admit the native spelling.

(See: `StructuredKeyedSequenceTest#'creates keyed routes from structured sequence items'`.)

```groovy
@DSL class Service { List<Route> routes }
@DSL class Route {
    @Key String routeName
    String path
}

def service = Service.Create.FromStruct([
    routes: [[routeName: 'health', path: '/health'], [routeName: 'metrics', path: '/metrics']]
], 'routes.yaml')
assert service.routes*.routeName == ['health', 'metrics']
```

The equivalent caller-parsed YAML is:

```yaml
routes:
  - routeName: health
    path: /health
  - routeName: metrics
    path: /metrics
```

Repeated keys still create fresh children, just as repeated ordinary `route('health') { ... }` calls do. A List keeps
them; Set equality and sorted comparators determine the destination result. Keyed sequences never reuse an earlier
child by key. Supplied traversal order, lifecycle, partial failures and Template recipe behavior follow the sequence
rules above. A key inside a keyed sequence item is required even inside a keyless root Template recipe: the recipe
supplies those child identities. This does not change keyless Template roots or outer-keyed Map bodies.

## Derived-key Map values

A supported String-keyed `Map`, `SortedMap` or `NavigableMap` with native scalar/enum values and
`@Field(keyMapping = { ... })` accepts a sequence of values. Each item calls the exact compiler-selected ordinary
value-only Builder adder; the mapping derives the actual stored key at runtime.

(See: `StructuredDerivedMapCharacterizationTest#'derives Map keys from structured values through the ordinary Builder adder'`.)

```groovy
@DSL class Palette {
    @Field(keyMapping = { it.toLowerCase() })
    Map<String, String> values
}

def ordinary = Palette.Create.With { value 'BLUE' }
def structured = Palette.Create.FromStruct([values: ['BLUE']], 'palette.yaml')
assert structured.values == ordinary.values
assert structured.values == [blue: 'BLUE']
```

The equivalent caller-parsed YAML is:

```yaml
values:
  - BLUE
```

Traversal follows supplied sequence order. Repeated derived keys use ordinary Map replacement and destination ordering;
an empty sequence leaves existing entries intact. Each reached item is validated and added before checking the next.
A mapping exception or null derived key fails at that item's input index and retains prior work on an active Builder.
Struct still rejects explicit null values. Normal lifecycle and Template recipe behavior apply: Template definition
maps its supplied values without lifecycle callbacks; recipients copy the resulting entries before normal configuration.

JSON Schema describes an array of the declared scalar/enum inputs. Generation never evaluates the mapping or predicts
its runtime keys. A compatible descendant override of the selected public adder follows ordinary Builder dispatch.
An authored replacement at the field declaration that prevents the generated association remains excluded, as do
converter-backed values, owned DSL values and non-String declared Map keys. Literal input Maps do not select this value-only route. Recompile matched Schema artifacts to emit the
exact field/adder selection; no new public signature or metadata annotation member is required.

## Other relationship boundaries

Owned DSL Maps with `@Field.keyMapping` remain excluded because derived keys conflict with literal structured instance
keys. Ordinary Builder DSL key mapping keeps its existing behavior. A direct keyed child uses its actual key member when the relationship has no Schema provider;
explicit `@Field.key` and compiler-known fixedKeys Cluster keys keep Schema authority and reject inner identity. LINK/reference lookup, derived-key owned Map
sequences, arbitrary polymorphic selection and other CollectionFactory scopes remain outside the admitted grammar. The
[explicit literal alternatives](#literal-collection-alternative) below is the bounded exception. Null at any depth,
arbitrary caller objects, helper/query/lifecycle names and multi-payload authored operations reject.
Zero-argument domain commands have only their explicitly authored behavior; there is no implicit reset/clear operation.
An ordinary unannotated property named `key` is normal domain input; actual `@Key` members follow the position-specific rules above.

Names follow compiler decisions: exclusion, compatible `@Struct.Name`/`@JsonProperty` literal, effective type profile,
then identity. See [literal names and exclusion](#literal-names-and-exclusion). String candidates follow
[operation selection](#select-a-string-operation); unresolved collisions reject without choosing a winner.
An unsupported Schema member can coexist with unrelated admitted entries. These naming annotations do not enable
Jackson codecs, naming strategies, mixins, aliases or mapper coercion.

## Groovy forms without a Struct equivalent

Availability belongs to each admitted family. A working Groovy overload or a YAML-compatible value alone does not
make an entry available. The [final 4.2 inventory](../implementation/issue-1015-struct-final-inventory.md)
records the evidence and dispositions under [#1015](https://github.com/klum-dsl/klum-ast/issues/1015);
remaining grammar investigations belong to [#952](https://github.com/klum-dsl/klum-ast/issues/952). In particular:

| Ordinary Groovy capability | Struct boundary and workaround |
| --- | --- |
| Subtype collection creators | Owned sequences require concrete nongeneric children, keyed or unkeyed. Only the [explicit literal keyed Map alternatives](#literal-collection-alternative) supply subtype selection. |
| Converter-backed or owned `@Field.keyMapping` Map adders | Only [native scalar/enum values](#derived-key-map-values) have a derived-key sequence. Use Groovy or an eligible domain List operation for other values. |
| String converters for owned DSL values | `child: supplied` is deferred post-4.2 to [#1033](https://github.com/klum-dsl/klum-ast/issues/1033). Use an admitted nested child body, an eligible Schema-authored operation, or ordinary Groovy `child 'supplied'`. |
| CharSequence-only Set converters and specialized converter containers | Only exact String converter Sets and exact String/CharSequence converter Lists/Maps are admitted. Use an exact String scalar-value converter where applicable, an eligible domain operation, or Groovy. |
| `@NamedParams`/`@NamedParam` Map operations | No closed named-parameter map grammar or argument spreading is projected. An independently admitted ordinary typed Map remains one payload, without named-parameter required/type guarantees. Use that contract, an eligible wrapper operation, or Groovy; L2 remains deferred under [#952](https://github.com/klum-dsl/klum-ast/issues/952). |
| Multi-argument/default/varargs operation and factory calls | Struct supplies one admitted payload or invokes a zero-argument command. A typed Map/List argument is not named/positional argument spreading. Expose an eligible one-payload domain operation or use Groovy. |
| Repeated or interleaved calls with the same name | A Map cannot retain duplicate member names. Use a domain List operation or Groovy. Normal Map traversal order does not introduce a general event-sequence language. |
| Implicit clear/replace and null setters | Null is rejected at every depth; empty containers make no population calls and do not clear a field. An eligible authored `clearRoutes()` command can be called as `clearRoutes: {}`; its body owns the effect. |
| Caller Class/Factory tokens, existing LINK targets and reference lookup | No type name, `$ref` or object token is interpreted. Caller-established context and ordinary Schema linking phases can still be used. Managed Jackson has its [own binding contract](Jackson-Integration.md). |
| Arbitrary closure/SAM scopes, Builder queries/results and Cluster grouping | No generic closure adaptation, query invocation or result chaining. Use admitted fields/operations directly; fixed Cluster keys retain [Schema authority](#construction-keys). The concrete virtual family below is a bounded exception. |
| Template selection, `copyFrom`, `applyLater` and multi-source composition | Caller code owns Template scopes, donors and scheduling. A [Struct Template](Templates.md#structured-input-templates) is a recipe definition, not a YAML selector. Applying bodies does not define merge/reset/precedence policy. |

Schema-defined [defaults](Default-Values.md), [phases](Model-Phases.md), [validation](Validation.md) and inheritance retain
their ordinary behavior without extra YAML directives. Struct population is separate from [copy strategies](Copy-Strategies.md).
Generated [JSON Schema](Json-Schema.md) describes the admitted input shapes; it neither promises every Groovy expression
nor exports a completed Model. Jackson codecs, aliases, mapper coercion and import/export behavior do not follow from
Struct's compatible literal naming annotations.

## Literal collection alternative

A default owned `Map<String, Element>` relationship can admit a finite set of explicitly declared literal alternatives
when `Element` is an abstract keyed DSL type and every selected subtype is concrete and nongeneric. All inherit the same
String construction key. The compiler records the exact field, aliases and concrete targets; structured input cannot
choose a Class or Factory. Struct configures that owned relationship directly through the normal internal Builder
construction route. It does not call public alias creators or the collection closure method, so absent, customized or
overridden convenience methods do not exclude the relationship. Ordinary Groovy calls keep their own method behavior.

(See: `StructuredMultipleLiteralAlternativeTest#'multiple explicit literal groups preserve supplied group and keyed entry order'`;
`StructuredLiteralAlternativeTest#'configures a concrete element through its literal collection alias'` retains the one-alias case.)

```groovy
@DSL class Catalog {
    @Field(alternatives = { [fixed: FixedElement, rolling: RollingElement] }) Map<String, Element> elements
}
@DSL abstract class Element {
    @Key String name
    @Owner Catalog owner
    String value
}
@DSL class FixedElement extends Element { String fixedValue }
@DSL class RollingElement extends Element { String rollingValue }

// Ordinary Model authoring:
Catalog.Create.With {
    elements {
        rolling('b') { rollingValue 'rolling' }
        rolling('c') {}
        fixed('a') { fixedValue 'fixed' }
    }
}
// The corresponding caller-parsed input:
def catalog = Catalog.Create.FromStruct([elements: [
    rolling: [b: [rollingValue: 'rolling'], c: [:]],
    fixed: [a: [fixedValue: 'fixed']]
]])
assert catalog.elements.keySet().toList() == ['b', 'c', 'a']
assert catalog.elements.b instanceof RollingElement
assert catalog.elements.a instanceof FixedElement
assert catalog.elements.b.owner.is(catalog)
```

A YAML parser can supply that Map for:

```yaml
elements:
  rolling:
    b:
      rollingValue: rolling
    c: {}
  fixed:
    a:
      fixedValue: fixed
```

Each alias may appear once in the supplied Map and may be omitted. A Schema declaring just one explicit alias remains
supported. Group order and each group's keyed-entry order follow the supplied Maps' iteration order. This is input
traversal, independent of canonical metadata order; it makes no portable parser-order promise. There is no syntax for
repeated or interleaved alias events.

`fixed` and `rolling` are exact literal aliases. Each outer instance key (`a`, `b` or `c`) is the authoritative String
construction key and is available before child PostCreate. Omit the child's actual key member from the body: both equal and conflicting inner identities reject
when reached. Empty relationship or alias mappings create no children; `fixed: {primary: {}}` creates a child with an
empty body. Every actual instance key must be a String; no key is inferred from a body member.

The relationship field follows ordinary external naming, exclusion and collision rules. Alias and instance keys remain
literal. Child member names follow the concrete subtype's own input contract. Caller iteration order is preserved across
aliases, instance entries and child members. A reached failure retains earlier effects, skips later operations and does
not attach a failing fresh child. Reconfiguration of an existing compatible Builder retains its identity and prior
attachment; an incompatible existing type fails through the ordinary explicit-type route. Each successful child call runs
one PostApply inside the existing Construction session. Active Builder input shares this grammar; Template Factory
input retains the ordinary deferred recipe lifecycle.

Unknown aliases, class-name selectors, key-first wrappers, scalar/List/null envelopes and non-mapping child bodies reject.
Alternatives on List/Set, concrete-base bodies alongside alias groups, auto-discovered names, generic targets,
unkeyed collections, LINK relationships and custom key mapping are outside this family. Existing concrete keyed-Map syntax is unchanged. YAML duplicate-key rejection belongs
to the parser. Recompile participating Schema artifacts to obtain complete association metadata; corruption fails during
contract verification even when the relationship is omitted. [JSON Schema](Json-Schema.md#literal-collection-alternative)
projects the same closed structural shape.

## Concrete virtual Builder scopes

A public `@Field void method(ConcreteType value)` can accept a nested mapping when its target is an unkeyed,
nongeneric concrete DSL type and the compiler can associate it with one ordinary generated creator. The `@Field`
annotation must have no explicit options. The interpreter enters the existing Construction session, configures the
child Builder, runs its ordinary `PostApply`, then invokes the virtual sink. It does not create a completed child Model
independently. Each invocation creates a fresh virtual child, as ordinary virtual-field creation does.

(See: `StructuredVirtualScopeDocumentaryTest#'a repository mapping configures its Builder before the virtual field consumes it'`.)

```groovy
@DSL class Registry {
    List<String> urls
    @Field void repository(Repository config) {
        urls << config.url
    }
}
@DSL class Repository { String url }

def ordinary = Registry.Create.With {
    repository { url 'https://packages.example' }
}
def mapped = Registry.Create.FromStruct([repository: [url: 'https://packages.example']])
assert mapped.urls == ordinary.urls
assert mapped.urls == ['https://packages.example']
```

Literal names, naming profiles, exclusions and external-name collision rules still apply. An unchanged inherited scope
retains its association. Redeclared virtual sinks are excluded where ordinary virtual-setter selection is not unique.
Keyed, generic, abstract, customized, overloaded or missing/generated-creator replacements are outside this family.
An authored closure method does not become a mapping scope merely because it has `@DelegatesToBuilder` metadata.
Other CollectionFactory families, polymorphic selectors and arbitrary closure adaptation remain unsupported.

Earlier siblings can already have run when a virtual child fails. A child-body failure prevents that sink and later
operations; a sink failure keeps its original cause and identifies the source label and scope path. Lifecycle failures
retain ordinary attribution. Calling a no-argument creator and then `applyStruct` on its result is not equivalent:
the creator has already run `PostApply` and the sink before returning.

Recompile Schemas with matched compiler/runtime/plugin artifacts for the required exact association facts. The
[JSON Schema](Json-Schema.md#concrete-virtual-scopes) describes the closed child body, without running the sink or
promising that construction will succeed. Existing Factory, active-Builder and Template entry modes retain their
ordinary lifecycle rules.

## Integer/String alternatives

Two Schema-authored `@Builder.Method` operations can share one effective Struct name when both carry
`@Struct.Operation`, one takes exact `int` or `Integer`, and the other takes exact `String`.
Builder projection and Struct admission remain separate annotations. Unmarked collisions and a single marked String
route keep their existing behavior. Generated converter overloads do not participate.

(See: [`StructuredScalarAlternativeDocumentaryTest#'one address accepts an integer or a String without changing its meaning'`](../../klum-ast/src/test/groovy/com/blackbuild/klum/ast/runtime/internal/StructuredScalarAlternativeDocumentaryTest.groovy);
[#1129](https://github.com/klum-dsl/klum-ast/issues/1129).)

```groovy
import com.blackbuild.klum.ast.Builder
import com.blackbuild.klum.ast.DSL
import com.blackbuild.klum.ast.Struct

@DSL class Destination {
    @Struct.Ignore Object value
    @Struct.Operation @Builder.Method void address(Integer input) { value = input }
    @Struct.Operation @Builder.Method void address(String input) { value = input }
    @Struct.Ignore @Builder.Method void address(Number input) { /* ordinary Builder helper */ }
    @Struct.Ignore @Builder.Method void address(AddressHelper input) { /* ordinary Builder helper */ }
}
class AddressHelper {}

assert Destination.Create.FromStruct([address: 8080]).value == 8080
assert Destination.Create.FromStruct([address: 'http']).value == 'http'
def text = Destination.Create.With { applyStruct([address: '8080']) }
assert text.value == '8080'
assert text.value.class == String
```

Actual Strings stay Strings, including numeric-looking text. Supported standard numeric wrappers use exact int32
conversion: integral `BigDecimal('8080.0')` and `1.0d` are accepted; fractions, overflow and nonfinite numbers reject.
This frontend conversion can differ from a Schema's ordinary Number helper: an application helper may reject `1.0d`
while Struct accepts it as exactly integral. Float/Double conversion cannot recover precision already lost by a parser.
Struct selects and invokes one recorded signature, without retrying the other arm after conversion or operation-body failure. Null, Boolean, Map, List, GString,
mutable CharSequence and arbitrary objects reject.

Both arms require complete compiler-frozen parameter facts, including an explicit count when there are no constraints.
Ignored Number and opaque helpers do not participate; any extra eligible candidate rejects the family. Effective names,
naming profiles and overrides resolve before admission. An override owns its current marker, name, exclusions and facts.
Use matching compiler/runtime/plugin artifacts and recompile participating Schemas. Historical two-mark contracts lack
these completeness facts and reject with recompilation guidance. Pre-change protocol-1 single-route JARs retain their
interpretation without new parameter completeness requirements.
New families require matched artifacts; an old runtime/plugin may still choose only the legacy String route and is not
a supported family consumer. Rebuild separately packaged parents as well as children.

[JSON Schema](Json-Schema.md#integerstring-alternatives) emits one `anyOf` property, with an int32-bounded integer branch
then a String branch. Each branch retains its own method prose, supported parameter constraints, examples and deprecation.
Only these qualified parameter sites gain constraint projection; ordinary authored operations keep their existing schema
behavior. Struct does not enforce parameter constraints or automatically validate against JSON Schema. Generation and Struct do not
validate operation bodies or imply completed-Model reconstruction. The [artifact qualification](../implementation/issue-1129-u3-evidence.md) covers independent Java/static/dynamic Groovy
3/4/5 clients and a bounded hierarchy with `@CompileStatic` Schema declarations on Groovy 4/5 JPMS. The named-module
result covers the recorded fixture; direct inherited-setter writes and ordinary numeric converter helpers are not qualified by it.
ScHelm adoption remains consumer-owned: its holder, presence/copy/wire behavior and real target Schemas need downstream qualification. This feature establishes no
[#1113](https://github.com/klum-dsl/klum-ast/issues/1113) reconstruction or
[#1114](https://github.com/klum-dsl/klum-ast/issues/1114) YAML scalar-fidelity guarantee.

## Select a String operation

`@Struct.Operation` marks one Schema-authored method with an existing public Builder projection. For each effective
external name, one eligible marked String operation wins. The bounded [Integer/String pair](#integerstring-alternatives)
below is the sole exception to multiple-mark rejection. Without a mark, there must be exactly one candidate.
Selection is fixed while reading the compiled contract, before seeing any input value.

(See: `StructuredOperationSelectionTest#'select the public endpoint operation before interpreting its String payload'`,
related to [#952](https://github.com/klum-dsl/klum-ast/issues/952).)

```groovy
import com.blackbuild.klum.ast.Builder
import com.blackbuild.klum.ast.DSL
import com.blackbuild.klum.ast.Struct

@DSL class Service {
    @Struct.Ignore String host

    @Struct.Operation @Builder.Method
    void endpoint(String value) { host = 'primary:' + value }

    @Struct.Name('endpoint') @Builder.Method
    void backupEndpoint(String value) { host = 'backup:' + value }
}

def parsed = [endpoint: 'api.internal'] // Selects endpoint; host becomes 'primary:api.internal'.
```

Only `endpoint` is an external input name here. Ordinary Groovy/Java calls keep their normal callable methods. Exclusion,
unsupported roles and missing public projections cannot be repaired with a mark. Place the marker on a method, never a
field: it cannot choose among several generated converters. An authored marked wrapper can expose an exact String or CharSequence route.

Inherited String operations retain their declaring contract. A String override replaces the parent operation's name and selection
intent, including when the override is renamed or ignored. Overriding an inherited String field's String input signature
also excludes the parent's external field route; overriding an unrelated overload leaves that String route intact.
Existing C1 converter routes remain excluded when a descendant
overrides their signature; the parent's converter constraints cannot describe different code.

A selected String route rejects numeric, null, GString and mutable CharSequence payloads without trying another overload.
Competing String/CharSequence projections have no implicit specificity preference: mark one eligible operation.
An exact selected CharSequence signature receives the original String; caller-supplied CharSequence objects are not input
Strings. Generated String and CharSequence converter origins follow the field rules above. The generated JSON Schema describes only the
selected operation's String grammar, prose and examples; constraints from a superseded field/converter do not transfer.

Recompile all participating Schema hierarchies with matching compiler/runtime/plugin artifacts. Explicit operation counts
and selection facts are required even for unmarked or excluded operations; missing or inconsistent facts fail closed.
These facts are part of metadata protocol version 1. See [migration](Migration.md#structured-string-operation-selection).

## Zero-argument commands

A public Schema-authored `@Builder.Method` with no arguments is a command. Supply an empty mapping to invoke its exact
public Builder operation once. Omission makes no call. Its return value, if any, is ignored. The method body defines its
behavior: KlumAST adds no reset, clear, scheduling or repeated-call semantics.

(See: `StructuredCommandTest#'an empty mapping invokes the domain reset command once'`,
related to [#952](https://github.com/klum-dsl/klum-ast/issues/952).)

```groovy
import com.blackbuild.klum.ast.Builder
import com.blackbuild.klum.ast.DSL

@DSL class Service {
    int timeout = 30
    @Builder.Method void resetTimeout() { timeout = 30 }
}

def ordinary = Service.Create.With { timeout 90; resetTimeout() }
def parsed = [timeout: 90, resetTimeout: [:]] // Sets 90, then invokes resetTimeout, yielding 30.
def structured = Service.Create.FromStruct(parsed)
assert structured.timeout == ordinary.timeout
assert structured.timeout == 30
```

The corresponding YAML preserves that operation order:

(See: `StructuredCommandTest#'an empty mapping invokes the domain reset command once'`.)

```yaml
timeout: 90
resetTimeout: {}
```

A blank YAML value (`resetTimeout:`) and explicit null are not call markers. Null, nonempty Maps, Lists and scalars reject;
`resetTimeout!` is an unknown name. Parsing stays caller-owned. The command follows the same literal/profile naming,
exclusion, exact inherited override and collision rules as other admitted entries. Only the explicitly marked
[Integer/String family](#integerstring-alternatives) selects one of two prevalidated arms by scalar kind.
`@Struct.Operation` retains its String-selection role and is not needed on a command. Query, lifecycle and framework helpers
are not commands. Inherited overrides own their names and exclusions, so an old parent spelling cannot call renamed code.

[Order and failures](#order-and-failures) apply: a command reached before a later invalid member may execute; no later
operation runs after failure. Generated [JSON Schema](Json-Schema.md#zero-argument-commands) describes a closed empty object.
Recompile participating Schema hierarchies with matching compiler/runtime/plugin artifacts for the required command-role
facts; see [migration](Migration.md#structured-zero-argument-commands).

## Order and failures

Input is checked one operation at a time and execution stops at the first encountered invalid name, payload, type,
child or invocation. Earlier operations and their ordinary side effects remain; later operations are not reached.
There is no whole-document payload preflight or rollback. A failed root construction returns no completed Model.
A failed Builder application can leave the caller's Builder partially configured; it does not reset or complete it,
and does not run PostApply for the failed application.

Source, root Map, active same-thread unsealed target and complete static contract checks precede traversal. The full
admitted ownership contract graph is verified even for omitted children, without executing user code. A newly allocated
keyed root or direct child reads its required construction key before allocation and PostCreate, wherever that key occurs
in its Map. Its remaining body is not checked ahead. A missing or invalid required key prevents that object's allocation;
earlier siblings may already have run. Externally supplied identity remains authoritative and inner keys reject when reached.

A typed List/Map passed as one authored operation argument is validated as one payload before that invocation. Generated
population routes instead check and invoke each element or Map entry in supplied order. Cyclic containers reject when
reached; repeated acyclic shared values remain allowed. The interpreter does not take a whole-input snapshot.

(See: `StructuredInputRuntimeTest#'supplied operation order configures the Builder until the first invalid member'`.)

```groovy
def parsed = [host: 'api', unknown: true, port: 8080]
// host is applied first; unknown then fails; port is not reached.
```

A caller that catches the failure must explicitly choose whether to abandon construction or retain the partial state.
The internal grammar test qualifies this behavior; no public reader or new construction API is introduced here.

Execution follows each supplied Map's iteration order recursively and each List's element order. An insertion-ordered
Map preserves the caller's chosen order; an unordered Map exposes its own iteration order. There is no portable parser
source-order guarantee or sorting imposed by the interpreter. Reversing order-sensitive operations can change the result.
Normal lifecycle, ownership, defaults, AutoLink, LinkTo, materialization and validation remain in their usual phases.

Local input/dispatch failures use `KlumModelException`, naming the source, escaped JSON Pointer, external name, public
Builder contract and expected/actual shape or type. Pointer tokens escape `/` as `~1` and `~` as `~0`; List indices are
included. Original operation causes are retained. Late lifecycle/validation failures keep their normal framework behavior
and are not attributed to an invented last input leaf. No input provenance is retained on the completed Model.
A Template or earlier operation may already have populated a child. Ordinary same-key reuse and different-key
rejection still apply during execution.
A parser must reject repeated raw JSON/YAML member names before collapsing them into a Map; neither this API nor JSON
Schema can recover discarded duplicates.

[Jackson integration](Jackson-Integration.md) remains an independent foreign-data binding route with its existing
callback and codec behavior. Structured input is opt-in and does not change named-parameter configuration or Jackson.

The internal grammar qualification fixtures live in
[`StructuredInputDocumentaryTest`](../../klum-ast/src/test/groovy/com/blackbuild/klum/ast/runtime/internal/StructuredInputDocumentaryTest.groovy):
“one structured operation configures several root properties” and
“Holder supplies completed LINK context for later phases after applying an already-prepared Builder”.
The key examples live in
[`StructuredInputKeyDocumentaryTest`](../../klum-ast/src/test/groovy/com/blackbuild/klum/ast/runtime/internal/StructuredInputKeyDocumentaryTest.groovy),
linked to [#954](https://github.com/klum-dsl/klum-ast/issues/954).
Related language work: [#932](https://github.com/klum-dsl/klum-ast/issues/932); optional matching JSON Schema generation
remains [#529](https://github.com/klum-dsl/klum-ast/issues/529).


### Inspect a structured input failure

When `FromStruct` or active `applyStruct` attributes a reached failure, the existing
`KlumModelException` exposes an immutable `StructuredInputFailure` through
`getStructuredInputFailure()` (Groovy property `structuredInputFailure`). The exception
retains its message, breadcrumbs and immediate cause.

- `PAYLOAD_REJECTED` identifies a reached input shape, type or value check.
- `UNADMITTED_INPUT` identifies a name or input with no admitted route at that position.
- `SELECTED_INVOCATION_FAILED` identifies a failure while dispatching or performing a selected public Builder operation.

The context exposes the opaque source label, escaped JSON Pointer, effective external name,
Schema declaration, selected public operation, selected converter and target, and expected payload
description independently. Unavailable facts are `null`. An empty pointer identifies the root,
an absent key has no reached child pointer, and a non-String key identifies its container.
An unadmitted spelling can appear in the pointer even when the effective name and declaration
are unavailable. Declaration owners use binary names, and recorded method signatures use JVM descriptors.

(See: `StructuredYamlDocumentaryTest#'read a typed failure after the caller parses YAML'`.)

```groovy
@DSL class Service {
    @Struct.Name('server-port') int port
}

// Parsed by the caller from service.yaml.
Map parsed = ['server-port': 'unavailable']
try {
    Service.Create.FromStruct(parsed, 'service.yaml')
} catch (KlumModelException failure) {
    def context = failure.structuredInputFailure
    assert context.category == StructuredInputFailure.Category.PAYLOAD_REJECTED
    assert context.pointer == '/server-port'
    assert context.schemaMember.name == 'port'
    assert context.expectedPayload == 'int'
}
```

When a Struct wrapper propagates context from its immediate cause, it exposes the same context
for that cause's attributed failure. For example, a converter can propagate a failure from
another Struct construction. The source label and pointer may then identify a different input
document from the outermost construction. Interpret the source label and pointer together.

A contract-read failure, an unattributed lifecycle failure, or a Java-deserialized exception can
have a `null` context.
Consumers choose how to render and disclose the facts. See [converter route facts](Converters.md#structured-input-failure-context).

## Advisory input examples

`@Struct.Examples` provides documentary strings. They are emitted as JSON Schema string examples, without parsing or
validation against the property type or runtime constraints. See [generated JSON Schema](Json-Schema.md#advisory-input-examples).

(See: `InputExamplesTest#'document example values without supplying defaults or changing input admission'`.)

```groovy
@DSL class Service {
    @Struct.Examples(['Catalog', 'catalog.internal']) String displayName
}

def configured = [displayName: 'Configured']
def omitted = [:]
// The explicit value configures displayName; omission does not supply an example as a default.
```

Documentation strings do not supply values or change input admission, naming/exclusion, defaults, validation or lifecycle.
The shared byte reader checks required string-array metadata without interpreting its contents. Compiler constant capture
never reads a static field reflectively to obtain a value. Owned/inherited public Builder declarations remain the authority;
no Model-byte fallback, Javadoc transport, provider or callback participates.

## Documentary constraint meta-annotations

`@Struct.ConstraintDescription('literal text')` belongs on an annotation type. It adds documentary text for Schema fields
using that annotation; it supplies no validation, default, example or input-admission rule. Bean composed constraints may
host first-level composing constraints for the built-in JSON Schema mappings. These facts do not enforce constraints at
Java/Groovy call boundaries or change structured-input interpretation. Projection policies and the exact composition
boundary are described in [JSON Schema](Json-Schema.md#composed-constraints-and-documentary-meta-annotations).
