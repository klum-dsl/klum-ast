/*
 * The MIT License (MIT)
 *
 * Copyright (c) 2015-2026 Stephan Pauxberger
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in all
 * copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
 * SOFTWARE.
 */
package com.blackbuild.klum.ast.runtime.internal;

import com.blackbuild.klum.ast.Required;
import com.blackbuild.klum.ast.Struct.ConstraintProjection.Policy;
import com.blackbuild.klum.ast.Validate;
import com.blackbuild.klum.ast.runtime.KlumFactory;
import com.blackbuild.klum.ast.runtime.internal.CompiledBuilderSchema.ScalarAlternatives;
import com.blackbuild.klum.ast.runtime.internal.CompiledBuilderSchema.ParameterConstraints;
import groovyjarjarasm.asm.AnnotationVisitor;
import groovyjarjarasm.asm.ClassReader;
import groovyjarjarasm.asm.ClassVisitor;
import groovyjarjarasm.asm.Opcodes;

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Modifier;
import java.math.BigInteger;
import java.math.BigDecimal;
import java.net.URISyntaxException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.StringJoiner;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.BiFunction;
import java.util.jar.Attributes;
import java.util.jar.JarFile;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/** Version-pinned internal tool entry. Load it and the matching Runtime in one isolated unnamed module. */
public final class JsonSchemaProjection implements BiFunction<List<String>, List<String>, Map<String, String>> {
    private static final String BUILDER = "_DSL$Builder";
    private static final String DIALECT = "https://json-schema.org/draft/2020-12/schema";
    private static final String STRING_TYPE = "string";
    private static final String ARRAY_TYPE = "array";
    private static final String BOOLEAN_TYPE = "boolean";
    private static final String ITEMS = "items";
    private static final String OBJECT_TYPE = "object";
    private static final String PROPERTIES = "properties";
    private static final String ADDITIONAL_PROPERTIES = "additionalProperties";
    private static final String DESCRIPTION = "description";
    private static final String DEPRECATED_TAG = "@deprecated";
    private static final String MINIMUM = "minimum";
    private static final String MAXIMUM = "maximum";
    private static final String JSON_INDENT = "    ";
    // Skip quoted member values when shortening annotation names or recognizing a compiler closure marker.
    private static final Pattern DECLARATION_TOKEN = Pattern.compile(
            "\"(?:[^\"\\\\]++|\\\\.)*+\"|@(?<annotation>[\\p{javaJavaIdentifierPart}.]+)(?:\\(\\))?"
                    + "|(?<closure>value=<runtime expression: ClosureExpression>)");
    private final Map<String, Object> definitions = new TreeMap<>();
    private final Map<String, String> diagnostics = new TreeMap<>();
    private InputContractResolver resolver;
    private final Map<Class<?>, CompiledBuilderSchema.ConstraintProfile> constraintProfiles = new LinkedHashMap<>();
    private enum KeyPosition { MEMBER, KEYLESS }

    public JsonSchemaProjection() {
        String toolVersion = artifactVersion(JsonSchemaProjection.class);
        String runtimeVersion;
        try {
            runtimeVersion = KlumFactory.class.getPackage().getImplementationVersion();
        } catch (NoClassDefFoundError failure) {
            throw new IllegalArgumentException("JSON Schema tool " + toolVersion
                    + " cannot load klum-ast-runtime from the isolated classpath", failure);
        }
        if (runtimeVersion == null || !runtimeVersion.equals(toolVersion)) {
            throw new IllegalArgumentException("JSON Schema tool " + toolVersion
                    + " requires klum-ast-runtime of the same version; found "
                    + (runtimeVersion == null ? "a Runtime without version metadata" : runtimeVersion));
        }
    }

    private static String artifactVersion(Class<?> type) {
        try (JarFile jar = new JarFile(Path.of(type.getProtectionDomain().getCodeSource().getLocation().toURI()).toFile())) {
            var manifest = jar.getManifest();
            String version = manifest == null ? null : manifest.getMainAttributes().getValue(Attributes.Name.IMPLEMENTATION_VERSION);
            if (version == null) throw new IllegalArgumentException("Missing version metadata in the JSON Schema tool JAR");
            return version;
        } catch (IOException | URISyntaxException failure) {
            throw new IllegalArgumentException("Cannot read the JSON Schema tool JAR version", failure);
        }
    }

