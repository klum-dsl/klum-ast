# #1123 GDSL metadata generation plan

The [accepted ADR](../adr/0037-gradle-independent-gdsl-metadata.md) defines the artifact and supported Java v1 API. [ADR 0025](../adr/0025-portable-schema-gdsl-metadata.md) remains the authority for the v1 envelope.

## Existing behavior

`KlumSchemaGdslProducer` finalizes the Gradle declarations, checks Schema coordinates, and validates before registering
the task and outgoing variant. `GenerateKlumGdslMetadata` validates before deleting existing output and writes its
sorted v1 envelope in UTF-8. The task's map properties cannot hold duplicate keys. The underlying declaration validator
accepts a list and rejects duplicate IDs, including when reading an archive catalog. `KlumGdslArchive` checks the origin
and format, revalidates the catalog, and compares canonical catalog and payload text before accepting an archive.
`KlumGdslProjectValidation` separately rejects project-wide conflicts. It remains at the Gradle edge.

The classifier is `gdsl` on the normal Schema GAV. The reproducible Gradle JAR contains the manifest with
`Klum-Schema-Coordinates` and `Klum-Gdsl-Format: 1`, plus `META-INF/klum-ide/gdsl/v1/mappings.json` and one
`<mapping-id>.gdsl` inside that directory per declaration. ZIP directory entries are allowed. The normal Schema JAR
does not acquire these files. An enabled empty catalog is still an explicit entry. Matching remains case-sensitive, and
normalized suffixes are checked for equal and suffix-contained overlap. Catalog field order and terminal LF are fixed.
The Gradle reader's surrounding archive failures retain the stale-output diagnostic.

## Implementation slices

1. **Extract and route the core.** Add a Java 17 project and migrate the format without changing its algorithm. Add the
   typed generation operation and switch the task, producer, archive reader and other format references in the same commit.
   Keep the plugin dependency implementation-scoped. Move core-level assertions from `KlumGdslMetadataFormatTest` into
   the core, retaining the existing v1 rules and identifying materially changed coverage with `@Issue("1123")`. Run the
   producer, archive, project-catalog and project-wide validation fixtures. Replay pinned task bytes against the new
   adapter, run a separate Java 17 consumer with only the built JAR, and exercise an invalid task action with existing
   output to establish validation-before-cleanup. Check the task's lazy inputs, cache behavior and classifier layout with
   the relevant existing producer fixtures. Use the repository testing risk matrix for Gradle and compatibility lanes.
2. **Qualify publication and document the consumer.** Add the approved artifact to the product inventory, BOM and both
   resolve-back inventories. Check `ReleaseCiWorkflowTest`, coverage aggregation, release inventory documentation and
   any exact product counts, including the finalize evidence notes. Resolve a locally staged publication through an
   isolated Maven consumer, verify the dependency-free POM and compare its output with the Gradle task. Inspect the
   published plugin dependency edge and the normal runtime/compiler dependency graphs. Document Java invocation,
   classifier packaging and the supported boundary in `docs/user/Portable-GDSL.md`, add navigation or migration notes
   as applicable, and update `CHANGES.md`. Keep the live release resolve-back as a separate exact-version qualification.
   Link the issue and check applicable SonarCloud findings at PR time.

Both slices belong to #1123. The second commit brings the publication surface into alignment with the first before any
delivery. The Java contract covers the facade, its immutable Mapping and v1 output on the Java 17+ classpath. Archive parsing,
Gradle lifecycle and IDE integration remain under ADR 0025. A named-module contract would need separate approval and
qualification.

## Coordination with #1233

The initial oracle is the unchanged task at `69fdc983e84c7ae7d476ed0fd4acf8cb8db95d07`. #1233 provides nearby product
inventory conventions. Its JSON Schema projection and loader are independent. Shared files include `settings.gradle`,
the plugin build, release documentation and both resolve-back builds. After verified integration, check the final landed
diff and replay affected verification on the new base. Treat a pinned-source probe as evidence for that pin until replay.

## Local parity evidence at the pinned base

A disposable build compiled the unmodified task, format, classifier task and archive reader from the source pin.
The small classifier fixture reproduced the producer's manifest and reproducible JAR configuration. A separate copy
adapted the task and archive reader to a JDK-only core JAR. A third process compiled and ran a Java consumer against that
same JAR, with no Gradle classes on its classpath. The builds used JDK 17 and Gradle 8.14.4 offline. `jdeps` reported
only `java.base` for the core.

| Case | Result |
| --- | --- |
| Two mappings in both input orders, with a decomposed accent, apostrophe and double quote | The Java consumer and the adapted task produced the same bytes and entry paths as the pinned task. Both Gradle classifiers matched byte for byte and both archive readers accepted them. Reversed inputs yielded identical output. |
| Empty declaration list | All three paths created the same empty catalog. Gradle classifiers matched byte for byte. |
| Invalid ID, slash in suffix and Builder type | Pinned and adapted tasks emitted the same Gradle diagnostic text. The Java consumer reported the same text through `IllegalArgumentException`. |
| Suffix overlap in both orders and NFC-equivalent suffixes | Both task paths and the Java consumer reported the same mapping IDs, normalized suffixes and witness filenames. |
| Duplicate ID | The pinned format validator and Java entrypoint reported the same text. This was exercised below the pinned task's map boundary. |

