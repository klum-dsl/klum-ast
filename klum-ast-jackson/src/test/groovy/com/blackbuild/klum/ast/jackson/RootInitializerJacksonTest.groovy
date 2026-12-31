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
package com.blackbuild.klum.ast.jackson

import com.blackbuild.klum.ast.AbstractDSLSpec
import com.blackbuild.klum.ast.runtime.KlumConstruction
import com.blackbuild.klum.ast.runtime.KlumModelException
import com.fasterxml.jackson.databind.ObjectMapper
import spock.lang.Issue

import static org.junit.Assert.assertThrows

@Issue('1237')
class RootInitializerJacksonTest extends AbstractDSLSpec {
    def setup() {
        createClass '''
            package initjackson
            @DSL class Service {
                String region = 'source'
                Service child
                List<String> events = []
                @PostCreate void created() { events << 'create:' + region }
                @PostApply void applied() { events << 'apply:' + region }
            }
        '''
    }

    def 'rejects replay on the initializing receiver before consuming the parser and permits later replay'() {
        given:
        def mapper = new ObjectMapper().findAndRegisterModules()
        def importer = KlumJacksonImporter.using(mapper)
        def parser = mapper.createParser('{"region":"imported"}')
        def input = KlumJacksonInput.parser(parser)

        when:
        def result = KlumConstruction.withRootInitializer(clazz.Create, { root ->
            root.region 'host'
            def rejection = assertThrows(KlumModelException, { importer.applyToBuilder(root, input) })
            assert rejection.message.contains('initializing root initjackson.Service before PostCreate')
            assert parser.currentToken() == null
            assert !parser.closed
            assert root.events.empty
            assert root.region == 'host'
        }) {
            clazz.Create.With {
                assert importer.applyToBuilder(delegate, input).is(delegate)
                region 'authored'
            }
        }

        then:
        result.region == 'authored'
        result.events == ['create:host', 'create:host', 'apply:imported', 'apply:authored']
        !parser.closed

        cleanup:
        parser?.close()
    }

    def 'managed replay roots and Templates are outside ordinary Factory initialization'() {
        given:
        def importer = KlumJacksonImporter.using(new ObjectMapper().findAndRegisterModules())
        def input = KlumJacksonInput.map([region: 'imported'])

        when:
        def values = KlumConstruction.withRootInitializer(clazz.Create, { assert false }) {
            [importer.readRoot(clazz, input), importer.readTemplate(clazz, input)]
        }

        then:
        values*.region == ['imported', 'imported']
        values*.events == [['create:source', 'apply:imported'], []]
    }

    def 'a distinct same-type child can receive Jackson Apply during root initialization'() {
        given:
        def factory = clazz.Create
        def importer = KlumJacksonImporter.using(new ObjectMapper().findAndRegisterModules())

        when:
        def result = KlumConstruction.withRootInitializer(factory, { root ->
            def child = root.child { region 'child' }
            assert importer.applyToBuilder(child, KlumJacksonInput.map([region: 'imported'])).is(child)
            assert root.events.empty
            root.region 'host'
        }) {
            factory.One()
        }

        then:
        result.region == 'host'
        result.events == ['create:host', 'apply:host']
        result.child.region == 'imported'
        result.child.events == ['create:source', 'apply:child', 'create:child', 'apply:imported']
    }
}