    @Override
    public Map<String, String> apply(List<String> roots, List<String> bodyRoots) {
        Map<String, String> result = new LinkedHashMap<>();
        projectRoots(roots, KeyPosition.MEMBER, ".schema.json", result);
        projectRoots(bodyRoots, KeyPosition.KEYLESS, ".builder-body.schema.json", result);
        return result;
    }

    private void projectRoots(List<String> roots, KeyPosition position, String suffix, Map<String, String> result) {
        for (String root : roots.stream().sorted().toList()) {
            definitions.clear();
            constraintProfiles.clear();
            diagnostics.clear();
            try {
                Class<?> builder = Class.forName(builderName(root), false, getClass().getClassLoader());
                resolver = new InputContractResolver();
                String rootDefinition = definition(builder, position, root, root, Set.of());
                Map<String, Object> document = new LinkedHashMap<>();
                document.put("$schema", DIALECT);
                document.put("$ref", reference(rootDefinition));
                document.put("$defs", new TreeMap<>(definitions));
                appendDescription(document, renderAuthoredDescription(RootDocumentation.read(getClass().getModule(), root)));
                document.put("x-klum-unsupported", new TreeMap<>(diagnostics));
                result.put(root + suffix, json(document, 0) + "\n");
            } catch (ClassNotFoundException | IOException | LinkageError | RuntimeException failure) {
                throw new IllegalArgumentException("Cannot generate JSON Schema for root '" + root
                        + "', key position " + position + "; supply the complete resolved Schema/API/runtime/annotation classpath and recompile with generated input enrichment: "
                        + failure.getMessage(), failure);
            }
        }
    }

    /** Load the optional prose reader only after the root contract has resolved, preserving classpath diagnostics. */
    private static final class RootDocumentation {
        private RootDocumentation() { }

        private static String read(Module module, String root) throws IOException {
            try (InputStream bytes = module.getResourceAsStream(root.replace('.', '/') + ".class")) {
                if (bytes == null) return null;
                Visitor documentation = new Visitor();
                new ClassReader(bytes).accept(documentation, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
                return documentation.text;
            }
        }

        /** Only exact Schema prose is inspected; implementation members and unrelated annotations remain untouched. */
        private static final class Visitor extends ClassVisitor {
            private String text;

            private Visitor() {
                super(Opcodes.ASM9);
            }

            @Override
            public AnnotationVisitor visitAnnotation(String descriptor, boolean visible) {
                if (!descriptor.equals("Lcom/blackbuild/annodocimal/annotations/AnnoDoc;")) return null;
                return new AnnotationVisitor(Opcodes.ASM9) {
                    @Override
                    public void visit(String name, Object value) {
                        if (name.equals("value")) text = (String) value;
                    }
                };
            }
        }
    }

    private static String builderName(String root) {
        if (root == null || root.isBlank() || Arrays.stream(root.split("\\.", -1)).anyMatch(part -> part.isEmpty()
                || !Character.isJavaIdentifierStart(part.codePointAt(0))
                || part.codePoints().anyMatch(value -> !Character.isJavaIdentifierPart(value))))
            throw new IllegalArgumentException("Expected a fully qualified DSL Model binary name: " + root);
        if (root.endsWith(BUILDER))
            throw new IllegalArgumentException("Generated Builder names are not rootTypes values; use DSL Model name '"
                    + root.substring(0, root.length() - BUILDER.length()) + "' instead of '" + root + "'");
        return root + BUILDER;
    }

    private String definition(Class<?> builder, KeyPosition position, String source, String rootModel,
                              Set<String> ownedFixed) throws ClassNotFoundException {
        Class<?> factory = Class.forName(builder.getName().substring(0, builder.getName().length() - "Builder".length())
                + "Factory", false, builder.getClassLoader());
        CompiledBuilderSchema schema = resolver.read(builder, factory);
        validateKeyPosition(schema, position, source);
        boolean keyless = position == KeyPosition.KEYLESS;
        String identity = builder.getName() + (keyless && !schema.keyName().isEmpty() ? "::keyless" : "");
        if (!ownedFixed.isEmpty()) identity += "::fixed@" + source;
        if (definitions.containsKey(identity)) return identity;
        if (rootModel != null && !schema.model().getName().equals(rootModel))
            throw new IllegalArgumentException("Resolved Builder contract '" + builder.getName() + "' belongs to DSL Model '"
                    + schema.model().getName() + "', not requested DSL Model '" + rootModel + "'");
        if (Modifier.isAbstract(schema.model().getModifiers()))
            throw new IllegalArgumentException("Abstract root/owned target requires a separately qualified alias policy: " + builder.getName());
        populateDefinition(schema, identity, position, source, ownedFixed);
        return identity;
    }

