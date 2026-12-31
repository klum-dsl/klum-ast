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

import static org.junit.Assert.assertThrows

@Issue('1237')
class RootInitializerApplyTest extends AbstractDSLSpec {
    private URLClassLoader artifacts

    def cleanup() {
        artifacts?.close()
    }

    def 'rejects #route before mutating the initializing receiver and allows it in authored configuration'() {
        given:
        createClass '''
            package initapply
            @DSL class Service {
                String region = 'source'
                List<String> events = []
                @Builder.Method void record(String value) { events << value }
                @PostCreate void created() { events << 'create:' + region }
                @PostApply void applied() { events << 'apply:' + region }
            }
        '''
        artifacts = new URLClassLoader([compilerConfiguration.targetDirectory.toURI().toURL()] as URL[],
                getClass().classLoader)
        def serviceType = artifacts.loadClass('initapply.Service')
        def payload = { region 'closure' }
        def operations = [
                map: { root -> root.apply([region: 'map']) },
                closure: { root -> root.apply(payload) },
                combined: { root -> root.apply([region: 'map', record: 'payload'], payload) },
                struct: { root -> root.applyStruct([region: 'struct']) },
                labelledStruct: { root -> root.applyStruct([region: 'struct'], 'service.yaml') }
        ]

        when:
        def result = KlumConstruction.withRootInitializer(serviceType.Create, { root ->
            root.region 'host'
            def rejection = assertThrows(KlumModelException, { operations[route](root) })
            assert rejection.message.contains('initializing root initapply.Service before PostCreate')
            assert root.region == 'host'
            assert root.events.empty
        }) {
            serviceType.Create.With {
                operations[route](delegate)
            }
        }

        then:
        result.region == applied
        result.events == ['create:host'] + payloadEvents + ["apply:$applied".toString(), "apply:$applied".toString()]

        where:
        route            | applied   | payloadEvents
        'map'            | 'map'     | []
        'closure'        | 'closure' | []
        'combined'       | 'closure' | ['payload']
        'struct'         | 'struct'  | []
        'labelledStruct' | 'struct'  | []
    }

    def 'rejects a resolved #route self-alias before the payload or callbacks run'() {
        given:
        createClass '''
            package initalias
            @DSL class Node {
                @Key String key
                @Field(key = { KeyCalls.count++; 'root' }) Node child
                Map<String, Node> nodes
                String value = 'source'
                List<String> events = []
                @PostCreate void created() { events << 'create:' + value }
                @PostApply void applied() { events << 'apply:' + value }
            }
            class KeyCalls { static int count }
        '''
        def factory = clazz.Create
        def keyCalls = KeyCalls
        List<String> payloadCalls = []
        def payload = { payloadCalls << 'payload'; value 'updated' }
        def attachAlias = route == 'single-child' ? { root -> root.child(root) } : { root -> root.nodes { node(root) } }
        def configureAlias = route == 'single-child' ? { root -> root.child(payload) } : { root -> root.nodes { node('root', payload) } }

        when:
        def result = KlumConstruction.withRootInitializer(factory, { root ->
            attachAlias(root)
            keyCalls.count = 0

            // An inner lexical scope cannot hide the active receiver's guard.
            KlumConstruction.withRootInitializer(factory, { assert false }) {
                def rejection = assertThrows(KlumModelException, { configureAlias(root) })
                assert rejection.message.contains('initializing root initalias.Node before PostCreate')
            }
            assert keyCalls.count == generatedCalls
            assert payloadCalls.empty
            assert root.value == 'source'
            assert root.events.empty
        }) {
            factory.With('root') {
                configureAlias(delegate)
            }
        }

        then:
        payloadCalls == ['payload']
        result.value == 'updated'
        result.events == ['create:source', 'apply:updated', 'apply:updated']
        keyCalls.count == generatedCalls * 3

        where:
        route          | generatedCalls
        'single-child' | 1
        'keyed-map'    | 0
    }

    def 'ordinary computed-key calls still create and configure distinct and virtual children'() {
        given:
        createClass '''
            @DSL class Child {
                @Key String id
                String value
                int creates
                int applies
                @PostCreate void created() { creates++ }
                @PostApply void applied() { applies++ }
            }
            @DSL class Parent {
                @Field(key = { KeyCalls.child++; 'ordinary' }) Child child
                List<String> virtualValues

                @Field(key = { KeyCalls.virtual++; 'synthetic' })
                void virtualChild(Child input) {
                    virtualValues << input.id + ':' + input.value
                }
            }
            class KeyCalls {
                static int child
                static int virtual
            }
        '''
        def factory = Parent.Create
        def keyCalls = KeyCalls

        when:
        def result = KlumConstruction.withRootInitializer(factory, { root ->
            def child = root.child { value 'new' }
            assert keyCalls.child == 2
            assert child.is(root.child { value 'reconfigured' })
            assert keyCalls.child == 4
            child.apply([value: 'applied'])
            root.virtualChild { value 'virtual' }
            assert keyCalls.virtual == 2
        }) {
            factory.One()
        }

        then:
        result.child.id == 'ordinary'
        result.child.value == 'applied'
        result.virtualValues == ['synthetic:virtual']
        result.child.creates == 1
        result.child.applies == 3
    }
}
