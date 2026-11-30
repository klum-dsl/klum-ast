# Builder-oriented structured input for 4.2

Date: 2026-10-31. Category-B public API clarification: 2026-11-01.
Category-B bounded raw-data extension: 2026-11-28 (accepted direction; R1/R2 merged, R3 local qualification recorded below).
Category-B keyed owned-Map compact-producer extension: 2026-11-28 (accepted direction; proof and implementation pending).
Category-B finite scalar-alternative extension: 2026-11-27 (accepted direction; implementation and artifact qualification recorded below).

Status: **Accepted; repository delivery reconciled on 2026-11-06 at `7cd6043c7089fcc592e130eba6d0eaf5a6fbfcb5`.**
V0, S1–S7, Factory/Builder A0–A3, L1-A/B, F2-B, owned unkeyed/keyed sequences, native derived-key Maps,
finite explicit alias groups, exact String converter Sets and CharSequence converter Lists/Maps are present in merged
source. See the [final #1015 inventory](../implementation/issue-1015-struct-final-inventory.md) for evidence and retained
boundaries. Earlier local-only and pending-merge wording below records slice-time qualification and is superseded for
repository delivery status; it does not establish a release or current adopter qualification. Scalar owned-child
String producers remain deferred post-4.2 under #1033, with the separately accepted
[keyed owned-Map increment](#keyed-owned-map-compact-producers--1033) planned below; unkeyed F1 remains bounded.
Other grammar requires its own accepted slice.
The separately accepted [#1129 Integer/String extension](#finite-integerstring-operation-alternatives--1129)
is implemented through U1/U2, with final U3 artifact qualification and documentation recorded in
[U3 evidence](../implementation/issue-1129-u3-evidence.md). The earlier delivery status does not assign it a release;
U3 draft delivery and Hive acceptance reconciliation remain separate.
The separately accepted [#1132 RawData extension](#bounded-raw-data-payloads--1132) is implemented through separately
authorized R1/R2. [R3 evidence](../implementation/issue-1132-r3-evidence.md) records local artifact qualification and its
publication gate. Downstream loader/CLI adoption and release reconciliation remain separate.
Implementation status: S1 replaces whole-document payload preflight with ordered per-operation execution, retaining
contract integrity and construction-key prerequisites. No new grammar is admitted. See the
[S1 evidence](../implementation/input-round-s1-evidence.md). S2 adds the method marker and shared exact String selection;
see [S2 evidence](../implementation/input-round-s2-evidence.md). S3a admits exact generated String converter origins; see
[S3a evidence](../implementation/input-round-s3a-evidence.md). S4 admits zero-argument Builder commands with empty mappings;
see [S4 evidence](../implementation/input-round-s4-evidence.md). S3b admits exact CharSequence scalar signatures;
see [S3b evidence](../implementation/input-round-s3b-evidence.md).
S7 adds explicit Gradle `bodyRootTypes` selection; see [S7 evidence](../implementation/input-round-s7-evidence.md).
S5 has a local implementation of one concrete unkeyed virtual-field family through the existing Consumer construction
interval; see [S5 evidence](../implementation/input-round-s5-evidence.md). Integration and final qualification remain separate.

Authority: the maintainer's INPUT-ROUND-PLAN decisions and accepted #953 Factory/Builder clarification, reconciled in the
[implementation and issue plan](../implementation/input-round-plan-4-2.md). The 4.2 horizon records that direction;
it does not change GitHub milestones or establish release qualification.

Partially supersedes [ADR 0031](0031-structured-schema-input-artifacts.md): whole-document preflight, the narrow
origin-dependent scalar-admission boundary, and deferral of the specific operations accepted below. Its reflection-first
architecture, generated-contract authority, naming, key authority, no-user-code inspection and delivered projections
remain. The clarification below supersedes the development reader-facade public boundary, including this ADR's
earlier proposed `readTemplate` facade; it does not change the admitted structured language. [ADR 0009](0009-jackson-interoperability.md) remains independent and unchanged.

Parent decisions: [Builder-first construction](0003-builder-first-materialization.md),
[AsBuilder](0004-asbuilder-composition-protocol.md), [public generated contracts](0005-generated-dsl-support-api.md),
[multi-Groovy compatibility](0011-shared-multi-groovy-compatibility-contract.md), and
[named-map safety](0022-conservative-named-map-safety.md).

## Accepted literal CollectionFactory slice — 2026-11-02

F2-A's maintainer decision accepts one explicit literal alternative on a default owned `Map<String, Element>` where
`Element` is abstract, keyed and nongeneric and its selected concrete nongeneric DSL subtype inherits the same String
key. F2-B implements `elements: {fixed: {primary: {value: configured}}}`: literal alias, outer String identity, concrete
keyless body. The outer key is authoritative; equal/conflicting inner keys reject when reached. Empty mappings perform
zero child calls. Traversal preserves caller order and earlier effects on failure.

The generated public field enrichment carries the inert field/alias/target/inherited String-key association and an
explicit finite count. F2.1's creator-independence reassessment below removes the earlier public scope/creator evidence. The unified
`GeneratedInput.Schema.version` is authoritative; no annotation-specific version is emitted or accepted. Descriptor,
completeness and corruption checks precede use without initializing Schema code. `CompiledBuilderSchema` supplies the
same validated association to interpretation and projection. Runtime binds the existing explicit-type keyed-map
configuration callback before child PostApply; JSON Schema emits a closed alias object and concrete keyless body.
No public receiver/Consumer API, private-method reflection, synthetic closure or new construction engine is added.

This is a bounded implementation, not general polymorphism: other collection shapes, nonliteral aliases,
generic targets, custom key mapping and caller Class/Factory selectors remain deferred under #952. See the
[user contract](../user/Structured-Input.md#literal-collection-alternative) and
[F2-B implementation evidence](../implementation/input-round-f2b-evidence.md). Merge and hosted qualification are separate.

## Multiple explicit literal alias groups — #1030

The maintainer-selected F2.1 extension admits finite multiple explicit aliases in the existing F2-B abstract keyed Map
family: `elements: {fixed: {a: {}}, rolling: {b: {}}}`. Every concrete target must independently satisfy the qualified
owned Map family; one unsupported or ambiguous target excludes the relationship. No subtype-name inference,
public selector policy or operation-event grammar is added. Other collection shapes, concrete-base/alias coexistence,
generic alternatives, automatic names and producers remain excluded.

Single associations use `LiteralAlternative`; multiple associations use an inert `LiteralAlternatives` container of the
same five-fact records: field, alias, concrete target, inherited key member and String key type. An exact finite
`Field.alternativeCount` detects incomplete rows. The unified Schema version stays authoritative. Inspection checks the
owning accessor's field/role selection, each target and inherited key, and duplicate aliases/targets without initializing
Schema code. The owning field/role selection uses the same accessor association as #1021 cut 3; no public creator method
is selected or invoked. Public creator descriptors, CollectionFactory-scope provenance and whole-creator-set equality
are unnecessary authority and are removed. Missing, customized or overridden convenience methods do not change Struct's
internal explicit-type preparation/attachment route; ordinary Groovy retains its method behavior. No additional
CollectionFactory family, subtype discovery, registry or dispatch policy is admitted. Recompile matched Schema artifacts. Metadata and JSON Schema alias properties use canonical alias order. Runtime
traverses supplied outer and inner Maps in their own iteration order within one collection scope; this is neither
metadata execution order nor a portable parser-order guarantee. Ordinary key reuse/type collisions, source paths,
ownership, lifecycle, Template recipes and partial failure remain authoritative. JSON Schema gives each optional alias
its concrete keyless body and adds no cross-alias identity, ordering or lifecycle constraint.

See [#1030 evidence](../implementation/issue-1030-multiple-literal-evidence.md) and the
[user contract](../user/Structured-Input.md#literal-collection-alternative). Merge and hosted qualification remain separate.

## Accepted ordinary owned sequence slice — 2026-11-03

SEQ-1 admits one List-of-child-body operation stream for exact ordinary owned `List<T>`, `Set<T>`, `SortedSet<T>` and
`NavigableSet<T>` fields of concrete nongeneric unkeyed DSL children. Every reached mapping prepares/configures one fresh
child through `FactoryHelper.prepareNestedBuilder` before ordinary collection attachment. The existing Consumer interval
is shared with ordinary creation; there is no returned-Builder reconfiguration, synthetic Closure, new public API or
second engine. Supplied order and first-failure partial state are authoritative for operations; destination equality,
comparators and ordinary graph lifecycle remain authoritative for collection outcomes. No preflight, rollback,
comparison/initializer repair or Builder placement-path repair is added. Struct diagnostics retain supplied indices.
Template definition/application preserve ordinary retained-recipe semantics. JSON Schema emits an array of closed child
bodies without uniqueness, cardinality, final-order or inferred comparator rules; it describes Struct grammar.

Compiler metadata on the public field accessor records the owned sequence relationship and its element invocation name
for construction attribution. The accessor type supplies the declared container and child Builder/DSL type. No public
creator method family is selected or required: Struct is an alternative input language, and this route uses the normal
internal preparation/attachment operation directly. Customized, overridden or absent sibling overloads do not exclude a
usable relationship. The resolver rejects missing or incompatible relationship/type/key/generic facts without executing
user code; matched compiler/runtime/plugin and Schema recompilation remain required. Keyed children, maps, abstract/subtype alternatives, CollectionFactory creators, custom/specialized
containers, EnumSet, aggregation, scalar converters and general recursive collection grammar are excluded from this slice.
See [SEQ-1 evidence](../implementation/input-round-seq1-evidence.md) for implementation and qualification status.

## Keyed owned sequence extension — #1026

The separately accepted #1026 slice extends SEQ-1 to concrete nongeneric keyed children in the same four ordinary
owned collection declarations. Each reached item uses the existing externally named member-key contract and strict
String payload policy before allocation, then the ordinary fresh-child preparation/configuration/attachment seam.
No new identity conversion, child reuse, metadata shape, public signature or construction engine is introduced.
Repeated identities, destination equality/comparators, lifecycle and Template recipes retain ordinary semantics.
The source-free projector emits arrays of closed self-contained child definitions with the actual required key.
Ignored/colliding key admission and corrupt contract metadata remain fail-closed. All other SEQ-1 exclusions remain.
See [implementation evidence](../implementation/issue-1026-keyed-sequence-evidence.md); merged and hosted qualification
are separate from the branch implementation.

## Native derived-key Map sequence extension — #1028

The separately accepted K1 slice admits value sequences for supported String-keyed Maps with concrete native
scalar/enum values and `@Field.keyMapping`. Exact compiler source-field provenance selects the existing public
value-only adder; existing `GeneratedInput.Selection(field, PROPERTY)` persists that association. The runtime validates
one exact native value parameter/return signature against the reflected Map value type and interprets the existing
LIST payload. Mixed, missing and incompatible selections fail closed. Its existing execution seam selects the effective
Builder method using that exact signature, checks dispatch agreement and invokes it. Compatible descendant overrides
therefore retain ordinary Builder behavior; no second operation selection is needed. No carrier member, role, protocol version,
public callable signature, generic key coercion or second key policy is introduced.

Interpretation calls ordinary Builder population in supplied order. Runtime mapping owns stored keys, replacement,
null-key/type failures, lifecycle and Template behavior. Projection emits the existing scalar/enum array shape without
executing mapping code. Converter-backed values (K2), owned DSL values (K3/K4), non-String declared keys,
CollectionFactory, alternatives and composition remain outside this slice. Recompile matched Schema artifacts.
See [implementation evidence](../implementation/issue-1028-derived-map-evidence.md).

## Exact String converter-backed Set sequences — SET-SEQ

The separately accepted R1 follow-on admits only exact non-DSL `Set<T>` element routes with one compiler-selected
public generated String adder. It reuses L1's association/count and descriptor controls, direct String collection hook
and ordered List payload. Every supplied String converts before ordinary Set insertion, including duplicates. Native
equality/comparators, defaults, final iteration order, partial effects, lifecycle and Template replay remain authoritative.
Empty input makes zero calls; no whole-property setter is selected. Source/index diagnostics retain original causes.
Source-free JSON Schema emits String arrays without uniqueness, cardinality, comparator, replacement or final-order
claims. CharSequence container routes, specialized Set declarations, owned DSL targets and constraint policy stay outside
this slice. Matched artifacts require recompilation. See [SET-SEQ evidence](../implementation/input-round-set-seq-evidence.md).

## Owned field relationship admission cleanup — #1021 cut 3

Direct concrete owned children and String-keyed owned Maps use the same normal internal preparation/attachment
mechanics as before. Their existing `GeneratedInput.Selection` field/role association is recorded once on the owning
field accessor, alongside the existing field, exclusion and child-key-authority facts. The accessor signature supplies
the declared child Builder type or Map key/value types. Compiler classification and the immutable runtime entry retain
no public sibling overload group for these relationships; construction invocation names remain the original field names.
Missing, contradictory or incompatible relationship/type/key facts still reject before interpretation or projection.
No annotation members, protocol version, public signatures or input shapes change; matched artifact recompilation remains
required, without a mixed-toolchain promise.

The ordinary internal seams authoritatively enforce active Construction ownership, mutability, fresh/reused child
configuration, key handling, attachment and lifecycle. Public creator overloads are unused by these Struct paths, so
their presence and customization do not establish admission. Ordinary Groovy calls continue dispatching normally.
Executable scalar/population/operation selections, the virtual callable sink and literal CollectionFactory association
checks retain their existing requirements. Cut 4 and the deferred Factory/CollectionFactory/collision questions remain
separate. This cleanup changes no JSON Schema, Jackson, naming, diagnostic or public Factory/Builder behavior.

## Context and successor boundary

The delivered interpreter has useful concrete-child, keyed-Map, scalar and authored-operation support. However, an
ordinary Builder can expose a useful String operation that structured input excludes because it came from a field
converter, an adapter, or a CharSequence factory. Converter constraint inspection has inadvertently become a stronger
admission boundary than the intended Builder language. A String operation is useful even when its schema says only
`type: string` and its body owns validation.

The accepted direction also changes a visible failure guarantee: v1 rejects a bad later payload before any operation,
whereas the new interpreter resolves and executes operations in order. A successor makes that compatibility change
auditable without rewriting v1 evidence or adding another contradictory checkpoint to ADR 0031. This is a category B
revision of the existing architecture, not a replacement construction engine.

The SCHEMA-ROUNDNESS assessment established that Schelm's existing three YAML documents do not demonstrate a missing
core capability. Subsequent maintainer direction nevertheless accepts broader Builder-oriented scalar completeness.
These are different claims. Neither the older adopter pass nor this plan proves the new language implemented.

## Decision

### Public Factory creation and Builder application — #953

The supported 4.2 surface is generated Factory creation plus public Builder application. `KlumStructuredInput` and
`StructuredInputSupport` are development-only APIs, absent from the released 4.1.0/4.1.1 artifacts. The reader/interpreter
belongs behind these capabilities, internal like `FactoryHelper`; there is no new public reader facade. Existing
source visibility in development builds does not establish a released compatibility commitment. Migrate development
callers directly, with no deprecated reader alias or compatibility bridge. The
[development-call migration table](../implementation/input-round-plan-4-2.md#development-api-migration--953) maps them.

The Template Factory forms below are implemented by merged [PR #1007](https://github.com/klum-dsl/klum-ast/pull/1007).
The remaining signatures have a local A0–A3 implementation; see [implementation evidence](../implementation/input-round-api-evidence.md). `T` is the Factory's Model type;
`body` and `document` are caller-parsed Maps. Wildcards avoid requiring callers to retype their parsed Maps; domain
member names and payloads still undergo the existing strict runtime checks.

| Public receiver | Ordinary signature | Optional diagnostic overload |
| --- | --- | --- |
| Common generated Factory (`Service.Create`) | `T FromStruct(Map<?, ?> document)` | `T FromStruct(Map<?, ?> document, String sourceName)` |
| Keyed generated Factory, additionally | `T FromStruct(String rootKey, Map<?, ?> body)` | `T FromStruct(String rootKey, Map<?, ?> body, String sourceName)` |
| Generated Template Factory (`Service.Create.Template`) | `T FromStruct(Map<?, ?> body)` | `T FromStruct(Map<?, ?> body, String sourceName)` |
| `KlumBuilder<T>`, inherited by generated Builder contracts | `void applyStruct(Map<?, ?> body)` | `void applyStruct(Map<?, ?> body, String sourceName)` |

Implement `applyStruct` on the runtime Builder base (`InternalKlumBuilder`); generated contracts inherit the common
capability rather than redeclaring a self-returning fluent method. Clients still must not implement or subclass generated
contracts. A generic helper may return the original typed `B` after calling the void method; it does not narrow, replace
or complete the receiver. Root creation stays on the selected Factory, without a Class-to-Factory registry.

Java API sketch, assuming a keyed `Service` Schema whose external key member is `name` and ordinary input member is `host`:

```java
import com.blackbuild.klum.ast.runtime.KlumBuilder;
import java.util.Map;

Service root = Service.Create.FromStruct(Map.of("name", "catalog", "host", "api"));
Service explicit = Service.Create.FromStruct("catalog", Map.of("host", "api"), "deployment.yaml");
Service template = Service.Create.Template.FromStruct(Map.of("host", "api"));

// A caller-owned helper; target is already prepared in its active Construction session.
static <B extends KlumBuilder<?>> B configure(B target, Map<?, ?> body, String sourceName) {
    target.applyStruct(body, sourceName);
    return target;
}
```

The same calls in Groovy (executable coverage is linked from the implementation evidence):

```groovy
def root = Service.Create.FromStruct([name: 'catalog', host: 'api'])
def explicit = Service.Create.FromStruct('catalog', [host: 'api'], 'deployment.yaml')
def template = Service.Create.Template.FromStruct([host: 'api'])
// Inside an existing session, after caller-specific context and identity have been prepared:
builder.applyStruct([host: 'api'], 'deployment.yaml')
```

#### Reserved Builder application signatures

Maintainer clarification, 2026-11-02: reserve the exact erased Builder signatures `applyStruct(Map)` and
`applyStruct(Map, String)`. Schema-authored operations, inherited operations, generated field configurators and default
argument overloads must not replace either common capability. Reject collisions during compilation with rename guidance;
keep both runtime implementations final so a stale binary override cannot bypass session/sealing guards. Recompile and
rename colliding Schema operations when upgrading. This narrow source/binary break is accepted; unrelated overloads remain
legal. It does not reserve the entire method name or change the separate `copyFrom` contract.

#### Source diagnostics and key authority

All four forms have the optional trailing `String sourceName` overload shown above. An explicitly supplied source name
must be non-null and nonempty. It is opaque diagnostic text only: never parse or open it as a file, URL or resource,
never derive identity from it, and never normalize it into a locator. Ordinary overloads supply generated diagnostic
labels. The implementation must cover both label paths without turning the label's spelling into a source-loading API.
Preserve input pointers, external names, declaring-contract attribution and original causes; normal lifecycle failures
retain their own attribution. A source label is neither provenance nor a model key.

A self-contained keyed Factory root obtains identity from its actual Schema key member, with established external naming
and #954 validation. An unkeyed root has no construction-key requirement. The explicit-key overload is keyed-Factory-only:
its `rootKey` supplies identity and its body forbids an inner root key, even an equal one. A prepared Builder keeps its
existing identity and accepts a keyless body. The Template root body is also keyless: recipient construction supplies
identity. These restrictions concern the Schema construction key, not an arbitrary property literally named `key`.
Preserve all nested positional rules, including direct-child keys and outer keyed-Map identity. No filename/URL inference
or automatic choice between self-contained and body schema modes is admitted.

#### Lifecycle and implementation boundary

Both root Factory routes reuse the internal reader and normal root lifecycle. In particular, the explicit-key overload
must preserve the old explicit-key reader's **one `PostApply`** behavior. Implement it through the same single root
configuration callback, not by calling public `applyStruct` inside a normal `With` callback and thereby adding another
`PostApply`. Preserve key availability before `PostCreate`, ownership, materialization, validation and nested-root guards.

`applyStruct` retains the ordinary active, same-thread, unsealed generated Builder restriction. It adds one ordinary
`PostApply` on success, does not replay `PostCreate` or complete the session, and can leave partial state on failure under
ordered traversal. It does not become an ordinary-Builder escape into Template definition. The generated Template
Factory uses the dedicated internal Template configuration seam described below.

No `AsBuilder.FromStruct`, root-method projection into relationship factories, factory registry, parser/file/URL
convenience, public descriptor API or new public reader facade follows. Relationships continue to use their existing
construction seams; a prepared child Builder can receive `applyStruct` within its owning session. Inspection remains
non-executing and generated-contract based. Implementation must qualify actual generated signatures, inherited Builder
capabilities, Java/static/dynamic Groovy 3/4/5 consumers, and applicable binary/JPMS linkage without exposing internals.

#### Compatibility with FromMap and managed Jackson

`Create.FromMap` remains unchanged and is not deprecated. It is a distinct copy-oriented route with type hints (`@type`),
String conversion and custom-Factory behavior, including nested delegation to the respective `FromMap` methods.
`Create.AsBuilder().FromMap` also retains its existing contract. `FromStruct` interprets admitted Schema operations and
strict payloads; it must not silently reroute `FromMap`, borrow its type-hint/coercion rules or bypass its custom overrides.
There is no evidence that released `FromMap` was an equivalent API replaced by structured input. Any future deprecation
would require its own evidence and compatibility decision.

Structured input is the preferred route for Schema-owned configuration. Managed Jackson has a durable, distinct role
for caller-owned foreign-format mapping/interoperability, while ordinary Jackson serialization supplies export of
completed Models. [ADR 0009](0009-jackson-interoperability.md) is unchanged: retain `KlumJacksonImporter` signatures,
four modes, mapper ownership/customization, lifecycle and diagnostics. This preference does not deprecate Jackson,
make structured schema describe foreign formats or export, or add an import/export round-trip promise.

### One admitted operation after compiler projection

The compiler projects Schema declarations into the public Builder contract. Structured admission operates on that
contract: authored method, generated setter, field converter or ordinary converter/factory origin is irrelevant to
eligibility once the operation's role, exact callable shape and semantics are established. Retain source association for
diagnostics, ownership, naming and independently qualified constraint facts; origin independence does not erase those
facts or admit every public method. Framework helpers, lifecycle/query controls and open dynamic selectors remain out.

Primary 4.2 scalar scope is one unambiguous admitted operation taking an exact String payload. A public String parameter
or a deterministic CharSequence parameter that accepts that same String may serve it. Do not convert numbers, booleans,
GStrings, arbitrary objects or mutable CharSequence instances into Strings, construct StringBuilder arguments, or treat
Object/Serializable as a new generic scalar route. Preserve existing exact numeric, boolean and enum input support.

For [#1064](https://github.com/klum-dsl/klum-ast/issues/1064), a direct `@Struct.Name` on an enum constant replaces its
declared name in the native enum payload grammar. Unannotated constants retain their exact names. The Schema compiler
rejects empty or duplicate effective tokens when it admits the enum. Import and JSON Schema read the same token mapping
from enum class declarations without initialization. The selected operation still receives the corresponding enum value.
Ordinary Groovy dispatch continues to follow its existing typed and converter routes. Alias support and enum converter
precedence are deferred. [#1065](https://github.com/klum-dsl/klum-ast/issues/1065)

Except for the separately accepted #1129 family below, selection is fixed from the compiled contract,
never from runtime value guessing, method enumeration order, method-name
preferences or “try each converter.” String and CharSequence candidates competing for one external input do not acquire
an implicit specificity preference. One authoritative mark wins among otherwise eligible operations; more than one mark
fails; without a mark, admission requires exactly one candidate. A mark cannot override exclusion, an unsupported role,
missing public projection or a signature collision that prevented the compiler from generating that operation.

Selection applies to an effective external member after established exclusion/name/profile resolution. A renamed
operation retains only its effective name. Inherited candidates and overrides must resolve to the exact callable
implementation; a descendant may not silently execute different code while retaining the parent's converter assertions.
Conflicting literal names, ignored construction keys and other malformed metadata still fail under existing rules.

**Accepted vocabulary: `@Struct.Operation`.** The maintainer selected `Struct` as the outer namespace for the shared
external-document contract. The [annotation inventory and naming decision](../implementation/input-round-annotation-vocabulary.md)
record Name, Ignore, Naming, Examples, Operation and constraint projection/description members. The maintainer also
confirmed that existing names were used only by internal tests and Schelm qualification: use a direct internal rename,
with no migration, cutover, aliases, deprecation window or compatibility bridge. This supersedes the earlier standalone
`InputOperation` and `StructuredInput.*` proposals. `Builder.Input` and ordinary converter vocabulary retain their meanings.
The following syntax selects the String operation; marking the CharSequence operation instead selects that exact signature:

```groovy
import com.blackbuild.klum.ast.Builder
import com.blackbuild.klum.ast.DSL
import com.blackbuild.klum.ast.Struct

@DSL
class Service {
    String host

    @Struct.Operation
    @Builder.Method void endpoint(String value) { host = value }
    @Builder.Method void endpoint(CharSequence value) { host = value.toString() }
}

// Model syntax already expresses the intended selected operation:
def model = Service.Create.With { endpoint 'api.internal' }
```

The first authoring target is a Schema method with a public Builder projection. Generated candidates carry the
equivalent compiler selection fact; users never edit generated source. Any additional source placement must identify
exactly one generated operation. A field annotation must not silently choose among several converter overloads.
An authored marked wrapper is a viable escape from an otherwise ambiguous generated family.

### Finite Integer/String operation alternatives — #1129

Date: 2026-11-27; reconciled 2026-11-28. Status: **U1/U2 merged; U3 artifact qualification and delivery documentation
implemented on its dedicated branch; see [U3 evidence](../implementation/issue-1129-u3-evidence.md) for checks and draft
delivery. No release target or downstream adoption qualification.**
Authority: the [maintainer's bounded-v1 decision](https://github.com/klum-dsl/klum-ast/issues/1129#issuecomment-7225119384)
and [separate Builder/Struct annotation clarification](https://github.com/klum-dsl/klum-ast/issues/1129#issuecomment-7225170536).
The [implementation plan](../implementation/issue-1129-struct-scalar-alternatives.md) records source evidence,
metadata completeness, dependency-ordered slices and executable acceptance gates. This extension changes only the
single-operation rule for the exact opt-in family described here; all other admission and failure rules remain.

After existing exclusion, naming/profile, inheritance and override resolution, one effective external member may admit
exactly two Schema-authored scalar operations: one exact `int` or `Integer` parameter and one exact `String` parameter.
Each must already have its own public Builder projection and its own `@Struct.Operation`. `@Builder.Method` and
`@Struct.Operation` remain separate decisions; no combined annotation or alias facility is introduced. Unmarked
same-name overloads retain collision rejection; one marked String/CharSequence operation retains existing single-route
selection. Unsupported roles, missing projections and compiler signature collisions cannot be overridden by a mark.
Generated converter arms do not participate in v1.
Excluded same-name helpers do not count toward the pair; an additional eligible candidate rejects without fallback.
Extend the existing resolver and its result for both consumers; do not add a separate family-resolution pipeline.

```groovy
import com.blackbuild.klum.ast.Builder
import com.blackbuild.klum.ast.DSL
import com.blackbuild.klum.ast.Struct

class OpaqueAddress { }

@DSL class Destination {
    @Struct.Ignore Object value
    @Struct.Operation @Builder.Method void address(Integer input) { value = input }
    @Struct.Operation @Builder.Method void address(String input) { value = input }
    @Struct.Ignore @Builder.Method void address(Number input) { value = input }
    @Struct.Ignore @Builder.Method void address(OpaqueAddress input) { value = input }
}

// Accepted four-overload shape; its complete qualification belongs to U2:
assert Destination.Create.FromStruct([address: 8080]).value == 8080
assert Destination.Create.FromStruct([address: '8080']).value.getClass() == String
assert Destination.Create.FromStruct([address: 'http']).value == 'http'
```

The finite candidate set is established without inspecting input or executing Schema code. At execution, an actual String
always selects its exact String arm, including numeric-looking Strings. Supported standard numeric inputs select the
integer arm and use current exact int32 conversion, including integral BigDecimal values; fractions, overflow, nonfinite
numbers and unsupported Number implementations reject. Numeric failure never retries the String arm. Dispatch uses the
selected recorded signature, never the runtime argument's overload preference. Null rejects. Boolean, Map and List are
outside this family. Integer/Long, integer/decimal, String/CharSequence, duplicate String routes/converters and other
overlapping or larger families retain rejection; this introduces no general union/ADT or KlumAST `IntOrString` Model.

The resolver supplies one immutable validated family to both FromStruct/applyStruct and JSON Schema. Projection emits
one property with two `anyOf` branches: int32-bounded integer and String. Each branch owns its arm's authored Javadoc,
supported inert parameter constraints, documentary String examples and source deprecation. Do not merge them into a
synthetic group-level description, constraint, examples or deprecation flag, or borrow destination-field/converter facts.
Reuse the closed constraint vocabulary and its conservative unsupported/policy behavior; executable parameter validation
under #971 is separate. A schema-valid payload still may fail the operation body or lifecycle.

Exact public descriptors, authored `GeneratedInput.Operation` facts, explicit authority and naming facts, plus declaring
`Schema.operationCount`, already identify the finite family. Do not add a group carrier, signature registry or protocol
bump merely for selection. Existing operation facts lack parameter constraints: capture, inert transport and reading must
be ordinary authored-operation infrastructure, reusing existing constraint rows. Separately, a newly admitted family
requires explicit completeness even for empty facts, and only its qualified parameter sites gain JSON Schema projection.
This does not authorize general parameter projection or enforcement. Missing/old/stripped or inconsistent required facts
reject the family with recompile/package guidance, never reducing it to one arm. Retain unified protocol 1 unless concrete
implementation evidence disproves additive compatibility; existing single-route interpretation remains. Matched artifacts
and recompiled participating hierarchies are required, without a legacy decoder or mixed-toolchain promise.

Ordinary Groovy dispatch, Factory signatures, active-session/sealing checks, positional keys, ownership, supplied ordering,
first-failure partial effects, Template recipes and completed-Model serialization retain their contracts. No Builder or
resolved family is persisted. ScHelm [#82](https://github.com/klum-dsl/schelm/issues/82) and
[PR #85](https://github.com/klum-dsl/schelm/pull/85) establish the concrete downstream need. Consumer acceptance is direct
FromStruct/applyStruct use of the existing authored pair under the real field name, without artificial names, new Struct
adapters or duplicated consumer dispatch. Existing downstream value holders, presence and wire serialization remain
consumer-owned, as does adoption qualification; no ScHelm dependency enters core tests. #1113 output/reconstruction
qualification and #1114 parsing remain separate. The planning change itself added
no production behavior; the later explicitly assigned [U1 slice](../implementation/issue-1129-u1-evidence.md) supplies
minimal behavior with empty parameter facts. The [U2 slice](../implementation/issue-1129-u2-evidence.md) adds authored
arm facts, qualified projection and effective-resolution controls. [U3 evidence](../implementation/issue-1129-u3-evidence.md)
records independent/historical artifact consumers, bounded JPMS scope, full-build results, final documentation and
draft delivery boundaries.

### Bounded raw-data payloads — #1132

Date: 2026-11-28. Status: **Accepted v1 contract; R1/R2 merged; R3 local qualification, publication gated.**
Authority: the confirmed [#1132 issue body](https://github.com/klum-dsl/klum-ast/issues/1132).
The [implementation plan](../implementation/issue-1132-bounded-raw-data.md) records current failure paths,
compiler/runtime/generator seams and three dependency-ordered qualification slices.

This is a Category-B extension of this ADR, governed by [ADR 0034](0034-bounded-structured-authoring.md).
It admits one explicit payload family inside existing construction and source-free contract resolution; no competing
ADR, shared object framework or second construction engine is needed. Earlier generic Object and null exclusions remain
current except for the separately opted-in RawData payload described here. The decision below records the accepted
contract; the slice evidence above owns implementation and qualification status.

Add composable `@Struct.RawData`, usable directly or through a domain annotation, on exactly a `Map<String, Object>`
field or a one-payload `@Builder.Method` with that exact declared type. The method still requires `@Builder.Method`;
it does not require `@Struct.Operation`. RawData admits a payload, while Operation selects an otherwise eligible route;
neither replaces Builder projection. Existing exclusion, naming, collision and role rules remain authoritative.
Raw Maps, wildcard/type-variable/specialized declarations, unmarked Object shapes and other targets gain no admission.

Accepted Schema and Model syntax (the linked R1 documentary example covers this bounded payload):

```groovy
import com.blackbuild.klum.ast.Builder
import com.blackbuild.klum.ast.DSL
import com.blackbuild.klum.ast.Struct

@DSL class Settings {
    @Struct.RawData Map<String, Object> configuration
}

@DSL class CommandSettings {
    @Struct.Ignore Map<String, Object> stored
    @Struct.RawData @Builder.Method
    void configuration(Map<String, Object> supplied) { stored = supplied }
}

def model = Settings.Create.FromStruct([configuration: [
    'literal.dotted.key': '8080', enabled: false, retries: 0,
    rows: [[weight: 1.25G], null], emptyMap: [:], emptyList: []
]])
```

Each supplied payload is a Map-rooted ordered acyclic tree: exact String keys, Maps, Lists, Strings, Booleans,
nested null and finite exact numeric leaves canonicalized to BigInteger/BigDecimal. Preserve keys literally, including
dots, without coercion, normalization or path interpretation. Preserve supplied Map traversal and List order. Copy every
container freshly; repeated acyclic containers become repeated structural values, with no caller aliases or identity
semantics. Reject arbitrary JVM objects, Classes, executable/tagged values, cycles, nonfinite numbers and unsupported
numeric implementations; never coerce numeric-looking Strings or recover precision already lost by a caller/parser.
Root Lists, scalars and null reject. No Struct depth/size quota or parser duplicate/resource policy is introduced.

Omission performs no operation and preserves the existing Builder value. A supplied Map, including `{}`, is one
whole-value operation: validate/copy that reached argument, then invoke once and replace rather than implicitly merge.
A RawData field must therefore bypass ordinary Map element population; the ordinary generated Map convenience method
must not silently change its Groovy behavior. The authored method receives the fresh whole Map through its exact public
Builder signature; its body owns its domain effects. Earlier operations remain on failure, later ones do not run, and an
invalid tree does not invoke its own operation. This is argument checking, not whole-document preflight or rollback.

Templates/defaults/copy, ownership, active same-thread unsealed Builder guards and lifecycle retain existing semantics.
In particular, Struct replacement is not a new Template/copy overwrite strategy, presence history, deep-immutability or
completed-Model reconstruction promise. Existing materialization and serialization continue; RawData adds no output
annotation or Jackson mapping rule. Broader copying work remains [#1117](https://github.com/klum-dsl/klum-ast/issues/1117).

Interpretation and JSON Schema consume the same validated compiler-owned admission fact and exact target type.
Generated Draft 2020-12 schema uses one reusable recursive tree definition with `anyOf` branches for object/array/string/
boolean/number/null; the member itself remains object-rooted. The number branch includes integers; no separate integer
branch is needed. Keep authored Javadoc, deprecation, documentary metadata and existing field `@Struct.Required` at the outer
member/use site, never on the shared recursive definition. Add no recursive constraint interpretation, Size projection,
custom nested schema fragment or automatic runtime JSON Schema gate.

Require matched compiler/runtime/schema-generator artifacts and recompiled participating Schemas. Missing, contradictory,
stripped or unsupported required facts must fail closed with recompile/upgrade guidance; neither arbitrary Object admission
nor a weaker schema is a fallback. Retain the existing protocol unless concrete implementation evidence requires a change;
no speculative protocol bump, legacy decoder or mixed-toolchain compatibility machinery is accepted.

ScHelm [#88](https://github.com/klum-dsl/schelm/issues/88) /
[PR #91](https://github.com/klum-dsl/schelm/pull/91) supply adopter evidence only, with neutral KlumAST fixtures and no
ScHelm dependency. [#952](https://github.com/klum-dsl/klum-ast/issues/952) retains broader grammar coordination,
[#1113](https://github.com/klum-dsl/klum-ast/issues/1113) completed-Model projection/reconstruction and
[#1114](https://github.com/klum-dsl/klum-ast/issues/1114) YAML parsing/emission. None is a prerequisite merely by adjacency.
No dependency, release placement, production implementation or issue closure follows from this planning change.

### Keyed owned-Map compact producers — #1033

Date: 2026-11-28. Status: **Accepted v1 contract; ordinary failure proof, implementation and qualification pending.**
Authority: maintainer-confirmed PLAN-1033 decisions following the
[keyed ScHelm adopter request](https://github.com/klum-dsl/klum-ast/issues/1033#issuecomment-7238951935).
The [implementation plan](../implementation/issue-1033-keyed-map-compact-producers.md) records the exact source base,
evidence limits, encoding proposal and gated slices. The issue's original unkeyed F1 investigation is retained;
this is a separately qualified keyed slice owned by the same issue. The issue remains open and tracker reconciliation
is separate. This decision grants no implementation, milestone or release authorization.

This is a Category-B extension of this ADR under [ADR 0034](0034-bounded-structured-authoring.md). It retains
compiler-owned admission, exact generated dispatch, the existing construction engine, positional identity and ordered
partial effects. It needs no successor ADR: there is no conflicting ownership, lifecycle or inspection architecture.
The conditional String-to-owned-child discussion below is superseded only for this accepted, still unimplemented slice.
F1 establishes no keyed equivalence and acquires no new direct-child or Template admission.

V1 admits compact String values alongside body Maps only in concrete owned `Map<String, T>` relationships with ordinary
String `@Key` identity. Outer literal String keys are exact; no coercion, normalization or inner identity is allowed,
even when the inner key equals the outer key. Exclude keyMapping, Lists/Sets, direct keyed children, polymorphic aliases,
generic/abstract targets, arbitrary argument spreading and general scalar-owned relations.

The child-local source-visible factory opts in with **`@Struct.KeyedProducer`**, with exactly two String parameters:
outer key first, compact payload second. There are no positional attributes. It is distinct from `@Struct.Operation`,
which continues to select Builder operations. The compiler must validate one exact eligible Builder-producing projection;
the marker neither infers one from the signature nor repairs an opaque Model-producing path. Missing, ambiguous or
incompatible projections reject. This illustrative future Schema/Model syntax is not currently executable:

```groovy
import com.blackbuild.klum.ast.DSL
import com.blackbuild.klum.ast.Field
import com.blackbuild.klum.ast.Key
import com.blackbuild.klum.ast.Struct

@DSL class Workload {
    @Field(members = 'secretEnv') Map<String, SecretEnv> secretEnv
}

@DSL class SecretEnv {
    @Key String variable
    String secret
    String key

    @Struct.KeyedProducer
    static SecretEnv fromRef(String variable, String text) {
        String[] parts = text.split('#', -1)
        if (parts.length != 2 || parts[0].trim().isEmpty() || parts[1].trim().isEmpty()) {
            throw new IllegalArgumentException('expected nonblank role#entry')
        }
        SecretEnv.Create.With(variable, secret: parts[0], key: parts[1])
    }
}

def model = Workload.Create.FromStruct([secretEnv: [
    ODL_KEY: 'platform#encryptionKey',
    OTHER_KEY: [secret: 'platform', key: 'anotherKey']
]], 'workload.yaml')
assert model.secretEnv.ODL_KEY.variable == 'ODL_KEY'
```

The delimiter/grammar is owned by the producer, not KlumAST. Ordinary source factory calls outside construction remain
Model-producing; the compiler's eligible projection produces an unsealed same-session child Builder. Runtime invokes
only the exact generated operation, validates the actual produced key equals the outer key **before attachment**, and
then uses ordinary ownership/Map attachment. Calling an already-attaching parent converter and checking afterward is
insufficient. Preserve active-thread/session/mutation guards, defaults, callback ordering, Owner, materialization and
completed-Model validation. Completed, sealed, foreign-session or otherwise ineligible results reject; no nested root
lifecycle, reflection discovery, registry, overload retry, synthetic closure or second allocation engine is introduced.

Both same-compilation source-visible producers and separately compiled producers from matching new compiler artifacts
are eligible. Treat the producer as a child-owned capability with one authoritative compiled fact selecting the exact
validated projection. Resolve it with the existing owned-Map relationship's child type and ordinary key semantics.
Reuse those facts; additional parent association or completeness metadata needs a demonstrated correctness or linkage
requirement. The fixed key/payload positions 0/1 follow from the closed contract and need no separate transport unless
an existing linkage requirement proves otherwise. K1 establishes the smallest sufficient representation through
executable source-free and integrity evidence; this decision prescribes no metadata layout. Downstream consumption
does not require producer source, and absent authority never permits signature inference.

Apply the matched compiler/runtime/plugin policy used by [#1129](../implementation/issue-1129-struct-scalar-alternatives.md#metadata-and-compatibility-proposal):
historical body-only Schemas retain their supported behavior with new readers; incomplete or inconsistent new producer
contracts fail closed in new readers with recompile/upgrade guidance; matched new artifacts support the complete compact
contract. New producer-aware Schemas on old runtime/projector artifacts are unsupported. Old readers may interpret them
as body-only; demonstrating rejection by those readers is not required. Add no redundant metadata, protocol bump,
runtime-floor negotiation, decoder or generated machinery solely to enforce rejection in that unsupported combination.
Retain protocol 1 unless a concrete correctness problem in a supported configuration requires reconsideration; return
that conflict to Hive before broadening the protocol. Metadata and any generated callable additions remain generated ABI,
requiring source-free, binary, Java/static/dynamic Groovy 3/4/5 and applicable JPMS qualification.

Compact input is limited to ordinary `Create.FromStruct` and active ordinary Builder `applyStruct`. Defer
`Template.FromStruct`, Template definition/capture/replay and every compact Template shorthand; `applyStruct` is no
bypass. Existing nested-body Template behavior remains independent.

| Earlier input → later input at the same literal key | Accepted ordinary parity |
| --- | --- |
| body → body | Reuse/configure the existing child. |
| compact → body | Reuse/configure the compact-created child. |
| body → compact | Create and replace with a newly produced child. |
| compact → compact | Create and replace again. |

A failed compact producer must not replace the attached entry. Earlier successful entries remain and the existing child
at that key stays attached. **First prove this target against ordinary keyed Builder behavior with a neutral
characterization; return any contradiction to Hive before implementing admission.** Source ordering alone is not that
proof. This is entry/attachment survivorship, not unchanged object state, rollback or a side-effect-free attempt:
reached allocations, callbacks and external effects may remain. Traverse supplied order and stop at the first reached
failure. Root failure returns no Model; a caught applyStruct failure may leave partial Builder state. Keep original
causes, source labels and escaped entry pointers; late lifecycle/validation keeps ordinary attribution.

The same validated compiled fact controls runtime admission and JSON Schema. Under Map `additionalProperties`, emit
a narrow union of the existing keyless body and String. Producer-authored documentation/examples may describe the String
branch. Do not transplant storage-field constraints, claim producer String-grammar validation, execute user code during
generation or add an automatic runtime schema gate. Reusable parameter-constraint transport/projection remains future
work under its own authority; #1129's scalar family and #981's C1 are not permission to import it here.

No input execution plan, Builder or source-presence history becomes serialized; normal completed-Model and Template
serialization remains independent. This input-only increment defines no compact output formatter, output annotation,
preferred spelling or reconstruction guarantee (#1113); YAML decoding/emission remains #1114. #1129 scalar alternatives,
#1132 RawData and broader #952 grammar are boundaries, not implementation scope.

Consequences: an opt-in can remove repeated parent helpers, but its cross-module generated contract and pre-attachment
identity fence require independent proof and consumer qualification. Reject implicit two-String discovery, treating
compact replacement as body merge, schema-only unions, storage-constraint inheritance and speculative mixed-toolchain
compatibility. **4.3 QoL planning candidate** records immediate adopter value and viable nested-body/parent-helper
workarounds; it is neither a quick win nor a release commitment. The plan estimates the remaining work without scheduling it.
K0–K3 are logical reasoning and qualification stages. K0 remains the initial hard gate; after it passes, Hive may combine
K1/K2 into one behavioral delivery with distinct reviewable commits. Avoid publishing an otherwise unusable annotation
to satisfy a stage boundary. Extend the shared fixture/matrix incrementally and apply publication gates to the actual
delivery, repeating specialized qualification only for a concrete change, failure or unresolved concern.

### Scalar converters, scopes and commands

L1-A extends the qualified scalar direction to exact `List<T>` fields of non-DSL scalar values with one existing
compiler-proven public String element adder. It reuses the paired converter association/count and PROPERTY selection;
the reflected List destination distinguishes an element route from scalar assignment. The resolver validates this exact
shape and shares a List-of-String payload with interpretation and schema projection. Ordinary element population owns
conversion, initializers/defaults, order and failure boundaries. No runtime converter discovery or container replacement
is introduced. Element parameter assertions remain outside this structural-only slice; scalar C1 authority is unchanged.
L1-B below separately admits scalar Map values. CHARSEQ-COL below extends exact List/Map routes to CharSequence;
other converter-backed collection shapes remain deferred; the owned unkeyed sequence slice above is independent. See [L1-A evidence](../implementation/input-round-l1a-evidence.md) for qualification/delivery status.

L1-B extends that same compiler association/count to exact `Map<String, T>` fields of non-DSL scalar values with one
existing public `(String key, String value)` adder. The declared key must be String and custom key mapping is excluded;
literal data keys remain authoritative. The reflected getter and selected signature validate the value destination.
Interpretation reuses ordinary per-entry population in supplied Map order, preserving defaults and keyed partial failures.
Projection emits String `additionalProperties` without executing user code or inspecting value-parameter constraints.
No new metadata carrier/version, general Map reinterpretation, whole-container invocation or owned-DSL admission follows.
See [L1-B evidence](../implementation/input-round-l1b-evidence.md) for qualification/delivery status.

CHARSEQ-COL is the separately accepted exact-dispatch correction for public generated `CharSequence` List-element
and literal String-keyed Map-value routes. Ordinary Groovy and Struct use the recorded signature, preserving the original
argument rather than redispatching a runtime String to an unprojected more-specific String factory. Ordinary GString
calls retain their original argument through CharSequence; Struct still admits only raw Strings. Public competing
String/CharSequence routes retain ambiguity/rejection; no specificity or author-selected overload policy is introduced.
The Map payload comes from parameter 1, independently of its String key at parameter 0. Typed generated hooks follow
scalar S3b's direct linkage and require matched artifacts/recompiled Schema hierarchies. String item/value schema is
structural only. CharSequence Sets remain excluded. See [CHARSEQ-COL evidence](../implementation/input-round-charseq-col-evidence.md).

Field-declared String converters are included, using their existing generated Builder operations. Same-compilation
values and third-party adapters are not excluded merely because they lack C1's separately compiled domain-parameter
inspection path. They still need a real, exact, unambiguous public projection. Do not extend general converter discovery,
default/varargs expansion or generic inference to manufacture one. Converter-backed containers require their own
admitted slice after scalar qualification; L1-A above admits only exact String List-element routes.

A String-to-concrete-DSL route is conditional: ordinary projected Builder semantics must already preserve same-session
unsealed ownership, key authority, callback ordering, attachment/reuse and diagnostics. A factory returning a completed
Model is not evidence of equivalence. If the proof fails, retain rejection; do not add nested root creation or conversion
through Jackson. The plan assigns the bounded proof separately from implementation.

Known nested Builder scopes take mapping payloads and enter the existing scope directly through framework construction
callbacks. Existing direct children and keyed Maps are the reference cases. No synthetic Groovy closure is created from
input. A closure delegate annotation alone does not prove an arbitrary method exposes a direct entry seam. Dynamic or
untyped delegation is excluded; a missing direct seam is a feasibility stop, not permission to execute user closures
during inspection or introduce a generic scope framework.

A zero-argument operation uses `operation: {}` in YAML: one external name with an empty mapping. A blank YAML value or
explicit null is not a call marker. Nonempty mappings, sequences and scalars reject for a zero-argument command. This
adds no implicit reset/clear semantics; an explicitly admitted domain command retains only its existing Builder behavior.

### Ordered execution and failure

Preserve each supplied Map's iteration order and each supplied List's element order recursively. No sorting, scheduling,
dependency resolution, repeated-call carrier or parser-order guarantee is added. Deterministic schema artifact ordering
and a Builder's normal sorted-container storage do not change interpreter traversal order.

There is **no whole-document payload preflight and no rollback**. Resolve the next admitted operation and validate its
own immediate payload before invoking it; descend through child scopes and population operations as reached. A typed
List/Map that is one authored method argument can be checked as that single argument before the one invocation. An
element-population route checks and invokes elements in supplied order. Stop on the first encountered failure. Later
names, child bodies and values are not checked ahead to promise an unchanged caller Builder.

Structural entry checks (source, root Map, active same-thread unsealed target, current contract completeness) still
precede use. In a self-contained keyed root or newly entered direct child, read only the required construction identity
before allocation; this prerequisite is not whole-body preflight and does not reorder its remaining operations. Preserve
all #954 key positions: actual key for self-contained roots/caller-key children; external key for explicit-root, active
Builder, fixed/derived/Cluster and keyed-Map positions. Never mutate or rebind supplied identity.

Contract integrity checking remains non-executing and fail closed. Complete static contract-graph verification may reject
malformed metadata before construction, including omitted referenced contracts; that is distinct from traversing supplied
payloads. Preserve that integrity fence while removing the prepared whole-input execution tree. Generation still checks
the entire emitted contract before replacing files. Neither integrity rule provides input transactionality.

On failure root `FromStruct` returns no Model, but earlier initializers, callbacks, operations or external effects may have run.
`applyStruct` may leave the caller's Builder partially configured. Do not auto-complete or roll it back; existing
session/exception cleanup remains authoritative. Preserve the source diagnostic label, escaped input pointer, external operation,
declaring contract and original cause. Lifecycle failures retain normal lifecycle attribution, not an invented last leaf.
Keep cycle rejection and support for repeated acyclic data; no whole-document immutable snapshot is promised.

### Construction modes and schema fidelity

Structured Template construction uses `Create.Template.FromStruct(body[, sourceName])` in 4.2. Use the existing Template
definition, materialization and recipe-copy semantics: the explicit result is a marked Template, definition runs no
lifecycle phases/callbacks, and later application uses fresh recipient Builders and their normal lifecycle. Admitted
configuration/converter bodies can execute while defining values; no-user-code inspection does not prohibit actual
configuration. Preserve Template key, ownership and recipe behavior rather than inferring mode from ambient state or
routing through ordinary root creation. Its root is keyless, with recipient identity supplied on application; nested
Template key rules remain, including keyed-Map identity.

S6 / [PR #1007](https://github.com/klum-dsl/klum-ast/pull/1007) was held while this boundary was clarified. The Hive
subsequently lifted that hold and assigned retargeting to the generated Template Factory contract, including both
source-name forms. The former public `KlumStructuredInput.readTemplate` proposal is superseded.

A separately selected keyless Builder-body schema variant is useful for caller-pre-keyed roots. It forbids the root key
while retaining the normal positional child rules. Default generated root schemas stay self-contained. Select the variant
explicitly with a Model root and purpose; private `::keyless` definition names never become a public API. Implementation
must choose a small additive Gradle configuration/output spelling and qualify coexistence and cache invalidation.
Neither core nor the generator infers identity from filenames/folders or chooses which file an editor should associate.

JSON Schema describes the structural grammar of the admitted operations where representable: String for scalar routes,
closed mappings for known scopes, and an empty object for zero-argument calls. Runtime/declaration facts may supply
truthful descriptions. No defaults, lifecycle, constructors, converters, validators or other user code run during
inspection/generation; structural validity never guarantees materialization or runtime success. New constraint
projection is later work. Retain the already qualified #959 mappings and #981 C1 parameter facts without transferring
them to a different selected operation or making parameter enforcement (#971) a prerequisite for admission.

`Struct.Examples` remains documentary strings, not parsed/typed examples. Unsupported structure must not be published as
an unrestricted object: omit compiler-excluded operations with diagnostics; fail generation for admitted shapes without
a truthful representation. Preserve all-or-nothing output replacement and warn consumers through documentation that
retained previous output is not evidence of fresh successful generation.

### Positive boundary and deferrals

The [support matrix](../implementation/input-round-plan-4-2.md#positive-support-matrix) distinguishes current support,
accepted implementation, conditional proof and deferred work. Unknown operation names fail closed. Dynamic member keys
belong only inside declared Maps, not in domain operation namespaces. Enums retain exact declared spelling.

Later contained NamedParams/NamedParam projection may describe one Map operation using only declared keys and proven
required/type facts. Arbitrary Map payloads retain their own typed data semantics; they are not inferred named arguments.
No multi-argument spreading or invocation redesign follows.

Explicit null, raw Object containers, generic File/URL loading, generic LINK/reference registries, repeated-call grammar,
non-String Map keys and broad polymorphism remain excluded/deferred. Owned DSL sequence forms outside SEQ-1 and custom key mapping beyond the native #1028 slice remain
conditional/deferred, with a quick-win revisit after higher-tier implementation and Schelm qualification. A bounded 4.2
CollectionFactory probe may inspect existing generated contracts, literal alternatives and keys; it may not design
generic subtype selection or composition. Composition remains a separate 4.3-oriented track.

Managed Jackson continues to own caller-mapper property binding, aliases, codecs, mixins, null/merge policy and its
explicit import modes. Structured input owns compiler-admitted operations and their grammar. Generated schemas describe
structured input, not arbitrary Jackson inputs or completed-object output. Shared construction mechanics do not imply
the same language, automatic JSON Schema validation, a round trip, or Jackson deprecation.

## Consequences and rejected alternatives

- The execution-time failure contract changes and needs migration documentation and explicit partial-state tests.
  Keeping preflight as an unadvertised compatibility mode would contradict the accepted semantics and duplicate engines.
- Scalar admission becomes independent from optional constraint extraction. More input routes can be useful while
  preserving strict payloads. General coercion, reflection-based converter search and retrying overloads are rejected.
- Generated metadata remains ABI: preserve released callable signatures, require complete selection facts, retain binary
  inheritance and exact dispatch checks, and qualify matched compiler/runtime/plugin/domain/Schema artifacts on
  Groovy 3/4/5 and applicable JPMS lanes. No old carrier decoder or mixed-toolchain promise is introduced.
- Preserve completed-Model and Template serialization, including existing recipe state and identity semantics. No
  Builder, input execution plan or importer state becomes serialized; no new persistence or import/export round trip
  follows. Retain applicable serialization regression coverage when adding structured Template construction.
- The reader, resolver, immutable compiled schema and closed projection catalog keep their internal responsibilities.
  Development-only reader calls migrate to Factory/Builder capabilities; no public reader facade is retained.
  No public descriptor API, registry, plugin SPI, parser dependency or new module is justified by this plan.
- Template construction and conditional DSL conversion reuse existing ownership/lifecycle machinery. Synthetic closures,
  completed-Model attachment and transactional rollback are rejected as different semantics.
- `Struct.*` and the direct internal rename are accepted. Update compiler/runtime/generated type references and internal
  tests/Schelm qualification consistently. No old-name compatibility or migration mechanism is required. Conditional
  feasibility results remain engineering evidence gates, not permission to silently broaden scope when a proof fails.
