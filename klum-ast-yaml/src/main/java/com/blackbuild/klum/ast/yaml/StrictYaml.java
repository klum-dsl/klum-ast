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

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.util.Objects;

import static com.blackbuild.klum.ast.yaml.KlumYamlException.Reason.ENCODING;
import static com.blackbuild.klum.ast.yaml.KlumYamlException.Reason.LIMIT;

final class StrictYaml implements KlumYaml {
    private static final String INPUT_BYTE_LIMIT_EXCEEDED = "Input exceeds the UTF-8 byte limit";

    private final KlumYamlLimits limits;

    StrictYaml(KlumYamlLimits limits) {
        this.limits = limits;
    }

    @Override
    public Object parse(String text, String sourceName) {
        Objects.requireNonNull(text, "text");
        requireSourceName(sourceName);
        if (text.length() > limits.getInputBytes()) {
            throw failure(sourceName, LIMIT, INPUT_BYTE_LIMIT_EXCEEDED);
        }

        int bytes = 0;
        int offset = 0;
        while (offset < text.length()) {
            int codePoint = text.codePointAt(offset);
            if (codePoint >= Character.MIN_SURROGATE && codePoint <= Character.MAX_SURROGATE) {
                throw failure(sourceName, ENCODING, "Malformed Unicode input");
            }
            bytes += utf8Width(codePoint);
            if (bytes > limits.getInputBytes()) {
                throw failure(sourceName, LIMIT, INPUT_BYTE_LIMIT_EXCEEDED);
            }
            offset += Character.charCount(codePoint);
        }
        return new YamlParser(limits, sourceName).parse(text);
    }

    @Override
    public Object parse(byte[] utf8, String sourceName) {
        Objects.requireNonNull(utf8, "utf8");
        requireSourceName(sourceName);
        if (utf8.length > limits.getInputBytes()) {
            throw failure(sourceName, LIMIT, INPUT_BYTE_LIMIT_EXCEEDED);
        }
        try {
            String text = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(utf8)).toString();
            return new YamlParser(limits, sourceName).parse(text);
        } catch (CharacterCodingException ex) {
            throw failure(sourceName, ENCODING, "Malformed UTF-8 input");
        }
    }

    @Override
    public String emit(Object tree, String sourceName) {
        requireSourceName(sourceName);
        return new YamlEmitter(limits, sourceName).emit(tree);
    }

    static int utf8Width(int codePoint) {
        if (codePoint <= 0x7f) return 1;
        if (codePoint <= 0x7ff) return 2;
        if (codePoint <= 0xffff) return 3;
        return 4;
    }

    private static void requireSourceName(String sourceName) {
        Objects.requireNonNull(sourceName, "sourceName");
        if (sourceName.isEmpty()) throw new IllegalArgumentException("sourceName must not be empty");
    }

    private static KlumYamlException failure(String sourceName, Reason reason, String detail) {
        return new KlumYamlException(sourceName, reason, detail, null, 0, 0);
    }
}
