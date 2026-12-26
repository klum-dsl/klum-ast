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
import groovy.io.FileType
import org.codehaus.groovy.control.MultipleCompilationErrorsException
import spock.lang.Issue
import spock.lang.See
import spock.lang.Tag

import javax.tools.ToolProvider
import java.lang.reflect.Modifier
import java.util.jar.JarEntry
import java.util.jar.JarOutputStream

@Issue('1195')
@Tag('documentary')
@See('https://github.com/klum-dsl/klum-ast/blob/master/docs/user/Builder-First-Migration.md#explicit-assignment-strategies')
class BuilderAssignmentDocumentaryTest extends AbstractDSLSpec {

    @Issue('1227')
    @See('https://github.com/klum-dsl/klum-ast/blob/master/docs/user/Schema-Provenance.md#migrate-direct-annotation-reads-in-43')
    def 'the authored assignment body is private and dispatch retains its synthetic marker'() {
        given:
        createClass(SCHEMA)
        def implementation = loader.loadClass('Metadata$Builder')

        when:
        def body = implementation.getDeclaredMethod('$klum$assignmentBody$annotations', Map)
        def dispatch = implementation.getDeclaredMethod('$klum$assignmentDispatch$annotations', Map)

        then:
        Modifier.isPrivate(body.modifiers)
        !body.synthetic
        body.returnType == Void.TYPE
        body.getDeclaredAnnotation(KlumGenerated) == null
        Modifier.isProtected(dispatch.modifiers)
        dispatch.synthetic
        dispatch.returnType == Void.TYPE
        dispatch.getDeclaredAnnotation(KlumGenerated).tags().contains('assignment-dispatch')
    }

    def 'an explicit assignment strategy controls an existing typed Map replacement setter'() {
        given:
        def type = createClass(SCHEMA)
        def supplied = [fresh: 'value']
        def invocations = []

        when:
        def model = type.Create.With {
            annotations(AssignmentStrategy.SKIP_NULL_OR_NEUTRAL, null)
            assert calls == 0
            annotations([seed: 'value'])
            annotations(AssignmentStrategy.SKIP_NULL_OR_NEUTRAL, [:])
            assert stored == [seed: 'value']
            annotations(AssignmentStrategy.SKIP_NULL_OR_NEUTRAL, supplied)
            assert stored.is(supplied)
            annotations(AssignmentStrategy.SET, [:])
            invocations.add(calls)
        }

        then:
        model.stored.isEmpty()
        invocations == [3]
        def api = getClass('Metadata_DSL$Builder')
        api.getMethod('annotations', AssignmentStrategy, Map).genericParameterTypes[1].typeName ==
                'java.util.Map<java.lang.String, java.lang.String>'
    }

    def 'bare and explicit null retain the setter error'() {
        given:
        def type = createClass(SCHEMA)

        when:
        type.Create.With {
            if (explicit) {
                annotations(AssignmentStrategy.SET, null)
            } else {
                annotations(null)
            }
        }

        then:
        def error = thrown(KlumModelException)
        error.message.contains('annotations requires a Map')

        where:
        explicit << [false, true]
    }

    def 'a separately compiled domain annotation selects the ordinary Map assignment policy'() {
        given:
        createNonDslClass('''
            import java.lang.annotation.ElementType
            import java.lang.annotation.Retention
            import java.lang.annotation.RetentionPolicy
            import java.lang.annotation.Target

            @Builder.Assignment(AssignmentStrategy.SKIP_NULL_OR_NEUTRAL)
            @Retention(RetentionPolicy.RUNTIME)
            @Target(ElementType.METHOD)
            @interface OptionalMetadata { }
        ''')
        def type = createClass(SCHEMA.replace('@Builder.Assignment', '@OptionalMetadata'))
        def input = new LinkedHashMap<String, String>([accepted: 'value']) {
            int evaluations

            @Override
            boolean isEmpty() {
                evaluations++
                return super.isEmpty()
            }
        }

        when:
        def model = type.Create.With {
            annotations(null)
            annotations([:])
            assert calls == 0
            annotations(input)
            assert input.getEvaluations() == 1
            assert calls == 1
            annotations(AssignmentStrategy.SET, input)
            assert input.getEvaluations() == 1
            assert calls == 2
            annotations(AssignmentStrategy.SET, [:])
            assert stored.isEmpty()
        }

        then:
        model.stored.isEmpty()
        model.calls == 3
    }

