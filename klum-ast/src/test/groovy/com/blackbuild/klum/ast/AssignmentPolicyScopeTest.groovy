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

import com.blackbuild.klum.ast.runtime.KlumModelException
import groovy.lang.DelegatesTo
import org.codehaus.groovy.control.MultipleCompilationErrorsException
import spock.lang.Issue
import spock.lang.See
import spock.lang.Tag

import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit

import static com.blackbuild.klum.ast.AssignmentStrategy.SET
import static com.blackbuild.klum.ast.AssignmentStrategy.SKIP_NULL
import static com.blackbuild.klum.ast.AssignmentStrategy.SKIP_NULL_OR_NEUTRAL

@Issue('1195')
class AssignmentPolicyScopeTest extends AbstractDSLSpec {

    @Tag('documentary')
    @See('https://github.com/klum-dsl/klum-ast/blob/master/docs/user/Builder-First-Migration.md#receiver-local-assignment-policy')
    def 'a source-specific policy block skips absent metadata and permits deliberate clearing'() {
        given:
        createClass('''
            import groovy.transform.CompileStatic

            @DSL
            @Builder.Assignment(AssignmentStrategy.SKIP_NULL)
            class Metadata {
                @Builder.Assignment(AssignmentStrategy.SET) String description = 'seeded'
                Map<String, String> storedAnnotations = [team: 'platform']
                Map<String, String> storedLabels = [tier: 'internal']
                int writes

                @Builder.Method @Builder.Assignment(AssignmentStrategy.SET)
                void annotations(Map<String, String> value) {
                    setWrites(writes + 1)
                    setStoredAnnotations(value)
                }

                @Builder.Method @Builder.Assignment
                void labels(Map<String, String> value) { setStoredLabels(value) }
            }

            @DSL class Service {
                Metadata metadata
            }

            @CompileStatic
            class ModelWriter {
                static Service fromSource(String summary, Map<String, String> sourceAnnotations,
                                          Map<String, String> sourceLabels) {
                    Service.Create.With {
                        metadata {
                            withAssignmentPolicy(AssignmentStrategy.SKIP_NULL_OR_NEUTRAL) {
                                description summary
                                annotations sourceAnnotations
                                labels(AssignmentStrategy.SET, sourceLabels)
                            }
                        }
                    }
                }
            }
        ''')

        when:
        def model = getClass('ModelWriter').fromSource('', [:], [:])

        then:
        model.metadata.description == 'seeded'
        model.metadata.storedAnnotations == [team: 'platform']
        model.metadata.storedLabels == [:]
        model.metadata.writes == 0
    }

    def 'nested policies restore the previous policy after return and after an exception'() {
        given:
        def schema = createClass(METADATA)
        def singleCheck = new LinkedHashMap<String, String>([fresh: 'value']) {
            int checks

            @Override
            boolean isEmpty() {
                checks++
                super.isEmpty()
            }
        }
        int sourceReads = 0

        when:
        def model = schema.Create.With {
            withAssignmentPolicy(SKIP_NULL_OR_NEUTRAL) {
                assert description(null) == null
                assert description('') == ''
                assert description == 'seeded'
                assert description('  ') == '  '
                assert description == '  '
                labels({ sourceReads++; [:] }())
                assert writes == 0
                assert labels(singleCheck) == null
                assert singleCheck.@checks == 1
                assert stored.is(singleCheck)
                assert writes == 1
                other('')
                assert other == ''

                withAssignmentPolicy(SKIP_NULL) {
                    description('')
                    labels([:])
                }
                assert description == ''
                assert stored == [:]
                description('after inner return')
                assert description(null) == null
                assert description == 'after inner return'

                try {
                    withAssignmentPolicy(SET) {
                        description(null)
                        labels(null)
                    }
                    assert false: 'Expected the authored null diagnostic'
                } catch (KlumModelException failure) {
                    assert failure.message.contains('labels require a Map')
                }
                description('after inner exception')
                labels([fresh: 'again'])
                description('')
                labels(null)
                assert description == 'after inner exception'
                assert stored == [fresh: 'again']
                assert writes == 3

                assert description(SET, null) == null
                labels(SET, [:])
                assert description == null
                assert stored == [:]
            }
            description('outside')
            labels([fresh: 'outside'])
            description('')
            labels([:])
        }

        then:
        sourceReads == 1
        model.description == ''
        model.stored == [:]
        model.writes == 6
    }

