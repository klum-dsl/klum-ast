# FAQ

## Why an AST and not just use a ModelBuilder?

A Groovy `ModelBuilder` relies heavily on dynamic methods and properties. In comparison, KlumAST generates a statically
described construction API that can be used with `@TypeChecked` or `@CompileStatic`. It also exposes
`@DelegatesTo` metadata that modern IDEs can use for Builder-closure assistance.

(See: `FAQDocumentaryTest#'configures a generated Builder from a type-checked model script'`.)

```groovy
@DSL
class Deployment {
    String environment
}

@TypeChecked
class TypeCheckedDeploymentConfiguration {
    static Deployment create() {
        Deployment.Create.With {
            environment 'production'
        }
    }
}
```

## Why don't I get code completion in my IDE?

For a current IntelliJ setup, use the Gradle Schema plugin and refresh the generated source mirrors after Schema changes:

```shell
./gradlew createKlumDslSourceMirrors
```

The refresh materializes the packaged IntelliJ GDSL contributors once in the root build directory and registers that
directory with every Schema module, alongside the generated declaration metadata from the mirrors. Neither is compiled
or published source. For Quick
Documentation on compiled declarations, install [AnnoDoc Support for IntelliJ IDEA](https://github.com/blackbuild/annodoc-intellij)
according to its release instructions. [Usage#all-in-one](Usage.md#all-in-one) describes the complete single-project setup. This is the 4.0
preview route; [#469](https://github.com/klum-dsl/klum-ast/issues/469) owns the first-RC real-project field test.

For a separate compiled Schema artifact, a Consumer project can also obtain normal IDE assistance from the generated public
API. The former global GDSL/DSLD setup is not the current setup path.

For a `DelegatingScript` with bare Builder calls, use the 4.1 opt-in
[IntelliJ suffix-mapping workflow](Portable-GDSL.md). The Schema owns the mapping; a Model explicitly consumes its
separate editor metadata. Source authoring needs refreshed Builder mirrors; binary consumers resolve the compiled
public Builder. The qualified contract covers regular non-nested Models in the recorded IntelliJ version, with
nested source-mirror/publication preparation separately tracked in [#826](https://github.com/klum-dsl/klum-ast/issues/826).

## What does the name mean?

KlumAST was formerly called ConfigDSL because its main usage was configuration files. While configuration files remain
one major use case, the project's target has broadened. Hence the renaming.

Klum stands for Konfiguration Library for Unified Modelling — and for turning models into supermodels (_wink, wink_).

Pronounce *Klum* as in German: /klʊm/, with the vowel in English *put*.

## Why another library? What are the differences?

Most DSL approaches fall into two categories:

- Dynamic approaches, such as Groovy's `NodeBuilder`, rely on `methodMissing` and similar features. They can be concise to
  author, but their dynamic surface limits static checks and IDE assistance. External DSL descriptors can supplement some
  IDEs, but do not provide compile-time checking or a portable generated API.

- Hard-wired DSLs define many methods with `Closure` parameters, as parts of the Gradle DSL do. They provide a strong IDE
  experience, but require authors to maintain substantial repetitive construction code.

KlumAST takes the second approach and generates type-safe, static models from annotation-controlled AST transformation,
reducing the boilerplate while retaining an IDE-friendly API.

As an additional bonus, KlumAST separates mutable construction Builders from completed DSL Objects. APIs consuming a
completed model do not see generated mutation methods, making development against a given DSL easier.
