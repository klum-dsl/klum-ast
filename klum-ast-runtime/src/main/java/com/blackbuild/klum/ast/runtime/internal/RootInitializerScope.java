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

import com.blackbuild.klum.ast.runtime.KlumBuilder;
import com.blackbuild.klum.ast.runtime.KlumFactory.BuilderFactoryProvider;
import com.blackbuild.klum.ast.runtime.KlumModelException;

import org.jetbrains.annotations.Nullable;

import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Lexical state for initialization of ordinary Factory roots. */
public final class RootInitializerScope {
    private static final ThreadLocal<Frame<?, ?>> CURRENT = new ThreadLocal<>();

    private RootInitializerScope() {}

    public static <M, B extends KlumBuilder<M>, R> R withRootInitializer(
            BuilderFactoryProvider<M, B> factory, Consumer<? super B> initializer, Supplier<R> action) {
        Objects.requireNonNull(factory, "factory");
        Objects.requireNonNull(initializer, "initializer");
        Objects.requireNonNull(action, "action");

        Frame<?, ?> outer = CURRENT.get();
        CURRENT.set(new Frame<>(factory, initializer, outer));
        try {
            return action.get();
        } finally {
            if (outer == null) {
                CURRENT.remove();
            } else {
                CURRENT.set(outer);
            }
        }
    }

    static void initialize(InternalKlumBuilder<?> root) {
        for (Frame<?, ?> frame = CURRENT.get(); frame != null; frame = frame.outer) {
            if (frame.factory.isBuilder(root)) {
                frame.initialize(root);
                return;
            }
        }
    }

    /** Shared by ordinary Builder Apply and the qualified Jackson adapter. */
    public static void requireApplyAllowed(@Nullable InternalKlumBuilder<?> receiver) {
        if (receiver == null)
            return;
        for (Frame<?, ?> frame = CURRENT.get(); frame != null; frame = frame.outer) {
            if (frame.initializing == receiver) {
                throw new KlumModelException("Cannot apply lifecycle-running configuration to the initializing root "
                        + receiver.getModelType().getName() + " before PostCreate. "
                        + "Use typed Builder operations or apply configuration after PostCreate.");
            }
        }
    }

    private static final class Frame<M, B extends KlumBuilder<M>> {
        private final BuilderFactoryProvider<M, B> factory;
        private final Consumer<? super B> initializer;
        private final Frame<?, ?> outer;
        private InternalKlumBuilder<?> initializing;

        private Frame(BuilderFactoryProvider<M, B> factory, Consumer<? super B> initializer, Frame<?, ?> outer) {
            this.factory = factory;
            this.initializer = initializer;
            this.outer = outer;
        }

        private void initialize(InternalKlumBuilder<?> root) {
            initializing = root;
            try {
                initializer.accept(factory.narrowBuilder(root));
            } finally {
                initializing = null;
            }
        }
    }
}
