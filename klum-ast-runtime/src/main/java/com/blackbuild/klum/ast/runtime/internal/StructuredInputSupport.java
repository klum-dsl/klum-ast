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

import com.blackbuild.klum.ast.runtime.KlumBuilder;
import com.blackbuild.klum.ast.runtime.KlumModelException;
import com.blackbuild.klum.ast.runtime.StructuredInputFailure.Category;
import com.blackbuild.klum.ast.runtime.internal.CompiledBuilderSchema.Entry;
import com.blackbuild.klum.ast.runtime.internal.CompiledBuilderSchema.ScalarAlternatives;
import com.blackbuild.klum.ast.runtime.internal.CompiledBuilderSchema.Key;
import com.blackbuild.klum.ast.runtime.internal.CompiledBuilderSchema.Payload;
import com.blackbuild.klum.ast.runtime.internal.CompiledBuilderSchema.Kind;
import com.blackbuild.klum.ast.runtime.internal.CompiledBuilderSchema.Role;
import com.blackbuild.klum.ast.runtime.internal.StructuredInputFailures.Facts;
import com.blackbuild.klum.ast.runtime.internal.StructuredInputFailures.MethodIdentity;
import com.blackbuild.klum.ast.runtime.internal.StructuredInputFailures.Route;
import com.blackbuild.klum.ast.runtime.internal.process.BreadcrumbCollector;
import com.blackbuild.klum.ast.runtime.internal.process.PhaseDriver;
import groovy.lang.Closure;
import groovy.lang.MetaMethod;
import org.codehaus.groovy.runtime.InvokerHelper;
import org.codehaus.groovy.runtime.InvokerInvocationException;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Internal Struct traversal and invocation through the resolved public Builder contract. */
public final class StructuredInputSupport {
    private static final String DOMAIN_NAME = "<domain>";

    private StructuredInputSupport() { }

    public static <T> T readRoot(Class<T> type, Object parsed, String sourceName) {
        return readRoot(type, parsed, sourceName, null);
    }

    public static <T> T readRoot(Class<T> type, Object parsed, String sourceName, Closure<?> overlay) {
        requireSource(sourceName);
        requireConcrete(type, sourceName);
        Domain domain = new Traversal(sourceName).domain(type, parsed, "", Position.ROOT);
        return createRoot(type, domain.key(), domain, overlay);
    }

    public static <T> T readTemplate(Class<T> type, Object parsed, String sourceName) {
        requireSource(sourceName);
        if (type == null || type.isInterface())
            throw new KlumModelException(sourceName + ": structured Template input requires a Schema class");
        Domain domain = new Traversal(sourceName, true).domain(type, parsed, "", Position.TEMPLATE_ROOT);
        return FactoryHelper.doCreateTemplate(type, domain::execute);
    }

    private static void requireConcrete(Class<?> type, String sourceName) {
        if (type == null || type.isInterface() || Modifier.isAbstract(type.getModifiers()))
            throw new KlumModelException(sourceName + ": structured input requires an exact concrete Schema type");
    }

    public static <T> T readRoot(Class<T> type, String rootKey, Object parsed, String sourceName) {
        return readRoot(type, rootKey, parsed, sourceName, null);
    }

    public static <T> T readRoot(Class<T> type, String rootKey, Object parsed, String sourceName, Closure<?> overlay) {
        requireSource(sourceName);
        requireConcrete(type, sourceName);
        Traversal traversal = new Traversal(sourceName);
        Domain domain = traversal.domain(type, parsed, "", Position.EXPLICIT_ROOT);
        if (DslHelper.isKeyed(type) != (rootKey != null))
            throw new KlumModelException(sourceName + ": supply an explicit rootKey for a keyed Schema and null for an unkeyed Schema");
        return createRoot(type, rootKey, domain, overlay);
    }

    private static <T> T createRoot(Class<T> type, String rootKey, Domain domain, Closure<?> overlay) {
        return FactoryHelper.createWithConfiguration(type, rootKey, builder -> {
            domain.execute(builder);
            if (overlay != null) {
                builder.applyOnly(null, (Closure<?>) overlay.clone());
            }
        });
    }

