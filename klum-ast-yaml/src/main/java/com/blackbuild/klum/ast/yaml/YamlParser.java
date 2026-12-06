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
import org.snakeyaml.engine.v2.api.LoadSettings;
import org.snakeyaml.engine.v2.common.ScalarStyle;
import org.snakeyaml.engine.v2.events.CollectionStartEvent;
import org.snakeyaml.engine.v2.events.Event;
import org.snakeyaml.engine.v2.events.MappingStartEvent;
import org.snakeyaml.engine.v2.events.NodeEvent;
import org.snakeyaml.engine.v2.events.ScalarEvent;
import org.snakeyaml.engine.v2.events.SequenceStartEvent;
import org.snakeyaml.engine.v2.exceptions.Mark;
import org.snakeyaml.engine.v2.exceptions.MarkedYamlEngineException;
import org.snakeyaml.engine.v2.exceptions.ReaderException;
import org.snakeyaml.engine.v2.nodes.Tag;
import org.snakeyaml.engine.v2.parser.ParserImpl;
import org.snakeyaml.engine.v2.resolver.CoreScalarResolver;
import org.snakeyaml.engine.v2.scanner.Scanner;
import org.snakeyaml.engine.v2.scanner.ScannerImpl;
import org.snakeyaml.engine.v2.scanner.StreamReader;
import org.snakeyaml.engine.v2.tokens.ScalarToken;
import org.snakeyaml.engine.v2.tokens.Token;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Optional;

import static com.blackbuild.klum.ast.yaml.KlumYamlException.Reason.LIMIT;
import static com.blackbuild.klum.ast.yaml.KlumYamlException.Reason.POLICY;
import static com.blackbuild.klum.ast.yaml.KlumYamlException.Reason.SYNTAX;
import static com.blackbuild.klum.ast.yaml.KlumYamlException.Reason.VALUE;

final class YamlParser {
    private static final Object URI_DECODER_LOCK = new Object();
    private static final CoreScalarResolver CORE = new CoreScalarResolver(false);
    private static final Path ROOT = new Path(null, "");

    private final KlumYamlLimits limits;
    private final String sourceName;
    private ParserImpl parser;
    private BomCheck bomCheck;
    private int nodes;

    YamlParser(KlumYamlLimits limits, String sourceName) {
        this.limits = limits;
        this.sourceName = sourceName;
    }

    Object parse(String text) {
        // Engine 3.2 shares one mutable URI decoder. Tag properties and %TAG handles
        // both require a literal '!' before the scanner can reach a percent escape.
        if (text.indexOf('%') < 0 || text.indexOf('!') < 0) return readDocument(text, false);
        synchronized (URI_DECODER_LOCK) {
            return readDocument(text, true);
        }
    }

    private Object readDocument(String text, boolean checkTagEscapes) {
        var settings = LoadSettings.builder().setCodePointLimit(limits.getInputBytes()).build();
        var reader = new StreamReader(settings, text);
        int interiorBom = text.indexOf('\uFEFF', 1);
        bomCheck = interiorBom >= 0 ? new BomCheck(text, interiorBom) : null;
        try {
            parser = new ParserImpl(settings, new CheckedScanner(settings, reader, checkTagEscapes ? text : null));
            expect(Event.ID.StreamStart);
            Event start = parser.next();
            if (start.getEventId() == Event.ID.StreamEnd) {
                throw failure(POLICY, "Expected one YAML document", null, start.getStartMark());
            }
            if (start.getEventId() != Event.ID.DocumentStart) throw new IllegalStateException("Expected document start");
            Object tree = read(parser.next(), ROOT, 1);
            expect(Event.ID.DocumentEnd);
            Event end = parser.next();
            if (end.getEventId() == Event.ID.DocumentStart) {
                throw failure(POLICY, "Multiple YAML documents", null, end.getStartMark());
            }
            if (end.getEventId() != Event.ID.StreamEnd) throw new IllegalStateException("Expected stream end");
            return tree;
        } catch (MarkedYamlEngineException ex) {
            throw failure(SYNTAX, "Malformed YAML", null, ex.getProblemMark().or(ex::getContextMark));
        } catch (ReaderException ex) {
            throw invalidSourceCharacter(text, ex);
        }
    }