    def 'a scope stays on its receiving Builder through child creation and deferred execution'() {
        given:
        createClass(METADATA + '''
            @DSL class Container {
                Metadata first
                Metadata second
            }
        ''')
        def firstBuilder
        def deferred

        when:
        def model = getClass('Container').Create.With {
            firstBuilder = first {}
            second {
                withAssignmentPolicy(SKIP_NULL_OR_NEUTRAL) {
                    description('')
                    firstBuilder.description('')
                    nested { description('') }
                    deferred = { description('') }
                }
                deferred()
                assert description == ''
                description('before applyLater')
                withAssignmentPolicy(SKIP_NULL_OR_NEUTRAL) {
                    applyLater { description('') }
                }
            }
        }
        def nextRoot = getClass('Metadata').Create.With { description('') }

        then:
        model.first.description == ''
        model.second.description == ''
        model.second.nested.description == ''
        nextRoot.description == ''
    }

    def 'a wrong-thread call cannot use a live scope or evaluate its assignment'() {
        given:
        def schema = createClass(METADATA)
        def unchecked = new LinkedHashMap<String, String>() {
            @Override
            boolean isEmpty() { throw new AssertionError((Object) 'evaluated input on another thread') }
        }
        def otherRoot
        def observed = []

        when:
        def model = schema.Create.With {
            def receiver = delegate
            withAssignmentPolicy(SKIP_NULL_OR_NEUTRAL) {
                def task = new FutureTask({
                    otherRoot = schema.Create.With {
                        description('')
                        def attempts = [
                                { receiver.withAssignmentPolicy(null) { assert false } },
                                { receiver.labels(unchecked) },
                                { receiver.labels(SKIP_NULL_OR_NEUTRAL, unchecked) }
                        ]
                        attempts.each { attempt ->
                            try {
                                attempt()
                                assert false: 'Expected the Construction session guard'
                            } catch (KlumModelException failure) {
                                observed.add(failure.message)
                            }
                        }
                    }
                } as Runnable, null)
                new Thread(task).start()
                task.get(10, TimeUnit.SECONDS)
                assert description('') == ''
                assert description == 'seeded'
            }
        }

        then:
        observed.size() == 3
        observed.every { it.contains('Construction session') }
        otherRoot.description == ''
        model.description == 'seeded'
    }

    def 'a Template scope affects definition and does not carry into its recipe replay'() {
        given:
        def schema = createClass(METADATA)

        when:
        def template = schema.Create.Template.With {
            withAssignmentPolicy(SKIP_NULL_OR_NEUTRAL) {
                description('')
                applyLater { description('') }
            }
        }
        def materialized
        schema.Template.With(template) {
            materialized = schema.Create.One()
        }

        then:
        template.description == 'seeded'
        materialized.description == ''
    }

    def 'scope entry checks sealed and expired Builders before the selector'() {
        given:
        createClass(METADATA + '''
            @DSL class Container {
                @Field(FieldType.LINK) Metadata linked
            }
        ''')
        def expired
        def completed = getClass('Metadata').Create.With { expired = delegate }

        when:
        getClass('Container').Create.With {
            linked = completed
            linked.withAssignmentPolicy(null) { assert false }
        }

        then:
        def sealed = thrown(KlumModelException)
        sealed.message.contains('sealed')

        when:
        expired.withAssignmentPolicy(null) { assert false }

        then:
        def inactive = thrown(KlumModelException)
        inactive.message.contains('Construction session has completed')

        when:
        getClass('Metadata').Create.With {
            withAssignmentPolicy(null) { assert false }
        }

        then:
        def invalid = thrown(NullPointerException)
        invalid.message == 'strategy'
    }

    def 'ordinary inheritance and explicit bypass agree for #boundary parent and #declaration'() {
        given:
        String parent = """
            @DSL
            $declaration
            class Parent {
                @Builder.Assignment String text = 'seeded'
                Map<String, String> stored = [seed: 'value']
                int parentCalls

                @Builder.Method @Builder.Assignment
                void entries(Map<String, String> value) {
                    setParentCalls(parentCalls + 1)
                    setStored(value)
                }
            }
        """
        String child = '''
            @DSL class Child extends Parent {
                int textCalls
                int mapCalls

                @Builder.Method
                String text(String value, int ignored = 0) {
                    setTextCalls(textCalls + 1)
                    "child: ${super.text(value)}"
                }

                @Builder.Method
                void entries(Map<String, String> value) {
                    setMapCalls(mapCalls + 1)
                    super.entries(value)
                }
            }
        '''
        URLClassLoader binaryParent
        GroovyClassLoader childCompiler
        Class<?> childType
        if (boundary == 'binary') {
            createClass(parent)
            binaryParent = new URLClassLoader([compilerConfiguration.targetDirectory.toURI().toURL()] as URL[], oldLoader)
            childCompiler = new GroovyClassLoader(binaryParent, compilerConfiguration)
            childType = childCompiler.parseClass(child)
        } else {
            createClass(parent + child)
            childType = getClass('Child')
        }

        when:
        def model = childType.Create.With {
            withAssignmentPolicy(SKIP_NULL_OR_NEUTRAL) {
                assert text('') == 'child: '
                assert text(SKIP_NULL_OR_NEUTRAL, '') == ''
                assert text(SET, '') == 'child: '
                assert textCalls == 2
                assert text == 'seeded'
                assert text(SET, 'new') == 'child: new'
                assert text == 'new'
                entries([:])
                entries(SET, [:])
                entries(SKIP_NULL_OR_NEUTRAL, [:])
                assert mapCalls == 2
                assert parentCalls == 0
                assert stored == [seed: 'value']
                entries(SET, [fresh: 'value'])
            }
        }

        then:
        model.textCalls == 3
        model.mapCalls == 3
        model.parentCalls == 1
        model.stored == [fresh: 'value']

        cleanup:
        childCompiler?.close()
        binaryParent?.close()

        where:
        [boundary, declaration] << [
                ['same-source', 'binary'],
                ['', '@Builder.Assignment(AssignmentStrategy.SKIP_NULL)']
        ].combinations()
    }

