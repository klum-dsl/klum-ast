# Schema Compiler Provenance

This implementation-facing reference belongs to [Behind the Curtain](Behind-the-Curtain.md). Most Schema and Model
authors do not need it for ordinary construction.

## Generated compiler provenance

Each transformed Schema class, including abstract Schemas, records its own compiler provenance. The two values are
`format`, currently `1`, and `compilerVersion`, the exact version of the emitting `klum-ast` artifact. Development and RC
suffixes are preserved.

Use `SchemaCompilerProvenance.findDeclared` on the KlumAST 4.3 runtime to read both the `GeneratedSchema` marker on
existing artifacts and the marker emitted by the 4.3 compiler. It returns an empty `Optional` for unmarked types.
This includes interfaces skipped by the transformation, plain Domain API classes, and generated Builders and Factories.
Provenance is declared by each class, so an unmarked subclass of a marked Schema also returns an empty result.

Java:

```java
import com.blackbuild.klum.ast.runtime.SchemaCompilerProvenance;

SchemaCompilerProvenance.findDeclared(WebService.class).ifPresent(provenance -> {
    int format = provenance.format();
    String compilerVersion = provenance.compilerVersion();
    System.out.printf("Schema provenance format %d, compiler %s%n", format, compilerVersion);
});
```

Groovy (See: `GeneratedSchemaProvenanceTest#'each transformed Schema declares its own compiler provenance'`.):

```groovy
import com.blackbuild.klum.ast.DSL
import com.blackbuild.klum.ast.runtime.SchemaCompilerProvenance

@DSL abstract class Service { String name }
@DSL class WebService extends Service { int port }

assert SchemaCompilerProvenance.findDeclared(Service).orElseThrow().format() == 1
assert SchemaCompilerProvenance.findDeclared(WebService).orElseThrow().compilerVersion()
```

The reader requires the KlumAST runtime and its usual dependencies. Schema compilation fails with a
compiler-provenance error if the emitting compiler artifact has missing, blank, or ambiguous version metadata.
Compiler provenance identifies the emitter. Runtime compatibility is a separate concern covered by
[#896](https://github.com/klum-dsl/klum-ast/issues/896).

## Migrate direct annotation reads in 4.3

1. Align the consuming application's dependencies on the 4.3 runtime. Keep existing Schema JARs in place.
2. Replace `type.getDeclaredAnnotation(GeneratedSchema.class)` and its null check with
   `SchemaCompilerProvenance.findDeclared(type)`, as in the examples above. For Schema JARs with the legacy marker,
   the reader supplies the same values. For unmarked JARs, handle the empty result.
3. Upgrade the Schema artifacts as appropriate. Direct `GeneratedSchema` reflection returns `null` on Schemas
   rebuilt with the new emitter. The legacy annotation type remains available for existing JARs.

A regenerated concrete Builder implementation also stops declaring type-level `KlumGenerated`. Tooling should
use the Schema's generated public Builder interface for Builder operations. On existing Builder JARs, direct
reflection can still see the original marker.

Standard JaCoCo can now report authored code on rebuilt Schemas and their Builder implementations, including
explicit getters, moved `@Builder.Method` code and authored assignment bodies. A rebuilt authored assignment body
remains private and now reports `Method.isSynthetic() == false`. Use matching executed and analyzed classes when
comparing coverage across runs.