    public static <B extends KlumBuilder<?>> B applyToBuilder(B target, Object parsed, String sourceName) {
        requireSource(sourceName);
        if (!(target instanceof InternalKlumBuilder<?> builder))
            throw new KlumModelException(sourceName + ": structured input requires an active generated Builder");
        PhaseDriver.requireCurrentConstructionSession(builder);
        if (builder.isSealed() || builder.isTemplate()
                || builder.getClass() != GeneratedBuilderSupport.builderTypeFor(builder.getModelType()))
            throw new KlumModelException(sourceName + ": structured input requires an unsealed ordinary generated Builder");
        Domain domain = new Traversal(sourceName).domain(builder.getModelType(), parsed, "", Position.ACTIVE_BUILDER);
        apply(builder, domain);
        return target;
    }

    private static <T> void apply(InternalKlumBuilder<T> builder, Domain domain) {
        builder.applyConfiguration(domain::execute);
    }

    private static void requireSource(String source) {
        if (source == null || source.isEmpty())
            throw new KlumModelException("Structured input requires a nonempty opaque sourceName");
    }

    private static String problemMessage(String source, String path, Class<?> contract, String name,
                                         String expected, Object actual) {
        return source + " at '" + (path.isEmpty() ? "/" : path) + "', external name '" + name
                + "', public Builder " + contract.getName() + ": expected " + expected + "; actual "
                + (actual == null ? "null" : actual.getClass().getName());
    }

    private enum Position {
        ROOT, DIRECT, EXPLICIT_ROOT, ACTIVE_BUILDER, TEMPLATE_ROOT, SCHEMA_CHILD, MAP_VALUE;
        boolean memberKey() { return this == ROOT || this == DIRECT; }
        String authority() {
            return switch (this) {
                case EXPLICIT_ROOT -> "explicit rootKey argument";
                case ACTIVE_BUILDER -> "already allocated active Builder";
                case TEMPLATE_ROOT -> "recipient of the Template";
                case SCHEMA_CHILD -> "Schema key provider";
                case MAP_VALUE -> "outer Map entry key";
                default -> throw new IllegalStateException("Position has no external key authority: " + this);
            };
        }
    }

    private interface Value { Object materialize(); }
    private record Scalar(Object value) implements Value {
        @Override public Object materialize() { return value; }
    }
    private record EnumValue(Class<?> type, String name) implements Value {
        @Override @SuppressWarnings({"unchecked", "rawtypes"})
        public Object materialize() { return Enum.valueOf((Class) type, name); }
    }
    private record Sequence(List<Value> values) implements Value {
        @Override public Object materialize() {
            List<Object> result = new ArrayList<>();
            values.forEach(value -> result.add(value.materialize()));
            return result;
        }
    }
    private record MapItem(String key, Value value) { }
    private record DataMap(List<MapItem> items) implements Value {
        @Override public Object materialize() {
            Map<String, Object> result = new LinkedHashMap<>();
            items.forEach(item -> result.put(item.key(), item.value().materialize()));
            return result;
        }
    }
    /** One reached scope; only its identity is read before allocation, never its remaining body. */
    private record Domain(Traversal traversal, CompiledBuilderSchema plan, Map<?, ?> input,
                          String path, Position position, String key) {
        void execute(InternalKlumBuilder<?> builder) { traversal.executeDomain(this, builder); }
    }

    private record Invocation(String source, String path, Entry entry, Method method) {
        // Only field-backed assignment and owned relationship routes use this name. The resolver always
        // supplies their Schema declaration, and inheritance and naming profiles preserve it.
        private String fieldName() { return entry.route().schemaMember().name(); }

        private String expectedPayload() {
            Payload payload = entry.payload();
            if (entry.role() == Role.PROPERTY && payload.item() != null) payload = payload.item();
            return switch (payload.kind()) {
                case EMPTY_OBJECT -> "empty Map";
                case NESTED_OBJECT -> "domain Map";
                case RAW_DATA -> "RawData root Map with String keys";
                case LIST -> "List";
                case MAP -> "Map with String keys";
                case ENUM -> enumToken(payload.type());
                case SCALAR -> expectedScalar(payload.type());
            };
        }

        private static String expectedScalar(Class<?> type) {
            if (type == boolean.class || type == Boolean.class) return "boolean";
            if (type == String.class || type == CharSequence.class) return "String";
            return type.getTypeName();
        }

        private void recordInvocation(InternalKlumBuilder<?> builder) {
            BuilderDispatchSupport.recordInvocation(builder, entry.operation());
            BreadcrumbCollector.getInstance().setVerb(entry.operation());
        }

