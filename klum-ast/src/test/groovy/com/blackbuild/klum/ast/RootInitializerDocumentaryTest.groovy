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
import spock.lang.Issue
import spock.lang.See
import spock.lang.Tag

@Issue('1237')
@Tag('documentary')
@See('https://github.com/klum-dsl/klum-ast/blob/master/docs/user/Convenience-Factories.md#initialize-a-root-before-postcreate')
class RootInitializerDocumentaryTest extends AbstractDSLSpec {
    def 'a host initializes a service before PostCreate and authored input can override it'() {
        given:
        createClass '''
            package rootinitializer
            @DSL class Service {
                String region
                List<String> events = []
                @PostCreate void created() { events << 'create:' + region }
                @PostApply void applied() { events << 'apply:' + region }
            }
        '''
        def artifacts = new URLClassLoader([compilerConfiguration.targetDirectory.toURI().toURL()] as URL[],
                getClass().classLoader)
        def serviceType = artifacts.loadClass('rootinitializer.Service')
        def defaults = serviceType.Create.Template.With(region: 'template-region')

        when:
        def service = serviceType.Template.With(defaults) {
            KlumConstruction.withRootInitializer(serviceType.Create, { root ->
                assert root.region == 'template-region'
                root.region 'host-region'
            }) {
                serviceType.Create.FromStruct([region: 'authored-region'])
            }
        }

        then:
        service.region == 'authored-region'
        service.events == ['create:host-region', 'apply:authored-region']

        cleanup:
        artifacts?.close()
    }
}
