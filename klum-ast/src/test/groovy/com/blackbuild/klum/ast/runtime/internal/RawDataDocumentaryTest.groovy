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
package com.blackbuild.klum.ast.runtime.internal

import com.blackbuild.klum.ast.AbstractDSLSpec
import spock.lang.Issue
import spock.lang.See
import spock.lang.Tag

@Issue('1132')
@Tag('documentary')
@See('https://github.com/klum-dsl/klum-ast/blob/master/docs/user/Structured-Input.md#bounded-raw-data')
class RawDataDocumentaryTest extends AbstractDSLSpec {
    private URLClassLoader artifacts

    def cleanup() { artifacts?.close() }

    def 'carries an external configuration tree through one explicit operation'() {
        given:
        createClass '''
            import com.blackbuild.klum.ast.*

            @DSL class Service {
                @Struct.RawData Map<String, Object> configuration = [initial: true]
                @Struct.Ignore Map<String, Object> received
                @Builder.Method @Struct.RawData void settings(Map<String, Object> value) {
                    received = value
                }
            }
        '''
        artifacts = new URLClassLoader([compilerConfiguration.targetDirectory.toURI().toURL()] as URL[], getClass().classLoader)
        def service = Class.forName('Service', false, artifacts)
        def data = ['server.port': '8080', enabled: false, retry: 0,
                    nested: [values: [null, [:], [], 42G, 1.25G]]]

        when:
        def model = service.Create.FromStruct([configuration: data, settings: data])

        then:
        model.configuration == data
        model.received == data
        model.configuration.retry.getClass() == BigInteger
        model.configuration.nested.values[4].getClass() == BigDecimal
        model.configuration.keySet().toList() == data.keySet().toList()
    }
}
