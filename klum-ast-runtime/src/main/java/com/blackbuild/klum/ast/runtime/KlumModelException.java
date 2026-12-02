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
package com.blackbuild.klum.ast.runtime;

import com.blackbuild.klum.ast.runtime.internal.StructuredInputFailures.Facts;
import com.blackbuild.klum.ast.runtime.internal.process.BreadcrumbCollector;

import java.io.Serial;

/**
 * Denotes an exception thrown during the creation of a model.
 */
public class KlumModelException extends KlumException {

    @Serial
    private static final long serialVersionUID = 5188433732195049703L;

    private final String breadCrumbPath;
    private final transient StructuredInputFailure structuredInputFailure;

    public KlumModelException() {
        this(null, null);
    }

    public KlumModelException(String message) {
        this(message, null);
    }

    public KlumModelException(String message, Throwable cause) {
        this(message, cause, null);
    }

    private KlumModelException(String message, Throwable cause, StructuredInputFailure context) {
        super(message, cause);
        this.structuredInputFailure = context;
        this.breadCrumbPath = BreadcrumbCollector.getInstance().getFullPath();
    }

    public KlumModelException(Throwable cause) {
        this(null, cause);
    }

    // Linked by StructuredInputFailures inside the runtime module.
    private static KlumModelException wrapStructuredInput(String message, Throwable cause, Facts facts) {
        StructuredInputFailure context = cause instanceof KlumModelException child ? child.structuredInputFailure : null;
        if (context == null && facts != null) {
            context = new StructuredInputFailure(facts);
        }
        return new KlumModelException(message, cause, context);
    }

    /**
     * Returns the in-process Struct context, or null when unavailable, including after Java deserialization.
     * When a Struct wrapper propagates context, it belongs to the attributed failure of the immediate cause.
     * Read its source label and pointer together because they may identify input from another construction.
     */
    public StructuredInputFailure getStructuredInputFailure() {
        return structuredInputFailure;
    }

    public String getBreadCrumbPath() {
        return breadCrumbPath;
    }

    @Override
    public String getMessage() {
        return super.getMessage() + " at " + breadCrumbPath;
    }
}