        private void invoke(InternalKlumBuilder<?> builder, Object[] arguments, String argumentPath) {
            try {
                MetaMethod selected = InvokerHelper.getMetaClass(builder).pickMethod(method.getName(), method.getParameterTypes());
                if (!entry.contract().isInstance(builder) || selected == null || !selected.isPublic()
                        || !selected.getName().equals(method.getName())
                        || !Arrays.equals(selected.getNativeParameterTypes(), method.getParameterTypes())
                        || !method.getReturnType().isAssignableFrom(selected.getReturnType()))
                    throw new IllegalArgumentException("Groovy selection does not match the recorded public contract signature " + method);
                recordInvocation(builder);
                selected.invoke(builder, arguments);
            } catch (RuntimeException failure) {
                Throwable cause = failure;
                while (cause instanceof InvokerInvocationException && cause.getCause() != null) cause = cause.getCause();
                if (cause instanceof Error error) throw error;
                String message = problemMessage(source, argumentPath, entry.contract(), entry.externalName(),
                        "successful invocation of " + method, arguments.length == 1 ? arguments[0] : arguments);
                throw StructuredInputFailures.wrap(message, cause,
                        entryFacts(Category.SELECTED_INVOCATION_FAILED, source, argumentPath, entry, method, expectedPayload()));
            }
        }
    }

    private static String enumToken(Class<?> type) {
        return "exact structured enum token of " + type.getName();
    }

    private static Facts entryFacts(Category category, String source, String path, Entry entry, Method method, String expected) {
        Route route = entry.route();
        return new Facts(category, source, path, entry.externalName(), route == null ? null : route.schemaMember(),
                MethodIdentity.of(method), route == null ? null : route.converter(), expected);
    }

    private static final class Traversal {
        private static final String ACYCLIC_INPUT = "acyclic input (cyclic container detected)";
        private static final Set<Class<?>> NUMBERS = Set.of(Byte.class, Short.class, Integer.class, Long.class,
                Float.class, Double.class, BigInteger.class, BigDecimal.class);
        private final String source;
        private final InputContractResolver resolver = new InputContractResolver();
        private final Map<Class<?>, CompiledBuilderSchema> plans = new HashMap<>();
        private final Map<Object, Boolean> visiting = new IdentityHashMap<>();
        private final boolean templateRoot;
        private Traversal(String source) { this(source, false); }
        private Traversal(String source, boolean templateRoot) { this.source = source; this.templateRoot = templateRoot; }

        private static String pointer(String parent, String token) {
            return parent + "/" + token.replace("~", "~0").replace("/", "~1");
        }

        private Domain domain(Class<?> model, Object input, String path, Position position) {
            return domain(model, input, path, position, null);
        }

        private Domain domain(Class<?> model, Object input, String path, Position position, Entry relationship) {
            CompiledBuilderSchema plan = plan(model, path);
            if (!(input instanceof Map<?, ?> map))
                throw domainProblem(plan, relationship, path, "domain Map with String keys", input);
            if (visiting.containsKey(input))
                throw domainProblem(plan, relationship, path, ACYCLIC_INPUT, input);
            Key key = plan.key();
            validatePosition(plan, key, position, path, input);
            String inputKey = null;
            if (position.memberKey() && key != null) {
                inputKey = requiredConstructionKey(plan, key, position, path, map);
            }
            return new Domain(this, plan, map, path, position, inputKey);
        }

        private KlumModelException domainProblem(CompiledBuilderSchema plan, Entry relationship, String path, String expected, Object input) {
            Facts facts = relationship == null
                    ? new Facts(Category.PAYLOAD_REJECTED, source, path, null, null, null, null, expected)
                    : entryFacts(Category.PAYLOAD_REJECTED, source, path, relationship, relationship.dispatch(), expected);
            return problem(path, plan.contract(), DOMAIN_NAME, expected, input, null, facts);
        }

