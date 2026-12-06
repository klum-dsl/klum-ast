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

import com.blackbuild.klum.ast.jackson.KlumAstModule;
import com.blackbuild.klum.ast.yaml.KlumYaml;
import com.blackbuild.klum.ast.yaml.KlumYamlException;
import com.blackbuild.klum.ast.yaml.KlumYamlLimits;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonPropertyOrder;
import com.fasterxml.jackson.databind.ObjectMapper;
import fixture.yaml.descriptor.Descriptor;
import fixture.yaml.descriptor.Component;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class DescriptorClient {
    @JsonPropertyOrder({"format", "kind", "id", "required", "jars", "labels", "note"})
    abstract static class DescriptorOrder {}

    @JsonPropertyOrder({"type", "jar"})
    abstract static class ComponentOrder {}

    public static void main(String[] args) throws Exception {
        ObjectMapper mapper = new ObjectMapper().registerModule(new KlumAstModule())
                .setSerializationInclusion(JsonInclude.Include.NON_NULL)
                .addMixIn(Descriptor.class, DescriptorOrder.class)
                .addMixIn(Component.class, ComponentOrder.class);
        KlumYaml yaml = KlumYaml.builder().withLimits(KlumYamlLimits.builder()
                .withInputBytes(64 * 1024).withOutputBytes(64 * 1024).build()).build();
        var readerOptions = new LoaderOptions();
        readerOptions.setAllowDuplicateKeys(false);
        var classicReader = new Yaml(new SafeConstructor(readerOptions));

        Map<String, Object> input = new LinkedHashMap<>();
        input.put("format", "1");
        input.put("kind", "application");
        input.put("id", "Grüße-λ-世界-😀");
        input.put("required", true);
        input.put("jars", List.of(entry("example.B", "lib/b.jar"), entry("example.A", "lib/a.jar")));
        Map<String, String> labels = new LinkedHashMap<>();
        labels.put("yes", "on");
        labels.put("on", "a\r\n\tb");
        labels.put("y", "a\u0085b\u2028c\u2029d");
        labels.put("n", "a" + (char) 0 + "b" + (char) 1);
        labels.put("null", "first\nsecond\n\n");
        input.put("labels", labels);

        Descriptor model = Descriptor.Create.FromStruct(input, "descriptor input");
        Map<?, ?> direct = mapper.convertValue(model, LinkedHashMap.class);
        Map<?, ?> viaNode = mapper.convertValue(mapper.valueToTree(model), LinkedHashMap.class);
        Main.checkOrdered(input, direct);
        Main.checkOrdered(input, viaNode);
        Main.checkOrdered(direct, mapper.convertValue(Descriptor.Create.FromStruct(direct), LinkedHashMap.class));

        String text = yaml.emit(direct, "package.yaml");
        Main.check(text.startsWith("format: \"1\"\nkind: \"application\"\n"), "descriptor presentation");
        Main.check(text.contains("  - type: \"example.B\"\n    jar: \"lib/b.jar\"\n"), "nested sequence indentation");
        Main.checkOrdered(direct, yaml.parse(text, "package.yaml"));
        Map<?, ?> decoded = classicReader.load(text);
        Main.checkOrdered(direct, decoded);
        Descriptor rebuilt = Descriptor.Create.FromStruct(decoded, "package.yaml");
        Main.check(rebuilt.getJars().get(0).getOwner() == rebuilt, "trusted Schema reinstates ownership");
        Main.checkOrdered(direct, mapper.convertValue(rebuilt, LinkedHashMap.class));

        Path destination = Path.of(args[0]);
        Files.writeString(destination, text);
        input.put("id", "a" + (char) 0xd800 + "b");
        Map<?, ?> invalidProjection = mapper.convertValue(Descriptor.Create.FromStruct(input), LinkedHashMap.class);
        try {
            String invalid = yaml.emit(invalidProjection, "package.yaml");
            Main.checkOrdered(invalidProjection, classicReader.load(invalid));
            Files.writeString(destination, invalid);
            throw new AssertionError("Expected malformed String to reject");
        } catch (KlumYamlException expected) {
            Main.check(Files.readString(destination).equals(text), "producer validates before replacing output");
        }
        System.out.println("descriptor-consumer=passed");
    }

    private static Map<String, String> entry(String type, String jar) {
        Map<String, String> result = new LinkedHashMap<>();
        result.put("type", type);
        result.put("jar", jar);
        return result;
    }
}
