# #1123 GDSL metadata generation plan

Status: Proposed. The [draft ADR](../adr/0037-gradle-independent-gdsl-metadata.md) owns the pending interface and
artifact decision. [ADR 0025](../adr/0025-portable-schema-gdsl-metadata.md) remains the authority for the v1 envelope.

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

## Proposed slices after design approval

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
delivery. There is no Schema DSL feature or compiler change. A new named-module contract would expand the approval and
fixture scope. Review the interface, artifact identity, stability promise and implementation dependency before slice 1.
The draft does not assign a milestone or reserve a release slot.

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