    private void populateDefinition(CompiledBuilderSchema schema, String identity, KeyPosition position, String source,
                                    Set<String> ownedFixed) throws ClassNotFoundException {
        boolean groupRedefined = collectConstraintProfiles(schema);
        Map<String, Object> object = new LinkedHashMap<>();
        definitions.put(identity, object); // Reserve each position before following recursive ownership.
        Map<String, Object> properties = new TreeMap<>();
        object.put("type", OBJECT_TYPE);
        object.put(PROPERTIES, properties);
        object.put(ADDITIONAL_PROPERTIES, false);
        TreeSet<String> required = new TreeSet<>();
        if (position != KeyPosition.KEYLESS && schema.key() != null) {
            Map<String, Object> key = new LinkedHashMap<>(Map.of("type", STRING_TYPE));
            appendDescription(key, renderAuthoredDescription(schema.key().documentation()));
            deprecate(key, schema.key().sourceDeprecated());
            examples(key, schema.key().examples());
            properties.put(schema.key().externalName(), key);
            required.add(schema.key().externalName());
        }
        for (CompiledBuilderSchema.Entry entry : schema.entries().values()) {
            if (ownedFixed.contains(entry.source()) && entry.rawInputRequired())
                throw unrepresentable(schema, position, source, "fixed field also requires raw input: " + entry.source());
            if (schema.fixedDefault(entry) || ownedFixed.contains(entry.source())) continue;
            properties.put(entry.externalName(), property(entry, groupRedefined, schema.ownedFixedDefaults(entry)));
            if (entry.rawInputRequired()) required.add(entry.externalName());
        }
        if (!required.isEmpty()) object.put("required", List.copyOf(required));
        for (CompiledBuilderSchema.Rejection rejection : schema.rejections())
            diagnostics.put(rejection.source(), rejection.reason());
    }

    private Map<String, Object> literalAlternatives(CompiledBuilderSchema.Entry entry) throws ClassNotFoundException {
        Map<String, Object> properties = new LinkedHashMap<>();
        for (CompiledBuilderSchema.LiteralAlternative alternative : entry.alternatives().values())
            properties.put(alternative.alias(), map(payload(alternative.payload(), keyPosition(entry), entry.source(), Set.of())));
        Map<String, Object> aliases = new LinkedHashMap<>();
        aliases.put("type", OBJECT_TYPE);
        aliases.put(ADDITIONAL_PROPERTIES, false);
        aliases.put(PROPERTIES, properties);
        return aliases;
    }

    private Map<String, Object> property(CompiledBuilderSchema.Entry entry, boolean groupRedefined,
                                         Set<String> ownedFixed) throws ClassNotFoundException {
        if (entry.scalarAlternatives() != null) {
            ScalarAlternatives family = entry.scalarAlternatives();
            return new LinkedHashMap<>(Map.of("anyOf", List.of(
                    familyBranch(family.integerArm(), family.integerConstraints(), groupRedefined),
                    familyBranch(family.stringArm(), family.stringConstraints(), groupRedefined))));
        }
        Map<String, Object> value = entry.role() == CompiledBuilderSchema.Role.LITERAL_ALTERNATIVE_MAP
                ? literalAlternatives(entry) : payload(entry.payload(), keyPosition(entry), entry.source(), ownedFixed);
        if (entry.role() == CompiledBuilderSchema.Role.KEYED_OWNED_MAP)
            value = map(value);
        if (entry.role() == CompiledBuilderSchema.Role.OWNED_SEQUENCE)
            value = new LinkedHashMap<>(Map.of("type", ARRAY_TYPE, ITEMS, value));
        boolean authoredOperation = entry.role() == CompiledBuilderSchema.Role.OPERATION
                || entry.role() == CompiledBuilderSchema.Role.COMMAND || entry.role() == CompiledBuilderSchema.Role.VIRTUAL_OBJECT;
        appendDescription(value, renderAuthoredDescription(authoredOperation ? entry.documentation() : entry.fieldDocumentation()));
        deprecate(value, entry.sourceDeprecated());
        examples(value, entry.examples());
        if (!authoredOperation && entry.payload().kind() != CompiledBuilderSchema.Kind.RAW_DATA) constrain(entry, value, groupRedefined);
        return value;
    }