        private void executeDomain(Domain domain, InternalKlumBuilder<?> builder) {
            CompiledBuilderSchema plan = domain.plan();
            if (visiting.put(domain.input(), Boolean.TRUE) != null)
                throw domainProblem(plan, null, domain.path(), ACYCLIC_INPUT, domain.input());
            try {
                for (Map.Entry<?, ?> supplied : domain.input().entrySet()) {
                    String name = suppliedName(plan, supplied.getKey(), domain.path());
                    String location = pointer(domain.path(), name);
                    Entry entry = plan.entries().get(name);
                    if (isKeyInput(plan.key(), domain.position(), name, entry)) {
                        // Member identity was required before allocation; external identities reject when reached.
                        if (!domain.position().memberKey()) {
                            constructionKeyValue(plan, plan.key(), domain.position(), location, supplied.getValue());
                        }
                    } else {
                        requireEntry(plan, plan.key(), entry, name, location, supplied.getValue());
                        execute(entry, supplied.getValue(), location, builder);
                    }
                }
            } finally { visiting.remove(domain.input()); }
        }

        private CompiledBuilderSchema plan(Class<?> model, String path) {
            CompiledBuilderSchema known = plans.get(model);
            if (known != null) return known;
            try {
                CompiledBuilderSchema decoded = templateRoot && path.isEmpty()
                        ? resolver.readTemplate(model) : resolver.read(model);
                plans.put(model, decoded); // Register before following ownership so recursive contracts terminate.
                for (Entry entry : decoded.entries().values()) planEntry(entry, path);
                return decoded;
            } catch (KlumModelException failure) {
                throw StructuredInputFailures.wrap(source + " at '" + (path.isEmpty() ? "/" : path) + "': " + failure.getMessage(), failure, null);
            }
        }

        private void planEntry(Entry entry, String path) {
            String entryPath = pointer(path, entry.externalName());
            if (!entry.alternatives().isEmpty()) {
                for (CompiledBuilderSchema.LiteralAlternative alternative : entry.alternatives().values())
                    plan(alternative.payload().type(), pointer(entryPath, alternative.alias()));
            } else if (entry.payload().kind() == Kind.NESTED_OBJECT) {
                plan(entry.payload().type(), entryPath);
            }
        }

        private void validatePosition(CompiledBuilderSchema plan, Key key, Position position, String path, Object input) {
            if (position.memberKey() && key != null) validateMemberKey(plan, key, path, input);
        }

        private String suppliedName(CompiledBuilderSchema plan, Object supplied, String path) {
            if (!(supplied instanceof String name)) {
                String expected = "String domain key";
                throw problem(path, plan.contract(), "<key>", expected, supplied, null,
                        new Facts(Category.PAYLOAD_REJECTED, source, path, null, null, null, null, expected));
            }
            return name;
        }

        private static boolean isKeyInput(Key key, Position position, String name, Entry entry) {
            return key != null && !key.ignored() && name.equals(key.externalName()) && (position.memberKey() || entry == null);
        }

        private String constructionKeyValue(CompiledBuilderSchema plan, Key key, Position position, String path, Object input) {
            if (!position.memberKey()) {
                throw problem(path, plan.contract(), key.externalName(),
                        "no in-document construction key declared by " + key.source() + "; identity belongs to "
                                + position.authority() + "; inner identity is forbidden even if equal", input, null,
                        new Facts(Category.UNADMITTED_INPUT, source, path, null, key.declaration(), null, null, null));
            }
            if (!(input instanceof String text)) {
                throw problem(path, plan.contract(), key.externalName(),
                        "String required construction key declared by " + key.source(), input, null,
                        keyPayloadFailure(key, path));
            }
            return text;
        }

        private void requireEntry(CompiledBuilderSchema plan, Key key, Entry entry, String name, String path, Object input) {
            if (entry != null) return;
            String spelling = key != null && !key.ignored() && !key.nativeName().equals(key.externalName())
                    ? "; accepted construction key spelling is '" + key.externalName() + "' declared by " + key.source() : "";
            throw problem(path, plan.contract(), name,
                    "an admitted entry; unavailable declarations: " + plan.rejections() + spelling, input, null,
                    unadmitted(path));
        }

        private String requiredConstructionKey(CompiledBuilderSchema plan, Key key, Position position,
                                               String path, Map<?, ?> input) {
            // Map lookup may use identity or a comparator; external names always use exact String equality.
            for (Map.Entry<?, ?> supplied : input.entrySet()) {
                if (key.externalName().equals(supplied.getKey())) {
                    return constructionKeyValue(plan, key, position, pointer(path, key.externalName()), supplied.getValue());
                }
            }
            throw problem(pointer(path, key.externalName()), plan.contract(), key.externalName(),
                    "required construction key declared by " + key.source() + " (member is absent)", null, null, keyPayloadFailure(key, null));
        }

