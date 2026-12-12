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
import com.blackbuild.klum.ast.runtime.generated.GeneratedInput
import com.blackbuild.klum.ast.runtime.validation.KlumValidationException
import org.codehaus.groovy.control.MultipleCompilationErrorsException
import spock.lang.Issue
import spock.lang.See
import spock.lang.Tag

import javax.tools.ToolProvider

@Issue('1195')
class StringAssignmentTest extends AbstractDSLSpec {

    @Tag('documentary')
    @See('https://github.com/klum-dsl/klum-ast/blob/master/docs/user/Builder-First-Migration.md#generated-string-setters')
    def 'a generated String setter returns a skipped input and preserves a seeded description'() {
        given:
        def service = createClass(SERVICE)

        when:
        def fresh = service.Create.With {
            assert description(AssignmentStrategy.SKIP_NULL, null) == null
            assert description(AssignmentStrategy.SKIP_NULL_OR_NEUTRAL, '') == ''
        }
        def seeded = service.Create.With {
            description 'seeded'
            assert description(AssignmentStrategy.SKIP_NULL, null) == null
            assert description(AssignmentStrategy.SKIP_NULL_OR_NEUTRAL, '') == ''
        }

        then:
        fresh.description == null
        seeded.description == 'seeded'
    }

    def 'a generated String setter applies the exact #strategy rule to #input'() {
        given:
        def service = createClass(SERVICE)

        when:
        def model = service.Create.With {
            assert description('seeded') == 'seeded'
            assert description(strategy, input) == input
        }

        then:
        model.description == expected

        where:
        strategy                              | input | expected
        AssignmentStrategy.SET                | null  | null
        AssignmentStrategy.SET                | ''    | ''
        AssignmentStrategy.SKIP_NULL          | ''    | ''
        AssignmentStrategy.SKIP_NULL          | 'now' | 'now'
        AssignmentStrategy.SKIP_NULL_OR_NEUTRAL | null  | 'seeded'
        AssignmentStrategy.SKIP_NULL_OR_NEUTRAL | '  '  | '  '
    }

    def 'the ordinary String setter keeps its return and validation with #declaration'() {
        given:
        def service = createClass(SERVICE.replace('@Builder.Assignment',
                declaration + ' @Validate({ it == null || !it.isEmpty() })'))

        when:
        def accepted = service.Create.With {
            assert description('now') == 'now'
        }

        then:
        accepted.description == 'now'
        getClass('Service_DSL$Builder').methods.any { it.name == 'description' && it.parameterCount == 2 } ==
                !declaration.isEmpty()

        when:
        service.Create.With { assert description('') == '' }

        then:
        def error = thrown(KlumValidationException)
        error.message.contains('description')

        where:
        declaration << ['', '@Builder.Assignment', '@Builder.Assignment(AssignmentStrategy.SET)']
    }

    def 'accepted String strategies preserve completed validation'() {
        given:
        def service = createClass(SERVICE.replace('String description',
                '@Validate({ !it.isEmpty() }) String description'))

        when:
        service.Create.With { description(strategy, '') }

        then:
        def error = thrown(KlumValidationException)
        error.message.contains('description')

        where:
        strategy << [AssignmentStrategy.SET, AssignmentStrategy.SKIP_NULL]
    }

    def 'a String strategy checks mutability before skipping or rejecting its strategy'() {
        given:
        def service = createClass(SERVICE)
        def captured
        def model = service.Create.With {
            captured = delegate
            description 'seeded'
        }

        when:
        captured.description(strategy, null)

        then:
        def error = thrown(KlumModelException)
        error.message.contains('Construction session has completed')
        model.description == 'seeded'

        where:
        strategy << [AssignmentStrategy.SKIP_NULL, null]
    }

    def 'an ordinary defaulted String setter checks mutability before skipping'() {
        given:
        def service = createClass(SCHEMA_DEFAULTED_SERVICE)
        def captured
        def model = service.Create.With { captured = delegate }

        when:
        captured.description(null)

        then:
        def error = thrown(KlumModelException)
        error.message.contains('Construction session has completed')
        model.description == 'seeded'
    }

    def 'a mutable Builder rejects a null strategy'() {
        given:
        def service = createClass(SERVICE)

        when:
        service.Create.With { description(null, null) }

        then:
        def error = thrown(NullPointerException)
        error.message == 'strategy'
    }