    private Map<String, Object> familyBranch(CompiledBuilderSchema.Entry arm,
                                            ParameterConstraints constraints,
                                            boolean groupRedefined) throws ClassNotFoundException {
        Map<String, Object> branch = property(arm, groupRedefined, Set.of());
        contributeConstraints(arm, branch, groupRedefined, constraints.policy(), constraints.rules(), ConstraintSite.FAMILY_PARAMETER);
        return branch;
    }

    private static String renderAuthoredDescription(String documentation) {
        if (documentation == null || !documentation.contains(DEPRECATED_TAG)) return documentation;
        List<String> lines = new ArrayList<>(documentation.lines().toList());
        // Normalized Javadoc ends with one line per block tag. Leave occurrences in the body and code blocks alone.
        for (int i = lines.size() - 1; i >= 0 && lines.get(i).startsWith("@"); i--) {
            String line = lines.get(i);
            if (line.equals(DEPRECATED_TAG)) {
                lines.remove(i);
            } else if (line.startsWith(DEPRECATED_TAG + " ")) {
                lines.set(i, "Deprecated: " + line.substring(DEPRECATED_TAG.length() + 1));
            }
        }
        return String.join("\n", lines).stripTrailing();
    }

    private static void examples(Map<String, Object> target, List<String> values) {
        if (!values.isEmpty()) target.put("examples", values);
    }

    private static void deprecate(Map<String, Object> value, boolean sourceDeprecated) {
        if (sourceDeprecated) value.put("deprecated", true);
    }

    private boolean collectConstraintProfiles(CompiledBuilderSchema schema) {
        constraintProfiles.putAll(schema.constraintProfiles());
        return schema.constraintProfiles().values().stream().anyMatch(CompiledBuilderSchema.ConstraintProfile::groupRedefined);
    }

    private void constrain(CompiledBuilderSchema.Entry entry, Map<String, Object> value, boolean groupRedefined) {
        CompiledBuilderSchema.ConstraintProfile profile = constraintProfiles.get(entry.contract());
        String field = entry.source().substring(entry.source().lastIndexOf('#') + 1);
        CompiledBuilderSchema.FieldConstraints constraints = profile.fields().get(field);
        if (constraints == null) throw new IllegalArgumentException("Missing constraint source facts for '" + entry.source()
                + "', external input '" + entry.externalName() + "', public Builder '" + entry.contract().getName()
                + "'; recompile and package the Schema with matching KlumAST versions");
        CompiledBuilderSchema.ConverterConstraints converter = profile.converters().get(field);
        contributeConstraints(entry, value, groupRedefined, constraints.policy(), constraints.rules(),
                converter == null ? ConstraintSite.PROPERTY : ConstraintSite.DOMAIN_VALUE);
        if (converter != null) contributeConverter(entry, value, converter);
    }

    private enum ConstraintSite { PROPERTY, DOMAIN_VALUE, FAMILY_PARAMETER }