        private void validateMemberKey(CompiledBuilderSchema plan, Key key, String path, Object input) {
            if (key.ignored()) {
                throw problem(pointer(path, key.externalName()), plan.contract(), key.externalName(),
                        "available required construction key declared by " + key.source()
                                + "; " + key.ignoreReason() + "; use an explicit rootKey for a root, or Schema derivation/keyed Map for a child", input, null,
                        new Facts(Category.UNADMITTED_INPUT, source, null, null, key.declaration(), null, null, null));
            }
            List<String> collisions = plan.keyCollisions();
            if (!collisions.isEmpty()) {
                throw problem(pointer(path, key.externalName()), plan.contract(), key.externalName(),
                        "unambiguous required construction key; external-name collision: " + key.source() + ", " + String.join(", ", collisions), input, null,
                        unadmitted(null));
            }
        }

        private Facts keyPayloadFailure(Key key, String path) {
            return new Facts(Category.PAYLOAD_REJECTED, source, path, key.externalName(), key.declaration(), null, null, "String");
        }

        private Facts unadmitted(String path) {
            return new Facts(Category.UNADMITTED_INPUT, source, path, null, null, null, null, null);
        }

        private void execute(Entry entry, Object input, String path, InternalKlumBuilder<?> builder) {
            if (entry.scalarAlternatives() != null) {
                executeScalarAlternative(entry, input, path, builder);
                return;
            }
            switch (entry.role()) {
                case RAW_DATA_PROPERTY -> {
                    Object copied = value(entry, entry.payload(), input, path).materialize();
                    Invocation invocation = new Invocation(source, path, entry, null);
                    invocation.recordInvocation(builder);
                    builder.$setInstanceAttribute(invocation.fieldName(), copied);
                }
                case OWNED_OBJECT -> {
                    if (!(input instanceof Map)) throw bad(entry, path, "domain Map for " + entry.payload().type().getName(), input, null);
                    Domain child = domain(entry.payload().type(), input, path, directPosition(entry), entry);
                    Invocation invocation = new Invocation(source, path, entry, null);
                    invocation.recordInvocation(builder);
                    builder.createSingleChildWithConfiguration(invocation.fieldName(), entry.payload().type(), false,
                            child.key() == null ? entry.fixedChildKey() : child.key(), child::execute);
                }
                case VIRTUAL_OBJECT -> executeVirtualChild(entry, input, path, builder);
                case OWNED_SEQUENCE -> executeSequence(entry, input, path, builder);
                case KEYED_OWNED_MAP -> executeChildren(entry, input, path, builder);
                case LITERAL_ALTERNATIVE_MAP -> executeAlternative(entry, input, path, builder);
                case COMMAND -> {
                    if (!(input instanceof Map<?, ?> map) || !map.isEmpty())
                        throw bad(entry, path, "empty Map for a zero-argument command", input, null);
                    new Invocation(source, path, entry, entry.dispatch()).invoke(builder, new Object[0], path);
                }
                case PROPERTY, OPERATION -> {
                    Invocation invocation = new Invocation(source, path, entry, entry.dispatch());
                    if (entry.role() == Role.PROPERTY && entry.payload().kind() == Kind.LIST) {
                        populateList(invocation, input, builder);
                    } else if (entry.role() == Role.PROPERTY && entry.payload().kind() == Kind.MAP) {
                        populateMap(invocation, input, builder);
                    } else {
                        invocation.invoke(builder, new Object[]{value(entry, entry.payload(), input, path).materialize()}, path);
                    }
                }
            }
        }

        private void executeScalarAlternative(Entry entry, Object input, String path, InternalKlumBuilder<?> builder) {
            ScalarAlternatives family = entry.scalarAlternatives();
            Entry arm;
            if (input instanceof String) {
                arm = family.stringArm();
            } else if (input != null && NUMBERS.contains(input.getClass())) {
                arm = family.integerArm();
            } else {
                throw bad(entry, path, "int32 Number or String", input, null);
            }
            // Conversion and invocation use one recorded signature; a failure never retries the other arm.
            new Invocation(source, path, arm, arm.dispatch()).invoke(builder,
                    new Object[]{value(arm, arm.payload(), input, path).materialize()}, path);
        }