The two-mapping catalog SHA-256 was
`ef76cd89cb7f68e84b3235a144906d282fc3c9c7963a25027a5d533287fc6781`. Its sample
`environment-schema-1.2.0-gdsl.jar` SHA-256 was
`b5f6b5d99d8c580b5dfc23d00540254e259fecab1d65b24af44a00de204f0fa0`.

The isolated Gradle fixture exercised the pinned task and archive reader directly. It modeled classifier configuration
without applying the repository's full Schema plugin. The probe did not exercise the published dependency graph, Maven
resolution, named-module loading, or IntelliJ. The repository-level producer and archive suites belong to slice 1.

## Local implementation qualification

With JDK 17.0.17 and Gradle 8.14.4, the repository checks for the extraction and release inventories are:

```sh
./gradlew --offline --max-workers=2 :klum-ast-gdsl-metadata:check :klum-ast-gradle-plugin:test \
  --tests '*Gdsl*' --tests '*ReleaseCiWorkflowTest'
```

This covers the Java facade through the relocated Groovy 3 format suite (20 cases) and Gradle through the existing
producer, archive, project catalog, project-wide validation, binary consumer and materialization suites (83 cases).
The binary consumer suite selects Groovy 3, 4 and 5 explicitly. The producer's cache and configuration-cache cases
include relocation and retirement. The invalid-task case verifies that both previously written files survive the error.
`ReleaseCiWorkflowTest` verifies both artifact inventories and the protected release contract (58 cases).

For the artifact rehearsal, stage all Maven publications into a disposable file repository using Gradle's regular
`publishAllPublicationsTo<RepositoryName>Repository` tasks, with `-Prelease.version=4.3.0-gdsl1123-local`.
Add the file repository to copies of the three release consumer builds. Run `verifyPublicMavenProduct`,
`verifyPublicPlugins`, and `verifyPublicProduct` with that exact `-PreleaseVersion` in the respective copies.
The two Maven inventories resolved the metadata JAR, and the marker checks resolved all three marker IDs.
Inspect the generated POMs and Gradle module metadata for the metadata library, the plugin, the BOM and the normal
product modules. The library POM and Gradle variants have zero dependencies. The plugin POM uses runtime scope at
the matching version, the runtime variant contains the dependency, and the BOM manages the same version. The
ordinary product modules have no dependency on the library. It has no class packages in common with the plugin
or Runtime.

Apply the staged Schema plugin by its normal plugin ID to an independent `org.example:environment-schema:1.2.0`
build. Use a simple `@DSL` Schema and build `jar klumGdslJar materializeKlumDslGdsl`; inspect its resolved ordinary
compile, runtime and test graphs for dependency isolation. For the two-mapping replay, use
`environment / .environment.groovy / example.Environment` and `zulu / .cafe\u0301'".groovy / example.Zulu`
(the second suffix contains the combining acute accent U+0301). Repeat in reverse order and with an empty mapping
list. Compare the generated files in `build/generated/klum-gdsl-metadata` with the pinned oracle. Publish the
Schema to the file repository and materialize it from a separate Model build using the exact library GAV and the
versionless `klumGdsl` selection. The rehearsal restricted the Schema group to Gradle Module Metadata so its POM
would not require a separate offline Groovy BOM import. The normal Model compile, runtime and test graphs contained
the Schema and no dependency on the metadata library or Gradle plugin.

Run the Java sample against the built library JAR alone using `javac --release 17 -cp "$jar"` and
`java -cp "$jar:$classes"`, writing the returned text as UTF-8. Resolve the same coordinate from the file
repository via Maven 3.9.11 and `maven-dependency-plugin:3.1.2:build-classpath` with a disposable local Maven
cache containing the plugin dependencies and no staged KlumAST product. Maven resolved exactly one application JAR,
identical to the built JAR. Repeat Java generation with that classpath. `jdeps --multi-release 17 --print-module-deps`
reports only `java.base`.

| Fixture | Canonical catalog SHA-256 | Classifier SHA-256 with matching manifest attribute order |
| --- | --- | --- |
| Two mappings, forward and reverse | `ef76cd89cb7f68e84b3235a144906d282fc3c9c7963a25027a5d533287fc6781` | `b5f6b5d99d8c580b5dfc23d00540254e259fecab1d65b24af44a00de204f0fa0` |
| Empty | `2bee2b8efc11fb1a7266527b6ceb54ab14bce6968c0b3a2c68765f2ab77ba113` | `29c9429de4d002b49faffd740fe07f76241cad0963ae44c61f6bedaa14ad483a` |

Both Java paths and the staged Schema plugin matched every oracle entry byte. Invalid ID, slash in suffix,
Builder type, suffix overlap in both orders, and NFC-equivalent overlap matched the pinned diagnostic text.
The Java list also matched the pinned duplicate-ID diagnostic. The full classifier bytes matched in the replay
with the same order of the two manifest attributes. In a separate JVM the existing `Map.of` used for manifest
attributes serialized them in reverse order. The attribute values, archive layout and canonical entry bytes matched.

The file repository resolves a local rehearsal version. Public registry resolve-back requires a published exact
version. Native editor and named-module qualification are outside this Java API's classpath contract.
