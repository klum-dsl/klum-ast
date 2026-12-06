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
package fixture.yaml.client;

import com.blackbuild.klum.ast.runtime.KlumModelException;
import com.blackbuild.klum.ast.runtime.StructuredInputFailure;
import com.blackbuild.klum.ast.yaml.KlumYaml;
import fixture.yaml.schema.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class Main {
    private static final String SOURCE = "service.yaml";

    public static void main(String[] args) {
        KlumYaml yaml = KlumYaml.builder().build();
        checkService(GroovyClient.statically(yaml));
        checkService(GroovyClient.dynamically(yaml));
        checkService(Service.Create.FromStruct("catalog", mapping(yaml.parse("host: yes", SOURCE)), SOURCE));
        checkService(Service.Create.FromStruct(mapping(yaml.parse("name: catalog\nhost: yes", SOURCE)), SOURCE));

        for (String root : List.of("---", "null", "[host]", "yes")) {
            Object value = yaml.parse(root, SOURCE);
            expect(IllegalArgumentException.class, () -> mapping(value));
        }
        KlumModelException nullRoot = expect(KlumModelException.class, () ->
                Service.Create.FromStruct("catalog", (Map<?, ?>) yaml.parse("---", SOURCE), SOURCE));
        check(nullRoot.getStructuredInputFailure().getCategory() == StructuredInputFailure.Category.PAYLOAD_REJECTED,
                "Struct rejects a null root");
        check(nullRoot.getStructuredInputFailure().getSourceLabel().equals(SOURCE)
                && nullRoot.getStructuredInputFailure().getPointer().isEmpty(), "root error uses the Struct label and pointer");
        check(Service.Create.FromStruct("catalog", mapping(yaml.parse("{}", SOURCE)), SOURCE)
                .getHost().equals("default-host"), "omitted Struct.Required uses the default");
        KlumModelException key = expect(KlumModelException.class, () ->
                Service.Create.FromStruct("catalog", mapping(yaml.parse("name: catalog", SOURCE)), SOURCE));
        check(key.getMessage().contains("inner identity is forbidden"), key.getMessage());

        Service.getEVENTS().clear();
        Service.Create.FromStruct("catalog", mapping(yaml.parse("record: first\nrecordAfter: later", SOURCE)), SOURCE);
        check(Service.getEVENTS().equals(List.of("first", "later", "apply")), "both operations are admitted in order");

        Service.getEVENTS().clear();
        KlumModelException missing = expect(KlumModelException.class, () -> Service.Create.FromStruct(
                "catalog", mapping(yaml.parse("record: first\nmodes: [null]\nrecordAfter: later", SOURCE)), SOURCE));
        check(Service.getEVENTS().equals(List.of("first")), "record executes before the reached null");
        check(missing.getStructuredInputFailure().getSourceLabel().equals(SOURCE), "Struct owns the source label");
        if (!missing.getStructuredInputFailure().getPointer().equals("/modes/0")) {
            throw new AssertionError("Struct owns the pointer", missing);
        }

        Service.getEVENTS().clear();
        RuntimeException lifecycle = expect(RuntimeException.class, () -> Service.Create.FromStruct(
                "catalog", mapping(yaml.parse("record: first\nhost: stop", SOURCE)), SOURCE));
        check(Service.getEVENTS().equals(List.of("first", "apply")), "Struct precedes PostApply");
        Throwable original = lifecycle;
        while (original.getCause() != null) {
            if (original instanceof KlumModelException modelFailure) {
                check(modelFailure.getStructuredInputFailure() == null, "PostApply has no Struct location");
            }
            original = original.getCause();
        }
        check(original == Service.getSTOP(), "PostApply retains the original failure");

        Object tree = yaml.parse("z: [{b: yes, a: 9007199254740993.25}, {d: null, c: on}]\na: true", SOURCE);
        Map<String, Object> first = new LinkedHashMap<>();
        first.put("b", "yes");
        first.put("a", new BigDecimal("9007199254740993.25"));
        Map<String, Object> second = new LinkedHashMap<>();
        second.put("d", null);
        second.put("c", "on");
        Map<String, Object> expected = new LinkedHashMap<>();
        expected.put("z", List.of(first, second));
        expected.put("a", true);
        checkOrdered(expected, tree);
        Object reparsed = yaml.parse(yaml.emit(tree, "output"), SOURCE);
        checkOrdered(tree, reparsed);
        Module client = Main.class.getModule();
        if (client.isNamed()) {
            Module parser = ModuleLayer.boot().findModule("org.snakeyaml.engine").orElseThrow();
            check(!client.canRead(parser), "the codec dependency is non-transitive");
        }
        System.out.println("yaml-consumer=passed");
    }

    private static void checkService(Service service) {
        check(service.getName().equals("catalog") && service.getHost().equals("yes"), "constructed service");
    }

    private static Map<?, ?> mapping(Object value) {
        if (value instanceof Map<?, ?> tree) return tree;
        throw new IllegalArgumentException("Expected a mapping in " + SOURCE);
    }

    static void checkOrdered(Object expected, Object actual) {
        check(expected == null ? actual == null : expected.equals(actual), "tree value equality");
        if (expected instanceof Map<?, ?> left && actual instanceof Map<?, ?> right) {
            check(new ArrayList<>(left.keySet()).equals(new ArrayList<>(right.keySet())), "mapping iteration order");
            left.forEach((key, value) -> checkOrdered(value, right.get(key)));
        }
        if (expected instanceof List<?> left && actual instanceof List<?> right) {
            for (int i = 0; i < left.size(); i++) checkOrdered(left.get(i), right.get(i));
        }
    }

    private static <T extends RuntimeException> T expect(Class<T> expected, Runnable action) {
        try {
            action.run();
        } catch (RuntimeException failure) {
            if (expected.isInstance(failure)) return expected.cast(failure);
            throw failure;
        }
        throw new AssertionError("Expected " + expected.getName());
    }

    static void check(boolean condition, String reason) {
        if (!condition) throw new AssertionError(reason);
    }
}
