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

import java.io.Serial;
import java.util.Optional;
import java.util.OptionalInt;

/** A rejected YAML operation with a structured diagnostic. */
public final class KlumYamlException extends IllegalArgumentException {
    static final String OUTPUT_LIMIT_MESSAGE = "Output exceeds the UTF-8 byte limit";


    /** The kind of codec operation that failed. */
    public enum Operation {
        /** Parsing caller-supplied YAML. */
        PARSE,
        /** Emitting YAML from a caller-supplied tree. */
        EMIT
    }

    /** The kind of rejection. */
    public enum Reason {
        /** The input is malformed YAML. */
        SYNTAX,
        /** The supplied text or tree contains malformed Unicode or UTF-8. */
        ENCODING,
        /** The document uses a feature outside the accepted YAML policy. */
        POLICY,
        /** The operation exceeded a configured or derived limit. */
        LIMIT,
        /** A scalar has an invalid or unsupported value. */
        VALUE
    }

    @Serial
    private static final long serialVersionUID = 1L;

    /** @serial The kind of codec operation that failed. */
    private final Operation operation;
    /** @serial The caller-supplied diagnostic label. */
    private final String sourceName;
    /** @serial The reason for rejection. */
    private final Reason reason;
    /** @serial The reached RFC 6901 pointer, if known. */
    private final String pointer;
    /** @serial The one-based input line, or zero when absent. */
    private final int line;
    /** @serial The one-based input column, or zero when absent. */
    private final int column;

    KlumYamlException(String sourceName, Reason reason, String detail, String pointer, int line, int column) {
        this(Operation.PARSE, sourceName, reason, detail, pointer, line, column);
    }

    KlumYamlException(Operation operation, String sourceName, Reason reason, String detail,
                      String pointer, int line, int column) {
        super(detail + " in " + escape(sourceName) + (line > 0 ? " (line " + line + ", column " + column + ")" : ""));
        this.operation = operation;
        this.sourceName = sourceName;
        this.reason = reason;
        this.pointer = pointer;
        this.line = line;
        this.column = column;
    }

    /** @return the operation that failed */
    public Operation getOperation() {
        return operation;
    }

    /** @return the original diagnostic label */
    public String getSourceName() {
        return sourceName;
    }

    /** @return the kind of rejection */
    public Reason getReason() {
        return reason;
    }

    /** @return the RFC 6901 pointer, with an empty string denoting the document root */
    public Optional<String> getPointer() {
        return Optional.ofNullable(pointer);
    }

    /** @return the one-based source line, when available */
    public OptionalInt getLine() {
        return line > 0 ? OptionalInt.of(line) : OptionalInt.empty();
    }

    /** @return the one-based source column in code points, when available */
    public OptionalInt getColumn() {
        return column > 0 ? OptionalInt.of(column) : OptionalInt.empty();
    }

    private static String escape(String text) {
        StringBuilder escaped = new StringBuilder(text.length());
        text.codePoints().forEach(codePoint -> {
            switch (Character.getType(codePoint)) {
                case Character.CONTROL, Character.FORMAT, Character.LINE_SEPARATOR,
                        Character.PARAGRAPH_SEPARATOR, Character.SURROGATE ->
                        escaped.append(String.format("\\u%04x", codePoint));
                default -> escaped.appendCodePoint(codePoint);
            }
        });
        return escaped.toString();
    }
}