    private void contributeConstraints(CompiledBuilderSchema.Entry entry, Map<String, Object> value, boolean groupRedefined,
                                       Policy policy, List<CompiledBuilderSchema.ConstraintRule> rules, ConstraintSite site) {
        List<Map<String, Object>> bounds = new ArrayList<>();
        List<Map<String, Object>> patterns = new ArrayList<>();
        List<String> unenforced = new ArrayList<>();
        boolean requiredLowering = rules.stream().anyMatch(rule -> defaultRule(rule, Required.class))
                && rules.stream().anyMatch(rule -> defaultRule(rule, Validate.class));
        for (CompiledBuilderSchema.ConstraintRule rule : rules) {
            if (policy != Policy.OMIT && !rule.description().isEmpty()) {
                appendDescription(value, rule.description());
            }
            if (rule.origin().equals("DOCUMENTARY")) continue;
            BuiltinConstraintCatalog.Result contribution = constraintContribution(entry, rule, groupRedefined, site);
            bounds.addAll(contribution.bounds());
            patterns.addAll(contribution.patterns());
            if (!suppressConstraintDescription(policy, contribution.projected())
                    && !(requiredLowering && defaultRule(rule, Validate.class))) {
                unenforced.add(runtimeConstraintDescription(policy, rule, contribution, site == ConstraintSite.FAMILY_PARAMETER));
            }
        }
        if (!unenforced.isEmpty()) appendDescription(value, String.join(",\n", unenforced));
        if (policy == Policy.PROJECT) {
            conjoinBounds(value, bounds);
            appendConjunction(value, patterns);
        }
        if (!rules.isEmpty() && policy != Policy.OMIT) {
            value.put("x-klum-constraint-source", entry.source() + (site == ConstraintSite.FAMILY_PARAMETER ? " parameter[0]" : ""));
        }
    }

    private static BuiltinConstraintCatalog.Result constraintContribution(CompiledBuilderSchema.Entry entry,
                                                                         CompiledBuilderSchema.ConstraintRule rule,
                                                                         boolean groupRedefined, ConstraintSite site) {
        return switch (site) {
            case DOMAIN_VALUE -> new BuiltinConstraintCatalog.Result(List.of(), List.of(), "constraint belongs to the converted domain value");
            case FAMILY_PARAMETER -> BuiltinConstraintCatalog.projectFamilyParameter(entry, rule, groupRedefined);
            case PROPERTY -> BuiltinConstraintCatalog.project(entry, rule, groupRedefined);
        };
    }

    private void contributeConverter(CompiledBuilderSchema.Entry entry, Map<String, Object> value,
                                     CompiledBuilderSchema.ConverterConstraints converter) {
        if (converter.policy() == Policy.OMIT) return; // Complete facts were already validated by the resolver.
        List<Map<String, Object>> patterns = new ArrayList<>();
        for (CompiledBuilderSchema.ConstraintRule rule : converter.rules()) {
            BuiltinConstraintCatalog.Result contribution = BuiltinConstraintCatalog.project(entry, rule, false);
            if (converter.policy() == Policy.PROJECT) patterns.addAll(contribution.patterns());
            if (converter.policy() == Policy.TEXT_ONLY || !contribution.projected()) {
                String reason = converter.policy() == Policy.TEXT_ONLY ? "parameter projection policy TEXT_ONLY" : contribution.reason();
                appendDescription(value, "Converter parameter constraint (no runtime parameter enforcement): "
                        + withReason(shortenAnnotations(rule.declaration()), reason));
            }
        }
        appendConjunction(value, patterns);
        if (!converter.rules().isEmpty()) value.put("x-klum-converter-constraint-source", converter.source());
    }

    private static String runtimeConstraintDescription(Policy policy, CompiledBuilderSchema.ConstraintRule rule,
                                                       BuiltinConstraintCatalog.Result contribution, boolean familyParameter) {
        if (closureBackedValidation(rule)) return "custom validation";
        String site = familyParameter ? "parameter" : "field";
        String reason = policy == Policy.TEXT_ONLY ? site + " projection policy TEXT_ONLY" : contribution.reason();
        String declaration = rule.owner().isEmpty() ? rule.declaration() : rule.declaration() + " via " + rule.owner();
        return withReason(shortenAnnotations(declaration), reason);
    }

    private static boolean defaultRule(CompiledBuilderSchema.ConstraintRule rule, Class<?> annotation) {
        return rule.origin().equals("DIRECT") && rule.owner().isEmpty() && rule.annotation().equals(annotation.getName())
                && rule.declaration().equals("@" + annotation.getName() + "()");
    }

    private static boolean closureBackedValidation(CompiledBuilderSchema.ConstraintRule rule) {
        if (!rule.annotation().equals(Validate.class.getName())) return false;
        Matcher token = DECLARATION_TOKEN.matcher(rule.declaration());
        while (token.find()) {
            if (token.group("closure") != null) return true;
        }
        return false;
    }