        private void executeVirtualChild(Entry entry, Object input, String path, InternalKlumBuilder<?> builder) {
            if (!(input instanceof Map)) throw bad(entry, path, "domain Map for " + entry.payload().type().getName(), input, null);
            Domain child = domain(entry.payload().type(), input, path, Position.DIRECT, entry);
            Invocation invocation = new Invocation(source, path, entry, entry.dispatch());
            invocation.recordInvocation(builder);
            builder.createVirtualChildWithConfiguration(entry.operation(), entry.payload().type(), child::execute,
                    nested -> invocation.invoke(builder, new Object[]{nested}, path));
        }

        private void executeAlternative(Entry entry, Object input, String path, InternalKlumBuilder<?> builder) {
            if (!(input instanceof Map<?, ?> map))
                throw bad(entry, path, "closed literal alias Map", input, null);
            enter(entry, input, path);
            try {
                BreadcrumbCollector.withInputScope(new Invocation(source, path, entry, null).fieldName(), () -> {
                    executeAliasGroups(entry, map, path, builder);
                    return null;
                });
            } finally { visiting.remove(input); }
        }

        private void executeAliasGroups(Entry entry, Map<?, ?> map, String path, InternalKlumBuilder<?> builder) {
            for (Map.Entry<?, ?> supplied : map.entrySet()) {
                if (!(supplied.getKey() instanceof String alias))
                    throw bad(entry, path, "literal String alias in " + entry.alternatives().keySet(), supplied.getKey(), null);
                String aliasPath = pointer(path, alias);
                var alternative = entry.alternatives().get(alias);
                if (alternative == null) {
                    throw problem(aliasPath, entry.contract(), entry.externalName(),
                            "literal alias in " + entry.alternatives().keySet(), supplied.getValue(), null,
                            entryFacts(Category.UNADMITTED_INPUT, source, aliasPath, entry, null, null));
                }
                executeChildren(entry, supplied.getValue(), aliasPath, builder, alternative);
            }
        }

        private void executeSequence(Entry entry, Object input, String path, InternalKlumBuilder<?> builder) {
            if (!(input instanceof List<?> list)) throw bad(entry, path, "List of child-body Maps", input, null);
            enter(entry, input, path);
            try {
                Invocation invocation = new Invocation(source, path, entry, null);
                for (int index = 0; index < list.size(); index++) {
                    String location = pointer(path, Integer.toString(index));
                    Domain child = domain(entry.payload().type(), list.get(index), location, Position.DIRECT, entry);
                    invocation.recordInvocation(builder);
                    try {
                        builder.addNewDslElementToCollectionWithConfiguration(invocation.fieldName(), entry.payload().type(), false,
                                child.key(), child::execute);
                    } catch (RuntimeException failure) {
                        throw problem(location, entry.contract(), entry.externalName(),
                                "successful ordinary child preparation and attachment", list.get(index), failure, null);
                    }
                }
            } finally { visiting.remove(input); }
        }

        private void executeChildren(Entry entry, Object input, String path, InternalKlumBuilder<?> builder) {
            executeChildren(entry, input, path, builder, null);
        }

        private void executeChildren(Entry entry, Object input, String path, InternalKlumBuilder<?> builder,
                                     CompiledBuilderSchema.LiteralAlternative alternative) {
            if (!(input instanceof Map<?, ?> map))
                throw bad(entry, path, "Map of literal String instance keys to domain Maps", input, null);
            enter(entry, input, path);
            try {
                Invocation invocation = new Invocation(source, path, entry, null);
                for (Map.Entry<?, ?> supplied : map.entrySet()) {
                    if (!(supplied.getKey() instanceof String key))
                        throw bad(entry, path, "String instance key", supplied.getKey(), null);
                    Domain child = domain(alternative == null ? entry.payload().type() : alternative.payload().type(),
                            supplied.getValue(), pointer(path, key), Position.MAP_VALUE, entry);
                    if (alternative == null) {
                        invocation.recordInvocation(builder);
                        builder.addNewDslElementToMapWithConfiguration(invocation.fieldName(), entry.payload().type(), false,
                                key, child::execute);
                    } else {
                        BuilderDispatchSupport.recordInvocation(builder, alternative.alias());
                        BreadcrumbCollector.getInstance().setVerb(alternative.alias());
                        builder.addNewDslElementToMapWithConfiguration(invocation.fieldName(), alternative.payload().type(), true,
                                key, child::execute);
                    }
                }
            } finally { visiting.remove(input); }
        }

