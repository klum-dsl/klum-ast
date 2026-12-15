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

import com.blackbuild.klum.ast.runtime.internal.VerifyPhase;

import java.util.function.Supplier;

/** Caller-controlled behavior for DSL construction. */
public final class KlumConstruction {

    private KlumConstruction() {}

    /**
     * Defers automatic verification for synchronous DSL constructions performed by {@code action} on this thread.
     * The action may perform any number of sequential root constructions. Each call restores the previous scope
     * when it returns or throws. Other threads follow their own verification policy.
     * Validation still records findings, and explicit verification through {@link KlumObjectSupport} still applies
     * the configured failure level to those findings.
     *
     * @param action the work to run with automatic verification deferred
     * @param <T> the action's result type
     * @return the action's result
     */
    public static <T> T withoutAutomaticVerification(Supplier<T> action) {
        return VerifyPhase.withoutAutomaticVerification(action);
    }
}