    private static String shortenAnnotations(String declaration) {
        Matcher token = DECLARATION_TOKEN.matcher(declaration);
        StringBuilder result = new StringBuilder();
        while (token.find()) {
            String annotation = token.group("annotation");
            if (annotation == null) continue;
            String simpleName = annotation.substring(annotation.lastIndexOf('.') + 1).replace('$', '.');
            token.appendReplacement(result, Matcher.quoteReplacement("@" + simpleName));
        }
        return token.appendTail(result).toString();
    }

    private static String withReason(String declaration, String reason) {
        return reason == null ? declaration : declaration + " (" + reason + ")";
    }

    private static boolean suppressConstraintDescription(Policy policy, boolean projected) {
        return policy == Policy.OMIT || policy == Policy.PROJECT && projected;
    }

    @SuppressWarnings("unchecked") // allOf is created here exclusively as a list of assertion maps.
    private static void appendConjunction(Map<String, Object> value, List<Map<String, Object>> additions) {
        if (additions.isEmpty()) return;
        List<Map<String, Object>> conjunction = new ArrayList<>((List<Map<String, Object>>) value.getOrDefault("allOf", List.of()));
        conjunction.addAll(additions);
        value.put("allOf", conjunction);
    }

    private static void conjoinBounds(Map<String, Object> value, List<Map<String, Object>> bounds) {
        // Preserve independent assertions when a keyword is already occupied, including machine bounds.
        List<Map<String, Object>> conjunction = new ArrayList<>();
        for (Map<String, Object> bound : bounds) {
            bound.forEach((keyword, endpoint) -> {
                if (value.putIfAbsent(keyword, endpoint) != null) conjunction.add(bound);
            });
        }
        appendConjunction(value, conjunction);
    }

    private static void appendDescription(Map<String, Object> value, String description) {
        if (description == null || description.isBlank()) return;
        Object existing = value.get(DESCRIPTION);
        value.put(DESCRIPTION, existing == null || existing.toString().isBlank() ? description : existing + "\n" + description);
    }

    private static KeyPosition keyPosition(CompiledBuilderSchema.Entry entry) {
        if (entry.role() == CompiledBuilderSchema.Role.KEYED_OWNED_MAP
                || entry.role() == CompiledBuilderSchema.Role.LITERAL_ALTERNATIVE_MAP
                || entry.schemaKey())
            return KeyPosition.KEYLESS;
        return KeyPosition.MEMBER;
    }

    private static void validateKeyPosition(CompiledBuilderSchema schema, KeyPosition position, String source) {
        if (schema.keyName().isEmpty()) return;
        if (position == KeyPosition.KEYLESS) return;
        CompiledBuilderSchema.Key key = schema.key();
        if (key.ignored())
            throw unrepresentable(schema, position, source, "required construction key " + key.source() + " " + key.ignoreReason());
        List<String> collisions = schema.keyCollisions();
        if (!collisions.isEmpty())
            throw unrepresentable(schema, position, source, "required construction key external-name collision for '"
                    + key.externalName() + "': " + key.source() + ", " + String.join(", ", collisions));
    }

    private static IllegalArgumentException unrepresentable(CompiledBuilderSchema schema, KeyPosition position,
                                                           String source, String reason) {
        return new IllegalArgumentException("Cannot represent admitted input at '" + source + "', public Builder '"
                + schema.contract().getName() + "', key position " + position + ": " + reason);
    }

    private Map<String, Object> payload(CompiledBuilderSchema.Payload payload, KeyPosition position, String source, Set<String> ownedFixed) throws ClassNotFoundException {
        return switch (payload.kind()) {
            case RAW_DATA -> rawData();
            case EMPTY_OBJECT -> new LinkedHashMap<>(Map.of("type", OBJECT_TYPE, PROPERTIES, Map.of(), ADDITIONAL_PROPERTIES, false));
            case SCALAR -> scalar(payload.type());
            case ENUM -> enumeration(payload.type());
            case LIST -> new LinkedHashMap<>(Map.of("type", ARRAY_TYPE, ITEMS, payload(payload.item(), KeyPosition.MEMBER, source, Set.of())));
            case MAP -> map(payload(payload.item(), KeyPosition.MEMBER, source, Set.of()));
            case NESTED_OBJECT -> {
                String identity = definition(payload.builder(), position, source, null, ownedFixed);
                yield new LinkedHashMap<>(Map.of("$ref", reference(identity)));
            }
        };
    }