    private KlumYamlException invalidSourceCharacter(String text, ReaderException ex) {
        String message = "Invalid character in YAML input";
        int offset;
        try {
            offset = text.offsetByCodePoints(0, ex.getPosition());
        } catch (IndexOutOfBoundsException ignored) {
            return failure(SYNTAX, message, null, Optional.empty());
        }
        // Engine reports an absolute code-point index for rejected characters in a decoded source.
        if (offset == text.length() || text.codePointAt(offset) != ex.getCodePoint()) {
            return failure(SYNTAX, message, null, Optional.empty());
        }
        return failureAt(text, SYNTAX, message, null, offset);
    }

    private void expect(Event.ID id) {
        if (parser.next().getEventId() != id) throw new IllegalStateException("Expected " + id);
    }

    private Object read(Event event, Path path, int depth) {
        admitNode(event, path, depth);
        checkIdentity(event, path);
        if (event instanceof ScalarEvent scalar) return readScalar(scalar, path);
        if (event instanceof MappingStartEvent mapping) return readMapping(mapping, path, depth);
        if (event instanceof SequenceStartEvent sequence) return readSequence(sequence, path, depth);
        throw new IllegalStateException("Expected a YAML node");
    }

    private void admitNode(Event event, Path path, int depth) {
        if (depth > limits.getDepth()) throw failure(LIMIT, "Node depth exceeds the limit", path, event.getStartMark());
        if (++nodes > limits.getNodes()) throw failure(LIMIT, "Node count exceeds the limit", path, event.getStartMark());
    }

    private void checkIdentity(Event event, Path path) {
        if (event.getEventId() == Event.ID.Alias) {
            throw failure(POLICY, "YAML aliases are unsupported", path, event.getStartMark());
        }
        if (event instanceof NodeEvent node && node.getAnchor().isPresent()) {
            throw failure(POLICY, "YAML anchors are unsupported", path, event.getStartMark());
        }
    }

    private LinkedHashMap<String, Object> readMapping(MappingStartEvent event, Path path, int depth) {
        checkTag(event, Tag.MAP, path);
        var result = new LinkedHashMap<String, Object>();
        while (!parser.checkEvent(Event.ID.MappingEnd)) {
            Event keyEvent = parser.next();
            admitNode(keyEvent, path, depth + 1);
            checkIdentity(keyEvent, path);
            if (!(keyEvent instanceof ScalarEvent scalar) || !resolveScalar(scalar, path).equals(Tag.STR)) {
                throw failure(POLICY, "Mapping keys must be strings", path, keyEvent.getStartMark());
            }
            String key = scalar.getValue();
            Path member = new Path(path, key);
            if (result.containsKey(key)) {
                throw failure(POLICY, "Duplicate mapping key", member, keyEvent.getStartMark());
            }
            // Every entry consumes at least one node before insertion, so total entries are bounded by nodes minus one.
            result.put(key, read(parser.next(), member, depth + 1));
        }
        expect(Event.ID.MappingEnd);
        return result;
    }

    private ArrayList<Object> readSequence(SequenceStartEvent event, Path path, int depth) {
        checkTag(event, Tag.SEQ, path);
        var result = new ArrayList<>();
        while (!parser.checkEvent(Event.ID.SequenceEnd)) {
            result.add(read(parser.next(), new Path(path, Integer.toString(result.size())), depth + 1));
        }
        expect(Event.ID.SequenceEnd);
        return result;
    }