    def 'the #placement SKIP_NULL default forwards empty Maps without inspecting emptiness'() {
        given:
        if (placement == 'domain') {
            createNonDslClass('''
                import java.lang.annotation.ElementType
                import java.lang.annotation.Retention
                import java.lang.annotation.RetentionPolicy
                import java.lang.annotation.Target

                @Builder.Assignment(AssignmentStrategy.SKIP_NULL)
                @Retention(RetentionPolicy.RUNTIME)
                @Target(ElementType.METHOD)
                @interface OptionalMetadata { }
            ''')
        }
        def type = createClass(SCHEMA.replace('@Builder.Assignment', declaration))
        def empty = new LinkedHashMap<String, String>() {
            @Override
            boolean isEmpty() { throw new AssertionError('Do not inspect emptiness') }
        }

        when:
        def model = type.Create.With {
            annotations(null)
            annotations(AssignmentStrategy.SKIP_NULL, null)
            assert calls == 0
            annotations(empty)
            assert stored.is(empty)
            annotations(AssignmentStrategy.SKIP_NULL, empty)
            assert stored.is(empty)
            annotations(AssignmentStrategy.SET, [:])
        }

        then:
        model.calls == 3
        model.stored.isEmpty()

        when:
        type.Create.With { annotations(AssignmentStrategy.SET, null) }

        then:
        def error = thrown(KlumModelException)
        error.message.contains('annotations requires a Map')

        where:
        placement | declaration
        'direct'  | '@Builder.Assignment(AssignmentStrategy.SKIP_NULL)'
        'domain'  | '@OptionalMetadata'
    }

    def 'explicit SET reaches the ordinary setter error despite its null-skipping default'() {
        given:
        def type = createClass(SCHEMA.replace(
                '@Builder.Assignment', '@Builder.Assignment(AssignmentStrategy.SKIP_NULL_OR_NEUTRAL)'))

        when:
        type.Create.With {
            annotations(AssignmentStrategy.SET, null)
        }

        then:
        def error = thrown(KlumModelException)
        error.message.contains('annotations requires a Map')
    }

    @Issue('1205')
    def 'an inherited Map strategy dispatches to the #signature override of a binary parent'() {
        given:
        createClass(SCHEMA_WITH_CLASS_DEFAULT)
        def binaryParent = new URLClassLoader([schemaArchive().toURI().toURL()] as URL[], oldLoader)
        def childCompiler = new GroovyClassLoader(binaryParent, compilerConfiguration)
        def child = childCompiler.parseClass("""
            import com.blackbuild.klum.ast.runtime.KlumModelException

            @DSL
            @Builder.Assignment(AssignmentStrategy.SKIP_NULL)
            class ChildMetadata extends Metadata {
                int childCalls

                @Builder.Method
                void annotations(Map<String, String> value$defaultParameter) {
                    if (value == null) throw new KlumModelException('child annotations requires a Map')
                    setChildCalls(childCalls + 1)
                    setStored(value)
                }
            }
        """)

        and:
        def supplied = [fresh: 'value']
        def named = child.Create.With(annotations: supplied)
        def model = child.Create.With {
            annotations([seed: 'value'])
            withAssignmentPolicy(AssignmentStrategy.SKIP_NULL_OR_NEUTRAL) {
                annotations([:])
                assert childCalls == 2
                assert stored == [:]
                annotations([seed: 'value'])
                annotations(AssignmentStrategy.SKIP_NULL, null)
                annotations(AssignmentStrategy.SKIP_NULL_OR_NEUTRAL, [:])
                assert childCalls == 3
                assert calls == 0
                assert stored == [seed: 'value']
            }
        }

        when:
        def explicit = child.Create.With {
            withAssignmentPolicy(AssignmentStrategy.SKIP_NULL_OR_NEUTRAL) {
                annotations(AssignmentStrategy.SET, supplied)
            }
        }

        then:
        named.childCalls == 1
        named.calls == 0
        named.stored == supplied
        model.childCalls == 3
        explicit.childCalls == 1
        explicit.calls == 0
        explicit.stored == supplied

        when:
        child.Create.With { annotations(null) }

        then:
        def ordinaryError = thrown(KlumModelException)
        ordinaryError.message.contains('child annotations requires a Map')

        when:
        child.Create.With {
            withAssignmentPolicy(AssignmentStrategy.SKIP_NULL_OR_NEUTRAL) {
                annotations(AssignmentStrategy.SET, null)
            }
        }

        then:
        def error = thrown(KlumModelException)
        error.message.contains('child annotations requires a Map')

        cleanup:
        childCompiler?.close()
        binaryParent?.close()

        where:
        signature | defaultParameter
        'exact'    | ''
        'default'  | ', int ignored = 0'
    }

