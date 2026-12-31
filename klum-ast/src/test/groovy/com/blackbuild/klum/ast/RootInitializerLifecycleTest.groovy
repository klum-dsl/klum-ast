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

@Issue('1237')
class RootInitializerLifecycleTest extends AbstractDSLSpec {
    def 'initialization preserves Template copy order, immediate child lifecycles and later authored precedence'() {
        given:
        createSecondaryClass '''
            package initialization
            import com.blackbuild.klum.ast.copy.Overwrite
            import com.blackbuild.klum.ast.copy.OverwriteStrategy

            class Trace {
                static List<String> events = []
                static Map<String, List<?>> links = [:]
                static Environment requiredTarget
                static Environment optionalTarget
            }

            @DSL class Defaults {
                @Key String id
                @Overwrite.Collection(OverwriteStrategy.Collection.ADD) List<String> roles
                @Overwrite.Collection(OverwriteStrategy.Collection.ALWAYS_REPLACE) List<String> modes
                String version = 'source'
            }

            @DSL class Environment { String region }

            @DSL class Leaf {
                String value
                @PostCreate void created() { Trace.events << 'leaf-create:' + value }
                @PostApply void applied() { Trace.events << 'leaf-apply:' + value }
            }

            @DSL class Application extends Defaults {
                @Required @Field(FieldType.LINK) Environment requiredEnvironment
                @Field(FieldType.OPTIONAL_LINK) Environment optionalEnvironment
                String label = 'source'
                String note = 'source'
                int replicas = 9
                boolean enabled = true
                Leaf leaf
                Application child
                int allocations = Trace.events.add('allocate') ? 1 : 0

                @Builder.Query String state() {
                    String.join('|', requiredEnvironment?.region ?: 'absent',
                            optionalEnvironment?.region ?: 'absent', version,
                            String.valueOf(replicas), String.valueOf(enabled), label, String.valueOf(note))
                }

                @PostCreate void created() {
                    Trace.links['create:' + id] = [requiredEnvironment, optionalEnvironment]
                    Trace.events << 'create:' + id + ':' + state()
                }
                @Builder.Method void clearOptional() { optionalEnvironment = null }
                @Builder.Method void release(String value) {
                    Trace.events << 'authored:' + id + ':' + state()
                    version = value
                }
                @PostApply void applied() {
                    Trace.links['apply:' + id] = [requiredEnvironment, optionalEnvironment]
                    Trace.events << 'apply:' + id + ':' + state()
                }
                @PostTree void tree() { Trace.events << 'tree:' + id + ':' + state() }
                @Validate void validated() {
                    assert requiredEnvironment.is(Trace.requiredTarget)
                    if (id == 'first') assert optionalEnvironment.is(Trace.optionalTarget)
                    if (id == 'second') assert optionalEnvironment == null
                    Trace.events << 'validate:' + id + ':' + state()
                }
            }
        '''
        def artifacts = new URLClassLoader([compilerConfiguration.targetDirectory.toURI().toURL()] as URL[],
                getClass().classLoader)
        def application = artifacts.loadClass('initialization.Application')
        def defaults = artifacts.loadClass('initialization.Defaults')
        def env = artifacts.loadClass('initialization.Environment')
        def canary = artifacts.loadClass('initialization.Trace')
        def trace = canary.events
        def required = env.Create.With(region: 'required')
        def optional = env.Create.With(region: 'optional')
        canary.requiredTarget = required
        canary.optionalTarget = optional
        def inherited = defaults.Create.Template.With {
            roles 'inherited'
            modes 'inherited'
            version 'inherited'
        }
        def exact = application.Create.Template.With {
            roles 'exact'
            modes 'exact'
            version 'template'
            leaf { value 'template' }
        }
        trace.clear()

        when:
        def models = application.Template.WithAll([inherited, exact]) {
            KlumConstruction.withRootInitializer(application.Create, { root ->
                trace << 'initialize:' + root.id
                assert root.version == 'template'
                assert root.roles == ['inherited', 'exact']
                assert root.modes == ['exact']
                assert root.leaf.value == 'template'
                root.requiredEnvironment required
                root.optionalEnvironment optional
                if (root.id == 'second') root.clearOptional()
                root.version 'host'
                root.replicas 0
                root.enabled false
                root.label ''
                root.note(null)
                canary.links['initialize:' + root.id] = [root.requiredEnvironment, root.optionalEnvironment]
                root.leaf { value 'host' }
                if (root.id == 'first') {
                    root.child('child') { requiredEnvironment required }
                }
            }) {
                [application.Create.FromStruct('first', [release: 'struct']) {
                    assert delegate.version == 'struct'
                    trace << 'overlay:first'
                    version 'overlay'
                }, application.Create.With('second') { release 'groovy' }]
            }
        }

        then:
        models*.allocations == [1, 1]
        models.every { it.requiredEnvironment.is(required) }
        models.first().optionalEnvironment.is(optional)
        def selectedLinks = canary.links['initialize:first']
        ['create:first', 'apply:first'].each { stage ->
            assert canary.links[stage][0].is(selectedLinks[0])
            assert canary.links[stage][1].is(selectedLinks[1])
        }
        models.last().optionalEnvironment == null
        models*.version == ['overlay', 'groovy']
        models*.roles == [['inherited', 'exact'], ['inherited', 'exact']]
        models*.modes == [['exact'], ['exact']]
        models*.leaf*.value == ['host', 'host']
        !models.first().leaf.is(models.last().leaf)
        exact.leaf.value == 'template'
        models.first().child.requiredEnvironment.is(required)
        models.first().child.version == 'template'
        trace.findAll { it.split(':').size() > 1 && it.split(':')[1] == 'first' } == [
                'initialize:first',
                'create:first:required|optional|host|0|false||null',
                'authored:first:required|optional|host|0|false||null',
                'overlay:first',
                'apply:first:required|optional|overlay|0|false||null',
                'tree:first:required|optional|overlay|0|false||null',
                'validate:first:required|optional|overlay|0|false||null'
        ]
        trace.take(5) == ['allocate', 'leaf-create:template', 'leaf-apply:template', 'initialize:first', 'leaf-apply:host']
        def childCreate = trace.indexOf('create:child:absent|absent|template|9|true|source|source')
        childCreate >= 0
        childCreate < trace.indexOf('create:first:required|optional|host|0|false||null')
        trace.contains('create:second:required|absent|host|0|false||null')
        trace.contains('validate:second:required|absent|groovy|0|false||null')

        cleanup:
        artifacts?.close()
    }
}
