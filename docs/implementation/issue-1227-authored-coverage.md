# Authored Schema and Builder coverage in 4.3

[Issue #1227](https://github.com/klum-dsl/klum-ast/issues/1227) ·
[4.3 placement](https://github.com/klum-dsl/klum-ast/issues/1227#issuecomment-8091072108) ·
[ADR 0015](../adr/0015-generated-schema-runtime-linkage.md#separate-provenance-from-coverage-exclusions-in-43-1227) ·
[User migration](../user/Schema-Provenance.md#migrate-direct-annotation-reads-in-43)

JaCoCo treats a type annotation with `Generated` in its simple name as a class-wide exclusion. Removing that
exclusion exposes authored lines when the annotation is provenance or ABI metadata. The 4.3 emitter records
that information on the same declarations through `SchemaProvenance` and `SchemaBuilderMetadata`. The client
reader reports each class's own declared compiler version and format. The compiler reads old and new Builder
links for binary parent projection. Each old Schema JAR retains its original markers.

Coverage exclusions for generated Schema and Builder operations live on the corresponding methods and
constructors. The projection preserves the prior annotations on the public Builder interface, including assignment
role tags. The private authored Map assignment body stays private and becomes non-synthetic. The generated
String assignment body and the protected dispatch bridges keep their synthetic flags.

## Packaged provenance and binary parent qualification

`GeneratedSchemaProvenanceConsumerTest` compiles the parent and child into separate JARs, projects source mirrors
through AnnoDocimal, and runs statically compiled Groovy and Java consumers with the candidate runtime.
Groovy 4 and 5 also run those consumers as named modules with the existing exports. The Groovy client invokes
the parent's explicit assignment overload and observes the child's override, then verifies a skipped call.
The test removes the child's provenance marker in an isolated negative control to check declared lookup
against a marked parent.

The test defaults to two distinct emitter strings on the current compiler. To qualify an actual earlier producer,
set `legacyProducerClasspath` below to the three original Maven Central JARs
`com.blackbuild.klum.ast:{klum-ast,klum-ast-annotations,klum-ast-runtime}:4.3.0-m.5`, joined with
the platform classpath separator. Only the producer process for the parent uses those artifacts. Child compilation
and the consumer both resolve the candidate. Keep the two results for review.

```sh
./gradlew \
  :klum-ast:test --tests '*GeneratedSchemaProvenanceConsumerTest' \
  :klum-ast:groovy4Tests --tests '*GeneratedSchemaProvenanceConsumerTest' \
  :klum-ast:groovy5Tests --tests '*GeneratedSchemaProvenanceConsumerTest'

./gradlew "-PlegacyProvenanceProducerClasspath=$legacyProducerClasspath" \
  :klum-ast:test --tests '*GeneratedSchemaProvenanceConsumerTest' \
  :klum-ast:groovy4Tests --tests '*GeneratedSchemaProvenanceConsumerTest' \
  :klum-ast:groovy5Tests --tests '*GeneratedSchemaProvenanceConsumerTest'
```

This qualifies the 4.3.0-m.5 parent to candidate child direction. An emitted version string records producer
identity. Compatibility across other releases belongs to [#896](https://github.com/klum-dsl/klum-ast/issues/896).

## Reproduce the standard JaCoCo report

Build the candidate compiler, runtime and annotations JARs with Gradle. Use Java 17, the Groovy 5.1.3 JAR and
JaCoCo 0.8.16 (`org.jacoco.agent` and `org.jacoco.cli` with classifier `nodeps`). Supply a runtime classpath
containing Groovy, the candidate runtime and annotations, and the AnnoDocimal and KlumCast annotations.
Supply a compiler classpath with those JARs plus the candidate compiler, `anno-docimal-ast`,
`anno-docimal-global-ast`, `klum-cast-spi` and `klum-cast-compile`. The build declares the AnnoDocimal and
KlumCast versions in [settings.gradle](../../settings.gradle).

```sh
python3 docs/implementation/fixtures/authored-coverage/qualify.py \
  --java "$JAVA17_HOME/bin/java" \
  --compiler-classpath "$compilerClasspath" --runtime-classpath "$runtimeClasspath" \
  --agent-jar "$jacocoAgentJar" --cli-jar "$jacocoCliJar" \
  /tmp/klum-1227-report
```

The [fixture](fixtures/authored-coverage/AuthoredCoverage.groovy) runs two opposing inputs against the same
compiled directory. The script analyzes those exact classes using the standard JaCoCo CLI and retains execution
data, XML, class files and `javap` line tables in its output directory. It records SHA-256 identities for the inputs.
The assertions cover
the authored getter, moved Builder method, private assignment body and one closure body. The client asserts values
that require the generated configuration method and the assignment wrapper to run. The report asserts that their
names and the dispatch bridge are absent. Groovy's class initializers may still appear in the report.

This is artifact qualification for the combined candidate. The normal Gradle, G3/G4/G5 and packaged-consumer
checks still apply, and final RC selection requires Hive review of the integrated evidence.
