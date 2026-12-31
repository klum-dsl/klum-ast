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

import com.blackbuild.klum.ast.runtime.KlumFactory.BuilderFactoryProvider;
import com.blackbuild.klum.ast.runtime.internal.RootInitializerScope;
import com.blackbuild.klum.ast.runtime.internal.VerifyPhase;

import java.util.function.Consumer;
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

    /**
     * Initializes each matching ordinary Factory root constructed synchronously by {@code action} on this thread.
     * Active Templates are applied first. The initializer receives the live root Builder before root PostCreate
     * and authored configuration, which can overwrite the supplied values. A nearer matching scope takes precedence.
     * The Factory selects its effective Model type and descendants, resolving a declared default implementation.
     * Template construction, owned child preparation, Jackson replay roots, and serialized restoration are outside
     * this scope. The previous scope is restored on return or failure.
     *
     * <p>Use typed Builder operations within the initializer. Lifecycle-running Apply on this receiver is rejected
     * before its configuration and callbacks. Trusted Schema code, such as a generated relationship key provider,
     * can execute while evaluating arguments before the runtime resolves the receiver.</p>
     *
     * <pre>{@code
     * Service service = KlumConstruction.withRootInitializer(
     *     Service.Create,
     *     root -> root.region("host-region"),
     *     () -> Service.Create.FromStruct(Map.of("region", "authored-region")));
     * }</pre>
     *
     * <p>Groovy clients can use the same Factory token:</p>
     * <pre>{@code
     * def service = KlumConstruction.withRootInitializer(Service.Create, { root ->
     *     root.region 'host-region'
     * }) {
     *     Service.Create.FromStruct([region: 'authored-region'])
     * }
     * }</pre>
     *
     * @param factory generated Factory token selecting the Model hierarchy and public Builder type
     * @param initializer typed configuration of each matching root before PostCreate
     * @param action synchronous work to run in the scope
     * @param <M> the Factory's Model type
     * @param <B> the Factory's public Builder type
     * @param <R> the action's result type
     * @return the action's result
     * @throws NullPointerException if any argument is null
     */
    public static <M, B extends KlumBuilder<M>, R> R withRootInitializer(
            BuilderFactoryProvider<M, B> factory, Consumer<? super B> initializer, Supplier<R> action) {
        return RootInitializerScope.withRootInitializer(factory, initializer, action);
    }
}
