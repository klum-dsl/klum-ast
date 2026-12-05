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
package com.blackbuild.klum.ast.runtime

import com.blackbuild.klum.ast.AbstractDSLSpec
import spock.lang.Issue
import spock.lang.See
import spock.lang.Tag

@Issue('1154')
class StructScalarsDocumentaryTest extends AbstractDSLSpec {

    @Tag('documentary')
    @See('https://github.com/klum-dsl/klum-ast/blob/master/docs/user/Structured-Input.md#standalone-enum-lookup')
    def 'looks up a token before calling an ordinary typed Builder'() {
        given:
        createNonDslClass('''
            package scalarinput

            import com.blackbuild.klum.ast.DSL
            import com.blackbuild.klum.ast.PostApply
            import com.blackbuild.klum.ast.Struct
            import com.blackbuild.klum.ast.runtime.StructScalars
            import groovy.transform.CompileStatic

            enum Transport {
                @Struct.Name('http/1.1') HTTP_1_1,
                @Struct.Name('h2c') CLEAR_TEXT_HTTP2,
                AUTO
            }

            @DSL class Endpoint {
                Transport transport
                static int applications = 0

                @PostApply void applied() { applications++ }
            }

            @CompileStatic
            class ProjectionConsumer {
                static Endpoint configure(String token) {
                    Transport selected = StructScalars.findExact(Transport.class, token).orElseThrow()
                    assert Endpoint.applications == 0
                    Endpoint.Create.With { transport(selected) }
                }
            }
        ''')

        and:
        def artifacts = new URLClassLoader([compilerConfiguration.targetDirectory.toURI().toURL()] as URL[],
                getClass().classLoader)
        Class endpoint = artifacts.loadClass('scalarinput.Endpoint')
        Class consumer = artifacts.loadClass('scalarinput.ProjectionConsumer')
        Class transport = artifacts.loadClass('scalarinput.Transport')

        when:
        def result = consumer.configure(token)

        then:
        result.transport.is(transport.valueOf(expected))
        endpoint.applications == 1

        and:
        StructScalars.findExact(transport, token).orElseThrow().is(result.transport)
        endpoint.applications == 1

        cleanup:
        artifacts?.close()

        where:
        token      | expected
        'http/1.1' | 'HTTP_1_1'
        'h2c'      | 'CLEAR_TEXT_HTTP2'
        'AUTO'     | 'AUTO'
    }
}
