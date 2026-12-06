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

import java.util.Objects;

/**
 * Converts between one YAML 1.2 Core document and an ordered Java value tree.
 * Consumers may implement this interface for their own test doubles.
 */
public interface KlumYaml {

    /**
     * Parses Unicode text. Input limits count the bytes of its UTF-8 representation.
     *
     * @param text complete document
     * @param sourceName nonempty diagnostic label
     * @return the decoded tree, possibly null
     * @throws KlumYamlException if parsing fails
     */
    Object parse(String text, String sourceName);

    /**
     * Parses strict UTF-8 bytes.
     *
     * @param utf8 complete document encoded as UTF-8
     * @param sourceName nonempty diagnostic label
     * @return the decoded tree, possibly null
     * @throws KlumYamlException if parsing fails
     */
    Object parse(byte[] utf8, String sourceName);

    /**
     * Emits one document from a stable, acyclic tree of String-keyed maps, lists, strings,
     * booleans, supported finite numbers and null. Traversal follows the caller's iteration order.
     *
     * @param tree root value, which may be null
     * @param sourceName nonempty diagnostic label
     * @return the complete YAML document
     * @throws KlumYamlException if emission fails
     */
    String emit(Object tree, String sourceName);

    /** @return a builder configured with the default limits */
    static Builder builder() {
        return new Builder();
    }

    /** Configures the built-in implementation. */
    final class Builder {
        private KlumYamlLimits limits = KlumYamlLimits.builder().build();

        private Builder() {
        }

        /**
         * @param limits limits to capture on build
         * @return this builder
         */
        public Builder withLimits(KlumYamlLimits limits) {
            this.limits = Objects.requireNonNull(limits, "limits");
            return this;
        }

        /** @return a reusable codec with independent budgets for each call */
        public KlumYaml build() {
            return new StrictYaml(limits);
        }
    }
}
