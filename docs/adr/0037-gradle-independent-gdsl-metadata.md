# Gradle-independent generation of canonical GDSL metadata

Date: 2026-12-28

Status: Accepted

Parent decision: [ADR 0025 — Portable Schema-owned IntelliJ GDSL metadata](0025-portable-schema-gdsl-metadata.md)

Tracking issue: [#1123 — Extract Gradle-independent canonical GDSL metadata generation](https://github.com/klum-dsl/klum-ast/issues/1123)

Implementation plan: [GDSL metadata generation](../implementation/issue-1123-gdsl-metadata-generation.md)

## Context

A Schema Developer building outside Gradle can package an editor classifier, but currently cannot invoke the canonical v1
generator without loading the Gradle plugin and Gradle API. The format is a data transformation. It does not need a Schema
classloader, Groovy, project state, or an editor. The existing producer, generation task, and archive validator share its
implementation.

## Decision

Publish a small Java 17 JAR, `com.blackbuild.klum.ast:klum-ast-gdsl-metadata`. It has no third-party
dependencies. Java/Maven build tooling opts in explicitly. The Gradle plugin takes an ordinary implementation dependency
on the same-version JAR so its producer, task, and archive validator share a single copy of the format. The JAR does not
enter normal Schema, Model, Runtime, or compiler dependency graphs. The BOM may manage its version without adding it to
any graph.

Expose one v1 generation operation and one immutable declaration type in a dedicated package. Java entry point:

```java
import com.blackbuild.klum.ast.gdsl.KlumGdslMetadata;
import com.blackbuild.klum.ast.gdsl.KlumGdslMetadata.Mapping;

import java.util.List;

var entries = KlumGdslMetadata.generate("org.example:environment-schema:1.2.0", List.of(
        new Mapping("environment", ".environment.groovy", "example.Environment"),
        new Mapping("zulu", ".zulu.groovy", "example.Zulu")));
```

The inputs are raw declaration strings and a diagnostic origin. This operation is permanently bound to canonical v1
output. An incompatible format would require a distinct entry point. Passing a list
preserves the ability to report duplicate IDs. The operation validates the complete list before returning an unmodifiable
map of relative entry paths to canonical text, catalog first and then payloads by mapping ID. Encode all values as UTF-8.
The origin labels mapping diagnostics. Publication identity remains the responsibility of the caller that writes the
archive. Known declaration failures use `IllegalArgumentException` with the existing diagnostic text.

The existing formatter remains the sole implementation of v1, including suffix NFC normalization, case sensitivity,
overlap detection, literal rendering, sorted catalog and lowercase hexadecimal SHA-256 over UTF-8 payload bytes. The
Gradle plugin keeps its own lifecycle, caching, outgoing variant, and publication identity checks. The task still prepares
output only after successful validation. Configuration-time and task-time failures remain `GradleException` diagnostics.
The archive reader retains its file context and stale-output diagnostics around core validation.

Support the Java 17+ classpath operation from Java and Maven tooling. The distinct Java package avoids introducing the
split-package condition encountered by #1122. Defer a supported JPMS module name and module-path contract until they are
explicitly approved and qualified. The library produces envelope entries. A classifier packager supplies the `gdsl`
classifier and the `Klum-Schema-Coordinates` and `Klum-Gdsl-Format: 1` manifest attributes agreed in ADR 0025.
IntelliJ discovery and materialization follow the existing contract and qualify independently of this Java API.

## Consequences

The supported contract from the artifact's first release consists of `KlumGdslMetadata.generate`, its nested
`Mapping` record in `com.blackbuild.klum.ast.gdsl`, and the canonical v1 output. Helpers in
`com.blackbuild.klum.ast.gdsl.internal` remain implementation details under ADR 0010 even where the Gradle plugin
needs Java-public access. The dependency-free operation has the same Java shape across the supported Groovy generations
and needs no Groovy runtime itself.

An alternative is to publish the same JAR with an explicit JPMS module from its first release. That would make the module
name and exports part of the compatibility contract and require a named-module consumer fixture in addition to classpath
tests. No confirmed use case presently calls for that promise. Putting the generator in Runtime would eliminate a
coordinate, but would add editor tooling to the ordinary Runtime surface and couple its delivery to that dependency.