    def 'explicit strategies retain the #transform setter lock'() {
        given:
        def type = createClass(SCHEMA.replace('import com.blackbuild.klum.ast.DSL', """
            import com.blackbuild.klum.ast.DSL
            import groovy.transform.$transform
            import java.util.concurrent.locks.ReentrantReadWriteLock
        """).replace('@Builder.Assignment', """
            @Builder.Assignment
            @$transform
        """).replace("                setCalls(calls + 1)", """
                def field = getClass().getDeclaredField('$lockName')
                field.accessible = true
                def lock = field.get(this)
                assert $holdsLock
                setCalls(calls + 1)
        """))
        when:
        def model = type.Create.With {
            annotations([seed: 'value'])
            annotations(AssignmentStrategy.SET, [:])
        }

        then:
        model.calls == 2
        model.stored.isEmpty()

        where:
        transform       | lockName         | holdsLock
        'Synchronized'  | '$lock'          | 'Thread.holdsLock(lock)'
        'WithReadLock'  | '$reentrantlock' | '((ReentrantReadWriteLock) lock).readHoldCount > 0'
        'WithWriteLock' | '$reentrantlock' | '((ReentrantReadWriteLock) lock).isWriteLockedByCurrentThread()'
    }

    def 'a skip avoids the #transform check and an explicit SET still executes it'() {
        given:
        def schema = createClass(SCHEMA.replace('import com.blackbuild.klum.ast.DSL', """
            import com.blackbuild.klum.ast.DSL
            import groovy.transform.$transform
        """).replace('@Builder.Assignment', """
            @Builder.Assignment
            @$transform(applyToAllClasses = false, applyToAllMembers = false$condition)
        """))
        boolean skipped = false

        when:
        schema.Create.With {
            withAssignmentPolicy(AssignmentStrategy.SKIP_NULL_OR_NEUTRAL) {
                Thread.currentThread().interrupt()
                try {
                    annotations([:])
                    skipped = true
                    annotations(AssignmentStrategy.SET, [:])
                } finally {
                    Thread.interrupted()
                }
            }
        }

        then:
        thrown(InterruptedException)
        skipped

        where:
        transform              | condition
        'ThreadInterrupt'      | ''
        'ConditionalInterrupt' | ', value = { Thread.currentThread().isInterrupted() }'
    }

    def 'a skip avoids an authored NullCheck while explicit SET keeps its diagnostic'() {
        given:
        def schema = createClass(SCHEMA.replace('import com.blackbuild.klum.ast.DSL', '''
            import com.blackbuild.klum.ast.DSL
            import groovy.transform.NullCheck
        ''').replace('@Builder.Assignment', '@Builder.Assignment @NullCheck'))

        when:
        def model = schema.Create.With {
            withAssignmentPolicy(AssignmentStrategy.SKIP_NULL) {
                annotations(null)
            }
        }

        then:
        model.calls == 0

        when:
        schema.Create.With {
            withAssignmentPolicy(AssignmentStrategy.SKIP_NULL) {
                annotations(AssignmentStrategy.SET, null)
            }
        }

        then:
        def invalid = thrown(IllegalArgumentException)
        invalid.message.contains('value cannot be null')
    }

    def 'an explicit SET reaches the canonicalized authored Map body'() {
        given:
        def schema = createClass(SCHEMA.replace('@Builder.Assignment', '@Builder.Assignment @Newify([String])')
                .replace('setStored(value)', 'setStored([source: String(value.source)])'))

        when:
        def model = schema.Create.With {
            withAssignmentPolicy(AssignmentStrategy.SKIP_NULL_OR_NEUTRAL) {
                annotations([:])
                annotations(AssignmentStrategy.SET, [source: 'value'])
            }
        }

        then:
        model.stored == [source: 'value']
        model.calls == 1
    }