    private Map<String, Object> rawData() {
        // Generated Builder identities always end in _DSL$Builder (optionally ::keyless), so this is disjoint.
        String identity = "klum::RawDataValue";
        Map<String, Object> ref = Map.of("$ref", reference(identity));
        definitions.computeIfAbsent(identity, ignored -> Map.of("anyOf", List.of(
                map(ref), Map.of("type", ARRAY_TYPE, ITEMS, ref), Map.of("type", STRING_TYPE),
                Map.of("type", BOOLEAN_TYPE), Map.of("type", "number"), Map.of("type", "null"))));
        return map(ref);
    }

    private static Map<String, Object> map(Map<String, Object> values) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("type", OBJECT_TYPE);
        result.put(ADDITIONAL_PROPERTIES, values);
        return result;
    }

    private static Map<String, Object> enumeration(Class<?> type) {
        List<String> names = EnumInputNames.tokens(type).keySet().stream().sorted().toList();
        if (names.isEmpty()) throw new IllegalArgumentException("Empty enum has no representable input values: " + type.getName());
        return new LinkedHashMap<>(Map.of("type", STRING_TYPE, "enum", names));
    }

    private static Map<String, Object> scalar(Class<?> type) {
        Map<String, Object> result = new LinkedHashMap<>();
        String name = type.getName();
        String jsonType = switch (name) {
            case "java.lang.String", "java.lang.CharSequence" -> STRING_TYPE;
            case BOOLEAN_TYPE, "java.lang.Boolean" -> BOOLEAN_TYPE;
            case "float", "double", "java.lang.Float", "java.lang.Double", "java.math.BigDecimal" -> "number";
            default -> "integer";
        };
        result.put("type", jsonType);
        int bits = switch (name) {
            case "byte", "java.lang.Byte" -> 8;
            case "short", "java.lang.Short" -> 16;
            case "int", "java.lang.Integer" -> 32;
            case "long", "java.lang.Long" -> 64;
            default -> 0;
        };
        if (bits != 0) {
            BigInteger limit = BigInteger.ONE.shiftLeft(bits - 1);
            result.put(MINIMUM, limit.negate());
            result.put(MAXIMUM, limit.subtract(BigInteger.ONE));
        }
        return result;
    }

    private static String reference(String identity) {
        return "#/$defs/" + URLEncoder.encode(identity.replace("~", "~0").replace("/", "~1"), StandardCharsets.UTF_8).replace("+", "%20");
    }

    /** Deterministic JSON with exact numeric values and no rendering dependency in runtime or the plugin. */
    private static String json(Object value, int depth) {
        if (value instanceof String string) return quote(string);
        if (value instanceof Map<?, ?> map) {
            Stream<String> members = map.entrySet().stream()
                    .sorted((a, b) -> a.getKey().toString().compareTo(b.getKey().toString()))
                    .map(entry -> quote(entry.getKey().toString()) + ": " + json(entry.getValue(), depth + 1));
            return jsonContainer("{", "}", members, depth);
        }
        if (value instanceof List<?> list) {
            return jsonContainer("[", "]", list.stream().map(item -> json(item, depth + 1)), depth);
        }
        if (value instanceof Boolean || value instanceof BigInteger || value instanceof BigDecimal) return value.toString();
        throw new IllegalArgumentException("Unexpected private JSON value: " + value);
    }

    private static String jsonContainer(String opening, String closing, Stream<String> entries, int depth) {
        String closingIndent = "\n" + JSON_INDENT.repeat(depth);
        String entryIndent = closingIndent + JSON_INDENT;
        StringJoiner result = new StringJoiner("," + entryIndent, opening + entryIndent, closingIndent + closing)
                .setEmptyValue(opening + closing);
        entries.forEachOrdered(result::add);
        return result.toString();
    }

    private static String quote(String value) {
        StringBuilder result = new StringBuilder("\"");
        for (char character : value.toCharArray()) {
            switch (character) {
                case '"' -> result.append("\\\"");
                case '\\' -> result.append("\\\\");
                default -> {
                    if (character < 32 || Character.isSurrogate(character)) result.append(String.format("\\u%04x", (int) character));
                    else result.append(character);
                }
            }
        }
        return result.append('"').toString();
    }
}
