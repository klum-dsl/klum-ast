# Optional YAML parsing

`com.blackbuild.klum.ast:klum-ast-yaml` parses one YAML 1.2 Core document into ordinary Java values on Java 17 or later.
Declare the artifact explicitly, with a matching KlumAST BOM or version. Named consumers use
`requires com.blackbuild.klum.ast.yaml;`. The module resolves its parser at runtime and exports only the KlumAST API.
Schema and Model plugins leave the codec dependency choice to the application.

This implementation slice provides parsing. Ordered emission and application-level composition are tracked in
[#1114](https://github.com/klum-dsl/klum-ast/issues/1114).

## Parse a document

```java
import com.blackbuild.klum.ast.yaml.KlumYaml;
import com.blackbuild.klum.ast.yaml.KlumYamlLimits;

var limits = KlumYamlLimits.builder().withInputBytes(64 * 1024).build();
var yaml = KlumYaml.builder().withLimits(limits).build();
Object tree = yaml.parse("name: catalog\nhost: yes\n", "service.yaml");
```

The label `service.yaml` describes input supplied by the caller. The codec also accepts strict UTF-8 bytes.
This example returns a `LinkedHashMap` containing two String values in document order. The other root forms are a
sequence, scalar, or null. Each call returns caller-owned, fresh mutable maps and lists. A configured codec can serve
independent calls concurrently.

Use a map root when passing the tree to [Structured Input](Structured-Input.md#adopt-yaml-for-a-schema). The caller
chooses when to invoke a Factory or Builder. [Jackson integration](Jackson-Integration.md) keeps its own mapper policy.

## Accepted YAML

- Supply exactly one document. An explicit empty document resolves to null. A blank or comment-only stream fails.
  A leading byte order mark is accepted. Within the document, quoted scalars can contain the BOM character.
- Mapping keys must decode as Strings. Repeated decoded keys fail before insertion. `<<` is an ordinary key.
- Core resolves plain booleans and nulls, integers to `BigInteger`, and finite decimal values to `BigDecimal`.
  Plain `yes`, `on` and dates remain Strings. Quote keys such as `"true"` when they must remain Strings.
- Explicit tags may use the standard Core `str`, `bool`, `int`, `float`, `null`, `map` and `seq` tags with
  the matching node kind and value. Directives, anchors, aliases and other tags are rejected.

## Limits and failures

`KlumYaml.builder().build()` captures the defaults. Override any setting through the limits builder.

| Builder method | Default | Supported range |
| --- | ---: | ---: |
| `withInputBytes` | 4,194,304 | 1–8,388,608 |
| `withDepth` | 64 | 1–128 |
| `withNodes` | 100,000 | 1–200,000 |
| `withScalarCodePoints` | 262,144 | 1–524,288 |

The root has depth one. Mapping keys and values count as separate nodes. Scalar limits use decoded Unicode code
points. Exact conversion also bounds decimal exponent, scale, and magnitude by the scalar allowance. Each call
starts with fresh counters.

`KlumYamlException` provides the operation, reason, supplied source label, and available one-based line and
code-point column. For reached tree errors it also provides an RFC 6901 pointer, with the empty pointer denoting
the root. Treat pointer segments as input data. The diagnostic message uses fixed descriptions and escapes control
characters in the source label.
