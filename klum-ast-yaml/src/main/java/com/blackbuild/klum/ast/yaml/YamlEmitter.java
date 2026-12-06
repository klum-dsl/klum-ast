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
package com.blackbuild.klum.ast.yaml;

import com.blackbuild.klum.ast.yaml.KlumYamlException.Reason;
import org.snakeyaml.engine.v2.api.DumpSettings;
import org.snakeyaml.engine.v2.api.StreamDataWriter;
import org.snakeyaml.engine.v2.common.FlowStyle;
import org.snakeyaml.engine.v2.common.ScalarStyle;
import org.snakeyaml.engine.v2.emitter.Emitter;
import org.snakeyaml.engine.v2.events.DocumentEndEvent;
import org.snakeyaml.engine.v2.events.DocumentStartEvent;
import org.snakeyaml.engine.v2.events.ImplicitTuple;
import org.snakeyaml.engine.v2.events.MappingEndEvent;
import org.snakeyaml.engine.v2.events.MappingStartEvent;
import org.snakeyaml.engine.v2.events.ScalarEvent;
import org.snakeyaml.engine.v2.events.SequenceEndEvent;
import org.snakeyaml.engine.v2.events.SequenceStartEvent;
import org.snakeyaml.engine.v2.events.StreamEndEvent;
import org.snakeyaml.engine.v2.events.StreamStartEvent;
import org.snakeyaml.engine.v2.nodes.Tag;
import org.snakeyaml.engine.v2.resolver.CoreScalarResolver;
import org.snakeyaml.engine.v2.scanner.StreamReader;

import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

import static com.blackbuild.klum.ast.yaml.KlumYamlException.OUTPUT_LIMIT_MESSAGE;
import static com.blackbuild.klum.ast.yaml.KlumYamlException.Operation.EMIT;
import static com.blackbuild.klum.ast.yaml.KlumYamlException.Reason.ENCODING;
import static com.blackbuild.klum.ast.yaml.KlumYamlException.Reason.LIMIT;
import static com.blackbuild.klum.ast.yaml.KlumYamlException.Reason.POLICY;
import static com.blackbuild.klum.ast.yaml.StrictYaml.utf8Width;
import static com.blackbuild.klum.ast.yaml.YamlPath.ROOT;

final class YamlEmitter {
    private static final DumpSettings MAPPING_SETTINGS = settings(2);
    private static final DumpSettings SEQUENCE_SETTINGS = settings(0);
    private static final CoreScalarResolver CORE = new CoreScalarResolver(false);
    private static final ImplicitTuple IMPLICIT = new ImplicitTuple(true, true);
    private static final Pattern PLAIN_KEY = Pattern.compile("[A-Za-z_][A-Za-z0-9_./-]*");
    private static final Set<String> LEGACY_KEYS = Set.of("y", "n", "yes", "no", "on", "off");

    private final KlumYamlLimits limits;
    private final String sourceName;
    private final BoundedOutput output = new BoundedOutput();
    private Emitter emitter;
    private final Set<Object> ancestors = Collections.newSetFromMap(new IdentityHashMap<>());
    private int nodes;
    private int numericBytes;
    private boolean terminalLiteral;

    YamlEmitter(KlumYamlLimits limits, String sourceName) {
        this.limits = limits;
        this.sourceName = sourceName;
    }

    private static DumpSettings settings(int indicatorIndent) {
        return DumpSettings.builder().setSplitLines(false)
                .setIndicatorIndent(indicatorIndent).setIndentWithIndicator(true).build();
    }

    String emit(Object tree) {
        emitter = new Emitter(tree instanceof List<?> ? SEQUENCE_SETTINGS : MAPPING_SETTINGS, output);
        emitter.emit(new StreamStartEvent());
        emitter.emit(new DocumentStartEvent(false, Optional.empty(), Map.of()));
        write(tree, ROOT, 1);
        // Keep a terminal literal's line feeds when a caller trims the framed document.
        emitter.emit(new DocumentEndEvent(terminalLiteral));
        emitter.emit(new StreamEndEvent());
        return output.text.toString();
    }

    private void write(Object value, YamlPath path, int depth) {
        admitNode(path, depth);
        terminalLiteral = false;
        if (value instanceof Map<?, ?> map) {
            enter(map, path);
            writeMapping(map, path, depth);
            ancestors.remove(map);
        } else if (value instanceof List<?> list) {
            enter(list, path);
            writeSequence(list, path, depth);
            ancestors.remove(list);
        } else if (value instanceof String text) {
            writeString(text, path, false);
        } else if (value == null || value instanceof Boolean) {
            writePlain(String.valueOf(value), path);
        } else {
            writeNumber(value, path);
        }
    }

    private void admitNode(YamlPath path, int depth) {
        if (depth > limits.getDepth()) throw failure(LIMIT, "Node depth exceeds the limit", path);
        if (++nodes > limits.getNodes()) throw failure(LIMIT, "Node count exceeds the limit", path);
    }

    private void enter(Object container, YamlPath path) {
        if (!ancestors.add(container)) throw failure(POLICY, "Cyclic value tree", path);
    }

    private void writeMapping(Map<?, ?> map, YamlPath path, int depth) {
        emitter.emit(new MappingStartEvent(Optional.empty(), Optional.empty(), true, FlowStyle.BLOCK));
        var keys = new HashSet<String>();
        for (var entry : map.entrySet()) {
            admitNode(path, depth + 1);
            if (!(entry.getKey() instanceof String key)) throw failure(POLICY, "Mapping keys must be strings", path);
            writeString(key, path, true);
            var member = new YamlPath(path, key);
            if (!keys.add(key)) throw failure(POLICY, "Duplicate mapping key", member);
            write(entry.getValue(), member, depth + 1);
        }
        emitter.emit(new MappingEndEvent(Optional.empty(), Optional.empty()));
    }