    def 'a disjoint Schema operation retains its name and structured descriptor'() {
        given:
        createClass('''
            @DSL class Service {
                String withAssignmentPolicy = 'seeded'
                AssignmentStrategy assignmentPolicyOr

                @Builder.Method void assertAssignmentMutable() { setWithAssignmentPolicy('authored') }
            }
        ''')
        def binaries = new URLClassLoader([compilerConfiguration.targetDirectory.toURI().toURL()] as URL[], oldLoader)
        def schema = binaries.loadClass('Service')
        def api = binaries.loadClass('Service_DSL$Builder')

        when:
        def scope = api.getMethod('withAssignmentPolicy', AssignmentStrategy, Closure)

        then:
        schema.Create.FromStruct([withAssignmentPolicy: 'structured']).withAssignmentPolicy == 'structured'
        schema.Create.With(withAssignmentPolicy: 'legacy').withAssignmentPolicy == 'legacy'
        def authored = schema.Create.With {
            assertAssignmentMutable()
            assignmentPolicyOr(SKIP_NULL)
        }
        authored.withAssignmentPolicy == 'authored'
        authored.assignmentPolicyOr == SKIP_NULL
        scope.returnType == Void.TYPE
        scope.parameterAnnotations[1].find { it instanceof DelegatesTo }.value() == api

        cleanup:
        binaries?.close()
    }

    def 'an overlapping Schema operation is diagnosed before policy scope projection'() {
        when:
        createClass("""
            @DSL class Service {
                $operation
            }
        """)

        then:
        def error = thrown(MultipleCompilationErrorsException)
        error.message.contains('conflicts with generated withAssignmentPolicy(AssignmentStrategy, Closure)')

        where:
        operation << [
                '@Builder.Method void withAssignmentPolicy(AssignmentStrategy policy, Closure block) {}',
                '@Builder.Method void withAssignmentPolicy(Object policy, Closure block, int repeat = 1) {}',
                '@Builder.Method void withAssignmentPolicy(Object... values) {}',
                'static void withAssignmentPolicy(Object policy, Closure block) {}',
                'protected static void withAssignmentPolicy(Object policy, Closure block) {}',
                'private static void withAssignmentPolicy(Object policy, Closure block) {}'
        ]
    }

    def 'a #visibility static fallback from a binary superclass keeps its collision diagnostic'() {
        given:
        createNonDslClass("""
            package legacy
            import groovy.transform.PackageScope

            class LegacySchemaBase {
                $declaration void withAssignmentPolicy(Object strategy, Closure body) {}
            }
        """)
        def binaries = new URLClassLoader([compilerConfiguration.targetDirectory.toURI().toURL()] as URL[], oldLoader)
        def compiler = new GroovyClassLoader(binaries, compilerConfiguration)

        when:
        compiler.parseClass('''
            package services
            import legacy.LegacySchemaBase

            @DSL class Service extends LegacySchemaBase {
                String description
            }
        ''')

        then:
        def error = thrown(MultipleCompilationErrorsException)
        error.message.contains('legacy.LegacySchemaBase conflicts with generated withAssignmentPolicy(AssignmentStrategy, Closure)')

        cleanup:
        compiler?.close()
        binaries?.close()

        where:
        visibility      | declaration
        'private'       | 'private static'
        'package-scope' | '@PackageScope static'
    }

    private static final String METADATA = '''
        import com.blackbuild.klum.ast.runtime.KlumModelException

        @DSL class Metadata {
            @Builder.Assignment String description = 'seeded'
            String other = 'seeded'
            Map<String, String> stored = [seed: 'value']
            Metadata nested
            int writes

            @Builder.Method @Builder.Assignment
            void labels(Map<String, String> value) {
                if (value == null) throw new KlumModelException('labels require a Map')
                setStored(value)
                setWrites(writes + 1)
            }
        }
    '''
}