    def 'a direct String declaration with #strategy applies its default to #input'() {
        given:
        def service = createClass(SERVICE.replace('@Builder.Assignment', "@Builder.Assignment($strategy)")
                .replace('import com.blackbuild.klum.ast.*', '''
                    import com.blackbuild.klum.ast.*
                    import static com.blackbuild.klum.ast.AssignmentStrategy.SKIP_NULL
                '''))

        when:
        def result = service.Create.With {
            description 'seeded'
            assert description(input) == input
        }

        then:
        result.description == expected

        where:
        strategy                                | input  | expected
        'SKIP_NULL'                             | null   | 'seeded'
        'SKIP_NULL'                             | ''     | ''
        'AssignmentStrategy.SKIP_NULL_OR_NEUTRAL' | null   | 'seeded'
        'AssignmentStrategy.SKIP_NULL_OR_NEUTRAL' | ''     | 'seeded'
        'AssignmentStrategy.SKIP_NULL_OR_NEUTRAL' | '  '   | '  '
    }

    @Tag('documentary')
    @See('https://github.com/klum-dsl/klum-ast/blob/master/docs/user/Builder-First-Migration.md#string-field-defaults')
    def 'a String field domain annotation supplies a default that explicit SET bypasses'() {
        given:
        createNonDslClass('''
            import java.lang.annotation.ElementType
            import java.lang.annotation.Retention
            import java.lang.annotation.RetentionPolicy
            import java.lang.annotation.Target

            @Target(ElementType.FIELD)
            @Retention(RetentionPolicy.RUNTIME)
            @Builder.Assignment(AssignmentStrategy.SKIP_NULL_OR_NEUTRAL)
            @interface KeepDescription {}
        ''')
        def service = createClass(SERVICE.replace('@Builder.Assignment String description',
                "@KeepDescription String description = 'seeded'"))

        when:
        def retained = service.Create.With {
            assert description(null) == null
            assert description('') == ''
        }
        def cleared = service.Create.With {
            assert description(AssignmentStrategy.SET, null) == null
        }
        def emptied = service.Create.With {
            assert description(AssignmentStrategy.SKIP_NULL, '') == ''
        }

        then:
        retained.description == 'seeded'
        cleared.description == null
        emptied.description == ''
    }

    def 'a String field rejects competing direct and domain assignment declarations'() {
        when:
        createClass('''
            import com.blackbuild.klum.ast.*
            import java.lang.annotation.ElementType
            import java.lang.annotation.Target

            @DSL
            class Service {
                @KeepDescription @Builder.Assignment String description
            }

            @Target(ElementType.FIELD)
            @Builder.Assignment(AssignmentStrategy.SKIP_NULL)
            @interface KeepDescription {}
        ''')

        then:
        def error = thrown(MultipleCompilationErrorsException)
        error.message.contains('Conflicting assignment strategies on description')
    }

    def 'a #boundary descendant cannot redeclare the inherited String field to change its assignment default'() {
        given:
        String child = '''
            @DSL
            class ChildService extends Service {
                @Builder.Assignment(AssignmentStrategy.SKIP_NULL) String description
            }
        '''
        if (boundary == 'binary') {
            createClass(SERVICE)
        }

        when:
        createClass(boundary == 'binary' ? child : SERVICE + child)

        then:
        def error = thrown(MultipleCompilationErrorsException)
        error.message.contains("'ChildService.description' shadows 'Service.description'")

        where:
        boundary << ['same-source', 'binary']
    }

    def 'a field opt-in requires an ordinary generated String setter'() {
        when:
        createClass(SERVICE.replace('@Builder.Assignment String description', declaration))

        then:
        def error = thrown(MultipleCompilationErrorsException)
        error.message.contains('requires a public generated String setter')

        where:
        declaration << [
                '@Builder.Assignment int replicas',
                '@Builder.Assignment CharSequence description',
                '@Builder.Assignment Service child',
                '@Builder.Assignment @Key String description',
                '@Builder.Assignment @Field(FieldType.PROTECTED) String description',
                '@Builder.Assignment String description; @Builder.Method String description(String value) { value }'
        ]
    }

    def 'Schema-level link options leave an unrelated String setter eligible'() {
        given:
        def service = createClass(SERVICE.replace('@DSL', '''
            @DSL
            @LinkTo
        ''').replace('import com.blackbuild.klum.ast.*', '''
            import com.blackbuild.klum.ast.*
            import com.blackbuild.klum.ast.layer3.LinkTo
        '''))

        when:
        def result = service.Create.With {
            description 'seeded'
            assert description(AssignmentStrategy.SKIP_NULL, null) == null
        }

        then:
        result.description == 'seeded'
    }

    def 'a same-name call accepting two nulls conflicts with a String strategy overload'() {
        when:
        createClass(SERVICE.replace('String description', """
            String description
            @Builder.Method void description($parameters) {}
        """))

        then:
        def error = thrown(MultipleCompilationErrorsException)
        error.message.contains("existing description($signature)")
        error.message.contains('generated description(AssignmentStrategy, String)')

        where:
        parameters                                     | signature
        'Object source, String value'                  | 'Object, String'
        "String source, String value, int ignored = 0" | 'String, String'
        'String source, String value, String... rest'  | 'String, String, String[]'
        'int... values'                                | 'int[]'
    }