    def 'a neutral opt-in rejects a canonicalization transform without supported body handling'() {
        when:
        createClass(SCHEMA.replace('import com.blackbuild.klum.ast.DSL', '''
            import com.blackbuild.klum.ast.DSL
            import groovy.transform.TimedInterrupt
        ''').replace('@Builder.Assignment', '''
            @Builder.Assignment
            @TimedInterrupt(value = 3600L, applyToAllClasses = false, applyToAllMembers = false)
        '''))

        then:
        def error = thrown(MultipleCompilationErrorsException)
        error.message.contains('Cannot apply an assignment scope to annotations with method transform @TimedInterrupt')
        error.message.contains('Move the transformed behavior to a separate helper')
    }

    def 'a declaration default rejects @#transform instead of bypassing the transform'() {
        when:
        createClass(SCHEMA.replace('import com.blackbuild.klum.ast.DSL', """
            import com.blackbuild.klum.ast.DSL
            import groovy.transform.$transform
        """).replace('@Builder.Assignment', """
            @Builder.Assignment(AssignmentStrategy.SKIP_NULL_OR_NEUTRAL)
            @$declaration
        """))

        then:
        def error = thrown(MultipleCompilationErrorsException)
        error.message.contains("Cannot apply an assignment default to annotations with method transform @$transform")
        error.message.contains('Move the transformed behavior to a separate helper')

        where:
        transform       | declaration
        'Synchronized'  | 'Synchronized'
        'WithReadLock'  | 'WithReadLock'
        'WithWriteLock' | 'WithWriteLock'
        'TimedInterrupt' | 'TimedInterrupt(value = 10L, applyToAllClasses = false)'
    }

    def 'a child can set a default on an explicit-only parent operation with a #boundary parent'() {
        given:
        Class<?> child
        URLClassLoader binaryParent
        GroovyClassLoader childCompiler
        if (boundary == 'same-source') {
            createClass(SCHEMA + DEFAULTED_CHILD)
            child = getClass('DefaultMetadata')
        } else {
            createClass(SCHEMA)
            binaryParent = new URLClassLoader([schemaArchive().toURI().toURL()] as URL[], oldLoader)
            childCompiler = new GroovyClassLoader(binaryParent)
            child = childCompiler.parseClass('''
                import com.blackbuild.klum.ast.AssignmentStrategy
                import com.blackbuild.klum.ast.Builder
                import com.blackbuild.klum.ast.DSL
            ''' + DEFAULTED_CHILD)
        }

        when:
        def model = child.Create.With {
            annotations([:])
            annotations(null)
            assert calls == 0
            annotations([seed: 'value'])
            assert calls == 10
            annotations(AssignmentStrategy.SET, [:])
        }

        then:
        model.stored.isEmpty()
        model.calls == 20

        cleanup:
        childCompiler?.close()
        binaryParent?.close()

        where:
        boundary << ['same-source', 'binary']
    }

    def 'a Schema cannot author the reserved assignment #member method'() {
        when:
        createClass(SCHEMA.replace('int calls', "int calls\n @Builder.Method void " + member + "(Map value) {}"))

        then:
        def error = thrown(MultipleCompilationErrorsException)
        error.message.contains("namespace is reserved for generated KlumAST members: $member")

        where:
        member << ['$klum$assignmentBody$annotations', '$klum$assignmentDispatch$annotations']
    }

    def 'a descendant cannot replace an inherited assignment overload'() {
        given:
        createClass(SCHEMA.replace('@Builder.Assignment', declaration))

        when:
        createClass('''
            @DSL
            class ChildMetadata extends Metadata {
                @Builder.Method
                void annotations(Map<String, String> value) {
                    setStored(value)
                }

                @Builder.Method
                void annotations(AssignmentStrategy strategy, Map<String, String> value) {
                    setStored(value)
                }
            }
        ''')

        then:
        def error = thrown(MultipleCompilationErrorsException)
        error.message.contains('existing annotations(AssignmentStrategy, Map)')
        error.message.contains('generated annotations(AssignmentStrategy, Map)')

        where:
        declaration << ['@Builder.Assignment', '@Builder.Assignment(AssignmentStrategy.SKIP_NULL_OR_NEUTRAL)']
    }

