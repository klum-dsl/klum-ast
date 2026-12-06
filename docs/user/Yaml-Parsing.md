# Optional YAML codec

`com.blackbuild.klum.ast:klum-ast-yaml` converts between one YAML 1.2 Core document and an ordered Java value tree on Java 17 or later.
Declare the artifact explicitly, with a matching KlumAST BOM or version. Named consumers use
`requires com.blackbuild.klum.ast.yaml;`. The module resolves its parser at runtime and exports only the KlumAST API.
Schema and Model plugins leave the codec dependency choice to the application.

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

## Construct a Model from YAML

The application selects the Schema and checks the parsed root before calling the generated Factory.

(See: `YamlArtifactDocumentaryTest#'separately packaged Java and Groovy #generation YAML consumers preserve construction boundaries'`.)

```java
import java.util.Map;

String source = "service.yaml";
Object tree = yaml.parse("host: yes\n", source);
if (!(tree instanceof Map<?, ?> body)) {
    throw new IllegalArgumentException("Expected a mapping in " + source);
}
Service service = Service.Create.FromStruct("catalog", body, source);
```

```groovy
import com.blackbuild.klum.ast.DSL
import com.blackbuild.klum.ast.Key
import com.blackbuild.klum.ast.yaml.KlumYaml

@DSL class Service {
    @Key String name
    String host
}

def yaml = KlumYaml.builder().build()
def tree = yaml.parse('host: yes', 'service.yaml')
if (!(tree instanceof Map)) throw new IllegalArgumentException('Expected a service mapping')
def service = Service.Create.FromStruct('catalog', (Map) tree, 'service.yaml')
assert service.host == 'yes'
```

With the positional key overload, the YAML body omits `name`. For a self-contained document, include `name` and use
the overload that takes the document and source label. Struct rejects any reached null and executes admitted operations
in document order. Explicit [JSON Schema validation](Json-Schema.md) belongs to the caller. `@Struct.Required` affects
generated input schemas, and normal completed-Model validation still runs during construction.

## Accepted YAML

- Supply exactly one document. An explicit empty document resolves to null. A blank or comment-only stream fails.
  A leading byte order mark is accepted. Within the document, quoted scalars can contain the BOM character.
- Mapping keys must decode as Strings. Repeated decoded keys fail before insertion. `<<` is an ordinary key.
- Core resolves plain booleans and nulls, integers to `BigInteger`, and finite decimal values to `BigDecimal`.
  Plain `yes`, `on` and dates remain Strings. Quote keys such as `"true"` when they must remain Strings.
- Explicit tags may use the standard Core `str`, `bool`, `int`, `float`, `null`, `map` and `seq` tags with
  the matching node kind and value. Directives, anchors, aliases and other tags are rejected.

## Emit an ordered tree

```java
import com.blackbuild.klum.ast.yaml.KlumYaml;
import com.blackbuild.klum.ast.yaml.KlumYamlLimits;
import java.util.LinkedHashMap;
import java.util.List;

var limits = KlumYamlLimits.builder().withOutputBytes(64 * 1024).build();
var yaml = KlumYaml.builder().withLimits(limits).build();
var tree = new LinkedHashMap<String, Object>();
tree.put("name", "catalog");
tree.put("on", "true");
tree.put("modes", List.of("0o10", "ready"));
String document = yaml.emit(tree, "catalog output");
```

(See: `KlumYamlDocumentaryTest#'emit an ordered tree and protect String keys and values'`.)

```groovy
def tree = [name: 'catalog', 'on': 'true', modes: ['0o10', 'ready']]
String document = yaml.emit(tree, 'catalog output')
```

The codec preserves the map's iteration order and the list's element order. It quotes ordinary String values, leaves
ordinary field names plain, and quotes keys such as `"on"` that some decoders interpret as other types. It uses
literal blocks for compatible multiline values and can terminate the document with `...` to preserve final line feeds.
The same ordered tree and configuration produce the same text within a codec version. Presentation may change between
versions.

The caller supplies a stable tree of maps with String keys, lists, Strings, booleans, numbers and null. Supported
numbers are `Byte`, `Short`, `Integer`, `Long`, `BigInteger`, `BigDecimal` and finite `Float` and `Double`. Binary
floating-point numbers become decimals equal to the exact stored values. For example, emitting `0.1d` preserves
the exact binary approximation to one tenth. Reparse retains integer or decimal category. Numeric spelling, original
wrapper class and the sign of floating-point zero may change. Repeated acyclic values expand at each placement.
Cycles and unsupported values fail.

## Limits and failures

`KlumYaml.builder().build()` captures the defaults. Override any setting through the limits builder.

| Builder method | Default | Supported range |
| --- | ---: | ---: |
| `withInputBytes` | 4,194,304 | 1–8,388,608 |
| `withOutputBytes` | 4,194,304 | 1–8,388,608 |
| `withDepth` | 64 | 1–128 |
| `withNodes` | 100,000 | 1–200,000 |
| `withScalarCodePoints` | 262,144 | 1–524,288 |

The root has depth one. Mapping keys and values count as separate nodes. Scalar limits use decoded Unicode code
points and emitted numeric token length. Exact conversion also bounds decimal exponent, scale, and magnitude by the
scalar allowance. The input and output byte limits apply independently. Escaping and indentation count toward the output
limit, and a failed emission returns no text. Each call starts with fresh counters.

`KlumYamlException` provides the operation, reason, supplied source label, and available one-based line and
code-point column. For reached tree errors it also provides an RFC 6901 pointer, with the empty pointer denoting
the root. Emission failures have no input line or column. Treat pointer segments as input data. The diagnostic message uses fixed descriptions and escapes control
characters in the source label.
