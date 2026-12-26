# Gradle plugins

KlumAST provides some Gradle plugins to make the setup of a Klum project easier. They consist of the following plugins:

## `com.blackbuild.convention.groovy`

This plugin is not specific to Klum and might be extracted to a separate project in the future. It basically sets the necessary dependencies for Groovy as well as a matching version of the Spock Framework.

The version can be set directly via a String or int property:

```groovy
plugins {
    id 'com.blackbuild.convention.groovy' version '<version>'
    id 'groovy'
}

groovyDependencies {
    groovyVersion = 3 // or "5.0.5"
}
```

Note that the plugin does **not** apply the groovy plugin; it only reacts to its presence.

Applying the plugin (provided the Groovy plugin is also applied) does the following thing:

- Create two additional configurations, `groovy` and `spock`, which are used to declare the dependencies on Groovy and Spock, linking those configurations to the `compileOnly` and `testImplementation` configurations
- Add the matching Groovy BOM as a platform to both `groovy` and `implementation`. The main Groovy module stays in `groovy`, and the matching Spock dependency stays in `spock`.
- Configure all test tasks with `useJunitPlatform()` 
- Spock dependencies can be skipped with "skipSpock = true"

For an explicitly configured Groovy 5.1 patch version such as `5.1.3`, the plugin defaults to
`org.spockframework:spock-core:2.4-groovy-5.0` and keeps the configured Groovy version. This is a dependency-selection
rule. KlumAST's Groovy 5 compatibility lane continues to cover Groovy 5.0.
An explicit dependency on the `spock` configuration takes precedence over the default.

If the plugin is applied to a child project, it will inherit the configured Groovy versions from the root project, if applicable (even if the Groovy plugin is not applied to the root project). That way, the Groovy version can be set in a single place. In a klum project, this is usually the only situation where the convention plugin needs to be used directly, as the other two plugins will apply it automatically.

### Runtime Groovy modules

The selected BOM constrains Groovy modules on both compile and runtime classpaths, including versionless
`implementation` and `runtimeOnly` dependencies. There is no need to add
`platform(groovyDependencies.groovyBomDependency.get())` manually for these modules.

(See: `GroovyDependenciesRuntimeTest#'versionless runtime modules use the selected Groovy BOM (#version, inherited: #inherited)'`.)

```groovy
plugins {
    id 'com.blackbuild.convention.groovy' version '<klum-version>'
    id 'groovy'
}

groovyDependencies { groovyVersion = '4.0.32' }

dependencies {
    implementation 'org.apache.groovy:groovy-yaml' // resolves to 4.0.32 at compile time and runtime
}
```

Groovy 3 uses the `org.codehaus.groovy` group; Groovy 4 and 5 use `org.apache.groovy`. Child projects inherit
the root's version selection as described above.

The BOM supplies version constraints; it does not add Groovy libraries by itself. Without a declared runtime
dependency, the convention plugin keeps Groovy core compile-only for production and available for tests through
`spock`. A declared auxiliary module may bring Groovy core transitively. Applications that need core directly
can declare versionless `implementation 'org.apache.groovy:groovy'` (or the Groovy 3 group).
Spock and dependencies declared only for tests stay off production classpaths, including when Spock is skipped.

## Prepare IDE artifacts with Takt

Apply the optional `com.blackbuild.takt.ide` plugin in the root build script:

```groovy
plugins {
    id 'com.blackbuild.takt.ide' version '0.1.1'
}
```

