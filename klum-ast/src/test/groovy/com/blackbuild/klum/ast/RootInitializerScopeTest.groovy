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

import com.blackbuild.klum.ast.runtime.KlumConstruction
import com.blackbuild.klum.ast.runtime.KlumModelException
import spock.lang.Issue

import java.util.concurrent.Callable
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

import static org.junit.Assert.assertThrows

@Issue('1237')
class RootInitializerScopeTest extends AbstractDSLSpec {
    def setup() {
        createClass '''
            @DSL abstract class Family { String value }
            @DSL(defaultImpl = Standard) abstract class Selectable extends Family {}
            @DSL class Standard extends Selectable {
                Standard child
                int creates
                int applies
                @PostCreate void created() { creates++ }
                @PostApply void applied() { applies++ }
            }
            @DSL class Special extends Standard {}
            @DSL class Sibling extends Selectable {}
        '''
    }

    def 'nearest matching Factory scope selects the effective Model hierarchy for each ordinary root'() {
        given:
        List<String> calls = []

        when:
        def models = KlumConstruction.withRootInitializer(Family.Create, { root ->
            calls << 'family'
            root.value 'family'
        }) {
            KlumConstruction.withRootInitializer(Selectable.Create, { root ->
                calls << 'selectable'
                root.value 'selectable'
            }) {
                def nested = KlumConstruction.withRootInitializer(Special.Create, { root ->
                    calls << 'special'
                    root.value 'special'
                }) {
                    [Special.Create.One(), Selectable.Create.One(), Sibling.Create.One()]
                }
                nested + Standard.Create.One() + Special.Create.One()
            } + Sibling.Create.One()
        }

        then:
        models*.class == [Special, Standard, Sibling, Standard, Special, Sibling]
        models*.value == ['special', 'selectable', 'family', 'selectable', 'selectable', 'family']
        calls == models*.value
        Standard.Create.One().value == null
    }

    def 'failure closes the root session and restores lexical scopes for retry and subsequent work'() {
        given:
        def failure = new IllegalStateException('initializer failed')
        def captured
        int attempts = 0

        when:
        def result = KlumConstruction.withRootInitializer(Standard.Create, { root ->
            root.value 'outer'
        }) {
            def retried = KlumConstruction.withRootInitializer(Standard.Create, { root ->
                if (++attempts == 1) {
                    captured = root
                    throw failure
                }
                assert assertThrows(KlumModelException, { Standard.Create.One() })
                        .message.contains('Cannot start an independent DSL Object factory')
                root.value 'retry'
            }) {
                assert assertThrows(IllegalStateException, {
                    Standard.Create.With { assert false: 'authored configuration ran after failure' }
                }).is(failure)
                assert captured.creates == 0
                assert captured.applies == 0
                assertThrows(KlumModelException, { captured.value('out of session') })
                Standard.Create.One()
            }
            assert assertThrows(IllegalStateException, {
                KlumConstruction.withRootInitializer(Standard.Create, { assert false }) { throw failure }
            }).is(failure)
            [retried, Standard.Create.One()]
        }

        then:
        attempts == 2
        result*.value == ['retry', 'outer']
        result*.creates == [1, 1]
        result*.applies == [1, 1]
        Standard.Create.One().value == null
    }

    def 'null #argument is rejected before the action runs or displaces the active scope'() {
        given:
        def factory = Standard.Create

        when:
        def result = KlumConstruction.withRootInitializer(factory, { it.value('outer') }) {
            assert assertThrows(NullPointerException, {
                KlumConstruction.withRootInitializer(
                        argument == 'factory' ? null : factory,
                        argument == 'initializer' ? null : { assert false },
                        argument == 'action' ? null : { assert false })
            }).message == argument
            assert Standard.Create.One().value == 'outer'
            null
        }

        then:
        result == null

        where:
        argument << ['factory', 'initializer', 'action']
    }

    def 'independent callers keep their own scopes and newly started threads do not inherit them'() {
        given:
        def factory = Standard.Create
        def pool = Executors.newFixedThreadPool(3)
        def ready = new CountDownLatch(3)

        when:
        def values = KlumConstruction.withRootInitializer(factory, { it.value('caller') }) {
            def tasks = ['first', 'second'].collect { label ->
                pool.submit({
                    KlumConstruction.withRootInitializer(factory, { it.value(label) }) {
                        ready.countDown()
                        assert ready.await(10, TimeUnit.SECONDS)
                        factory.One().value
                    }
                } as Callable)
            }
            tasks << pool.submit({
                ready.countDown()
                assert ready.await(10, TimeUnit.SECONDS)
                factory.One().value
            } as Callable)
            tasks.collect { it.get(15, TimeUnit.SECONDS) } + factory.One().value
        }

        then:
        values == ['first', 'second', null, 'caller']

        cleanup:
        pool?.shutdownNow()
    }

    def 'only actual ordinary roots run the initializer during regular scripts and Template snapshots'() {
        given:
        def recipe = createSecondaryClass('return Standard.Create.One()', 'OrdinaryRecipe.groovy')
        def marker = new File(compilerConfiguration.targetDirectory, 'META-INF/klum-model/Standard.properties')
        marker.parentFile.mkdirs()
        marker.text = 'model-class=OrdinaryRecipe'
        loader.addURL(compilerConfiguration.targetDirectory.toURI().toURL())
        def factory = Standard.Create
        def original = factory.With(value: 'serialized')
        def bytes = new ByteArrayOutputStream()
        new ObjectOutputStream(bytes).withCloseable { it.writeObject(original) }
        def dynamicLoader = loader
        int calls = 0

        when:
        def models = KlumConstruction.withRootInitializer(Standard.Create, { root ->
            calls++
            root.value 'initialized'
        }) {
            def ordinary = Standard.Create.From(recipe)
            def snapshot = Standard.Create.Template.FromClasspath(loader)
            def directTemplate = Standard.Create.Template.With(value: 'recipe')
            def parent = factory.With {
                child factory.AsBuilder().With(value: 'child')
            }
            def restored = new ObjectInputStream(new ByteArrayInputStream(bytes.toByteArray())) {
                @Override
                protected Class<?> resolveClass(ObjectStreamClass descriptor) {
                    try {
                        return dynamicLoader.loadClass(descriptor.name)
                    } catch (ClassNotFoundException ignored) {
                        return super.resolveClass(descriptor)
                    }
                }
            }.withCloseable { it.readObject() }
            [ordinary, snapshot, directTemplate, parent, restored]
        }

        then:
        calls == 3
        models*.value == ['initialized', 'initialized', 'recipe', 'initialized', 'serialized']
        models[3].child.value == 'child'
        models[3].child.creates == 1
        models[3].child.applies == 1
    }
}
