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

import org.codehaus.groovy.control.MultipleCompilationErrorsException
import spock.lang.Issue
import spock.lang.See
import spock.lang.Tag

import javax.tools.ToolProvider

@Issue('1195')
class SchemaAssignmentTest extends AbstractDSLSpec {

    @Tag('documentary')
    @See('https://github.com/klum-dsl/klum-ast/blob/master/docs/user/Builder-First-Migration.md#schema-wide-assignment-defaults')
    def 'a Schema convention applies to opted-in setters unless a member selects SET'() {
        given:
        def type = createClass('''
            @DSL
            @Builder.Assignment(AssignmentStrategy.SKIP_NULL)
            class Service {
                @Builder.Assignment String description = 'seeded'
                @Builder.Assignment(AssignmentStrategy.SET) String label = 'seeded'
                String owner = 'seeded'
            }
        ''')

        when:
        String supplied = null
        def service = type.Create.With {
            assert description(supplied) == null
            assert label(supplied) == null
            owner(supplied)
        }

        then:
        service.description == 'seeded'
        service.label == null
        service.owner == null
        hasNoMethod(getClass('Service_DSL$Builder'), 'owner', AssignmentStrategy, String)
    }

    def 'opted-in String and Map setters fall back to SET with #convention'() {
        given:
        def type = createClass("""
            @DSL
            $declaration
            class Service {
                @Builder.Assignment String description = 'seeded'
                Map<String, String> stored = [seed: 'value']

                @Builder.Method @Builder.Assignment
                void metadata(Map<String, String> value) { setStored(value) }
            }
        """)

        when:
        def service = type.Create.With {
            description(null)
            metadata([:])
        }

        then:
        service.description == null
        service.stored == [:]

        where:
        convention          | declaration
        'no class policy'   | ''
        'bare class policy' | '@Builder.Assignment'
    }

    def 'member and invocation strategies override a Schema convention for both setter shapes'() {
        given:
        def type = createClass('''
            @DSL
            @Builder.Assignment(AssignmentStrategy.SKIP_NULL_OR_NEUTRAL)
            class Service {
                @Builder.Assignment(AssignmentStrategy.SKIP_NULL) String description = 'seeded'
                Map<String, String> stored = [seed: 'value']
                Map<String, String> unselected = [seed: 'value']
                int calls

                @Builder.Method @Builder.Assignment(AssignmentStrategy.SKIP_NULL)
                void metadata(Map<String, String> value) {
                    setCalls(calls + 1)
                    setStored(value)
                }

                @Builder.Method
                void replaceUnselected(Map<String, String> value) { setUnselected(value) }
            }
        ''')

        when:
        def service = type.Create.With {
            assert description(null) == null
            assert description == 'seeded'
            assert description('') == ''
            assert description == ''
            description('changed')
            description(AssignmentStrategy.SKIP_NULL_OR_NEUTRAL, '')
            assert description == 'changed'
            description(AssignmentStrategy.SET, null)

            metadata(null)
            assert calls == 0
            assert metadata([:]) == null
            assert stored == [:]
            metadata([changed: 'value'])
            metadata(AssignmentStrategy.SKIP_NULL_OR_NEUTRAL, [:])
            assert stored == [changed: 'value']
            metadata(AssignmentStrategy.SET, [:])

            replaceUnselected([:])
        }

        then:
        service.description == null
        service.stored == [:]
        service.calls == 3
        service.unselected == [:]
        hasNoMethod(getClass('Service_DSL$Builder'), 'replaceUnselected', AssignmentStrategy, Map)
    }