Run `./gradlew :prepareIde` after cleaning the build or changing the Schema. KlumAST contributes the existing root
source-mirror aggregate, which also refreshes the shared GDSL directory. Schema projects contribute JSON Schema
generation when either [root selection](Json-Schema.md#choose-the-root-shape) contains an entry. Model projects
contribute GDSL materialization when [binary GDSL consumption](Portable-GDSL.md#consume-a-published-binary-schema)
is enabled. Each artifact uses its producer's usual output location.

The individual producer tasks remain available for manual refresh. IDE sync and editor activation are separate steps.

## `com.blackbuild.klum-ast-schema`

This plugin is used in Schema projects (as well as a DSL Object `api` project in a [Layer 3](Layer3.md) layout). It does
the following things:

- applies AnnoDocimal's Groovy plugin for generating documentation
- applies Groovy and JavaLibrary plugins
- activates source code and javadoc jars
- registers `createKlumDslSourceMirrors` to refresh AnnoDocimal source mirrors for generated `Foo_DSL` support
  namespaces through AnnoDocimal's cacheable, configuration-cache-safe projection task. Run this task after schema changes in a single-project build. In a multi-project build, use the root
  `./gradlew generateAllKlumDslSourceMirrors` aggregate instead; it lazily runs each participating Schema project's task,
  including `api` and `schema` in a Layer 3 layout. It compiles the real generated interfaces first when necessary and
  exposes the mirror directory to IntelliJ as a generated source root. Each refresh first materializes the packaged GDSL
  contributors once below the root build directory and registers that one generated resource root with every Schema module,
  so IntelliJ discovers the contributors without module-local copies. The aggregate has no payload of its own; GDSL and
  mirrors are IDE metadata and are not compiled, packaged, published, or added to downstream classpaths.
- if `maven-publish` plugin is applied, configures the publication
- adds the `com.blackbuild.convention.groovy` plugin, which configures Groovy and spock dependencies, version can be set via the `klumSchema` extension (defaulting to Groovy 3). If the configured project is not the root project **and** the root project has the `com.blackbuild.convention.groovy` plugin applied, the version will be inherited from the root project instead.
- adds the necessary dependencies for KlumAST itself:
  - `klum-ast` as compileOnly dependency
  - `klum-ast-runtime` as api dependency
  - both dependencies are added without explicit versions; the version is enforced by importing the `klum-ast-bom` platform at the plugin's version

### Opt-in JSON Schema generation

`klumSchema.jsonSchema.rootTypes` selects fully qualified DSL Model names for self-contained documents;
`bodyRootTypes` selects caller-pre-keyed Builder bodies:

```groovy
klumSchema.jsonSchema {
    rootTypes.add('example.Deployment')
    bodyRootTypes.add('example.Deployment')
}
```

`generateKlumJsonSchema` writes human-readable Draft 2020-12 files without executing Schema code. The example produces
`example.Deployment.schema.json` and `example.Deployment.builder-body.schema.json` below
`build/generated/klum-json-schema`. Run the task directly or through [Takt IDE preparation](#prepare-ide-artifacts-with-takt).
Generation adds no publication wiring. See
[JSON Schema generation](Json-Schema.md#choose-the-root-shape) for root-key ownership, classpath configuration,
cache/output behavior and structural limits.

### Opt-in DelegatingScript metadata (4.1)

`klumSchema { gdsl { publish = true; mappings { ... } } }` declares Schema-owned literal filename suffixes and
Model targets. Enabled metadata contributes to local source authoring, and Maven publication adds a separate
`gdsl` classifier JAR and Gradle Module Metadata capability/variant. `generateKlumGdslMetadata` and `klumGdslJar`
produce editor metadata; it stays outside ordinary Schema JARs, sources/Javadocs, and POM dependency graphs.
The same project GAV versions both the Schema and its mapping. See
[IntelliJ completion for DelegatingScripts](Portable-GDSL.md#declare-the-schema-mapping) for declarations and limits.

### Named Schema modules

The Schema plugin validates a user-owned `src/main/java/module-info.java` through
`validateKlumSchemaModule`. It is included in `check` and, when `maven-publish`
is applied, before Maven publication. The task never edits the descriptor.

Groovy 4 and 5 may use a named Schema module. Its descriptor requires the
annotations and runtime modules, `requires static com.blackbuild.klum.ast.compiler`,
and `org.apache.groovy`; when the project declares the Jackson or Bean Validation
adapter, it must also require that adapter and open each Schema package to its
reflection target. See [Migration#named-modules-and-groovy](Migration.md#named-modules-and-groovy) for a complete
descriptor example.

Groovy 3 is classpath-only for KlumAST Schema projects. If it finds a descriptor,
the validation task fails with a copyable remediation: remove `module-info.java`
and use the ordinary classpath, or move the Schema to Groovy 4 or 5. Do not add
`--add-reads`, `--add-exports`, `--patch-module`, or similar workaround flags.
Generated `Foo_DSL` mirrors remain IntelliJ metadata, never module sources.

This means that a fully working schema project can be set up with the following minimal build.gradle:

```groovy
plugins {
    id 'com.blackbuild.klum-ast-schema' version '<klum-version>'
    id "maven-publish"
}

publishing {
    repositories {...}
}
```
## `com.blackbuild.klum-ast-model`

This plugin is used in model projects. It does the following things:

- applies Groovy and JavaLibrary plugins
- activates source code jars (no javadoc, since this would make no sense)
- if `maven-publish` plugin is applied, configures the publication
- adds the `com.blackbuild.convention.groovy` plugin, which configures Groovy and spock dependencies, version can be set via the `klumModel` extension (defaulting to Groovy 3). If the configured project is not the root project **and** the root project has the `com.blackbuild.convention.groovy` plugin applied, the version will be inherited from the root project instead.
- Adds a `schemas` configuration, inherited by the api configuration, that can be use to declare dependencies on schema projects. 
- Creates a model descriptor for every entry in klumModel.topLevelScripts to be consumed by Create.FromClasspath.

A simple model project can look like:

```groovy
plugins {
    id 'com.blackbuild.klum-ast-model' version '<klum-version>'
    id "maven-publish"
}

klumModel {
    groovyVersion = "3" // default
    schemas {
        schema "my-group:my-schema:1.0"
    }
    topLevelScript "my.group.schema.Configuration", "model.Configuration"
    topLevelScript "my.group.schema.server.Target", "model.server.Targets"
}
```

### Opt-in metadata consumption (4.1)

Enable `klumModel { gdsl { enabled = true } }` and explicitly select metadata in `dependencies { klumGdsl ... }`.
Use `project(':schema')` for a source Schema or versionless `'group:artifact'` for the preferred binary GMM path;
the normal `schemas` dependency selects the origin/version. The exact `'group:artifact:version:gdsl@jar'` spelling
is the explicit POM-only fallback. Defaults are off; metadata is non-transitive and never joins normal classpaths or
Model publications. See [the complete consumer workflow](Portable-GDSL.md#consume-a-published-binary-schema).

An enabled Model registers the shared IDEA resource root. Run root `materializeKlumDslGdsl` explicitly in binary-only
builds; source builds use the mirror refresh tasks. Normal builds and Gradle import do not refresh metadata.
The Model plugin also ensures the root has the standard Gradle Base lifecycle, including root `clean`, so generated
IDE state can be removed after final opt-out. This does not apply Java or the Model plugin to the root.
See [refresh and retirement](Portable-GDSL.md#refresh-intellij-metadata).

For tests that load the real compiled script and descriptor, follow
[Test a separately compiled Model](Testing-Models-and-Schemas.md#test-a-separately-compiled-model).

## Layer 3 topology checklist

For a separately compiled [Layer 3](Layer3.md) build:

- Apply the Schema plugin to both Domain API and concrete Schema projects. Declare the Schema's dependency on the
  Domain API explicitly, normally with `api project(':domain-api')`.
- Apply the Model plugin to the configured Model project, select the Schema with `schemas`, and register the root
  type/script class pair with `topLevelScript`.
- Keep a generic client's compile dependencies on the Domain API. Supply the concrete Schema and Model at runtime through
  application wiring; Schema-specific tests may depend on them directly.
- Select aligned KlumAST plugin/runtime versions and one matching Groovy/Spock pair across participating projects.
  Rebuild and [test the actual Model](Testing-Models-and-Schemas.md#test-a-separately-compiled-model) when changing that selection.

## Multi module

Schema and Model can be combined in a multi-project build. Refresh source mirrors for IntelliJ support;
DelegatingScript recipes can additionally use the [4.1 suffix-mapping workflow](Portable-GDSL.md#consume-a-source-schema).
Because the root project applies the shared convention plugin at the matching KlumAST version, its child Schema and
Model projects can use the packaged plugin IDs without repeating that version.

Root:

```groovy
plugins {
    id 'com.blackbuild.convention.groovy' version '<klum-version>'
}

groovyDependencies {
    groovyVersion = "3"
}
```

Schema:

```groovy
plugins {
    id 'com.blackbuild.klum-ast-schema'
}
```
Model:

```groovy
plugins {
    id 'com.blackbuild.klum-ast-model'
}

klumModel {
    schemas {
        schema project(":schema")
    }
    topLevelScript "my.group.schema.Configuration", "model.Configuration"
    topLevelScript "my.group.schema.server.Target", "model.server.Targets"
}
```