    def 'rejects competing direct and domain assignment strategies on the same setter'() {
        given:
        createNonDslClass('''
            import java.lang.annotation.Retention
            import java.lang.annotation.RetentionPolicy

            @Builder.Assignment(AssignmentStrategy.SKIP_NULL_OR_NEUTRAL)
            @Retention(RetentionPolicy.RUNTIME)
            @interface OptionalMetadata { }
        ''')

        when:
        createClass(SCHEMA.replace('@Builder.Assignment', '@Builder.Assignment @OptionalMetadata'))

        then:
        def error = thrown(MultipleCompilationErrorsException)
        error.message.contains('Conflicting assignment strategies')
    }

    def 'a sealed Builder rejects an #invocation policy before evaluating Map emptiness'() {
        given:
        def type = createClass(SCHEMA_WITH_CLASS_DEFAULT)
        def captured = []
        def model = type.Create.With {
            annotations([seed: 'value'])
            captured.add(delegate)
        }
        def incoming = new LinkedHashMap<String, String>() {
            @Override
            boolean isEmpty() {
                throw new AssertionError((Object) 'evaluated input after the Construction session')
            }
        }

        when:
        if (invocation == 'explicit') {
            captured.first().annotations(AssignmentStrategy.SKIP_NULL_OR_NEUTRAL, incoming)
        } else {
            captured.first().annotations(incoming)
        }

        then:
        def error = thrown(KlumModelException)
        error.message.contains('Construction session has completed')
        model.stored == [seed: 'value']
        model.calls == 1

        where:
        invocation << ['explicit', 'ordinary']
    }

    def 'strategies and policy scopes are callable from separately compiled Java and Groovy against a Schema JAR'() {
        given:
        createClass(SCHEMA_WITH_CLASS_DEFAULT
                .replace('import com.blackbuild.klum.ast.DSL',
                        'import com.blackbuild.klum.ast.DSL\n        import groovy.transform.CompileStatic')
                .replace('void annotations(Map<String, String> value)', '@CompileStatic void annotations(Map<String, String> value)'))
        File schemaJar = schemaArchive()
        File source = new File(tempFolder.root, 'MapWriter.java')
        source.text = '''
            import com.blackbuild.klum.ast.AssignmentStrategy;
            import groovy.lang.Closure;
            import java.util.Map;

            public final class MapWriter {
                public static void configure(Metadata_DSL.Builder<Metadata> builder) {
                    builder.annotations(Map.of("seed", "value"));
                    builder.annotations(Map.of());
                    builder.withAssignmentPolicy(AssignmentStrategy.SKIP_NULL_OR_NEUTRAL, new Closure<Void>(builder) {
                        public Void doCall() {
                            builder.annotations(Map.of());
                            builder.annotations(AssignmentStrategy.SET, Map.of("java", "value"));
                            return null;
                        }
                    });
                }
            }
        '''
        File javaClasses = tempFolder.newFolder('java-consumer')
        String classpath = [System.getProperty('java.class.path'), schemaJar.absolutePath].join(File.pathSeparator)
        assert ToolProvider.systemJavaCompiler.run(
                null, null, null, '-classpath', classpath, '-d', javaClasses.absolutePath, source.absolutePath) == 0
        def binaryLoader = new URLClassLoader([schemaJar.toURI().toURL(), javaClasses.toURI().toURL()] as URL[], oldLoader)
        def groovyLoader = new GroovyClassLoader(binaryLoader)

        when:
        def api = binaryLoader.loadClass('Metadata_DSL$Builder')
        def configure = binaryLoader.loadClass('MapWriter').getMethod('configure', api)
        def fromJava = binaryLoader.loadClass('MetadataOwner').Create.With {
            metadata {
                configure.invoke(null, delegate)
            }
        }.metadata
        def writer = groovyLoader.parseClass('''
            import com.blackbuild.klum.ast.AssignmentStrategy
            import groovy.transform.CompileStatic

            class GroovyMapWriter {
                @CompileStatic
                static MetadataOwner checked() {
                    MetadataOwner.Create.With {
                        metadata {
                            annotations([seed: 'value'])
                            annotations([:])
                            withAssignmentPolicy(AssignmentStrategy.SKIP_NULL_OR_NEUTRAL) {
                                annotations([:])
                                annotations(AssignmentStrategy.SET, ['static': 'value'])
                            }
                        }
                    }
                }

                static MetadataOwner dynamic() {
                    MetadataOwner.Create.With {
                        metadata {
                            withAssignmentPolicy(AssignmentStrategy.SKIP_NULL_OR_NEUTRAL) {
                                annotations(null)
                                annotations(AssignmentStrategy.SET, [dynamic: 'value'])
                            }
                        }
                    }
                }
            }
        ''')
        def fromStaticGroovy = writer.checked().metadata
        def fromDynamicGroovy = writer.dynamic().metadata

        then:
        fromJava.stored == [java: 'value']
        fromJava.calls == 2
        fromStaticGroovy.stored == ['static': 'value']
        fromStaticGroovy.calls == 2
        fromDynamicGroovy.stored == [dynamic: 'value']
        fromDynamicGroovy.calls == 1

        cleanup:
        groovyLoader?.close()
        binaryLoader?.close()
    }