    def 'a #boundary descendant collision is rejected when the #optIn owns the String setter'() {
        given:
        String imports = 'import com.blackbuild.klum.ast.*\n'
        String conflict = '@Builder.Method void description(Integer source, String value, int ignored = 0) {}'
        String setter = '@Builder.Assignment String description'
        String parent = imports + '@DSL class BaseService { ' + (optIn == 'parent' ? setter : conflict) + ' }'
        String child = '@DSL class ChildService extends BaseService { ' + (optIn == 'child' ? setter : conflict) + ' }'
        GroovyClassLoader binaries
        if (boundary == 'binary') {
            createClass(parent)
            binaries = new GroovyClassLoader(oldLoader, compilerConfiguration)
            binaries.addClasspath(compilerConfiguration.targetDirectory.absolutePath)
        }

        when:
        if (binaries) {
            binaries.parseClass(imports + child)
        } else {
            createClass(parent + '\n' + child)
        }

        then:
        def error = thrown(MultipleCompilationErrorsException)
        error.message.contains('existing description(Integer, String)')
        error.message.contains('generated description(AssignmentStrategy, String)')

        cleanup:
        binaries?.close()

        where:
        boundary      | optIn
        'same-source' | 'parent'
        'same-source' | 'child'
        'binary'      | 'parent'
        'binary'      | 'child'
    }

    def 'binary Java and Groovy callers can select a strategy or use a compatible same-name operation'() {
        given:
        createClass(SCHEMA_DEFAULTED_SERVICE.replace("String description = 'seeded'", '''
            String description = 'seeded'
            @Builder.Method
            void description(int source, String value) { setDescription(value) }
        '''))
        File schemaClasses = compilerConfiguration.targetDirectory
        File javaClasses = tempFolder.newFolder('java-consumer')
        File javaSource = new File(tempFolder.root, 'ServiceWriter.java')
        javaSource.text = '''
            import com.blackbuild.klum.ast.AssignmentStrategy;

            public final class ServiceWriter {
                public static String configure(Service_DSL.Builder<Service> builder) {
                    builder.description(1, "from Java");
                    builder.description(null);
                    if (!"from Java".equals(builder.getDescription())) {
                        throw new AssertionError("Expected the ordinary call to preserve the description");
                    }
                    return builder.description(AssignmentStrategy.SET, "");
                }
            }
        '''
        String classpath = [System.getProperty('java.class.path'), schemaClasses.absolutePath].join(File.pathSeparator)
        assert ToolProvider.systemJavaCompiler.run(
                null, null, null, '-classpath', classpath, '-d', javaClasses.absolutePath, javaSource.absolutePath) == 0
        def binaries = new URLClassLoader([schemaClasses, javaClasses]*.toURI()*.toURL() as URL[], oldLoader)
        def consumers = new GroovyClassLoader(binaries)

        when:
        def service = binaries.loadClass('Service')
        def configure = binaries.loadClass('ServiceWriter').getMethod('configure', binaries.loadClass('Service_DSL$Builder'))
        def javaModel = service.Create.With { assert configure.invoke(null, delegate) == '' }
        def writer = consumers.parseClass('''
            import com.blackbuild.klum.ast.AssignmentStrategy
            import groovy.transform.CompileStatic

            class GroovyServiceWriter {
                @CompileStatic
                static Service checked() {
                    Service.Create.With {
                        assert description('checked') == 'checked'
                        assert description((String) null) == null
                        assert description(AssignmentStrategy.SKIP_NULL, null) == null
                    }
                }

                static Service dynamic() {
                    Service.Create.With {
                        description(1, 'dynamic')
                        assert description('') == ''
                        assert description(AssignmentStrategy.SKIP_NULL_OR_NEUTRAL, '') == ''
                    }
                }
            }
        ''')

        then:
        javaModel.description == ''
        writer.checked().description == 'checked'
        writer.dynamic().description == 'dynamic'
        service.Create.With(description: 'named').description == 'named'
        service.Create.With(description: '').description == 'seeded'
        service.Create.With(description: [1, 'primitive']).description == 'primitive'

        cleanup:
        consumers?.close()
        binaries?.close()
    }

