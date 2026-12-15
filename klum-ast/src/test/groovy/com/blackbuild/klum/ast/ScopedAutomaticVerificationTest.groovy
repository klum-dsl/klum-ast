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
package com.blackbuild.klum.ast

import com.blackbuild.klum.ast.runtime.DefaultKlumPhase
import com.blackbuild.klum.ast.runtime.KlumConstruction
import com.blackbuild.klum.ast.runtime.KlumModelException
import com.blackbuild.klum.ast.runtime.KlumObjectSupport
import com.blackbuild.klum.ast.runtime.StructuredInputFailure.Category
import com.blackbuild.klum.ast.runtime.internal.layer3.KlumVisitorException
import com.blackbuild.klum.ast.runtime.internal.process.AbstractPhaseAction
import com.blackbuild.klum.ast.runtime.internal.process.PhaseDriver
import com.blackbuild.klum.ast.runtime.validation.KlumValidationException
import spock.lang.AutoCleanup
import spock.lang.Issue

import java.util.concurrent.Callable
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

@Issue('1215')
class ScopedAutomaticVerificationTest extends AbstractDSLSpec {

    @AutoCleanup URLClassLoader artifactLoader
    Class<?> configuration

    def setup() {
        createClass '''
            package pk

            @DSL
            class Configuration {
                @Required
                String name

                @PostTree
                void checkLifecycle() {
                    if (name == 'invalid lifecycle')
                        throw new IllegalStateException('lifecycle failure')
                }
            }
        '''
        artifactLoader = new URLClassLoader([compilerConfiguration.targetDirectory.toURI().toURL()] as URL[], oldLoader)
        configuration = artifactLoader.loadClass('pk.Configuration')
    }

    def 'sequential scoped roots defer verification and a peer VERIFY action still runs'() {
        given:
        def observed = []
        def peer = new AbstractPhaseAction(DefaultKlumPhase.VERIFY) {
            @Override
            protected void doExecute() {
                observed << PhaseDriver.instance.rootObject
            }
        }

        when:
        def models = KlumConstruction.withoutAutomaticVerification {
            PhaseDriver.instance.addPhase(peer)
            def first = configuration.Create.One()
            def second = configuration.Create.One()
            [first, second]
        }

        then:
        models.size() == 2
        observed.size() == 1
        observed[0].is(models[0])
        models.every { KlumObjectSupport.of(it).validation.result.issues.size() == 1 }

        when:
        configuration.Create.One()

        then:
        thrown(KlumValidationException)
    }

    def 'nested scopes restore the outer scope after normal and exceptional exits'() {
        given:
        def failure = new IllegalStateException('inner callback failure')

        when:
        def model = KlumConstruction.withoutAutomaticVerification {
            def value = KlumConstruction.withoutAutomaticVerification { 'no roots needed' }
            assert value == 'no roots needed'
            assert configuration.Create.One() != null
            try {
                KlumConstruction.withoutAutomaticVerification { throw failure }
                assert false: 'the callback failure should escape the nested scope'
            } catch (IllegalStateException actual) {
                assert actual.is(failure)
            }
            configuration.Create.One()
        }

        then:
        KlumObjectSupport.of(model).validation.result.issues.size() == 1

        when:
        configuration.Create.One()

        then:
        thrown(KlumValidationException)
    }

    def 'an overlapping caller on a new thread verifies automatically'() {
        given:
        def executor = Executors.newSingleThreadExecutor()
        def entered = new CyclicBarrier(2)

        when:
        def model = KlumConstruction.withoutAutomaticVerification {
            // Start the thread in the scope to detect accidental inheritance as well as a shared flag.
            def ordinary = executor.submit({
                entered.await(10, TimeUnit.SECONDS)
                try {
                    configuration.Create.One()
                    return null
                } catch (KlumValidationException failure) {
                    return failure
                }
            } as Callable<KlumValidationException>)
            entered.await(10, TimeUnit.SECONDS)
            def scoped = configuration.Create.One()
            assert ordinary.get(10, TimeUnit.SECONDS) instanceof KlumValidationException
            scoped
        }

        then:
        KlumObjectSupport.of(model).validation.result.issues.size() == 1

        cleanup:
        executor.shutdownNow()
    }

    def 'structured input admission and lifecycle failures still escape the scope'() {
        given:
        def factory = configuration.Create

        when:
        KlumConstruction.withoutAutomaticVerification {
            configuration.Create.FromStruct([unknown: 'value'])
        }

        then:
        def admission = thrown(KlumModelException)
        admission.structuredInputFailure.category == Category.UNADMITTED_INPUT
        admission.structuredInputFailure.pointer == '/unknown'

        when:
        KlumConstruction.withoutAutomaticVerification {
            configuration.Create.FromStruct([name: 'invalid lifecycle'])
        }

        then:
        def lifecycle = thrown(KlumVisitorException)
        lifecycle.cause instanceof IllegalStateException
        lifecycle.cause.message == 'lifecycle failure'

        when:
        KlumConstruction.withoutAutomaticVerification {
            factory.With { factory.One() }
        }

        then:
        def nested = thrown(KlumModelException)
        nested.message.contains('independent DSL Object factory')

        when:
        configuration.Create.One()

        then:
        thrown(KlumValidationException)
    }
}