    def 'ordinary named-map dispatch matches a Schema without opt-in for existing inputs'() {
        given:
        def baseline = createClass(SCHEMA.replace('Metadata', 'PlainMetadata').replace('@Builder.Assignment', ''))
        def optedIn = createClass(SCHEMA)

        when:
        def before = baseline.Create.With(annotations: input)
        def after = optedIn.Create.With(annotations: input)

        then:
        before.stored == [named: 'value']
        after.stored == before.stored
        after.calls == before.calls

        where:
        input << [[named: 'value'], [7, [named: 'value']]]
    }

    def 'compiled Struct input keeps using the ordinary operation'() {
        given:
        createClass(SCHEMA)
        createClass(SCHEMA.replace('Metadata', 'PlainMetadata').replace('@Builder.Assignment', ''))
        def binaryLoader = new URLClassLoader([compilerConfiguration.targetDirectory.toURI().toURL()] as URL[], oldLoader)
        def optedIn = binaryLoader.loadClass('Metadata')
        def baseline = binaryLoader.loadClass('PlainMetadata')
        Map input = parseYaml('stored: {struct: value}')

        expect:
        optedIn.Create.FromStruct(input).stored == [struct: 'value']
        baseline.Create.FromStruct(input).stored == [struct: 'value']

        cleanup:
        binaryLoader?.close()
    }

    def 'an admitted whole-value Struct operation uses the receiver policy after validation'() {
        given:
        createClass(SCHEMA_WITH_CLASS_DEFAULT.replace('Map<String, String>', 'Map<String, Object>').replace(
                'void annotations(Map<String, Object> value)', '@Struct.RawData void annotations(Map<String, Object> value)'))
        def binaryLoader = new URLClassLoader([compilerConfiguration.targetDirectory.toURI().toURL()] as URL[], oldLoader)
        def type = binaryLoader.loadClass('Metadata')
        Map parsed = parseYaml('annotations: {}')

        when:
        def empty = type.Create.FromStruct([annotations: [:]])
        def assigned = type.Create.FromStruct([annotations: [team: 'platform']])
        def scoped = type.Create.With {
            withAssignmentPolicy(AssignmentStrategy.SET) {
                applyStruct(parsed, 'metadata.yaml')
            }
        }

        then:
        empty.calls == 0
        assigned.calls == 1
        assigned.stored == [team: 'platform']
        scoped.calls == 1
        scoped.stored == [:]

        when:
        type.Create.With {
            withAssignmentPolicy(AssignmentStrategy.SKIP_NULL_OR_NEUTRAL) {
                applyStruct([annotations: [AssignmentStrategy.SET, [:]]])
            }
        }

        then:
        def error = thrown(KlumModelException)
        error.message.contains('/annotations')

        when:
        type.Create.FromStruct([withAssignmentPolicy: [AssignmentStrategy.SET, [:]]])

        then:
        def unknown = thrown(KlumModelException)
        unknown.message.contains('/withAssignmentPolicy')

        cleanup:
        binaryLoader?.close()
    }

