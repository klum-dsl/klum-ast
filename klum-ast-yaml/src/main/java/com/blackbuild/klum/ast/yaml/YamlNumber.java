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

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.function.BiFunction;

import static com.blackbuild.klum.ast.yaml.KlumYamlException.OUTPUT_LIMIT_MESSAGE;
import static com.blackbuild.klum.ast.yaml.KlumYamlException.Reason.LIMIT;
import static com.blackbuild.klum.ast.yaml.KlumYamlException.Reason.VALUE;

final class YamlNumber {
    private final int scalarLimit;
    private final int remainingBytes;
    private final BiFunction<Reason, String, KlumYamlException> failure;

    YamlNumber(int scalarLimit, int remainingBytes, BiFunction<Reason, String, KlumYamlException> failure) {
        this.scalarLimit = scalarLimit;
        this.remainingBytes = remainingBytes;
        this.failure = failure;
    }

    String format(Object value) {
        Class<?> type = value.getClass();
        String text;
        if (type == BigInteger.class) {
            BigInteger integer = (BigInteger) value;
            checkDigits(minimumDigits(integer), integer.signum() < 0, 0);
            text = integer.toString();
        } else if (type == BigDecimal.class) {
            text = decimal((BigDecimal) value);
        } else if (value instanceof Float || value instanceof Double) {
            text = binaryDecimal(((Number) value).doubleValue());
        } else if (value instanceof Byte || value instanceof Short || value instanceof Integer || value instanceof Long) {
            text = value.toString();
        } else {
            throw failure.apply(VALUE, "Unsupported YAML tree value");
        }
        checkTokenLength(text.length());
        return text;
    }

    @SuppressWarnings("java:S2111") // This constructor preserves the exact stored binary value.
    private String binaryDecimal(double binary) {
        if (!Double.isFinite(binary)) throw failure.apply(VALUE, "Nonfinite decimal");
        checkScale(binaryScale(binary));
        return decimal(new BigDecimal(binary));
    }

    private String decimal(BigDecimal value) {
        int scale = value.scale();
        checkScale(scale);
        BigInteger unscaled = value.unscaledValue();
        boolean negative = unscaled.signum() < 0;
        int minDigits = minimumDigits(unscaled);
        checkDigits(minDigits, negative, scale == 0 ? 2 : 1);
        if (minDigits - scale - 1 > scalarLimit) throw failure.apply(LIMIT, "Decimal magnitude exceeds the limit");

        // The lower bound caps conversion work. The exact digit count can differ near the boundary.
        String signedDigits = unscaled.toString();
        String digits = negative ? signedDigits.substring(1) : signedDigits;
        int exponent = digits.length() - scale - 1;
        if (Math.abs(exponent) > scalarLimit) throw failure.apply(LIMIT, "Decimal magnitude exceeds the limit");
        if (scale == 0) return signedDigits + ".0";

        // Use the BigDecimal decimal layout with bounded padding and an explicit exponent for large scales.
        String sign = negative ? "-" : "";
        if (scale > 0 && exponent >= -6) {
            int point = digits.length() - scale;
            if (point > 0) return sign + digits.substring(0, point) + "." + digits.substring(point);
            return sign + "0." + "0".repeat(-point) + digits;
        }
        String fraction = digits.length() == 1 ? "" : "." + digits.substring(1);
        return sign + digits.charAt(0) + fraction + "E" + (exponent >= 0 ? "+" : "") + exponent;
    }

    private void checkScale(int scale) {
        if (Math.abs((long) scale) > scalarLimit) throw failure.apply(LIMIT, "Decimal scale exceeds the limit");
    }

    // After cancelling powers of two in the significand, a denominator of 2^n needs n decimal places.
    private static int binaryScale(double value) {
        if (value == 0) return 0;
        int exponent = Math.getExponent(value);
        long leadingBit = 1L << 52;
        long significand = Double.doubleToRawLongBits(value) & (leadingBit - 1);
        if (exponent >= Double.MIN_EXPONENT) significand |= leadingBit;
        return Math.max(0, 52 - Math.max(exponent, Double.MIN_EXPONENT) - Long.numberOfTrailingZeros(significand));
    }

    private void checkDigits(int digits, boolean negative, int overhead) {
        checkTokenLength(digits + (negative ? 1 : 0) + overhead);
    }

    private void checkTokenLength(int size) {
        if (size > scalarLimit) throw failure.apply(LIMIT, "Numeric token exceeds the scalar limit");
        if (size > remainingBytes) throw failure.apply(LIMIT, OUTPUT_LIMIT_MESSAGE);
    }

    private static int minimumDigits(BigInteger value) {
        // A conservative lower bound using 0.30102 < log10(2). Signed bit length also supplies
        // a lower bound for negative magnitudes without allocating a negated copy.
        return 1 + (int) (Math.max(0, value.bitLength() - 1) * 30102L / 100000L);
    }
}