        private void populateList(Invocation invocation, Object input, InternalKlumBuilder<?> builder) {
            Entry entry = invocation.entry();
            String path = invocation.path();
            if (!(input instanceof List<?> list)) throw bad(entry, path, "List", input, null);
            enter(entry, input, path);
            try {
                for (int i = 0; i < list.size(); i++) {
                    String location = pointer(path, Integer.toString(i));
                    Object item = value(entry, entry.payload().item(), list.get(i), location).materialize();
                    invocation.invoke(builder, new Object[]{item}, location);
                }
            } finally { visiting.remove(input); }
        }

        private void populateMap(Invocation invocation, Object input, InternalKlumBuilder<?> builder) {
            Entry entry = invocation.entry();
            String path = invocation.path();
            if (!(input instanceof Map<?, ?> map)) throw bad(entry, path, "Map with String keys", input, null);
            enter(entry, input, path);
            try {
                for (Map.Entry<?, ?> supplied : map.entrySet()) {
                    if (!(supplied.getKey() instanceof String key)) throw bad(entry, path, "String data-map key", supplied.getKey(), null);
                    String location = pointer(path, key);
                    Object item = value(entry, entry.payload().item(), supplied.getValue(), location).materialize();
                    invocation.invoke(builder, new Object[]{key, item}, location);
                }
            } finally { visiting.remove(input); }
        }

        private static Position directPosition(Entry entry) {
            if (entry.schemaKey()) return Position.SCHEMA_CHILD;
            return Position.DIRECT;
        }

        private Value value(Entry entry, Payload payload, Object input, String path) {
            if (input == null) throw bad(entry, path, payload.kind() + " " + payload.type().getTypeName(), null, null);
            if ((input instanceof Map || input instanceof List) && visiting.containsKey(input))
                throw bad(entry, path, ACYCLIC_INPUT, input, null);
            return switch (payload.kind()) {
                case RAW_DATA -> new Scalar(rawData(entry, input, path));
                case SCALAR -> scalar(entry, payload.type(), input, path);
                case ENUM -> enumValue(entry, payload.type(), input, path);
                case LIST -> {
                    if (!(input instanceof List<?> list)) throw bad(entry, path, "List", input, null);
                    enter(entry, input, path);
                    try {
                        List<Value> items = new ArrayList<>();
                        for (int i = 0; i < list.size(); i++)
                            items.add(value(entry, payload.item(), list.get(i), pointer(path, Integer.toString(i))));
                        yield new Sequence(List.copyOf(items));
                    } finally { visiting.remove(input); }
                }
                case MAP -> {
                    if (!(input instanceof Map<?, ?> map)) throw bad(entry, path, "Map with String keys", input, null);
                    enter(entry, input, path);
                    try {
                        List<MapItem> items = new ArrayList<>();
                        for (Map.Entry<?, ?> item : map.entrySet()) {
                            if (!(item.getKey() instanceof String key)) throw bad(entry, path, "String data-map key", item.getKey(), null);
                            items.add(new MapItem(key, value(entry, payload.item(), item.getValue(), pointer(path, key))));
                        }
                        yield new DataMap(List.copyOf(items));
                    } finally { visiting.remove(input); }
                }
                case NESTED_OBJECT, EMPTY_OBJECT -> throw bad(entry, path, "a compiler-recorded owned relationship", input, null);
            };
        }

        private Object rawData(Entry entry, Object input, String path) {
            if (!(input instanceof Map<?, ?>)) throw bad(entry, path, "RawData root Map with String keys", input, null);
            return rawValue(entry, input, path);
        }

        private Object rawValue(Entry entry, Object input, String path) {
            if (!(input instanceof Map<?, ?> || input instanceof List<?>)) return rawLeaf(entry, input, path);
            enter(entry, input, path);
            try {
                if (input instanceof Map<?, ?> map) return rawMap(entry, map, path);
                List<Object> copy = new ArrayList<>();
                int index = 0;
                for (Object item : (List<?>) input) {
                    copy.add(rawValue(entry, item, pointer(path, Integer.toString(index++))));
                }
                return copy;
            } finally { visiting.remove(input); }
        }

