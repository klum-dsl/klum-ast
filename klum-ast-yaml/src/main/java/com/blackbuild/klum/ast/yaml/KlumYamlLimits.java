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

/** Immutable per-document codec limits. A root node has depth one and mapping keys count as nodes. */
public final class KlumYamlLimits {
    private static final int MIB = 1024 * 1024;

    private final int inputBytes;
    private final int outputBytes;
    private final int depth;
    private final int nodes;
    private final int scalarCodePoints;

    private KlumYamlLimits(Builder builder) {
        inputBytes = builder.inputBytes;
        outputBytes = builder.outputBytes;
        depth = builder.depth;
        nodes = builder.nodes;
        scalarCodePoints = builder.scalarCodePoints;
    }

    /** @return a builder initialized to the default limits */
    public static Builder builder() {
        return new Builder();
    }

    /** @return largest input size in UTF-8 bytes */
    public int getInputBytes() {
        return inputBytes;
    }

    /** @return largest output size in UTF-8 bytes */
    public int getOutputBytes() {
        return outputBytes;
    }

    /** @return deepest permitted node, counting the root as one */
    public int getDepth() {
        return depth;
    }

    /** @return largest number of nodes, counting mapping keys and values separately */
    public int getNodes() {
        return nodes;
    }

    /** @return largest decoded scalar or key in Unicode code points */
    public int getScalarCodePoints() {
        return scalarCodePoints;
    }

    /** Overrides individual limits. All values must be positive and within the supported ranges. */
    public static final class Builder {
        private int inputBytes = 4 * MIB;
        private int outputBytes = 4 * MIB;
        private int depth = 64;
        private int nodes = 100_000;
        private int scalarCodePoints = 256 * 1024;

        private Builder() {
        }

        /**
         * @param inputBytes limit in the range 1 to 8,388,608 bytes
         * @return this builder
         */
        public Builder withInputBytes(int inputBytes) {
            this.inputBytes = bounded("inputBytes", inputBytes, 8 * MIB);
            return this;
        }

        /**
         * @param outputBytes limit in the range 1 to 8,388,608 bytes
         * @return this builder
         */
        public Builder withOutputBytes(int outputBytes) {
            this.outputBytes = bounded("outputBytes", outputBytes, 8 * MIB);
            return this;
        }

        /**
         * @param depth limit in the range 1 to 128
         * @return this builder
         */
        public Builder withDepth(int depth) {
            this.depth = bounded("depth", depth, 128);
            return this;
        }

        /**
         * @param nodes limit in the range 1 to 200,000
         * @return this builder
         */
        public Builder withNodes(int nodes) {
            this.nodes = bounded("nodes", nodes, 200_000);
            return this;
        }

        /**
         * @param scalarCodePoints limit in the range 1 to 524,288 code points
         * @return this builder
         */
        public Builder withScalarCodePoints(int scalarCodePoints) {
            this.scalarCodePoints = bounded("scalarCodePoints", scalarCodePoints, 512 * 1024);
            return this;
        }

        /** @return an immutable snapshot of the configured limits */
        public KlumYamlLimits build() {
            return new KlumYamlLimits(this);
        }

        private static int bounded(String name, int value, int maximum) {
            if (value < 1 || value > maximum) {
                throw new IllegalArgumentException(name + " must be between 1 and " + maximum);
            }
            return value;
        }
    }
}