    def 'compiled bare domain declarations inherit while compiled explicit SET overrides'() {
        given:
        File annotationClasses = tempFolder.newFolder('java-annotations')
        List<File> sources = [
                scriptFile('policy/Inherit.java', domainAnnotation('Inherit', '', 'FIELD', 'METHOD')),
                scriptFile('policy/Replace.java', domainAnnotation('Replace', '(AssignmentStrategy.SET)', 'FIELD', 'METHOD')),
                scriptFile('policy/Preserve.java', domainAnnotation('Preserve', '(AssignmentStrategy.SKIP_NULL_OR_NEUTRAL)', 'TYPE'))
        ]
        assert ToolProvider.systemJavaCompiler.run(null, null, null,
                '-classpath', System.getProperty('java.class.path'), '-d', annotationClasses.absolutePath,
                *sources*.absolutePath) == 0
        def annotationLoader = new URLClassLoader([annotationClasses.toURI().toURL()] as URL[], oldLoader)
        def compiler = new GroovyClassLoader(annotationLoader, compilerConfiguration)
        def type = compiler.parseClass('''
            import policy.Inherit
            import policy.Preserve
            import policy.Replace

            @DSL
            @Preserve
            class Service {
                @Inherit String description = 'seeded'
                @Replace String label = 'seeded'

                Map<String, String> stored = [seed: 'value']
                Map<String, String> replaced = [seed: 'value']

                @Builder.Method @Inherit
                void metadata(Map<String, String> value) { setStored(value) }

                @Builder.Method @Replace
                void replacement(Map<String, String> value) { setReplaced(value) }
            }
        ''')

        when:
        def service = type.Create.With {
            description(null)
            label(null)
            metadata([:])
            replacement([:])
        }

        then:
        service.description == 'seeded'
        service.label == null
        service.stored == [seed: 'value']
        service.replaced == [:]

        cleanup:
        compiler?.close()
        annotationLoader?.close()
    }

    def 'a #boundary child applies its convention only to its own declarations'() {
        given:
        String parentSource = '''
            @DSL
            @Builder.Assignment(AssignmentStrategy.SKIP_NULL_OR_NEUTRAL)
            class Parent {
                @Builder.Assignment String parentText = 'parent'
                Map<String, String> parentEntries = [parent: 'value']

                @Builder.Method @Builder.Assignment
                void parentMetadata(Map<String, String> value) { setParentEntries(value) }
            }
        '''
        String childSource = '''
            @DSL
            @Builder.Assignment(AssignmentStrategy.SKIP_NULL)
            class Child extends Parent {
                @Builder.Assignment String childText = 'child'
                Map<String, String> childEntries = [child: 'value']

                @Builder.Method @Builder.Assignment
                void childMetadata(Map<String, String> value) { setChildEntries(value) }
            }
        '''
        URLClassLoader binaries
        GroovyClassLoader compiler
        Class<?> child
        if (boundary == 'binary') {
            createClass(parentSource)
            binaries = new URLClassLoader([compilerConfiguration.targetDirectory.toURI().toURL()] as URL[], oldLoader)
            compiler = new GroovyClassLoader(binaries, compilerConfiguration)
            child = compiler.parseClass(childSource)
        } else {
            createClass(parentSource + childSource)
            child = getClass('Child')
        }

        when:
        def result = child.Create.With {
            parentText('')
            parentMetadata([:])
            childText(null)
            childMetadata(null)
            assert childText == 'child'
            assert childEntries == [child: 'value']
            childText('')
            childMetadata([:])
        }

        then:
        result.parentText == 'parent'
        result.parentEntries == [parent: 'value']
        result.childText == ''
        result.childEntries == [:]

        cleanup:
        compiler?.close()
        binaries?.close()

        where:
        boundary << ['same-source', 'binary']
    }

    def 'a Schema rejects competing direct and domain assignment declarations'() {
        when:
        createClass('''
            import java.lang.annotation.ElementType
            import java.lang.annotation.Retention
            import java.lang.annotation.RetentionPolicy
            import java.lang.annotation.Target

            @DSL
            @Builder.Assignment
            @Preserve
            class Service {
                @Builder.Assignment String description
            }

            @Builder.Assignment(AssignmentStrategy.SKIP_NULL)
            @Target(ElementType.TYPE)
            @Retention(RetentionPolicy.RUNTIME)
            @interface Preserve {}
        ''')

        then:
        def error = thrown(MultipleCompilationErrorsException)
        error.message.contains('Conflicting assignment strategies on Service')
    }

    private static String domainAnnotation(String name, String strategy, String... targets) {
        String targetConstants = targets.collect { "ElementType.$it" }.join(', ')
        """
            package policy;

            import com.blackbuild.klum.ast.AssignmentStrategy;
            import com.blackbuild.klum.ast.Builder;
            import java.lang.annotation.ElementType;
            import java.lang.annotation.Retention;
            import java.lang.annotation.RetentionPolicy;
            import java.lang.annotation.Target;

            @Builder.Assignment$strategy
            @Retention(RetentionPolicy.RUNTIME)
            @Target({$targetConstants})
            public @interface $name {}
        """
    }
}