    private void writeSequence(List<?> list, YamlPath path, int depth) {
        emitter.emit(new SequenceStartEvent(Optional.empty(), Optional.empty(), true, FlowStyle.BLOCK));
        int index = 0;
        for (Object element : list) {
            write(element, new YamlPath(path, Integer.toString(index++)), depth + 1);
        }
        emitter.emit(new SequenceEndEvent(Optional.empty(), Optional.empty()));
    }

    private void writeString(String text, YamlPath path, boolean key) {
        boolean literal = inspectString(text, path) && !key;
        ScalarStyle style = ScalarStyle.DOUBLE_QUOTED;
        if (literal) {
            style = ScalarStyle.LITERAL;
            terminalLiteral = text.endsWith("\n");
        } else if (key && isPlainKey(text)) {
            style = ScalarStyle.PLAIN;
        }
        // A known String tag keeps Engine from treating an empty root scalar as an empty document.
        // Its implicit tuple still omits the tag in the emitted quoted scalar.
        Optional<String> tag = text.isEmpty() ? Optional.of(Tag.STR.getValue()) : Optional.empty();
        emitter.emit(new ScalarEvent(Optional.empty(), tag, IMPLICIT, text, style));
    }

    private boolean inspectString(String text, YamlPath path) {
        int points = 0;
        int bytes = 0;
        int previous = 0;
        boolean multiline = false;
        boolean literal = !text.endsWith(" ");
        int offset = 0;
        while (offset < text.length()) {
            int cp = text.codePointAt(offset);
            if (cp >= Character.MIN_SURROGATE && cp <= Character.MAX_SURROGATE) {
                throw failure(ENCODING, "Malformed Unicode value", path);
            }
            checkScalarSize(++points, path);
            bytes += utf8Width(cp);
            if (bytes > output.remaining()) throw failure(LIMIT, OUTPUT_LIMIT_MESSAGE, path);
            if (cp == '\n') {
                multiline = true;
                literal &= previous != ' ';
            } else {
                // Use literal style only for LF line breaks and unescaped printable content.
                literal &= cp >= 0x20 && cp != 0x85 && StreamReader.isPrintable(cp) && quoteEscape(cp) == null;
            }
            previous = cp;
            offset += Character.charCount(cp);
        }
        return multiline && literal;
    }

    private static boolean isPlainKey(String text) {
        return PLAIN_KEY.matcher(text).matches() && CORE.resolve(text, true).equals(Tag.STR)
                && !LEGACY_KEYS.contains(text.toLowerCase(Locale.ROOT));
    }

    private void writeNumber(Object value, YamlPath path) {
        // Numeric tokens occupy ASCII bytes. Include tokens pending in Engine's event lookahead.
        int remaining = Math.min(output.remaining(), limits.getOutputBytes() - numericBytes);
        var number = new YamlNumber(limits.getScalarCodePoints(), remaining,
                (reason, detail) -> failure(reason, detail, path));
        String text = number.format(value);
        numericBytes += text.length();
        writePlain(text, path);
    }

    private void writePlain(String text, YamlPath path) {
        checkScalarSize(text.length(), path);
        emitter.emit(new ScalarEvent(Optional.empty(), Optional.empty(), IMPLICIT, text, ScalarStyle.PLAIN));
    }

    private void checkScalarSize(int points, YamlPath path) {
        if (points > limits.getScalarCodePoints()) throw failure(LIMIT, "Scalar size exceeds the code point limit", path);
    }

    private KlumYamlException failure(Reason reason, String detail, YamlPath path) {
        return new KlumYamlException(EMIT, sourceName, reason, detail, path == null ? null : path.pointer(), 0, 0);
    }

    private final class BoundedOutput implements StreamDataWriter {
        private final StringBuilder text = new StringBuilder();
        private int bytes;

        int remaining() {
            return limits.getOutputBytes() - bytes;
        }

        @Override
        public void write(String chunk) {
            write(chunk, 0, chunk.length());
        }

        @Override
        public void write(String chunk, int offset, int length) {
            int end = offset + length;
            int start = offset;
            int width = 0;
            int index = offset;
            while (index < end) {
                int cp = chunk.codePointAt(index);
                String escape = quoteEscape(cp);
                if (escape != null) {
                    append(chunk, start, index, width);
                    append(escape, 0, escape.length(), escape.length());
                    start = index + 1;
                    width = 0;
                } else {
                    width += utf8Width(cp);
                    checkRemaining(width);
                }
                index += Character.charCount(cp);
            }
            append(chunk, start, end, width);
        }

        private void append(String chunk, int start, int end, int width) {
            checkRemaining(width);
            text.append(chunk, start, end);
            bytes += width;
        }

        private void checkRemaining(int width) {
            if (width > remaining()) throw failure(LIMIT, OUTPUT_LIMIT_MESSAGE, null);
        }
    }

    // Engine can write these characters raw. Plain keys and literal blocks exclude them,
    // so each occurrence here is already within a double-quoted scalar.
    private static String quoteEscape(int cp) {
        return switch (cp) {
            case 0x7f -> "\\x7f";
            case 0x2028 -> "\\u2028";
            case 0x2029 -> "\\u2029";
            case 0xfeff -> "\\uFEFF";
            default -> null;
        };
    }
}