        private Map<String, Object> rawMap(Entry entry, Map<?, ?> input, String path) {
            Map<String, Object> copy = new LinkedHashMap<>();
            for (Map.Entry<?, ?> item : input.entrySet()) {
                if (!(item.getKey() instanceof String key)) {
                    throw bad(entry, path, "String RawData key", item.getKey(), null);
                }
                copy.put(key, rawValue(entry, item.getValue(), pointer(path, key)));
            }
            return copy;
        }

        // RawData requires the exact represented binary value; valueOf would substitute a rounded decimal spelling.
        @SuppressWarnings("java:S2111")
        private Object rawLeaf(Entry entry, Object input, String path) {
            if (input == null || input instanceof String || input instanceof Boolean) return input;
            Class<?> type = input.getClass();
            if (!NUMBERS.contains(type)) throw bad(entry, path, "RawData String, Boolean, null or finite exact number", input, null);
            if (type == BigInteger.class || type == BigDecimal.class) return input;
            if (type == Byte.class || type == Short.class || type == Integer.class || type == Long.class) {
                return BigInteger.valueOf(((Number) input).longValue());
            }
            double value = ((Number) input).doubleValue();
            if (!Double.isFinite(value)) throw bad(entry, path, "finite RawData number", input, null);
            return new BigDecimal(value);
        }

        private Value scalar(Entry entry, Class<?> type, Object input, String path) {
            if (type == String.class || type == CharSequence.class) {
                if (!(input instanceof String)) throw bad(entry, path, "String", input, null);
                return new Scalar(input);
            }
            if (type == boolean.class || type == Boolean.class) {
                if (!(input instanceof Boolean)) throw bad(entry, path, "boolean", input, null);
                return new Scalar(input);
            }
            if (!NUMBERS.contains(input.getClass())) throw bad(entry, path, type.getTypeName(), input, null);
            try {
                BigDecimal number = input instanceof BigDecimal decimal ? decimal : new BigDecimal(input.toString());
                return new Scalar(switch (type.getName()) {
                    case "byte", "java.lang.Byte" -> number.byteValueExact();
                    case "short", "java.lang.Short" -> number.shortValueExact();
                    case "int", "java.lang.Integer" -> number.intValueExact();
                    case "long", "java.lang.Long" -> number.longValueExact();
                    case "java.math.BigInteger" -> number.toBigIntegerExact();
                    case "java.math.BigDecimal" -> number;
                    case "float", "java.lang.Float" -> finiteFloat(number);
                    case "double", "java.lang.Double" -> finiteDouble(number);
                    default -> throw new IllegalArgumentException("Unsupported scalar target " + type.getTypeName());
                });
            } catch (IllegalArgumentException | ArithmeticException failure) {
                throw bad(entry, path, "finite numeric value exactly representable as " + type.getTypeName(), input, failure);
            }
        }

        private static float finiteFloat(BigDecimal number) {
            float result = number.floatValue();
            if (!Float.isFinite(result)) throw new ArithmeticException("Non-finite/overflow float");
            return result;
        }

        private static double finiteDouble(BigDecimal number) {
            double result = number.doubleValue();
            if (!Double.isFinite(result)) throw new ArithmeticException("Non-finite/overflow double");
            return result;
        }

        private Value enumValue(Entry entry, Class<?> type, Object input, String path) {
            String constant = null;
            if (input instanceof String token) {
                try {
                    constant = EnumInputNames.tokens(type).get(token);
                } catch (RuntimeException failure) {
                    throw problem(path, entry.contract(), entry.externalName(),
                            "valid packaged enum declarations for " + type.getName(), input, failure, null);
                }
            }
            if (constant == null)
                throw bad(entry, path, enumToken(type), input, null);
            return new EnumValue(type, constant);
        }

        private void enter(Entry entry, Object container, String path) {
            if (visiting.put(container, Boolean.TRUE) != null)
                throw bad(entry, path, ACYCLIC_INPUT, container, null);
        }

        private KlumModelException problem(String path, Class<?> contract, String name, String expected,
                                           Object actual, Throwable cause, Facts facts) {
            return StructuredInputFailures.wrap(problemMessage(source, path, contract, name, expected, actual), cause, facts);
        }

        private KlumModelException bad(Entry entry, String path, String expected, Object actual, Throwable cause) {
            Method selected = entry.scalarAlternatives() == null ? entry.dispatch() : null;
            return problem(path, entry.contract(), entry.externalName(), expected, actual, cause,
                    entryFacts(Category.PAYLOAD_REJECTED, source, path, entry, selected, expected));
        }
    }
}
