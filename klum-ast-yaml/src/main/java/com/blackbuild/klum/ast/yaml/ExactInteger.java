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

import java.math.BigInteger;
import java.util.HashMap;
import java.util.Map;

final class ExactInteger {
    static final int CHUNK_DIGITS = 1024;

    private ExactInteger() {
    }

    static BigInteger parse(String digits, int radix) {
        int start = 0;
        while (start < digits.length() - 1 && digits.charAt(start) == '0') start++;
        if (digits.length() - start <= CHUNK_DIGITS) return new BigInteger(digits.substring(start), radix);
        return parseChunks(digits, start, digits.length(), radix, new HashMap<>());
    }

    // Parsing one digit group at a time into a growing BigInteger is quadratic on Java 17.
    // Combine similarly sized chunks and reuse the radix powers within this scalar.
    private static BigInteger parseChunks(String digits, int start, int end, int radix, Map<Integer, BigInteger> powers) {
        int length = end - start;
        if (length <= CHUNK_DIGITS) return new BigInteger(digits.substring(start, end), radix);
        int rightLength = length / 2;
        int middle = end - rightLength;
        BigInteger left = parseChunks(digits, start, middle, radix, powers);
        BigInteger right = parseChunks(digits, middle, end, radix, powers);
        BigInteger place = powers.computeIfAbsent(rightLength, exponent -> BigInteger.valueOf(radix).pow(exponent));
        return left.multiply(place).add(right);
    }
}