    def 'rejects an assignment opt-in when an existing Builder operation accepts the same two null arguments'() {
        when:
        createClass(SCHEMA.replace('int calls', """
            int calls

            @Builder.Method
            void annotations($parameters) {}
        """))

        then:
        def error = thrown(MultipleCompilationErrorsException)
        error.message.contains("existing annotations($signature)")
        error.message.contains('generated annotations(AssignmentStrategy, Map)')

        where:
        parameters                                                         | signature
        'String source, Map<String, String> value'                           | 'String, Map'
        'Integer source, Map<String, String> value'                          | 'Integer, Map'
        'Object source, String value'                                        | 'Object, String'
        "AssignmentStrategy mode, Map<String, String> value, String n = ''"  | 'AssignmentStrategy, Map'
        "Integer source, Map<String, String> value, String n = ''"           | 'Integer, Map'
        'Object... args'                                                     | 'Object[]'
        'int... args'                                                        | 'int[]'
    }

    def 'rejects a conflicting operation across #boundary inheritance when #owner introduces the opt-in'() {
        given:
        String conflicting = """
            @Builder.Method void annotations(Integer source, Map<String, String> value, String note = '') {}
        """
        String parentSource = owner == 'parent' ? SCHEMA :
                SCHEMA.replace('@Builder.Assignment', '').replace('int calls', "int calls\n$conflicting")
        String childMethod = owner == 'parent' ? conflicting : '''
            @Builder.Method @Builder.Assignment
            void annotations(Map<String, String> value) { setStored(value) }
        '''
        String childSource = """
            @DSL
            class ChildMetadata extends Metadata {
                $childMethod
            }
        """
        URLClassLoader binaryParent
        GroovyClassLoader childCompiler
        if (boundary == 'binary') {
            createClass(parentSource)
            binaryParent = new URLClassLoader([schemaArchive().toURI().toURL()] as URL[], oldLoader)
            childCompiler = new GroovyClassLoader(binaryParent, compilerConfiguration)
        }

        when:
        if (childCompiler) {
            childCompiler.parseClass('''
                import com.blackbuild.klum.ast.Builder
                import com.blackbuild.klum.ast.DSL
            ''' + childSource)
        } else {
            createClass(parentSource + childSource)
        }

        then:
        def error = thrown(MultipleCompilationErrorsException)
        error.message.contains('existing annotations(Integer, Map)')
        error.message.contains('generated annotations(AssignmentStrategy, Map)')

        cleanup:
        childCompiler?.close()
        binaryParent?.close()

        where:
        boundary      | owner
        'same-source' | 'parent'
        'same-source' | 'child'
        'binary'      | 'parent'
        'binary'      | 'child'
    }

    private File schemaArchive() {
        File archive = new File(tempFolder.root, 'schema.jar')
        File classes = compilerConfiguration.targetDirectory
        new JarOutputStream(archive.newOutputStream()).withCloseable { jar ->
            classes.eachFileRecurse(FileType.FILES) { file ->
                jar.putNextEntry(new JarEntry(classes.toPath().relativize(file.toPath()).toString()))
                file.withInputStream { it.transferTo(jar) }
                jar.closeEntry()
            }
        }
        archive
    }

    private static final String DEFAULTED_CHILD = '''
        @DSL
        @Builder.Assignment(AssignmentStrategy.SKIP_NULL_OR_NEUTRAL)
        class DefaultMetadata extends Metadata {
            @Builder.Method
            @Builder.Assignment
            void annotations(Map<String, String> value) {
                setCalls(calls + 10)
                setStored(value)
            }
        }
    '''

    private static final String SCHEMA = '''
        import com.blackbuild.klum.ast.AssignmentStrategy
        import com.blackbuild.klum.ast.Builder
        import com.blackbuild.klum.ast.DSL
        import com.blackbuild.klum.ast.runtime.KlumModelException

        @DSL
        class Metadata {
            Map<String, String> stored
            int calls

            @Builder.Method
            void annotations(int source, Map<String, String> value) {
                annotations(value)
            }

            @Builder.Method
            @Builder.Assignment
            void annotations(Map<String, String> value) {
                if (value == null) throw new KlumModelException('annotations requires a Map')
                setCalls(calls + 1)
                setStored(value)
            }
        }

        @DSL
        class MetadataOwner {
            Metadata metadata
        }
    '''

    private static final String SCHEMA_WITH_CLASS_DEFAULT = SCHEMA.replace('class Metadata {',
            '@Builder.Assignment(AssignmentStrategy.SKIP_NULL_OR_NEUTRAL)\n        class Metadata {')
}
