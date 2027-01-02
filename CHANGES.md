# 4.3.0 (2027-01-02)

## Features

- Supply typed host values before root `@PostCreate` with
  [lexical root initialization](docs/user/Convenience-Factories.md#initialize-a-root-before-postcreate).
  Active Templates apply first, and authored configuration retains later precedence.
  Related [#1237](https://github.com/klum-dsl/klum-ast/issues/1237).

- Share Model validation through [interface validation classes](docs/user/Validation.md#validation-classes-in-interfaces)
  with an explicit constructor that accepts the declaring interface. Review previously inactive declarations in
  [existing interface JARs](docs/user/Migration.md#interface-validation-classes-in-existing-jars) when upgrading.
  Related: [#1232](https://github.com/klum-dsl/klum-ast/issues/1232).

- Publish the existing JSON Schema projector as the optional `klum-ast-json-schema-tool` artifact. Gradle resolves it
  on demand. Version-pinned adapters can use it from an isolated classpath without Gradle.
  See [JSON Schema generation](docs/user/Json-Schema.md#version-pinned-java-adapters) and
  [#1122](https://github.com/klum-dsl/klum-ast/issues/1122).

- Add `klum-ast-gdsl-metadata` for [canonical v1 generation from Java or Maven](docs/user/Portable-GDSL.md#generate-metadata-from-java-or-maven).
  The Java 17+ library has no dependencies and uses the same format as the Gradle plugins.
  See [#1123](https://github.com/klum-dsl/klum-ast/issues/1123).

- Report authored Schema and Builder code in standard JaCoCo when Schemas are rebuilt. Use
  `SchemaCompilerProvenance.findDeclared(Class<?>)` to read compiler provenance across both marker encodings.
  Direct `GeneratedSchema` reflection returns `null` on newly emitted Schemas. See
  [migration guidance](docs/user/Schema-Provenance.md#migrate-direct-annotation-reads-in-43) and
  [#1227](https://github.com/klum-dsl/klum-ast/issues/1227).

- Contribute KlumAST's source mirrors, opted-in Model GDSL and configured JSON Schema generation to the root
  [Takt IDE preparation task](docs/user/Gradle-Plugins.md#prepare-ide-artifacts-with-takt) when the build explicitly
  applies Takt IDE. Related: [#1196](https://github.com/klum-dsl/klum-ast/issues/1196).

- Add [explicit enum field metadata](docs/user/Advanced-Techniques.md#enum-field-metadata) on ordinary scalar,
  List, and Map fields of concrete standalone Schemas. Set it with a typed `fieldName$` Builder call and read
  the effective value from the completed Model. Successful `ALWAYS_REPLACE` copies from a completed Model of
  the same Schema also transfer the field's metadata, including its declaration default.
  Related: [#1111](https://github.com/klum-dsl/klum-ast/issues/1111).

- Defer automatic verification for synchronous construction within a calling thread with
  `KlumConstruction.withoutAutomaticVerification`. Validation still records findings, which callers can verify
  explicitly on the completed tree or a selected subtree. See [skipping verification](docs/user/Validation.md#skipping-verification)
  ([#1215](https://github.com/klum-dsl/klum-ast/issues/1215)).

- Add explicit assignment strategies for opted-in authored typed Map setters and generated String setters. Callers
  can forward every input, skip only null, or skip null and empty input. String overloads return the supplied String
  when they skip assignment. Authored Map setters and generated String setters support direct or domain annotation
  defaults for ordinary calls. An opted-in setter with a bare declaration inherits its declaring Schema's convention
  when present. A `withAssignmentPolicy` block overrides these defaults for the receiving Builder until the block
  exits. An explicit call strategy takes precedence over the block policy. The compiler diagnoses conflicting
  overloads and unsupported local method transforms on opted-in Map setters.
  See [explicit assignment strategies](docs/user/Builder-First-Migration.md#explicit-assignment-strategies),
  [receiver-local assignment policy](docs/user/Builder-First-Migration.md#receiver-local-assignment-policy),
  and [#1195](https://github.com/klum-dsl/klum-ast/issues/1195).

- Rename the experimental `AssignmentStrategy.SKIP_NULL_OR_EMPTY` constant from `4.3.0-m.3` to
  `SKIP_NULL_OR_NEUTRAL`. It still skips null, empty typed Maps and zero-length Strings. The rename affects
  source and compiled clients. Update references and recompile affected Schemas and consumers together with
  matching KlumAST artifacts. See [migration guidance](docs/user/Migration.md#assignment-strategy-name-after-430-m3)
  ([#1195](https://github.com/klum-dsl/klum-ast/issues/1195)).

- Add an optional Java 17 artifact for a [bounded YAML 1.2 Core codec](docs/user/Yaml-Parsing.md). Parse strict UTF-8
  into an ordered Java tree and emit one document with exact numbers, protected String keys and values, and independent
  input and output limits. The application can compose the tree with a Schema Factory or active Builder, or emit a
  caller-configured Jackson projection. See [#1114](https://github.com/klum-dsl/klum-ast/issues/1114).

- Resolve an exact Structured Input enum token before calling an ordinary typed Builder with
  `StructScalars.findExact`. See [standalone enum lookup](docs/user/Structured-Input.md#standalone-enum-lookup)
  ([#1154](https://github.com/klum-dsl/klum-ast/issues/1154)).

- Set class-level fixed values with a typed `@DefaultValues(fixed = true)` annotation. Replace earlier values with a warning
  before dependent defaults run, and validate the completed Model. Omit the effective property from JSON Schema while
  retaining Struct admission. See [fixed values](docs/user/Default-Values.md#fixed-values)
  ([#1107](https://github.com/klum-dsl/klum-ast/issues/1107)).

- Apply typed fixed defaults at individual owning fields, including owned collection elements and map values. Generated
  JSON Schema omits fixed child properties at those positions. See [fixed values on an owning field](docs/user/Default-Values.md#fixed-values-on-an-owning-field).

- Expose typed reached-failure context on `KlumModelException` from `FromStruct` and active `applyStruct`.
  Preserve the exception message, breadcrumbs and cause while exposing available input, declaration,
  selected operation and converter facts. See [structured input failures](docs/user/Structured-Input.md#inspect-a-structured-input-failure)
  ([#1152](https://github.com/klum-dsl/klum-ast/issues/1152)).

- Retain concrete completed Model Class and immediate authoritative incoming Schema declaration on stored validation
  results, including early Builder findings, through Optional readers. Preserve honest absence and original LINK target
  context without rerunning validation or reconstructing paths. See [stored result context](docs/user/Validation.md#stored-result-context)
  ([#1151](https://github.com/klum-dsl/klum-ast/issues/1151)); core issue origins now separately retain field, relationship-constraint, discovered method-rule and explicit-report
  facts, including distinct comparator-equivalent contributors and honest unavailable presence. The issue collection is
  now read-only; producers must use `addIssue()` and create a fresh issue per result. See
  [stored issue origins](docs/user/Validation.md#stored-issue-origins). The optional Bean adapter now retains the provider-known constraint annotation Class, actual violation template and
  descriptor default template without inferring a declaring member or occurrence.

- Add the minimal explicit `@Struct.RawData` compiler/runtime/schema vertical for exact `Map<String, Object>` fields and
  one-payload Builder methods. Copy bounded acyclic data trees with exact numeric values, replace supplied Maps including
  empty Maps, and emit one recursive JSON Schema definition. Use matched artifacts and recompiled Schemas. R2 qualifies
  annotation identity plus active Builder, Template/copy and rejection boundaries; R3 adds source-free domain/parent/Schema
  JAR consumers and root/body projection qualification. Downstream loader/CLI adoption remains consumer-owned.
  See [bounded raw data](docs/user/Structured-Input.md#bounded-raw-data)
  ([#1132](https://github.com/klum-dsl/klum-ast/issues/1132)).

- Admit an explicitly marked, Schema-authored `int`/`Integer` and `String` operation pair under one Struct name, with
  exact numeric conversion and matching int32/String JSON Schema alternatives. Supported parameter constraints, prose,
  examples and policies stay arm-local; ignored helpers stay outside the family. Independent Java/static/dynamic Groovy
  3/4/5 JAR consumers, pre-change single-route binaries and bounded Groovy 4/5 JPMS checks qualify the contract. Rebuild
  the participating hierarchy with matched artifacts; ScHelm adoption remains consumer-owned. See
  [Integer/String alternatives](docs/user/Structured-Input.md#integerstring-alternatives)
  ([#1129](https://github.com/klum-dsl/klum-ast/issues/1129)).

## Fixes

- Keep inherited override diagnostics stable in generated [JSON Schemas](docs/user/Json-Schema.md#supported-input-and-limits)
  when a byte-identical dependency JAR moves. Root and Builder-body schemas retain the declaration and rejection reason
  ([#1207](https://github.com/klum-dsl/klum-ast/issues/1207)).

- Honor `@Struct.Ignore` when a child Builder operation overrides an inherited String field through default
  arguments. Struct rejects the input and both JSON Schema projections omit it. Recompile affected child Schemas
  ([#1206](https://github.com/klum-dsl/klum-ast/issues/1206)).

- Route inherited explicit Map assignment strategies to the child's ordinary setter when Groovy supplies its
  one-argument form from a trailing default argument. Recompile affected child Schemas
  ([#1205](https://github.com/klum-dsl/klum-ast/issues/1205)).

- Update the optional [Jackson 2 adapter](docs/user/Jackson-Integration.md#jackson-version) to Jackson Databind 2.23.0 by default.

- Select the published Spock 2.4 Groovy 5.0 artifact for explicitly configured Groovy 5.1 patch versions. KlumAST's
  Groovy 5 compatibility lane continues to cover Groovy 5.0. See [Gradle plugin guidance](docs/user/Gradle-Plugins.md#comblackbuildconventiongroovy)
  ([#1110](https://github.com/klum-dsl/klum-ast/issues/1110)).
- Copy nested JDK immutable value-factory and legacy empty/singleton List, Map and Set values without constructing their
  private runtime implementations. Preserve encounter order, nested-value isolation and exact TreeMap/TreeSet comparators.
  See [copy boundaries](docs/user/Copy-Strategies.md#nested-standard-value-containers)
  ([#1117](https://github.com/klum-dsl/klum-ast/issues/1117)).

## Release tooling

- After RC/final publication, REL-1 runs the first bounded, credential-free Portal and Maven Central
  [availability proof](RELEASING.md#hosted-public-availability-proof). The publication receipt and local command
  support controlled read-only recovery. Manual tag/release creation follows successful proof, then independent
  REL-2 and consumer qualification.
- Allow an explicitly approved [direct patch final](RELEASING.md#direct-patch-finals) for an exact version
  and source SHA on its matching maintenance line when no RC has already been published or rejected.

## Documentation

- Activate the Season 4.3 KlumAST artwork on the repository README and documentation landing page.
- Document existing Jackson in-memory effective-value projection, with executable examples of a named reconstruction
  subset and its limits. Caller mapper policy, explicit validation and asymmetric export remain unchanged; no general
  Model/Struct inverse or new API is introduced. See [Jackson integration](docs/user/Jackson-Integration.md#in-memory-effective-value-projection)
  ([#1113](https://github.com/klum-dsl/klum-ast/issues/1113)).
- Compare Model authoring with KlumAST's Groovy closure DSL and Sundrio/Lombok fluent Java APIs, with deep-object examples,
  script composition, diagnostic context, the Groovy dependency tradeoff, and supporting validation/YAML/Pkl context.
  See [related approaches](docs/user/Related-Approaches.md)
  ([#1108](https://github.com/klum-dsl/klum-ast/issues/1108)).

# 4.2.2 (2026-12-11)

- Update AnnoDocimal to 1.0.2 to preserve literal dollar signs and exact parameter names in projected Javadoc
  ([AnnoDocimal #103](https://github.com/blackbuild/anno-docimal/issues/103)).
- Update the optional `klum-ast-jackson` adapter default to Jackson Databind 2.21.9 (Jackson 2.21 LTS).
  See [Jackson version setup](docs/user/Jackson-Integration.md#jackson-version).
- Include the project’s MIT license at `META-INF/LICENSE` in published main, sources, Javadoc, and test-fixtures JARs
  ([#1170](https://github.com/klum-dsl/klum-ast/issues/1170)).
- Repair Groovy 4/5 named-module Builder property assignment, including inherited writes in `@Builder.Method`, and direct
  generated Builder scalar/List/Map converter calls. Generated calls link through the existing exported generated-runtime
  base while retaining runtime normalization, mutation guards and converter argument handling. Recompile affected Schema
  artifacts with matching patched compiler/runtime versions; replacing the runtime alone does not repair older generated
  bytecode. See [migration guidance](docs/user/Migration.md#named-module-helper-repair)
  ([#1137](https://github.com/klum-dsl/klum-ast/issues/1137)).
- Emit projected custom Factory methods in a deterministic order so repeated compilations of the same Schema with the
  same toolchain produce identical Factory class files ([#1124](https://github.com/klum-dsl/klum-ast/issues/1124)).

# 4.2.1 (2026-11-20)

- [Generated JSON Schema](https://github.com/klum-dsl/klum-ast/blob/874ccf53a0c648a98e0d8def99e8ac802101fdc6/docs/user/Json-Schema.md)
  uses the selected Schema class's embedded Javadoc for the root description, replacing generic validation caveats.
  If the class has no retained documentation, the root description is omitted
  ([#1093](https://github.com/klum-dsl/klum-ast/issues/1093), [PR #1094](https://github.com/klum-dsl/klum-ast/pull/1094)).
- The [Model Phases guide](https://github.com/klum-dsl/klum-ast/blob/874ccf53a0c648a98e0d8def99e8ac802101fdc6/docs/user/Model-Phases.md)
  shows Model authors what happens from Builder configuration through completion. A dedicated Lifecycle Participants
  reference covers extension authoring
  ([#1095](https://github.com/klum-dsl/klum-ast/issues/1095), [PR #1096](https://github.com/klum-dsl/klum-ast/pull/1096)).
- The [4.2 upgrade checklist](https://github.com/klum-dsl/klum-ast/blob/874ccf53a0c648a98e0d8def99e8ac802101fdc6/docs/user/Migration.md#to-42)
  walks through recompilation, JSON Schema regeneration, optional IDE source mirror refresh, and representative Model
  tests. The migration guide explains why each item in a supported keyed sequence supplies its own construction key
  ([#1097](https://github.com/klum-dsl/klum-ast/issues/1097), [PR #1100](https://github.com/klum-dsl/klum-ast/pull/1100)).
- The [ownership guide](https://github.com/klum-dsl/klum-ast/blob/874ccf53a0c648a98e0d8def99e8ac802101fdc6/docs/user/Basics.md#ownership-and-owner)
  explains `@Owner`, `LINK`, and when `OPTIONAL_LINK` owns a child or references an existing target. The
  [construction-key guide](https://github.com/klum-dsl/klum-ast/blob/874ccf53a0c648a98e0d8def99e8ac802101fdc6/docs/user/Structured-Input.md#construction-keys)
  identifies where Structured Input supplies keys, including within sequence items and through outer Map entries
  ([#1098](https://github.com/klum-dsl/klum-ast/issues/1098), [PR #1102](https://github.com/klum-dsl/klum-ast/pull/1102)).
- The [illustrated Structured Input guide](https://github.com/klum-dsl/klum-ast/blob/874ccf53a0c648a98e0d8def99e8ac802101fdc6/docs/user/Structured-Input.md#from-authoring-to-a-completed-model)
  follows a keyed Service from authoring to a completed Model. It shows how optional external JSON Schema checks and
  the validation that runs during `FromStruct` can produce different results
  ([#1099](https://github.com/klum-dsl/klum-ast/issues/1099), [PR #1103](https://github.com/klum-dsl/klum-ast/pull/1103)).

# 4.2.0 (2026-11-17)

## Structured Import

- Construct Models from caller-parsed mappings containing Lists and scalars through generated `Create.FromStruct` factories,
  configure active Builders with `applyStruct`, and define reusable keyless Templates with `Create.Template.FromStruct`.
  Root factories also accept a trailing Builder closure for caller context and overrides before one normal lifecycle
  completion. Parsing YAML/JSON remains caller-owned; managed Jackson import is a separate path.
  See [Structured Input](docs/user/Structured-Input.md) and [Templates](docs/user/Templates.md#structured-input-templates)
  ([#932](https://github.com/klum-dsl/klum-ast/issues/932), [#953](https://github.com/klum-dsl/klum-ast/issues/953),
  [#1038](https://github.com/klum-dsl/klum-ast/issues/1038)).
- Support nested concrete owned children, keyed roots and children, owned child sequences, literal String-keyed Maps,
  native scalar/enum derived-key Maps, and explicit alternatives for the abstract keyed owned Map family, including
  separately compiled Schema dependencies. Selected String converters cover scalars and supported List/Set/Map values;
  CharSequence routes cover scalars and List/Map values. Authored operations accept one admitted payload or an empty
  mapping for a zero-argument command.
  `@Struct.Operation` resolves eligible String-operation selection. These are bounded input forms, not general Groovy
  grammar parity. See [supported forms and boundaries](docs/user/Structured-Input.md#groovy-forms-without-a-struct-equivalent)
  ([#952](https://github.com/klum-dsl/klum-ast/issues/952), [#954](https://github.com/klum-dsl/klum-ast/issues/954),
  [#957](https://github.com/klum-dsl/klum-ast/issues/957), [#1026](https://github.com/klum-dsl/klum-ast/issues/1026),
  [#1028](https://github.com/klum-dsl/klum-ast/issues/1028), [#1030](https://github.com/klum-dsl/klum-ast/issues/1030)).
- Share external naming and exclusion with JSON Schema through `@Struct.Name`, `@Struct.Ignore`, and type-level
  `@Struct.Naming` profiles, including KEBAB_CASE. Construction keys retain their position-specific authority.
  Input operations execute in supplied iteration order; a later failure preserves earlier effects on an active Builder,
  while a failed root factory returns no Model. See [naming](docs/user/Structured-Input.md#literal-names-and-exclusion)
  and [ordered failures](docs/user/Migration.md#ordered-structured-input-failures).
- Use `@Struct.Name` on an enum constant to replace its declared name in Structured Input and generated JSON Schema.
  Unannotated constants retain their declared names. See [enum value names](docs/user/Structured-Input.md#enum-value-names)
  ([#1064](https://github.com/klum-dsl/klum-ast/issues/1064)).

## JSON Schema Support

- Generate Draft 2020-12 JSON Schema from compiled public Builder contracts with the opt-in Schema-plugin task
  `generateKlumJsonSchema`. Explicit root selection supports both self-contained documents and caller-pre-keyed
  Builder bodies. Generation follows the admitted Struct shapes, names and construction-key positions, including binary
  dependencies, without initializing or executing Schema code. See [JSON Schema generation](docs/user/Json-Schema.md)
  ([#529](https://github.com/klum-dsl/klum-ast/issues/529), [#953](https://github.com/klum-dsl/klum-ast/issues/953)).
- Document the complete Groovy-to-YAML adoption journey, including caller-owned parsing, the self-contained versus
  caller-pre-keyed root choice, matching `rootTypes` / `bodyRootTypes` artifacts, and consumer-owned editor association.
  See [YAML adoption](docs/user/Structured-Input.md#adopt-yaml-for-a-schema)
  ([#1083](https://github.com/klum-dsl/klum-ast/issues/1083)).
- Project supported Jakarta numeric bounds, pragmatic `@NotBlank`, conservative String Pattern assertions and first-level AND compositions,
  including constraints on qualified String-converter parameters. `@Struct.ConstraintProjection` selects assertion,
  description-only or omitted constraint output; unsupported forms remain descriptive where policy permits. Add
  documentary String examples, constraint descriptions and advisory deprecation without changing runtime validation or defaults.
  See [constraint projection](docs/user/Json-Schema.md#field-constraint-projection),
  [non-blank Strings](docs/user/Json-Schema.md#non-blank-string-constraints) and
  [converter parameters](docs/user/Json-Schema.md#compiled-converter-parameters)
  ([#959](https://github.com/klum-dsl/klum-ast/issues/959), [#981](https://github.com/klum-dsl/klum-ast/issues/981),
  [#1074](https://github.com/klum-dsl/klum-ast/issues/1074)).
- Use authored field documentation for generated property descriptions. Keep deprecation advice and runtime-only
  constraints concise and separate from JSON Schema assertions. Render retained constraints as annotation lines with commas
  on every line except the last, omit empty parentheses, order composing provenance as inner via outer, and suppress only
  the duplicate default `@Validate()` lowered from default `@Required`
  ([#1063](https://github.com/klum-dsl/klum-ast/issues/1063),
  [#1075](https://github.com/klum-dsl/klum-ast/issues/1075)).
- Declare raw-input field presence with `@Struct.Required`, directly or through transitive domain annotations,
  including inherited and renamed fields. JSON Schema `required` means presence, not non-nullness or runtime
  `@Required`/Jakarta validation. Import, defaults and lifecycle behavior are unchanged. Editors and explicitly invoked
  validators consume the generated schema; `FromStruct` and `applyStruct` do not validate against it automatically.
  See [raw-input presence](docs/user/Json-Schema.md#raw-input-field-presence) and the
  [Groovy/YAML adoption recipe](docs/user/Structured-Input.md#adopt-yaml-for-a-schema)
  ([#1055](https://github.com/klum-dsl/klum-ast/issues/1055), [#1053](https://github.com/klum-dsl/klum-ast/issues/1053),
  [#1015](https://github.com/klum-dsl/klum-ast/issues/1015)).

## Other improvements and fixes

- Suppress the spurious validation-closure compiler warning for `@Optional` and explicit
  `@Validate(Validate.Ignore)` and `@Validate(Validate.GroovyTruth)` declarations
  ([#1087](https://github.com/klum-dsl/klum-ast/issues/1087)).
- Add caller Builder closure overlays to ordinary-root compiled `DelegatingScript` and classpath recipe factories:
  recipe, then overlay, then one normal lifecycle completion, preserving completed external LINK identity.
  See [root recipe overlays](docs/user/Convenience-Factories.md#compiled-root-recipe-overlays)
  ([#829](https://github.com/klum-dsl/klum-ast/issues/829)).
- Record the emitting compiler version on transformed Schemas through runtime-retained `GeneratedSchema` metadata.
  Existing unmarked binaries remain usable; this adds no minimum-runtime check or compatibility enforcement.
  See [Schema Compiler Provenance](docs/user/Schema-Provenance.md)
  ([#896](https://github.com/klum-dsl/klum-ast/issues/896)).
- Improve Map-copy diagnostics with Schema/key and relative input-member context, and allow `copyFrom(Map)` to configure
  construction-only Builder fields. Reject Schema-authored effective `copyFrom(Object)` signatures that shadow framework
  lifecycle guards; distinct overloads remain allowed, and already compiled conflicting binaries retain their behavior.
  See [copy strategies](docs/user/Copy-Strategies.md) and
  [reserved-signature migration](docs/user/Migration.md#reserved-builder-copy-signature)
  ([#992](https://github.com/klum-dsl/klum-ast/issues/992), [#989](https://github.com/klum-dsl/klum-ast/issues/989),
  [#1011](https://github.com/klum-dsl/klum-ast/issues/1011)).

## Migration

Use the [4.2 upgrade checklist](docs/user/Migration.md#to-42) for matched recompilation, JSON Schema regeneration,
optional IDE source-mirror refresh and representative Model tests. It links to the migration details for changed
generated signatures and reserved Builder operations.


# 4.1.0 (2026-10-20)

- Support general abstract `@Builder.Method` operations with compiler-enforced concrete subtype implementations,
  including inherited setters backed by subtype storage/defaults. Abstract-parent field Templates remain supported;
  invoking an unrealized abstract Builder operation during Template definition reports that an implementing concrete
  subtype is required. Builder-only methods remain absent from completed and Template Models. See
  [inheritance](docs/user/Inheritance.md#abstract-builder-operations)
  ([#925](https://github.com/klum-dsl/klum-ast/issues/925)).

- Restored compilation of `@Overwrite` declarations that configure only `missing`, including meta-annotations;
  declarations with no configured strategy remain invalid
  ([#921](https://github.com/klum-dsl/klum-ast/issues/921)).

- Expanded [Layer 3 guidance](docs/user/Layer3.md) with additive Schema evolution behind an unchanged Domain API and
  local versus shared strategy relationships. Added [compiled-Model testing](docs/user/Testing-Models-and-Schemas.md#test-a-separately-compiled-model)
  through classpath descriptors and a [Gradle topology checklist](docs/user/Gradle-Plugins.md#layer-3-topology-checklist).

- Scalar `FieldType.LINK` copying with default or explicit `Single.MERGE` now selects a non-null ordinary completed
  donor by identity when the receiver already holds a completed target. Null donors preserve the receiver; neither
  referent is recursively configured or has lifecycle/validation replayed. Owned scalar merges and other strategies
  retain their behavior. See [copy strategies](docs/user/Copy-Strategies.md#merge)
  ([#917](https://github.com/klum-dsl/klum-ast/issues/917)).

- Class-selected relationship creators now return the declared polymorphic Builder instead of the `defaultImpl`
  Builder, avoiding sibling-subtype cast failures for OPTIONAL_LINK, owned, keyed, Collection, and Map creation.
  Implicit default creation, Templates, completed targets, and existing-child guards retain their behavior.
  Recompile affected Schemas and clients using the generated Class-selected signatures; see
  [migration guidance](docs/user/Migration.md#explicit-subtype-creation-with-defaultimpl)
  ([#913](https://github.com/klum-dsl/klum-ast/issues/913)).

- Reject primitive `boolean` Schema fields annotated with direct or propagated `@Required`, with a diagnostic
  naming the field and recommending boxed `Boolean`. Required `Boolean` still accepts `false`
  ([#899](https://github.com/klum-dsl/klum-ast/issues/899)).

- Release tooling: require exact-SHA ordinary CI and a trusted SonarCloud App check before pending
  documentation and release approval, then repeat the checks immediately before publication.
  Missing, changed or unavailable GitHub evidence rejects publication without repeating the CI matrix.
  Protected signing, staging, Maven upload and Plugin Portal operations now require successful local
  authorization, version, documentation and verification dependencies even for direct, reordered,
  parallel or `--continue` requests. Unsigned Maven Local and file-repository development remain usable
  ([#903](https://github.com/klum-dsl/klum-ast/issues/903)).

- Added default-only `@PropagateAnnotation` composition on DSL Schema classes, fields and methods,
  with one-hop, target/default-member and duplicate checks and normal Required/AutoCreate/Query/Cluster
  behavior. Repeated requests and genuine applied-domain containers are qualified across source and
  compiled Java/Groovy libraries; duplicate diagnostics identify both occurrences, and container/default
  use locations survive projection and Required/Optional lowering. Collector selections are rejected;
  early collector rewriting remains unsupported. Domain values are retained without forwarding. Uses the neutral KlumCast contributor seam
  and aligned public `0.5.0` artifacts from Central. Recompile consuming Schemas after changing
  requests and remove newly duplicated explicit annotations. Direct-annotation parity is qualified for
  abstract/source/binary inheritance, public Builder/Factory and cluster signatures, Java/static Groovy
  consumers, source mirrors, Required/Optional lowering and AutoCreate lifecycle ordering. Separate-artifact
  qualification covers foreign local transforms, compiler-free runtime consumers, changed-request
  recompilation and Groovy 4/5 named modules. Practical domain-default/relationship examples and
  [migration guidance](docs/user/Migration.md#composing-domain-annotations) distinguish optional defaults
  and customized direct creation. Editor alias recognition remains unqualified.
  See [annotation propagation](docs/user/Annotation-Propagation.md)
  ([#890](https://github.com/klum-dsl/klum-ast/issues/890)).

- The Groovy convention plugin now applies the selected Groovy BOM to production implementation/runtime dependencies,
  so versionless auxiliary modules such as `groovy-yaml` resolve without a manual BOM declaration. Groovy core remains
  compile-only unless a runtime dependency requires it. Groovy 3/4/5 and inherited root selections are covered
  ([#886](https://github.com/klum-dsl/klum-ast/issues/886)).

- Namespaced the pre-release lifecycle-participant API under `LifecycleParticipant`: `Creator`, `Mutator`,
  `CreationHandler`, `MutationHandler`, `InvocationContext`, and `MutationContext`. The six former top-level
  types are removed without aliases; recompile annotation/handler libraries and Schemas together. Runtime behavior
  is unchanged. See [migration guidance](docs/user/Migration.md#external-lifecycle-participants)
  ([#883](https://github.com/klum-dsl/klum-ast/issues/883)).

- Added annotation-driven external lifecycle creators and mutators on direct DSL relationship fields in AutoCreate,
  AutoLink, Default and PostTree, with creation before mutation, checked assignment, exact annotation typing and
  fresh public no-arg handlers. Repeated mutations within one domain annotation retain declaration/container order;
  mixed singular/container declarations and distinct annotations have unspecified relative order. Schema-type
  mutation uses singular lookup and Java inheritance semantics. Sealed mutators select FAIL (default) or SKIP.
  Java and dynamic/static Groovy 3/4/5 consumers, Groovy 4/5 named modules, existing validation and bounded
  Template/import/serialization routes are qualified. Collection/Map field participation is rejected for this release;
  HANDLE and a Closure helper have no public API. Late-created children do not replay earlier phases.
  See [participant guidance](docs/user/Lifecycle-Participants.md) and
  [final acceptance](docs/implementation/issue-867-lp8-evidence.md)
  ([#867](https://github.com/klum-dsl/klum-ast/issues/867)).

- Added `KlumBuilderSupport<T>.getModelType(): Class<T>` for the concrete represented Model subtype, including
  erased/base-typed Builders and sealed completed-LINK wrappers. Immutable type metadata remains readable before
  OWNER and after completion or abort, independently of ownership queries and mutation eligibility
  ([#868](https://github.com/klum-dsl/klum-ast/issues/868)).

- Added read-only owning Schema declaration queries through `KlumBuilderSupport.of(builder).getStructure()`
  and completed `KlumObjectSupport` Structure. Both expose immutable `KlumSchemaRelationship` and typed Optional
  annotation queries independent of Owner values. Each Builder request requires its current active session and a phase
  after OWNER(15), including normal sealed receivers and completed LINK wrappers. Consumer-owned AUTO_LINK policy can
  select an existing completed target by identity; framework LinkTo selection is unchanged. Null completed Object
  receivers now throw `NullPointerException`. Accepted Template-definition declarations are retained internally, with
  fresh recipient capture for single-field copy/application and normal managed imports. Same-version Java serialization
  preserves declarations and graph/recipe identity; historical streams are not promised and serialized Templates should
  be regenerated on upgrade. Public Template rejection remains intact. Java 17 and static/dynamic Groovy 3/4/5
  artifact consumers and Groovy 4/5 JPMS consumers are qualified without new module exports or broad opens.
  Copy qualification preserves existing aliases and returns empty metadata when no authoritative claim exists, even
  for unique container placements. Empty metadata can describe a root or valid unavailable ownership; consumer AUTO_LINK
  examples handle absence explicitly. Normal OPTIONAL_LINK aggregation and existing recipe-copy materialization remain
  distinct and unchanged ([#856](https://github.com/klum-dsl/klum-ast/issues/856)).

- Sealed Builders now reject framework collection/Map additions and child, converter, producer, Template, and script
  factory operations before value normalization, child lookup/allocation, callbacks, or attachment. This also covers empty
  bulk inputs and completed-Model `LINK` wrappers; active construction and wrapper reads retain their behavior
  ([#855](https://github.com/klum-dsl/klum-ast/issues/855)).

- Added an opinionated [Schema Style Guide](docs/user/Schema-Style-Guide.md), reachable from onboarding and navigation,
  with a cohesive example of designing the Model DSL and Schema together, immutable domain values with convenient
  converters, clear relationships, nearby constraints, small derived queries, and semantic documentation. Design
  guidance links to the detailed framework contracts
  ([#838](https://github.com/klum-dsl/klum-ast/issues/838)).

- Nested Schema types colliding with generated Builder, factory, Template adapter, collection/Cluster factory, or
  converter closure implementations now receive a source-positioned rename diagnostic before Groovy's duplicate-class
  error. Only exact names of types actually generated by that Schema are reserved; unrelated underscore-prefixed helpers
  remain legal. Conflicts between generated implementations retain compiler rejection without a source-declaration rename
  diagnostic ([#837](https://github.com/klum-dsl/klum-ast/issues/837)).

- Dynamic Groovy `Child.Template` now selects the generated child scope below abstract DSL superclasses. The hidden
  abstract Template implementation has a distinct name, avoiding Groovy's nested-class/property collision while keeping
  generated public `Create`/`Template` contracts and ordinary user-defined static inheritance intact. Recompile affected
  Schemas and regenerate serialized abstract Templates from source recipes. User nested types colliding with the hidden
  implementation now receive an actionable rename diagnostic at their declaration
  ([#835](https://github.com/klum-dsl/klum-ast/issues/835)).

- Added `Create.Template.FromClasspath()` and its `ClassLoader` overload using the existing classpath marker convention
  and diagnostics. Delegating scripts create replayable Templates directly; ordinary scripts may return an existing
  Template or a Model that is copied into a value-only Template snapshot after its normal lifecycle. Already-executed
  deferred actions are not retained for replay ([#833](https://github.com/klum-dsl/klum-ast/issues/833)).

- Terminal dynamic Builder-closure and `DelegatingScript` typos now identify the public generated Builder or collection
  factory contract and suggest its actual operations consistently across Groovy 3, 4, and 5. The error remains catchable
  as `MissingMethodException`; successful dynamic fallbacks, user-code failures, and named-map diagnostics retain their
  behavior ([#205](https://github.com/klum-dsl/klum-ast/issues/205)).

- Custom Groovy `@EqualsAndHashCode` now warns when generated equality/hash code selects owner, transient, or `$`
  implementation fields. Explicit `includes` and handwritten equality remain silent; annotation configuration and
  equality semantics are unchanged ([#240](https://github.com/klum-dsl/klum-ast/issues/240)).

- Compilation now rejects same-named user-declared instance fields/properties across a DSL inheritance hierarchy,
  including owners, defaults, and construction-only Builder state. The diagnostic identifies both declarations and
  points at the descendant declaration. Static field shadowing, method/getter overrides, abstract-getter implementations,
  Java ancestor fields, and implementation fields excluded from Builder storage remain legal. Generation markers and
  synthetic flags do not exempt competing DSL storage ([#371](https://github.com/klum-dsl/klum-ast/issues/371)).

- Added a Tips and Tricks guide for explicitly named Builder relationship helpers using existing `@Builder.Method`,
  `@Builder.Input`, and `copyFrom` behavior. The executable example seeds a fresh owned subtype without changing an
  existing domain converter. Explicit Schema-owned helpers are the supported practical route in 4.1; automatic seeded
  relationship overloads (ADR 0024, SEED-0 through SEED-3) are deferred beyond this release
  ([#342](https://github.com/klum-dsl/klum-ast/issues/342)).

- Added opt-in, Schema-owned portable IntelliJ GDSL metadata for regular non-nested `DelegatingScript` recipes with
  intentional `.groovy` filename suffixes. Source authoring uses refreshed public Builder mirrors; binary Models
  explicitly select a separate same-Schema-version metadata variant, with an exact classifier fallback for POM-only
  repositories. One editor-only root refresh validates managed mappings, rejects suffix/version conflicts, and retires
  stale contributions. Native IntelliJ IDEA Ultimate 2026.2.3 completion, Builder navigation, and Parameter Info are
  qualified; runtime receivers and generated APIs retain their behavior. Nested Model mirror/publication limitations
  remain separate in [#826](https://github.com/klum-dsl/klum-ast/issues/826)
  ([#805](https://github.com/klum-dsl/klum-ast/issues/805)).

- Added `@RelationshipConstraint` for domain-defined constraints on owned, `LINK`, and `OPTIONAL_LINK` DSL relationship fields,
  including collection and map entries. Typed callbacks inspect completed values during validation; failures belong to
  the source field, while linked targets retain their lifecycle and stored results. Separate `@DefaultValues` and
  constraint annotations can decorate one field, and compiled Schema annotations expose bounds through reflection.
  Class and scalar constraints and a combined defaults/constraints annotation remain outside this 4.1 field contract
  ([#799](https://github.com/klum-dsl/klum-ast/issues/799)).

- Dynamic Model and Grape scripts now receive a Klum-specific `KlumModelException` when a named-map key has no matching
  one-argument Builder operation. The diagnostic names the key and target Model, retains the original
  `MissingMethodException` as its cause, and preserves normal dispatch and partial application before the failing entry
  ([#794](https://github.com/klum-dsl/klum-ast/issues/794), related to
  [#487](https://github.com/klum-dsl/klum-ast/issues/487)).

- Added native Groovy named-parameter metadata for plain literal maps passed to generated `Create.With` and fixed-target
  single, collection, map, and Cluster relationship creators. Static Groovy 3, 4, and 5 consumers now receive key and
  value checks derived from the complete public Builder hierarchy, including inherited operations, method-first
  overrides, `setX`, relationship adders, converters, `copyFrom`, and explicit one-argument `@Builder.Method`s. Ambiguous
  overloads fall back to a safe common type; runtime dispatch, lifecycle, ownership, materialization, Java APIs, and
  map-variable, Template, polymorphic, custom-Factory, and import paths are unchanged. Computed-key and spread-map
  expressions are explicitly unsupported static forms on the newly annotated calls
  ([#792](https://github.com/klum-dsl/klum-ast/issues/792)).

- Added the canonical `com.blackbuild.klum.ast.Builder` schema-vocabulary namespace and its first self-contained category,
  `@Builder.Method`, for methods that exist only on generated Builders. Deprecated `@Mutator` remains source-compatible
  and is promoted to `@Builder.Method` during compilation, so validation, movement, field retargeting, public
  `Foo_DSL.Builder`, IDE mirrors, and emitted runtime annotations use one canonical path; migrate by changing only the
  annotation spelling. The companion input, result, query, and narrowing capabilities are delivered in the same explicit
  4.1 contract
  ([#689](https://github.com/klum-dsl/klum-ast/issues/689)).

- Added `@Builder.Input` and `@Builder.Result` as explicit, position-level opt-ins for shared Model/Builder helpers. Marked
  DSL Object, Collection, and Map positions project to exact generated public Builder types while Model methods retain
  their completed-state signatures; selected Builder methods are retargeted directly. Unsupported generic shapes,
  collapsed overloads, and unavailable precompiled twins fail deterministically, while existing Construction-session,
  sealing, attachment, and ownership boundaries remain unchanged
  ([#650](https://github.com/klum-dsl/klum-ast/issues/650)).

- Added `@Builder.Query` as an explicit opt-in for projecting a side-effect-free Model query onto the generated public
  Builder contract. The original method remains on completed Models; Builder calls read current construction state.
  KlumAST rejects mutation, construction-only state, DSL Object/Builder-bearing results, and unavailable precompiled
  projections, while unannotated Model methods remain absent from Builder and IDE-mirror surfaces
  ([#651](https://github.com/klum-dsl/klum-ast/issues/651)).

- Added `isModelOrBuilder`, `isBuilder`, and `narrowBuilder` to generated `Foo.Create` factory tokens. Lifecycle code can test
  ordinary Model-hierarchy identity in either state and narrow a matching Builder to its exact public generated contract
  without exposing implementation types or changing identity, ownership, sealing, or Construction-session state
  ([#648](https://github.com/klum-dsl/klum-ast/issues/648)).

- Reconciled the complete explicit Builder-capability contract across direct and inherited Schemas, emitted public
  descriptors, Java and static-Groovy consumers, and AnnoDocimal mirrors. The 4.1 surface remains the four explicit
  `Builder` annotations plus factory-token narrowing; selector-interface grouping is deferred to untargeted
  [#783](https://github.com/klum-dsl/klum-ast/issues/783) without reserving another public type
  ([#689](https://github.com/klum-dsl/klum-ast/issues/689)).

- Added field-local `withTemplates(Iterable) { ... }` operations to generated collection factories. Each marked Template
  becomes exactly one fresh owned child in call order, and the trailing child-Builder closure configures every child once
  after recipe replay. The operation installs no scoped Template state; map relationships retain their existing key
  derivation and duplicate behavior, while `LINK` collections expose no such operation
  ([#135](https://github.com/klum-dsl/klum-ast/issues/135)).
- Added a copyable 4.0.1 direct-schema `start-klum-project` skill with a frozen tagged authority record, a one-module public-coordinate adopter mission, and links from setup and Schema-testing guidance. The separate Catwalk consumer baseline and broader onboarding journeys remain under their own work ([#469](https://github.com/klum-dsl/klum-ast/issues/469)).

- Added the published `klum-ast-test-support` artifact with its small public `TemplateScope` lifetime API for
  materialized Template setup in Schema and Model tests. A new Testing Models and Schemas guide covers focused completed-model and
  validation assertions, the public Spock lifecycle pattern, and its boundary with target integration/acceptance tests
  ([#658](https://github.com/klum-dsl/klum-ast/issues/658), [#758](https://github.com/klum-dsl/klum-ast/issues/758)).

- Added an accessible Builder-first relationship visual to the Basics guide, with cross-links from Static Models and
  Model Phases. It distinguishes owned composition, framework-managed `@Owner` backlinks, and non-owning `LINK` side
  connections, including the Owner-before-materialization timing boundary ([#727](https://github.com/klum-dsl/klum-ast/issues/727)).

- Added `@Cluster(fixedKeys = true)` for direct keyed DSL Object relationships. A Cluster-selected Schema member now
  derives its child key from its field name and exposes no key-taking Builder creator, equivalent to
  `@Field(key = Field.FieldName)` without per-field annotations. Selected unkeyed fields, collections/maps, and explicit
  field-key configuration fail at Schema compilation; unselected fields and runtime lifecycle/composition behavior are
  unchanged ([#356](https://github.com/klum-dsl/klum-ast/issues/356)).

- Added repeatable `@OwnerProvidedDefaults` for an owned DSL Object to inherit absent contract properties from exactly one
  compatible owner. KlumAST validates the JavaBean contract and donor/configuration types at Schema compilation, then
  applies a fixed value-only policy first inside the Default phase: configured values remain authoritative, owned DSL
  values become fresh recipient composition, completed `LINK` values retain identity, and a missing runtime donor records
  a non-fatal warning. Unannotated Schemas and generated APIs are unchanged; generic mixins remain separate
  ([#494](https://github.com/klum-dsl/klum-ast/issues/494)).

- Added a version-pinned `@Grab` workflow for trusted standalone Model scripts backed by a separately compiled and
  published Schema, including controlled-cache, internal Maven repository, and intentionally disconnected operation
  guidance. An isolated-process documentary test starts with only Groovy and Ivy, then resolves a temporary published
  Schema, its KlumAST runtime closure, and a transitive fixture dependency across Groovy 3, 4, and 5; a companion test locks
  the Schema plugin's published BOM/runtime metadata contract. Target Schema publication, cache-transfer, and network-policy
  verification remains an explicit deployment-owner responsibility
  ([#552](https://github.com/klum-dsl/klum-ast/issues/552)).

## Bugfixes

- Explicit `@LinkTo(provider = { ... }, field = "...")` now reads configured Builder storage during AUTO_LINK,
  retaining getter fallback for properties without storage. Sealed wrappers around completed `LINK` models read the
  completed domain value consistently during construction, including explicit `@LinkTo` fields, configuration closures,
  custom Builder methods, and lifecycle property reads; ordinary completed-model and other providers retain property
  access. Dynamic wrapper reads also support getter-only Model properties when no existing Builder property owns the
  name; Builder infrastructure and the statically known Builder contract are preserved. Existing sealed mutation
  guards, Owner paths, relationship identity, and materialization timing remain unchanged
  ([#841](https://github.com/klum-dsl/klum-ast/issues/841)).

- Declarative `@LinkTo` relationships now accept compatible completed DSL Models returned through sealed `LINK`
  providers as well as active Builders. Unrelated targets remain rejected with diagnostics naming the declared Schema
  field type; existing ownership and materialization behavior is preserved ([#853](https://github.com/klum-dsl/klum-ast/issues/853)).

- Ambiguous explicit-null direct relationship values in named maps now report an actionable `KlumModelException` with
  the Model, Builder operation/key, and construction path, retaining the original `MethodSelectionException` as direct
  cause. Custom MetaClass dispatch and handler exceptions remain unchanged. Omit the key to preserve configuration,
  or use an explicitly typed setter inside a Builder closure to deliberately clear a relationship
  ([#846](https://github.com/klum-dsl/klum-ast/issues/846)).

- Statically checked custom typed factories can forward `@DelegatesToBuilder` closures directly to `With`. Source and
  generated Factory contracts now agree on the public Builder delegate and `DELEGATE_ONLY` strategy, while custom
  delegate subtypes and method return types remain intact. Existing uncast `super.With` and explicitly cast forwarding
  remain valid under both `@TypeChecked` and `@CompileStatic`
  ([#842](https://github.com/klum-dsl/klum-ast/issues/842)).

- `@Cluster` properties and getters declared by `@DSL` interfaces now fail during Schema compilation with guidance to use
  an abstract DSL base class. Supported class and abstract-class Cluster projections are unchanged; first-class interface
  projection remains future work ([#786](https://github.com/klum-dsl/klum-ast/issues/786)).

- Qualified [AnnoDocimal 1.0.1](https://github.com/blackbuild/anno-docimal/releases/tag/v1.0.1) for Schema projects.
  Its default Javadoc-stub task now resolves public nested types from the compile classpath, and source projection plus
  Javadoc generation retain semantic block tags after legacy unmatched paragraphs. IDEA-only source mirrors remain outside
  compilation and publication inputs ([#772](https://github.com/klum-dsl/klum-ast/issues/772)).

## Documentation only

- Linked the optional Catwalk Podinfo Helm target-contract showcase from Target Contract Modeling and Gradle onboarding. KlumAST retains the product-owned guide and fixture; Catwalk supplies independent consumer evidence without becoming a release gate ([#469](https://github.com/klum-dsl/klum-ast/issues/469)).

- Linked the optional, immutable public 4.0.1 smart-home Layer 3 showcase from direct-schema onboarding and the model guides. KlumAST remains the authority for setup and concepts; Catwalk supplies the executable four-role consumer journey ([#469](https://github.com/klum-dsl/klum-ast/issues/469)).

- Defined Layer 3 crisply as the abstract Domain API–concrete Schema–Model pattern whose unique KlumAST feature is a
  `@Cluster` projection. The environment example now demonstrates generic and Schema-specific consumers, bounded and
  fixed-key Cluster construction, and distinguishes general automatic creation/linking from Layer 3 behavior
  ([#454](https://github.com/klum-dsl/klum-ast/issues/454)).

# 4.0.0 The Makeover - 2026-08-20

This is a breaking release. See the [Builder-first construction migration](docs/user/Builder-First-Migration.md) for required client and extension changes.

## Documentation infrastructure

- Clarified when to choose `@Required`, a field `@Validate` closure, or an `@Validate` method for a validation rule.
- Made the initial Schema onboarding examples directly copyable by showing the canonical `com.blackbuild.klum.ast`
  imports for `@DSL`, `@Key`, and `@Validate` ([#742](https://github.com/klum-dsl/klum-ast/issues/742)).
- Corrected 4.0 Fundamentals terminology for validation, lifecycle examples, Builder-first ownership timing, rooted composition, Owner backlinks, and `LINK` side connections. Gradle Onboarding now documents optional local source-mirror automation while retaining explicit portable refresh tasks. Exact versioned documentation now exposes the Changelog and a square Season 4 favicon ([#724](https://github.com/klum-dsl/klum-ast/issues/724)).
- Current 4.x user documentation is authored in `docs/user/` and rendered locally from an explicit Git revision into an immutable exact-version static HTML tree. The renderer captures a deterministic site manifest and versioned Season/logo input, while the former mutable wiki publisher fails closed ([#456](https://github.com/klum-dsl/klum-ast/issues/456)).
- Exact 4.x documentation renders six isolated module-Javadoc trees below `/&lt;version&gt;/api/` for `klum-ast`, runtime, annotations, Jackson, Bean Validation, and the Gradle plugin. The BOM and IDE-only source mirrors are not public API inputs ([#456](https://github.com/klum-dsl/klum-ast/issues/456)).
- Protected release orchestration now requires #456's separately permissioned, immutable, unlisted pending documentation/Javadoc stage on `gh-pages` before artifact publication. It validates the exact stage/version/master SHA and returns only a manifest-bound evidence handoff; it neither publishes artifacts nor advances aliases ([#456](https://github.com/klum-dsl/klum-ast/issues/456)).
- Protected publication now proves Plugin Portal markers once from an isolated fixture, then polls the isolated Maven Central product fixture for at most two hours. A maintainer explicitly creates the annotated tag and matching release after that proof; REL-2: Verify public release rejects any lightweight or mismatched record before it re-proves the product and promotes documentation. RCs can advance `/preview/`, while only finals can advance `/stable/` and a maintained-line alias such as `/4.0/` ([#488](https://github.com/klum-dsl/klum-ast/issues/488), [#456](https://github.com/klum-dsl/klum-ast/issues/456)).
- Public documentation now has a styled root landing and styled release aliases using the selected immutable version's local CSS and approved branding logo; a tightly scoped Pages-writer repair path backfills an earlier promotion without changing its immutable version tree ([#456](https://github.com/klum-dsl/klum-ast/issues/456)).
- Current user-documentation examples use the portable `<klum-version>` token. Exact rendered snapshots replace it with their own version so KlumAST artifact and plugin coordinates are copy-ready without making source documentation version-specific ([#456](https://github.com/klum-dsl/klum-ast/issues/456)).

## Dependency compatibility

- Promoted to final [AnnoDocimal 1.0.0](https://github.com/blackbuild/anno-docimal/releases/tag/v1.0.0), released from
  [`2780ab1b4e919d40ec19476eac1e3288378fda0b`](https://github.com/blackbuild/anno-docimal/commit/2780ab1b4e919d40ec19476eac1e3288378fda0b).
  KlumAST uses its supported documentation-authoring and source-projection
  APIs. The schema plugin retains its IDEA-only mirror policy while using the configuration-cache-safe projection task;
  property documentation is projected verbatim to generated Model and Builder accessors unless an accessor supplies its
  own documentation ([#461](https://github.com/klum-dsl/klum-ast/issues/461)). Source-mirror projection now resolves
  public generated-interface references from the Schema compile classpath without making mirrors compilation inputs
  ([#700](https://github.com/klum-dsl/klum-ast/issues/700), [#523](https://github.com/klum-dsl/klum-ast/issues/523)).
- Promoted to final [KlumCast 0.4.0](https://github.com/klum-dsl/klum-cast/releases/tag/v0.4.0), released from
  [`770b1ad2d6b4c109b4e5131b294fa2dafdef09b4`](https://github.com/klum-dsl/klum-cast/commit/770b1ad2d6b4c109b4e5131b294fa2dafdef09b4):
  `klum-cast-annotations`, `klum-cast-spi`, and `klum-cast-compile`. The artifacts have stable automatic module names
  (`com.blackbuild.klum.cast.annotations`, `.spi`, and `.compiler`) and no split KlumCast packages. Recompile schemas
  and custom checks for 4.0 ([#524](https://github.com/klum-dsl/klum-ast/issues/524)).
- Migrated KlumAST's eight name-bound compiler checks to KlumCast's stateless `Check` SPI. Their expected violations now emit source-positioned structured diagnostics; diagnostic codes are the check implementation names, while unexpected failures remain technical errors with their causes. Invalid `@Overwrite.Single(MERGE)` strategies on non-DSL fields are rejected during compilation ([#460](https://github.com/klum-dsl/klum-ast/issues/460)).

## Java modules

- Named schema modules are supported with Groovy 4 and 5; Groovy 3 remains supported on the ordinary classpath. The Schema plugin validates the user-owned descriptor as part of `check` and Maven publication, reporting copyable missing directives without editing it. A named schema requires the documented `org.apache.groovy` dependency and a qualified `opens` directive to KlumAST runtime, Jackson when used, and Hibernate Validator when Bean Validation is used. No JVM module-path workaround flags are required ([#391](https://github.com/klum-dsl/klum-ast/issues/391)).
- Fixed Groovy 4/5 named-schema materialization for owned direct, collection, and keyed relationships without changing the approved module descriptors or requiring consumer flags ([#622](https://github.com/klum-dsl/klum-ast/issues/622)).

## Validation

- Default-value annotations marked with `@DefaultValues` now reject compilation when used outside a `@DSL` class or a
  field declared by one. The diagnostic names the misplaced annotation and the supported targets ([#697](https://github.com/klum-dsl/klum-ast/issues/697)).
- `KlumValidationException` is now solely `com.blackbuild.klum.ast.runtime.validation.KlumValidationException`; update
  imports and caught types. The former runtime-package class has been removed as an intentional 4.0 source and binary
  compatibility break ([#657](https://github.com/klum-dsl/klum-ast/issues/657)).
- Added the supported `KlumSchemaSupport`/`KlumValidationReporter` facade for custom lifecycle diagnostics, including
  explicit target reporting, suppression, and configured fail-level access. The preliminary `Validator` and
  `ValidatorBase` types are removed with direct 4.0 migration guidance; #406 remains the separate compile-time
  placement rule ([#626](https://github.com/klum-dsl/klum-ast/issues/626)).

## Builder-first construction

- Template definition now forms a separate nested Builder-composition scope. Generated converter twins create
  Template-owned children while defining `Create.Template.With` or `From`, including inside an active root Construction
  session; no nested lifecycle or session attachment occurs, and ordinary `Create.AsBuilder` behavior resumes when the
  Template scope exits ([#731](https://github.com/klum-dsl/klum-ast/issues/731)).

- Replaced the active-session JavaBean accessor and Groovy-property spelling with the one explicit Java/Groovy operation
  `Foo.Create.AsBuilder()`. Update nested Builder creation, importer calls, and static consumers to call the operation;
  `getAsBuilder()` and `Create.AsBuilder` are intentionally not retained. The change corrects IntelliJ completion before
  the 4.0 API freeze without changing construction-session or lifecycle behavior. Its generated public factory contract
  consistently names the declared model and Builder even when `@DSL(defaultImpl = ...)` selects the runtime implementation
  ([#729](https://github.com/klum-dsl/klum-ast/issues/729)).
- Public `Foo_DSL.Builder` contracts and their IDEA-only AnnoDocimal mirrors now explicitly expose supported generated
  relationship-creator overloads that omit the optional trailing configuration closure. This is an additive 4.0 API
  correction; existing lifecycle, relationship, Factory, and source-DSL behavior is unchanged ([#719](https://github.com/klum-dsl/klum-ast/issues/719)).

- Template root creation now lives below `Foo.Create.Template.With` and `From`; `Foo.Template.With` and `WithAll` are
  reserved for scoped application. The conflicting `Foo.Create.Template(...)` and `TemplateFrom(...)` methods are
  removed. The documented `Foo.Template.Create(...)` and `CreateFrom(...)` calls remain deprecated forwarding aliases
  throughout 4.x. The Builder-first migration helper provides only direct, type-qualified starting rewrites; review its
  diff and complete the migration checklist ([#710](https://github.com/klum-dsl/klum-ast/issues/710)).
- The scoped Template-application generated type is now `Foo_DSL.TemplateScope`; `Foo.Template` carries that descriptor.
  `Foo_DSL.Factory.Template` remains the distinct type for the `Foo.Create.Template` root-creation field. Explicitly typed
  RC clients must rename and recompile; the intentionally removed `Foo_DSL.Template` has no compatibility alias
  ([#737](https://github.com/klum-dsl/klum-ast/issues/737)).
- IntelliJ support now materializes the packaged GDSL contributors once in a root-owned, IDE-only directory and registers
  that single physical resource root with every Schema module. After a mirror refresh, it contributes static `Foo.Create`
  and `Foo.Template` properties as the public `Foo_DSL.Factory` and `Foo_DSL.TemplateScope` contracts. Because IntelliJ's
  documented GDSL property helper normalizes those names to lowercase JavaBean properties, 4.0 uses a temporary,
  version-sensitive internal raw-member hook, validated with IntelliJ IDEA 2026.2; [IDEA-392559](https://youtrack.jetbrains.com/issue/IDEA-392559/GDSL-property-cannot-contribute-a-literal-uppercase-static-property-name)
  tracks the supported IntelliJ API needed to replace it. The bridge changes neither bytecode nor read-only runtime
  semantics. Ordinary classes and unresolved support namespaces receive no synthetic property, and the retained polymorphic
  closure contributor delegates through the public `Foo_DSL.Builder` contract. Neither the GDSL root nor the mirrors are
  compilation, publication, or downstream inputs ([#703](https://github.com/klum-dsl/klum-ast/issues/703)).
- Fixed cross-source `@Owner(root = true)` public Builder accessors to expose the target model's
  `Root_DSL.Builder<Root>` contract instead of the hidden `Root$Builder` implementation. Generated
  AnnoDocimal source mirrors now preserve that same public type ([#702](https://github.com/klum-dsl/klum-ast/issues/702)).
- Fixed same-source forward relationship declarations so public Builder accessors, creators, and AnnoDocimal source
  mirrors use the target's `Child_DSL.Builder<Child>` contract rather than the hidden `Child$Builder`
  implementation ([#728](https://github.com/klum-dsl/klum-ast/issues/728)).
- Public static methods declared on custom `Factory` classes now fail compilation instead of being silently omitted from
  `Create`. Make these public factory operations instance methods; private, protected, and package-private static helpers
  and model-level static converters remain supported ([#706](https://github.com/klum-dsl/klum-ast/issues/706)).
- Qualified same-source static model converters now project to active-session Builders in relocated lifecycle and
  mutator code, while ordinary root converter calls retain their completed-model result ([#662](https://github.com/klum-dsl/klum-ast/issues/662)).

- Fixed declared DSL relationship fields, including direct, collection, map, and `@Owner` fields, to retain their declared
  public Builder type when a `defaultImpl` exists; ordinary relationship creation continues to select the default
  implementation ([#666](https://github.com/klum-dsl/klum-ast/issues/666)).
- Uninitialized `SortedSet`/`NavigableSet` and `SortedMap`/`NavigableMap` fields now receive their
  natural-order sorted defaults before Builder-first materialization. Their completed views remain
  sorted and immutable, while explicit `TreeSet`/`TreeMap` comparators continue to be preserved
  ([#664](https://github.com/klum-dsl/klum-ast/issues/664)).
- Factory maps continue to prefer an explicit same-named Builder mutator over direct field storage. KlumAST now warns
  when an exact single-argument `@Mutator` override returns the field value or compatible Builder, points direct
  assignment to `setX`, and rejects other non-void return types as likely helper-method collisions. `void` overrides and
  no-field map-method fallback remain valid ([#661](https://github.com/klum-dsl/klum-ast/issues/661)).
- Statically checked Builder-phase code now identifies source-visible `Child.Create.With`, `One`, and `From` root
  factories, explains that they return a completed model, and directs nested composition to `Child.Create.AsBuilder().*`
  attached to an owned relationship. Completed-model validation, ordinary static source factories, non-DSL `Create`, and
  valid Builder composition remain valid ([#656](https://github.com/klum-dsl/klum-ast/issues/656)).
- Statically checked Builder-phase code now rejects `instanceof SomeDslModel` when a relationship value is known to be a
  Builder before materialization. The diagnostic reports the inferred Builder type and points to the Builder-first
  migration guide; completed-model validation, ordinary non-model checks, and operands known only as `Object` remain
  valid ([#654](https://github.com/klum-dsl/klum-ast/issues/654)).
- Added a deliberately incomplete, best-effort 3.x-to-4.0 migration starter script for known annotation,
  `KlumModelException`, and copy-annotation import moves plus current-target validation-reporter edits. It runs from a
  schema module in a clean disposable Git worktree and requires diff review, normal compilation, and the Builder-first
  migration checklist; it is not an automatic migration tool ([#652](https://github.com/klum-dsl/klum-ast/issues/652)).
- Added the portable `build-domain-first-schema` skill, task-oriented domain-first guidance, and an executable Layer 3 smart-home journey. The fixture separates generic API, fixed floorplan Schema, registered Model script, and API-only `client-demo`; it covers Cluster projection, provider-polymorphic Builder calls, `@DefaultValues` labels, and a bounded field-test artifact ([#471](https://github.com/klum-dsl/klum-ast/issues/471)).

- Added a task-oriented Gradle onboarding preview, portable `start-klum-project`, `author-klum-model`, and `feature-advisor` Agent Skills, plus an executable minimal fixture. `feature-advisor` also assesses whether KlumAST or its skill distribution needs an update ([#470](https://github.com/klum-dsl/klum-ast/issues/470)).
- Added the portable `build-target-contract-schema` skill and an executable direct-schema Helm journey. It renders two validated service models as human-readable values files with semantic golden-contract evidence, makes the Layer 3 decision explicit, and keeps resource-backed defaults and ordered configuration composition with #79 and #304 ([#472](https://github.com/klum-dsl/klum-ast/issues/472)).

- Replaced mutable generated RW objects with generated Builders inheriting from `KlumBuilder`, while preserving DSL inheritance. Builders own field initializers, relationship state, mutators, and lifecycle work through `POST_TREE` ([#416](https://github.com/klum-dsl/klum-ast/issues/416), [#266](https://github.com/klum-dsl/klum-ast/issues/266)).
- Fixed generated Builder fields and accessors to retain declared simple collection and map generic types for lifecycle static checking, including inherited fields, while relationship collections retain their generated Builder element types ([#646](https://github.com/klum-dsl/klum-ast/issues/646)).
- Added the `INSTANTIATE` phase at ordinal 40. It materializes the complete graph before validation, including cycles and self-links, then runs validation against completed DSL Objects.
- Completed DSL Objects no longer expose generated `apply` or construction-path members directly. Non-transient simple fields are final; `FieldType.TRANSIENT` remains mutable ([#323](https://github.com/klum-dsl/klum-ast/issues/323)).
- Relationship fields hold Builders during construction. `OPTIONAL_LINK` preserves Layer 3 `@LinkTo` overrides per single, List, and Map entry: a fresh same-session Builder is owned composition, while an already claimed Builder or completed model is aggregation. `LINK` remains aggregation-only and rejects fresh Builders; `KlumBuilder.link(fieldName, target)` provides non-destructive custom Auto-Link fallback ([#474](https://github.com/klum-dsl/klum-ast/issues/474)).
- Completed collections are independent read-only snapshots. Supported declarations are `List`, `Set`, `SortedSet`/`NavigableSet`, `Map`, `SortedMap`/`NavigableMap`, and `EnumSet`; unsupported concrete or custom declarations now fail schema compilation.
- Split construction and completed-model state between `KlumBuilder` and `KlumModelProxy`. `KlumInstanceProxy` is now a deprecated Builder-only compatibility adapter, and `VisitingPhaseAction` is replaced by state-specific Builder and Model variants.
- Replaced the legacy `$_RW`/`KlumRwObject` Builder implementation contract with generated, self-typed
  `Foo_DSL.Builder<SELF extends Foo> extends KlumBuilder<SELF>` capabilities. Inherited Builder interfaces retain their
  parent interface and thread the same leaf `SELF`; factories expose the concrete `Foo_DSL.Builder<Foo>`. Runtime operations
  are internal; use generated Builder/factory
  interfaces and `@DelegatesToBuilder`. `@DelegatesToRW` remains a deprecated source alias
  ([#394](https://github.com/klum-dsl/klum-ast/issues/394)).
- Added `createKlumDslSourceMirrors` to the schema Gradle plugin. Run it after schema changes to compile the real
  `Foo_DSL` interfaces and refresh their AnnoDocimal IDE source mirrors without compiling, packaging, publishing, or
  propagating the mirrors themselves ([#434](https://github.com/klum-dsl/klum-ast/issues/434)).
- Renamed the root multi-project IDE-mirror aggregate to `generateAllKlumDslSourceMirrors`, making its all-Schema-project
  scope explicit. It lazily refreshes each participating Schema project's IDE-only mirror task, including Layer 3
  `api`/`schema` layouts, without generating or exposing a root payload ([#559](https://github.com/klum-dsl/klum-ast/issues/559)).
- Generated completed-model and Builder getters now carry field-derived AnnoDoc documentation, including deprecation
  reasons ([#383](https://github.com/klum-dsl/klum-ast/issues/383)).
- Provisional Builder validation issues transfer to the completed-model companion, and each `InstanceValidator` is memoized once per completed model.
- Added active-session `Create.AsBuilder().With`, `One`, `FromMap`, and `From(DelegatingScript)` operations. They create an
  unsealed owned Builder in the current root Construction session, apply active Templates, and run `PostCreate`, explicit
  configuration, and `PostApply` once without starting a nested lifecycle. Calls outside the session, across root sessions,
  or after lifecycle completion fail with migration guidance; ordinary materializing Scripts remain root-only
  ([#436](https://github.com/klum-dsl/klum-ast/issues/436)).
- Added statically precise polymorphic relationship selection with `child(ConcreteChild.Create) { ... }`. Generated
  factories expose the exact public `ConcreteChild_DSL.Builder<ConcreteChild>` through a public provider contract, while
  single, collection, map, named-parameter, and keyed child creation stays in the current parent session. The dynamic
  `child(ConcreteChild) { ... }` Class selector remains supported and unchanged
  ([#620](https://github.com/klum-dsl/klum-ast/issues/620)).
- Restored Builder-first collection, map, Cluster, direct `DelegatingScript`, converter, alternative, and custom-factory
  composition. Source-visible model-producing methods receive synthetic `$klum$asBuilder$...` twins linked through AST
  metadata; generated public contracts expose concrete `Foo_DSL.Builder` results while direct root factory behavior remains
  completed-model-oriented. Multi-result projections retain their original container, iteration order, comparator,
  duplicates, and map keys. Opaque or precompiled model producers are omitted from generated APIs and matching dynamic calls
  fail with targeted migration guidance ([#437](https://github.com/klum-dsl/klum-ast/issues/437),
  [ADR 0004](https://github.com/klum-dsl/klum-ast/blob/master/docs/adr/0004-asbuilder-composition-protocol.md)).
- Fixed Builder-producing projection for source-visible recursive unqualified static factory and converter calls, including
  overload selection. The generated relationship APIs and IDE mirrors now expose the matching public Builder overloads for
  single, List, and Map relationships without changing direct root-factory behavior ([#642](https://github.com/klum-dsl/klum-ast/issues/642)).
- Added the Java-first `KlumObjectSupport.of(completedObject)` facade for a completed DSL Object root or subtree. Its
  construction-path getter and composition-only `Structure` helper expose paths, direct ownership, relative paths, and
  cycle-safe typed traversal. Its `Validation` helper exposes `getResult()` for the target and `getSubtreeResults()` for
  the target plus owned subtree, and verifies stored results without rerunning validators. Subtree result lists include
  every stored result, including results without issues; the deprecated
  `Validator.getValidationResultsFromStructure` and `verifyStructure` adapters now inherit that broader list contract.
  The Model companion and generic metadata access are now internal ([#435](https://github.com/klum-dsl/klum-ast/issues/435),
  [#390](https://github.com/klum-dsl/klum-ast/issues/390),
  [ADR 0006](https://github.com/klum-dsl/klum-ast/blob/master/docs/adr/0006-completed-object-support.md)). Its sole
  public construction-string getter is `getConstructionPath()`; no `getBreadcrumbPath()` facade alias remains
  ([#390](https://github.com/klum-dsl/klum-ast/issues/390), [#549](https://github.com/klum-dsl/klum-ast/issues/549)).
- Corrected the public `KlumObjectSupport.Structure` traversal boundary: `ModelVisitor` remains runtime-internal, while
  typed `visit(Class<R>, BiConsumer<String, R>)` and `findAll(Class<R>)` remain the completed-model client API
  ([#693](https://github.com/klum-dsl/klum-ast/issues/693)).
- Split the generated internal companion into sealed Model and Template variants. Ordinary models retain no deferred
  actions; every owned Template node carries persistent recipe identity and paths, while pre-existing ordinary `LINK`
  targets retain their identity. Direct Template relationship assignment, including `LINK`, is rejected with rehydration
  guidance ([#438](https://github.com/klum-dsl/klum-ast/issues/438)).
- Defined copy-source behavior: ordinary completed models and Maps are value-only; marked Templates add immutable recipe
  replay; same-session unsealed Builders add an ephemeral dehydrated snapshot of pending actions without identity
  conversion. Sealed and cross-session Builders are rejected.
- Generated public Builder contracts now expose the same-model active-Builder `copyFrom` overload, so Builder lifecycle
  merges are statically checked without exposing internal Builder implementations ([#644](https://github.com/klum-dsl/klum-ast/issues/644)).
- `applyLater`/`scheduleApplyLater` now reject every phase at or after `INSTANTIATE` (40) immediately and direct
  completed-model work to `ModelVisitingPhaseAction`.

## Templates, serialization, and Jackson

- Templates remain DSL Object recipes and rehydrate into fresh Builder graphs on every application. Template `applyLater`
  recipes are stored in immutable serializable recipe state, cloned on replay, and validated when the Template
  materializes. Captured values must be serializable and captured Builders are rejected. Java serialization preserves
  graph-wide Template identity without serializing Builders, Construction sessions, scopes, or mutable recipe collections.
- Completed-model companion state is serializable. Technical metadata rejects non-serializable values immediately.
- Defined Jackson as asymmetric external-format interoperability rather than Klum persistence: managed import binds foreign
  data through Builders, completed models export through ordinary Jackson APIs, and KlumAST adds no wire-format or producer
  metadata. External version fields and migration adapters remain Schema-owned
  ([#447](https://github.com/klum-dsl/klum-ast/issues/447),
  [ADR 0009](https://github.com/klum-dsl/klum-ast/blob/master/docs/adr/0009-jackson-interoperability.md)).
- Jackson serialization rejects marked Templates, including nested values, so JSON cannot silently discard recipe actions.
- Jackson import now binds resolved public configuration properties into root and owned child Builders between `PostCreate` and
  `PostApply`, then runs one normal lifecycle, materialization, validation, and verification pipeline. Missing input keeps
  initializer/default behavior; present values, `null`, and containers replace authoritatively. Resolved `@JsonProperty`,
  `@JsonAlias`, naming strategies, mixins, access/ignore rules, and unknown-property policy are honored without ambient
  Templates or copy/overwrite semantics ([#439](https://github.com/klum-dsl/klum-ast/issues/439),
  [#251](https://github.com/klum-dsl/klum-ast/issues/251),
  [ADR 0009](https://github.com/klum-dsl/klum-ast/blob/master/docs/adr/0009-jackson-interoperability.md)).
  Explicit type-level custom deserializers remain the opt-out.
- Added `KlumJacksonImporter` and `KlumJacksonInput` as the explicit Jackson 2 import seam. Caller-owned mapper/reader
  configuration is captured without mutation; root, value-only Template, active-session Builder, and existing-Builder
  application modes each consume one parser/tree/Map input ([#463](https://github.com/klum-dsl/klum-ast/issues/463)).
- Added executable asymmetric YAML interoperability evidence: one foreign input is imported through one Builder lifecycle
  and ordinary Jackson export emits an intentionally enriched, separately owned projection. Import/export fixtures cover
  foreign aliases, composition, polymorphism, null and unknown-field policy, `LINK`, Templates, diagnostics, custom
  serializers, and the absence of Klum wire metadata; no round-trip or Jackson-owned layering contract is introduced
  ([#464](https://github.com/klum-dsl/klum-ast/issues/464)).
- Jackson `LINK` import is reference-only. Explicit Jackson identities with `alwaysAsId`, custom property codecs, and
  custom `ObjectIdResolver`s preserve completed targets and same-session Builder identity across backward and forward
  references, including Collection and Map `LINK`s. Inline input fails with focused mapping errors. Export requires an
  explicit projection and may use identity, omission, scalar/custom structure, or a deliberate inline serializer; Owner and
  Role remain framework-managed ([#440](https://github.com/klum-dsl/klum-ast/issues/440)).
- Jackson views, inclusion, formats, Simple Value codecs, mixins, and polymorphic owned DSL subtypes work without replacing
  Klum construction. `@JsonCreator`, direct model mutators, foreign Jackson Builders, completed-model owned deserializers,
  and managed/back references cannot take over Builder allocation. The former public `KlumValueInstantiator` and
  `SettableKlumBeanProperty` extension classes remain removed.

# 3.0.1
- New annodocimal version, ignores irrelevant inner class entries in class files

# 3.0.0

- Support for Groovy 2 has been dropped, support for Groovy 5 has been added
- Minimum Java version is now 17
- Only include base groovy module instead of groovy-all in gradle plugins
- Gradle plugins now support versions as strings ("5", "5.0" or "5.0.5") or int (5) instead of the GroovyVersion enum, which is deprecated. 

# 2.2.0
- Breaking change: Dropped manualValidation() support
- Minor Breaking change: `toString()` methods are not created anymore. If needed, they can still be generated using the default Groovy `@ToString` annotation. 
- Validation improvements (see [Validation](https://github.com/klum-dsl/klum-ast/wiki/Validation) [#395](https://github.com/klum-dsl/klum-ast/issues/395))
  - Validation-phase is split into validation and verify phases.
  - Provided new (preliminary) methods to explicitly create validation issues. This allows validation issues to be created in earlier phases, as well as multiple issues in a single validation/lifecycle method.
  - further validation issues can explicitly be suppressed for specific fields and specific maximum levels
  - New annotation `@Optional` as alias for `@Validate(Validate.Ignore)`
  - VerifyPhase can now be skipped using system property `klum.validation.skipVerify`
  - Results of a complete structure can be retrieved using `Validator.getValidationResultsFromStructure(Object)` or verified later using `Validator.verifyStructure(Object)`
  - Deprecation checks now run in the new early validation phase and check only for manually set values, not values created by later phases
  - new annotation `@Notify` to raise issues if a field is set or unset in the early validation phase.
  - new module: klum-ast-bean-validation to provide Bean Validation integration (JSR380). (see [Validation](https://github.com/klum-dsl/klum-ast/wiki/Validation#Validation-levels-and-JSR380) [#395](https://github.com/klum-dsl/klum-ast/issues/395))
  - Validation methods can be collected into inner classes annotated with `@Validate` (see [Validation](https://github.com/klum-dsl/klum-ast/wiki/Validation#on-in-inner-classes) and [#415](https://github.com/klum-dsl/klum-ast/issues/415))
- Added a bom with all module versions (`com.blackbuild.klum.ast:klum-ast-bom`) for easier dependency management. Note that this BOM is already applied by the gradle plugins

## Bugfixes
- `StructureUtil.getPathOfFieldContaining()` and therefore `@Role` fields ignored fields where the value was actually a subclass of the field type.
- CopyFrom and templating failed on primitive values. See [#400](https://github.com/klum-dsl/klum-ast/issues/400)
- modelPath / Validation path was off if using various complex inner factories or AutoCreates

# 2.1.4/2.1.5
- Prevent ConcurrentModificationExceptions when calling `applyLater` from a lifecycle method

# 2.1.3
- `StructureUtil.visit()` and `StructureUtil.deepFind()` should ignore `Owner` and `Link` fields (see [#396](https://github.com/klum-dsl/klum-ast/issues/396))
- internal: `StructureUtil.deepFind()` should internally use a visitor instead of duplicating logic (see [#397](https://github.com/klum-dsl/klum-ast/issues/397)) 

# 2.1.2
- Validate problems should include the structure path along with the breadcrumb path

# 2.1.1
- KlumValidationException should omit empty KlumValidationResult instances.

# 2.1.0
No new features, but all deprecated features from 2.0.0 have been removed. All dropped methods are correctly declared in 2.0.0,
along with their migration paths.

## Dropped methods and features (see [Migration](https://github.com/klum-dsl/klum-ast/wiki/Migration)):
- The `@Validation` annotation. Use `@Validate` on class level instead.
- Creator methods on the model class have been dropped
  - `X.create*()` -> `X.Create.*()`
- The generated `validate()` method. Use `Validator.validate()` instead. This means that creating own `validate()` methods is legal again.
- Template-specific methods are now pooled in a new `BoundTemplateHandler` class, which is accessible for as static Field Template.
  - `X.withTemplate()` -> `X.Template.With()`
  - `X.withTemplates()` -> `X.Template.WithAll()`
  - `X.Create.TemplateFrom()` -> `X.Template.CreateFrom()`
  - `X.Create.AsTemplate()` -> `X.Template.Create()`
  - `withTemplate()` and `withTemplates()` are now deprecated, use the new methods instead.

# 2.0.0
## New Features
- New Field Type: BUILDER: Getters are protected or private in model, but dsl methods are public
- Compatibility with Groovy 3 and 4. KlumAST is currently still built with Groovy 2.4 (for compatibility with Jenkins). Tests are run with Groovy 3 and 4 as well.
- Replace basic jackson transformation with a dedicated (beta) JacksonModule (see [Jackson Integration](https://github.com/klum-dsl/klum-ast/wiki/Migration))).
- First steps for Layer3 models. (see [Layer3](https://github.com/klum-dsl/klum-ast/wiki/Layer3))    
- Split model creation into distinct phases (see [#156](https://github.com/klum-dsl/klum-ast/issues/156), [#155](https://github.com/klum-dsl/klum-ast/issues/155),[#187](https://github.com/klum-dsl/klum-ast/issues/187) and [Model Phases](https://github.com/klum-dsl/klum-ast/wiki/Model-Phases))
- New Phases:
  - PostTree: is run after the model is completely realized ([#280](https://github.com/klum-dsl/klum-ast/issues/280)
  - AutoCreate: automatic creation of null fields ([#275](https://github.com/klum-dsl/klum-ast/issues/275)
  - Owner: Sets owners and calls owner methods ([#284](https://github.com/klum-dsl/klum-ast/issues/284))
  - AutoLink: Links fields to other fields in the model ([#275](https://github.com/klum-dsl/klum-ast/issues/275)
  - Defaults: sets default values ([#196](https://github.com/klum-dsl/klum-ast/issues/196)
  - Validate: Validation of the model
- In addition to lifecycle methods, fields of type `Closure` can now be used to define model provided (instead of schema provided) lifecycle methods. These closures will be executed in their respective Lifecycle phases.
- default implementation: by providing the attribute `defaultImpl` on either `@DSL` or `@Field`, one can allow the creation of non-polymorphic field methods even for interfaces and abstract types. (see [Default Implementations](https://github.com/klum-dsl/klum-ast/wiki/Basics#default-implementations))
- Creator methods have been moved to a separate creator class (see [#76](https://github.com/klum-dsl/klum-ast/issues/76)), creator methods on the model class have been deprecated (see [Migration](https://github.com/klum-dsl/klum-ast/wiki/Migration)). 
- Custom creator classes can be provided (see [Factory Classes](https://github.com/klum-dsl/klum-ast/wiki/Factory-Classes))
- Methods of creator classes (including custom creators) are included in collection factories (see [#300](https://github.com/klum-dsl/klum-ast/issues/300) and [Factory Classes](https://github.com/klum-dsl/klum-ast/wiki/Factory-Classes#Creator-methods-and-collection-factories))
- Creator class also supports creating templates from scripts (files or URLS) (see [Templates](https://github.com/klum-dsl/klum-ast/wiki/Templates) and [#322](https://github.com/klum-dsl/klum-ast/issues/322))
- Switch annotation validation to [KlumCast](https://github.com/klum-dsl/klum-cast) Framework (see [#312](https://github.com/klum-dsl/klum-ast/issues/312)))
- Generate Documentation for almost all generated methods via [AnnoDocimal](https://github.com/blackbuild/anno-docimal) (see [#197](https://github.com/klum-dsl/klum-ast/issues/197)))
- [Gradle Plugin](https://github.com/klum-dsl/klum-ast/wiki/Gradle-Plugins) for easier project setup
- Various owner improvements:
  - Owner targets now can be transitive, i.e. be filled with the value of an ancestor of the specified type (instead of the direct owner) (see [Transitive Owners](https://github.com/klum-dsl/klum-ast/wiki/Basics#transitive-owners) and [#49](https://github.com/klum-dsl/klum-ast/issues/49))
  - Ower fields can be filled with the actual root of the model. This works even if no explicit owner field is present (see [Root Owner](https://github.com/klum-dsl/klum-ast/wiki/Basics#root-owners))
  - Owner objects can be converted before handing them to owner fields or methods (see [Owner Converters](https://github.com/klum-dsl/klum-ast/wiki/Basics#owner-converters) and [#189](https://github.com/klum-dsl/klum-ast/issues/189))
  - New `@Role` annotation to infer the name of the owner field containing an object (see [Role fields](https://github.com/klum-dsl/klum-ast/wiki/Layer3#role-fields) and [#86](https://github.com/klum-dsl/klum-ast/issues/86))
- Overwrite strategies for `copyFrom` and templates (see [Copy Strategies](https://github.com/klum-dsl/klum-ast/wiki/Copy-Strategies), [#309](https://github.com/klum-dsl/klum-ast/issues/309), [#348](https://github.com/klum-dsl/klum-ast/issues/348))
- Multiple calls to a single object closure now configure the same object instead of completely overriding the previous field, the same for map entries using the same key. (see [#325](https://github.com/klum-dsl/klum-ast/issues/325)). While this is a more natural behaviour, it might break existing code in some corner cases, see [Migration](https://github.com/klum-dsl/klum-ast/wiki/Migration)).
- Breadcrumbs: each Method or closures encountered while creating model is used to setup a breadcrumb path. This path is used in exceptions to identify the location of the problem in the scripts, which is especially handy when the model is split over various scripts. (see [Exception Handling](https://github.com/klum-dsl/klum-ast/wiki/Exception-Handling) and [#264](https://github.com/klum-dsl/klum-ast/issues/264))
- Rework exception handling as a whole, this includes a new hierarchy of exceptions (see [Exception Handling](https://github.com/klum-dsl/klum-ast/wiki/Exception-Handling)) which contain relevant information about the phase in which the exception occured as well as the object which caused the exception. This is especially useful for validation exceptions. (see [#149](https://github.com/klum-dsl/klum-ast/issues/149) and [#288](https://github.com/klum-dsl/klum-ast/issues/288))
- Validations are now all executed, even if exceptions are encountered. All violations are aggregated into a single `KlumValidationException` which is thrown at the end of the phase (see [#146](https://github.com/klum-dsl/klum-ast/issues/146))
- New `FromMap` factory to allow a "poor man's deserialization" (see [Convenience Factories](https://github.com/klum-dsl/klum-ast/wiki/Convenience-Factories#Map) and [#359](https://github.com/klum-dsl/klum-ast/issues/359)) 
- DefaultValues annotations provide an annotation based way to set default values in Layer3 scenarios (see [Default Values](https://github.com/klum-dsl/klum-ast/wiki/Default-Values#DefaultValues-annotation) and [#361](https://github.com/klum-dsl/klum-ast/issues/361))
- `@Cluster`-Fields create now a factory closure for that field, containing only the cluster members (see [#365](https://github.com/klum-dsl/klum-ast/issues/365))
- `applyLater` methods for all objects that can be used to hook closures to be applied in later phases (see [Model Phases](https://github.com/klum-dsl/klum-ast/wiki/Model-Phases))
- Validations have additional levels (WARNING, DEPRECATION and INFO) that can be set for each individual validation. Non error validations to lead to failure in the model (see [#145](https://github.com/klum-dsl/klum-ast/issues/145) and [Validation](https://github.com/klum-dsl/klum-ast/wiki/Validation))

## Improvements
- Creator classes also support methods creating multiple instances at once (see [#319](https://github.com/klum-dsl/klum-ast/issues/319))
- CopyFrom now creates deep clones (see [#36](https://github.com/klum-dsl/klum-ast/issues/36))
- `boolean` fields are never validated (makes no sense), `Boolean` fields are evaluated against not null, not against Groovy Truth (i.e. the field must have an explicit value assigned) (see [#223](https://github.com/klum-dsl/klum-ast/issues/223))
- Provide `@Required` as an alternative to an empty `@Validate` annotation (see [#221](https://github.com/klum-dsl/klum-ast/issues/221))
- `EnumSet` fields are now supported. Note that for enum sets a copy of the underlying set is returned as opposed to a readonly instance. (see [#249](https://github.com/klum-dsl/klum-ast/issues/249))
- Converter methods are now honored for Alternatives methods as well. (see [#270](https://github.com/klum-dsl/klum-ast/issues/270))
- `@Validate` now can be placed on classes. This effectively replaces `@Validate(option=Validation.Option.VALIDATE_UNMARKED)`, which is internally converted to the new format (see [#276](https://github.com/klum-dsl/klum-ast/issues/276)). The `@Validation` annotation is deprecated.
- Sanity check: Key Fields must not have `@Owner` or `@Field` annotations.
- Selector members for `@LinkTo` annotations allows to determine the link source from the provider based on the value of another field (see [#302](https://github.com/klum-dsl/klum-ast/issues/302))
- @LinkTo now correctly handles empty collections/maps as target
- Allow a custom key-provider function for `createFrom(URL)` and `createFrom(File)` 
- `@Cluster` can also be placed on fields, which will be converted into a getter method (see [#366](https://github.com/klum-dsl/klum-ast/issues/366))
- `@Cluster` can be combined with `@AutoCreate` to auto create all members of the annotated cluster (see [#363](https://github.com/klum-dsl/klum-ast/issues/363))
- Templates that where active during an object's creation are now stored in the proxy of that object and will be applied to any object created by that object in later phases (usually AutoCreate) (see [#377](https://github.com/klum-dsl/klum-ast/issues/377))
- `@DefaultValues` has a `valueTarget` member that is used to remap the `value` member of the targeted annotation to a specific field (see [#370](https://github.com/klum-dsl/klum-ast/issues/370))
- new Layer3 `@DefaultApply` annotation that can be used for complex, schema-controlled default values (see [#370](https://github.com/klum-dsl/klum-ast/issues/370) and [Default Values](https://github.com/klum-dsl/klum-ast/wiki/Default-Values#DefaultValues-annotation))

## Deprecations (see [Migration](https://github.com/klum-dsl/klum-ast/wiki/Migration)):
- The `@Validation` annotation is deprecated. Use `@Validate` on class level instead.
- creator methods on the model class have been deprecated.
- The generated `validate()` method is now deprecated, use `KlumInstanceProxy.validate()` instead. This means that creating own `validate()` methods is legal again.
- Template-specific methods are now pooled in a new `BoundTemplateHandler` class, which is accessible for as static Field Template.
  - `X.withTemplate()` -> `X.Template.With()`
  - `X.withTemplates()` -> `X.Template.WithAll()`
  - `X.Create.TemplateFrom()` -> `X.Template.CreateFrom()`
  - `X.Create.AsTemplate()` -> `X.Template.Create()`
  - `withTemplate()` and `withTemplates()` are now deprecated, use the new methods instead.

## Breaking changes (see [Migration](https://github.com/klum-dsl/klum-ast/wiki/Migration))
- it is a compile error to place the `@Validate` annotation on a boolean field.
- KlumAST is split into different modules, klum-ast-compile is compile-time only,
  klum-ast-runtime is needed for runtime as well. This completes
  the changes started in 1.2.0
- In order for the serialization in jackson to work, the new klum-ast-jackson module needs to be included in the project (see [Jackson Integration](https://github.com/klum-dsl/klum-ast/wiki/Jackson-Integration))
- The naming of virtual fields is changed, now the virtual field
  is identical to the method name (previously, the first element of the camel
  cased method name was removed).
- methods named `doValidate` are no longer considered Validate methods by default.
- Static Type Checking for Configuration Scripts does not (yet) work under Groovy 3
- Previously, only public methods were checked for illegal write access. This has been changed to include all visibilities. Protected methods that are conceptually write access methods must now also be annotated with @Mutator, otherwise a compile error is thrown.
- Owner fields are now set in a later phase, meaning that they are not yet set when apply closures are resolved. This logic must be moved to a later phase (postTree), for example using lifecycle closures.
- Default values are no longer a modification of the getter but rather explicitly set during the 'default' phase. This might result in subtle differences in the behavior, especially when using a non-template as template / target for
 `copyFrom`. Make sure to create template instances with `Create.Template` if you want to use them as templates.
- `withTemplates(Map, Closure)` now only accepts anonymous templates, i.e. the signature changed from `withTemplates(Map<Class, Object>, Closure)` to `withTemplates(Map<Class, Map<String, Object>, Closure)`. Calls using concrete templates now must use `withTemplates(List<Object>, Closure)` instead.

## Fixes
- `Required.value()` is correctly translated to `Validate.message()` (see [#373](https://github.com/klum-dsl/klum-ast/issues/373)).
- `CopyHandler` ignores the `IGNORED` field type (see [#374](https://github.com/klum-dsl/klum-ast/issues/374)).
- Root objects of the wrong type are ignored, allowing partial Models for testing.
- Unqualified links in `KlumFactory` Javadoc no longer cause Javadoc failures.
- The Gradle model plugin uses the script class rather than the model class in its model descriptor.
- `ClusterModel` annotation filtering retrieves the actual `Field` object.
- Script names are determined correctly when a filename contains multiple dots (see [#328](https://github.com/klum-dsl/klum-ast/issues/328)).
- Generated RW classes are public, so static type checking works when owner and child are in different packages.
- The AnnoDocimal inner-enum final-modifier fix is included.
- `@Overrides` is not copied to RW delegation methods (see [#340](https://github.com/klum-dsl/klum-ast/issues/340)).
- Polymorphic virtual setters work correctly (see [#250](https://github.com/klum-dsl/klum-ast/issues/250)).
- Converter methods honor default values (see [#268](https://github.com/klum-dsl/klum-ast/issues/268)).
- Nested generic types work correctly (see [#248](https://github.com/klum-dsl/klum-ast/issues/248)).
- Converter methods work for maps of DSL Objects (see [#242](https://github.com/klum-dsl/klum-ast/issues/242)).
- Generated classes with generic field types and generic factories such as `List.of` are valid (see [#243](https://github.com/klum-dsl/klum-ast/issues/243)).
- A default delegate may be a getter rather than a field (see [#244](https://github.com/klum-dsl/klum-ast/issues/244)).
- `apply` accepts a Map-only call (see [#241](https://github.com/klum-dsl/klum-ast/issues/241)).
- Key fields work correctly in hierarchies (see [#238](https://github.com/klum-dsl/klum-ast/issues/238)).
- Creator-method visibility is correct (see [#232](https://github.com/klum-dsl/klum-ast/issues/232)).