    private void checkTag(CollectionStartEvent event, Tag expected, Path path) {
        if (!event.getTag().orElse(expected.getValue()).equals(expected.getValue())) {
            throw failure(POLICY, "Unsupported YAML collection tag", path, event.getStartMark());
        }
    }

    private Tag resolveScalar(ScalarEvent event, Path path) {
        checkScalar(event, path);
        if (event.getTag().isPresent()) {
            String tag = event.getTag().orElseThrow();
            if (tag.equals(Tag.STR.getValue())) return Tag.STR;
            if (tag.equals(Tag.BOOL.getValue())) return Tag.BOOL;
            if (tag.equals(Tag.INT.getValue())) return Tag.INT;
            if (tag.equals(Tag.FLOAT.getValue())) return Tag.FLOAT;
            if (tag.equals(Tag.NULL.getValue())) return Tag.NULL;
            throw failure(POLICY, "Unsupported YAML scalar tag", path, event.getStartMark());
        }
        Tag tag = CORE.resolve(event.getValue(), event.isPlain());
        return tag.equals(Tag.ENV_TAG) ? Tag.STR : tag;
    }

    private void checkScalar(ScalarEvent event, Path path) {
        String value = event.getValue();
        int points = 0;
        int offset = 0;
        while (offset < value.length()) {
            int codePoint = value.codePointAt(offset);
            if (codePoint >= Character.MIN_SURROGATE && codePoint <= Character.MAX_SURROGATE) {
                throw failure(SYNTAX, "Invalid Unicode escape", path, event.getStartMark());
            }
            if (++points > limits.getScalarCodePoints()) {
                throw failure(LIMIT, "Scalar size exceeds the code point limit", path, event.getStartMark());
            }
            offset += Character.charCount(codePoint);
        }
    }

    private Object readScalar(ScalarEvent event, Path path) {
        Tag tag = resolveScalar(event, path);
        String value = event.getValue();
        if (tag.equals(Tag.STR)) return value;
        if (tag.equals(Tag.NULL) && (value.isEmpty()
                || !value.equals(" ") && CoreScalarResolver.NULL.matcher(value).matches())) return null;
        if (tag.equals(Tag.BOOL) && CoreScalarResolver.BOOL.matcher(value).matches()) return value.equalsIgnoreCase("true");
        if (tag.equals(Tag.INT) && CoreScalarResolver.INT.matcher(value).matches()) return integer(value, path, event);
        if (tag.equals(Tag.FLOAT) && CoreScalarResolver.FLOAT.matcher(value).matches()) return decimal(value, path, event);
        throw failure(VALUE, "Invalid scalar for its YAML tag", path, event.getStartMark());
    }

    private BigInteger integer(String token, Path path, Event event) {
        // The scalar size check bounds both the token length and the worst-case integer bit length.
        int radix = 10;
        int offset = 0;
        if (token.startsWith("0x")) {
            radix = 16;
            offset = 2;
        } else if (token.startsWith("0o")) {
            radix = 8;
            offset = 2;
        } else if (token.charAt(0) == '+' || token.charAt(0) == '-') {
            offset = 1;
        }
        BigInteger number = ExactInteger.parse(token.substring(offset), radix);
        if (number.bitLength() > 4L * limits.getScalarCodePoints()) {
            throw failure(LIMIT, "Integer magnitude exceeds the limit", path, event.getStartMark());
        }
        return token.charAt(0) == '-' ? number.negate() : number;
    }