    def 'a binary descendant inherits the strategy and dispatches accepted input once to its override'() {
        given:
        createClass(SERVICE)
        def parent = new URLClassLoader([compilerConfiguration.targetDirectory.toURI().toURL()] as URL[], oldLoader)
        def compiler = new GroovyClassLoader(parent, compilerConfiguration)
        def child = compiler.parseClass('''
            import com.blackbuild.klum.ast.Builder
            import com.blackbuild.klum.ast.DSL

            @DSL
            class ChildService extends Service {
                int calls

                @Builder.Method
                String description(String value) {
                    setCalls(calls + 1)
                    setDescription(value)
                    "assigned: $value"
                }
            }
        ''')

        when:
        def result = child.Create.With {
            assert description(AssignmentStrategy.SKIP_NULL, null) == null
            assert description(AssignmentStrategy.SKIP_NULL_OR_NEUTRAL, '') == ''
            assert calls == 0
            assert description(AssignmentStrategy.SET, 'current') == 'assigned: current'
        }

        then:
        result.description == 'current'
        result.calls == 1

        cleanup:
        compiler?.close()
        parent?.close()
    }

    def 'a #boundary descendant can override a defaulted String setter with #signature'() {
        given:
        String childSource = '''
            @DSL
            @Builder.Assignment(AssignmentStrategy.SKIP_NULL)
            class ChildService extends Service {
                int calls

                @Builder.Method
                String description(String value) {
                    setCalls(calls + 1)
                    if (value == 'use super') {
                        assert super.description('') == ''
                    } else {
                        setDescription(value)
                    }
                    "assigned: $value"
                }
            }
        '''.replace('String value)', signature + ')')
        URLClassLoader binaries
        GroovyClassLoader compiler
        def child
        if (boundary == 'binary') {
            createClass(SCHEMA_DEFAULTED_SERVICE)
            binaries = new URLClassLoader([compilerConfiguration.targetDirectory.toURI().toURL()] as URL[], oldLoader)
            compiler = new GroovyClassLoader(binaries, compilerConfiguration)
            child = compiler.parseClass(childSource)
        } else {
            createClass(SCHEMA_DEFAULTED_SERVICE + childSource)
            child = getClass('ChildService')
        }

        when:
        def result = child.Create.With {
            assert description(AssignmentStrategy.SKIP_NULL, null) == null
            assert description(AssignmentStrategy.SKIP_NULL_OR_NEUTRAL, '') == ''
            assert calls == 0
            assert description('use super') == 'assigned: use super'
            assert calls == 1
            assert description == 'seeded'
            assert description(AssignmentStrategy.SET, 'use super') == 'assigned: use super'
            assert calls == 2
            assert description == 'seeded'
            assert description(AssignmentStrategy.SET, '') == 'assigned: '
            assert calls == 3
            assert description == ''
            assert description(null) == 'assigned: null'
        }

        then:
        result.description == null
        result.calls == 4

        cleanup:
        compiler?.close()
        binaries?.close()

        where:
        boundary      | signature
        'same-source' | 'String value'
        'same-source' | 'String value, int ignored = 0'
        'binary'      | 'String value'
        'binary'      | 'String value, int ignored = 0'
    }

    def 'compiled Struct and YAML use the ordinary String operation and exclude the selector'() {
        given:
        createClass(SCHEMA_DEFAULTED_SERVICE)
        def binaries = new URLClassLoader([compilerConfiguration.targetDirectory.toURI().toURL()] as URL[], oldLoader)
        def service = binaries.loadClass('Service')
        def api = binaries.loadClass('Service_DSL$Builder')
        def ordinary = api.getMethod('description', String)
        def selector = api.getMethod('description', AssignmentStrategy, String)

        when:
        def model = service.Create.FromStruct(parseYaml("description: ''"))

        then:
        model.description == 'seeded'
        ordinary.getAnnotation(GeneratedInput.Selection).field() == 'description'
        selector.getAnnotation(GeneratedInput.Selection) == null
        selector.getAnnotation(GeneratedInput.Operation) == null

        when:
        service.Create.FromStruct(parseYaml('description: [SKIP_NULL, text]'))

        then:
        def error = thrown(KlumModelException)
        error.message.contains('/description')

        when:
        service.Create.FromStruct(parseYaml('description: null'))

        then:
        def nullError = thrown(KlumModelException)
        nullError.message.contains('/description')

        cleanup:
        binaries?.close()
    }

    private static final String SERVICE = '''
        import com.blackbuild.klum.ast.*

        @DSL
        class Service {
            @Builder.Assignment String description
        }
    '''

    private static final String DEFAULTED_SERVICE = SERVICE.replace('@Builder.Assignment String description',
            "@Builder.Assignment(AssignmentStrategy.SKIP_NULL_OR_NEUTRAL) String description = 'seeded'")

    private static final String SCHEMA_DEFAULTED_SERVICE = SERVICE
            .replace('@DSL', '@DSL @Builder.Assignment(AssignmentStrategy.SKIP_NULL_OR_NEUTRAL)')
            .replace('String description', "String description = 'seeded'")
}
