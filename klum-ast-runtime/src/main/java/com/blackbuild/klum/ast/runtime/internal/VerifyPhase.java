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
package com.blackbuild.klum.ast.runtime.internal;

import com.blackbuild.klum.ast.runtime.DefaultKlumPhase;
import com.blackbuild.klum.ast.runtime.KlumObjectSupport;
import com.blackbuild.klum.ast.runtime.internal.process.AbstractPhaseAction;
import com.blackbuild.klum.ast.runtime.internal.process.PhaseDriver;

import java.util.function.Supplier;

/**
 * Phase action that verifies stored validation findings.
 */
public class VerifyPhase extends AbstractPhaseAction {

    public static final String SKIP_VERIFY_PROPERTY = "klum.validation.skipVerify";

    private static final ThreadLocal<Boolean> AUTOMATIC_VERIFICATION_DEFERRED = new ThreadLocal<>();

    public VerifyPhase() {
        super(DefaultKlumPhase.VERIFY);
    }

    public static <T> T withoutAutomaticVerification(Supplier<T> action) {
        Boolean previous = AUTOMATIC_VERIFICATION_DEFERRED.get();
        AUTOMATIC_VERIFICATION_DEFERRED.set(Boolean.TRUE);
        try {
            return action.get();
        } finally {
            if (previous == null) {
                AUTOMATIC_VERIFICATION_DEFERRED.remove();
            } else {
                AUTOMATIC_VERIFICATION_DEFERRED.set(previous);
            }
        }
    }

    @Override
    public boolean shouldSkip() {
        return super.shouldSkip() || Boolean.TRUE.equals(AUTOMATIC_VERIFICATION_DEFERRED.get());
    }

    @Override
    protected void doExecute() {
        KlumObjectSupport.of(PhaseDriver.getInstance().getRootObject()).getValidation().verify();
    }

    @Override
    public String getSkipProperty() {
        return SKIP_VERIFY_PROPERTY;
    }
}