    private BigDecimal decimal(String token, Path path, Event event) {
        int start = token.charAt(0) == '+' || token.charAt(0) == '-' ? 1 : 0;
        if (token.charAt(start) == '.' && !isDigit(token.charAt(start + 1))) {
            throw failure(VALUE, "Nonfinite decimal", path, event.getStartMark());
        }
        Significand significand = scanSignificand(token, start);
        int limit = limits.getScalarCodePoints();
        // The decoded token caps precision. Scale and magnitude can still exceed it via a compact exponent.
        int scale = significand.fractionDigits() - exponent(token, significand.end(), limit, path, event);
        if (Math.abs(scale) > limit) {
            throw failure(LIMIT, "Decimal scale exceeds the limit", path, event.getStartMark());
        }
        int precision = significand.precision();
        if (precision != 0 && Math.abs(precision - scale - 1) > limit) {
            throw failure(LIMIT, "Decimal magnitude exceeds the limit", path, event.getStartMark());
        }
        if (precision <= ExactInteger.CHUNK_DIGITS) return new BigDecimal(token);
        String digits = token.substring(start, significand.end()).replace(".", "");
        BigInteger unscaled = ExactInteger.parse(digits, 10);
        return new BigDecimal(token.charAt(0) == '-' ? unscaled.negate() : unscaled, scale);
    }

    private static Significand scanSignificand(String token, int offset) {
        int precision = 0;
        int fractionDigits = 0;
        boolean fraction = false;
        while (offset < token.length()) {
            char current = token.charAt(offset);
            if (current == '.') {
                fraction = true;
            } else if (isDigit(current)) {
                if (fraction) fractionDigits++;
                if (current != '0' || precision != 0) precision++;
            } else {
                break;
            }
            offset++;
        }
        return new Significand(offset, fractionDigits, precision);
    }

    private record Significand(int end, int fractionDigits, int precision) {
    }

    private int exponent(String token, int offset, int limit, Path path, Event event) {
        if (offset == token.length()) return 0;
        char first = token.charAt(++offset);
        boolean negative = first == '-';
        if (negative || first == '+') offset++;
        int absolute = 0;
        for (; offset < token.length(); offset++) {
            absolute = absolute * 10 + token.charAt(offset) - '0';
            if (absolute > limit) {
                throw failure(LIMIT, "Decimal exponent exceeds the limit", path, event.getStartMark());
            }
        }
        return negative ? -absolute : absolute;
    }

    private static boolean isDigit(char character) {
        return character >= '0' && character <= '9';
    }

    private KlumYamlException failure(Reason reason, String message, Path path, Optional<Mark> mark) {
        String pointer = path == null ? null : path.pointer();
        if (bomCheck != null && mark.isPresent()) {
            // Engine excludes even quoted BOMs when advancing columns.
            String text = bomCheck.text;
            int offset = text.offsetByCodePoints(0, mark.orElseThrow().getIndex());
            return failureAt(text, reason, message, pointer, offset);
        }
        return new KlumYamlException(sourceName, reason, message, pointer,
                mark.map(position -> position.getLine() + 1).orElse(0),
                mark.map(position -> position.getColumn() + 1).orElse(0));
    }

    private KlumYamlException failureAt(String text, Reason reason, String message, String pointer, int offset) {
        int line = 1;
        int column = 1;
        int cursor = text.startsWith("\uFEFF") ? 1 : 0;
        while (cursor < offset) {
            int codePoint = text.codePointAt(cursor);
            cursor += Character.charCount(codePoint);
            if (codePoint == '\n' || codePoint == '\r' && (cursor == text.length() || text.charAt(cursor) != '\n')) {
                line++;
                column = 1;
            } else {
                column++;
            }
        }
        return new KlumYamlException(sourceName, reason, message, pointer, line, column);
    }

    private record Path(Path parent, String segment) {
        String pointer() {
            StringBuilder result = new StringBuilder();
            appendTo(result);
            return result.toString();
        }

        private void appendTo(StringBuilder result) {
            if (parent == null) return;
            parent.appendTo(result);
            result.append('/').append(segment.replace("~", "~0").replace("/", "~1"));
        }
    }

    private final class CheckedScanner implements Scanner {
        private final StreamReader reader;
        private final Scanner delegate;
        private final String tagSource;
        private int tagEndIndex;
        private int tagEndOffset;

        CheckedScanner(LoadSettings settings, StreamReader reader, String tagSource) {
            this.reader = reader;
            this.delegate = new ScannerImpl(settings, reader);
            this.tagSource = tagSource;
        }

        @Override
        public boolean checkToken(Token.ID... choices) {
            try {
                return delegate.checkToken(choices);
            } catch (NumberFormatException ex) {
                throw malformedNumber();
            }
        }

        @Override
        public boolean checkToken(Token.ID choice) {
            try {
                return delegate.checkToken(choice);
            } catch (NumberFormatException ex) {
                throw malformedNumber();
            }
        }

        @Override
        public Token peekToken() {
            try {
                return admitToken(delegate.peekToken());
            } catch (NumberFormatException ex) {
                throw malformedNumber();
            }
        }

        @Override
        public Token next() {
            // Engine 3.2 consumes an already queued token here. checkToken and peekToken can scan.
            Token token = admitToken(delegate.next());
            if (tagSource != null && token.getTokenId() == Token.ID.Tag) validateTagEscapes(token);
            return token;
        }

        @Override
        public boolean hasNext() {
            return checkToken();
        }

        @Override
        public void resetDocumentIndex() {
            delegate.resetDocumentIndex();
        }

        private void validateTagEscapes(Token token) {
            int startIndex = token.getStartMark().orElseThrow().getIndex();
            int startOffset = tagSource.offsetByCodePoints(tagEndOffset, startIndex - tagEndIndex);
            tagEndIndex = token.getEndMark().orElseThrow().getIndex();
            tagEndOffset = tagSource.offsetByCodePoints(startOffset, tagEndIndex - startIndex);
            int offset = startOffset;
            while (offset < tagEndOffset) {
                if (tagSource.charAt(offset) != '%') {
                    offset++;
                    continue;
                }
                if (offset + 2 >= tagEndOffset
                        || !isAsciiHex(tagSource.charAt(offset + 1)) || !isAsciiHex(tagSource.charAt(offset + 2))) {
                    throw failureAt(tagSource, SYNTAX, "Malformed YAML tag URI escape", null, offset);
                }
                offset += 3;
            }
        }

        private boolean isAsciiHex(char character) {
            return isDigit(character) || character >= 'A' && character <= 'F' || character >= 'a' && character <= 'f';
        }

        private KlumYamlException malformedNumber() {
            // Engine 3.2 can throw this directly on an overflowing escape or directive number.
            return failure(SYNTAX, "Malformed YAML numeric token", null, reader.getMark());
        }

        private Token admitToken(Token token) {
            if (token.getTokenId() == Token.ID.Directive) {
                throw failure(POLICY, "YAML directives are unsupported", null, token.getStartMark());
            }
            if (bomCheck != null) bomCheck.admit(token);
            return token;
        }
    }

    // Engine accepts raw BOMs as plain content or trivia. Check only sources containing an interior BOM,
    // using the scanner's quoted-token spans instead of interpreting YAML quoting or comments again.
    private final class BomCheck {
        private final String text;
        private int offset;
        private int index;

        BomCheck(String text, int offset) {
            this.text = text;
            this.offset = offset;
            this.index = text.codePointCount(0, offset);
        }

        void admit(Token token) {
            if (offset < 0) return;
            int end = token.getEndMark().orElseThrow().getIndex();
            if (index >= end) return;
            if (index < token.getStartMark().orElseThrow().getIndex() || !isQuoted(token)) {
                throw failureAt(text, SYNTAX, "Unexpected byte order mark", null, offset);
            }
            do {
                int next = text.indexOf('\uFEFF', offset + 1);
                if (next >= 0) index += text.codePointCount(offset, next);
                offset = next;
            } while (offset >= 0 && index < end);
        }

        private boolean isQuoted(Token token) {
            return token instanceof ScalarToken scalar
                    && (scalar.getStyle() == ScalarStyle.DOUBLE_QUOTED || scalar.getStyle() == ScalarStyle.SINGLE_QUOTED);
        }
    }
}
