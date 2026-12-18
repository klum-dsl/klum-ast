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

import com.blackbuild.annodocimal.generator.ProjectionPolicy
import com.blackbuild.annodocimal.generator.SourceProjector
import com.blackbuild.klum.ast.runtime.KlumModelException
import com.blackbuild.klum.ast.runtime.KlumObjectSupport
import com.blackbuild.klum.ast.runtime.internal.CompiledBuilderSchemaReplacementProbe
import groovy.transform.NamedParams
import org.codehaus.groovy.control.CompilerConfiguration
import org.codehaus.groovy.control.MultipleCompilationErrorsException
import org.codehaus.groovy.control.messages.WarningMessage
import spock.lang.Issue

import javax.tools.ToolProvider
import java.lang.reflect.Parameter
import java.nio.file.Files
import java.util.jar.JarEntry
import java.util.jar.JarOutputStream

@Issue('1111')
class EnumFieldMetadataArtifactTest extends AbstractDSLSpec {

    private static final String SCHEMA = '''
        package enumfield

        import com.blackbuild.klum.ast.Builder
        import com.blackbuild.klum.ast.DSL
        import com.blackbuild.klum.ast.Field
        import com.blackbuild.klum.ast.copy.Overwrite
        import com.blackbuild.klum.ast.copy.OverwriteStrategy
        import groovy.transform.CompileStatic
        import policy.Origin
        import policy.WithOrigin

        @DSL
        class Plan {
            @WithOrigin String note
            @Overwrite.Map(OverwriteStrategy.Map.ALWAYS_REPLACE)
            @WithOrigin(Origin.IMPORTED) Map<String, String> labels
            @WithOrigin List<String> metadata
            PayloadKind kind
            @Field(converters = [{ long epoch -> new Date(epoch) }])
            Date published

            @Builder.Method
            void note$(String value, boolean ignored) { note = value }

            @Builder.Method
            void helper$(String value) { note = value }
        }

        @DSL
        class Baseline {
            String note
            Map<String, String> labels
            List<String> metadata
            PayloadKind kind
            @Field(converters = [{ long epoch -> new Date(epoch) }])
            Date published

            @Builder.Method
            void helper$(String value) { note = value }
        }

        enum PayloadKind { TEXT, DOCUMENT }
    '''

    private static final String HOLDER = '''
        @DSL
        class Folder {
            Plan plan
        }
    '''

    private static final String HOLDER_IMPORTS = '''
        package enumfield
        import com.blackbuild.klum.ast.DSL
        import groovy.transform.CompileStatic
        import policy.Origin
    '''

    private static final String STATIC_CLIENT = '''
        package enumfield
        import groovy.transform.CompileStatic
        import policy.Origin

        @CompileStatic
        class StaticWriter {
            static Plan write() {
                Plan.Create.With(note: (String) null, labels: [tier: 'backend'], kind: PayloadKind.DOCUMENT, published: 123L) {
                    note('temporary')
                    note(null)
                    labels$(Origin.MANUAL)
                    metadata$(Origin.IMPORTED)
                }
            }

            static Folder nested() {
                Folder.Create.With {
                    plan(['helper$': 'named helper'])
                }
            }
        }
    '''

    private static final String DYNAMIC_CLIENT = '''
        package enumfield
        import policy.Origin

        class DynamicWriter {
            static Plan write() {
                Plan.Create.With(note: null, labels: [tier: 'backend'], kind: PayloadKind.DOCUMENT, published: 123L) {
                    note('temporary')
                    note(null)
                    labels$(Origin.MANUAL)
                    metadata$(Origin.IMPORTED)
                }
            }
        }
    '''

    private File policyJar
    private File schemaJar
    private File schemaClasses
    private URLClassLoader artifacts

    def setup() {
        File policyClasses = tempFolder.newFolder('policy-classes')
        compileGroovy(policyClasses, oldLoader, '''
            package policy
            import com.blackbuild.klum.ast.FieldMetadata
            enum Origin { MANUAL, UNSPECIFIED, IMPORTED }
            @FieldMetadata(Origin)
            @interface WithOrigin {
                Origin value() default Origin.UNSPECIFIED
            }
        ''', 'Origin.groovy')
        policyJar = jar(policyClasses, 'policy.jar')

        schemaClasses = tempFolder.newFolder('schema-classes')
        new URLClassLoader([policyJar.toURI().toURL()] as URL[], oldLoader).withCloseable { policy ->
            compileGroovy(schemaClasses, policy, SCHEMA, 'Plan.groovy')
        }
        schemaJar = jar(schemaClasses, 'schema.jar')
        artifacts = new URLClassLoader([schemaJar, policyJar]*.toURI()*.toURL() as URL[], oldLoader)
        Thread.currentThread().contextClassLoader = artifacts
    }

    def cleanup() {
        artifacts?.close()
    }

    def 'generated JVM operations bind in independently compiled Java and Groovy consumers'() {
        given:
        def origin = artifacts.loadClass('policy.Origin')
        def builder = artifacts.loadClass('enumfield.Plan_DSL$Builder')
        def planType = artifacts.loadClass('enumfield.Plan')
        def baselineType = artifacts.loadClass('enumfield.Baseline')
        def kind = artifacts.loadClass('enumfield.PayloadKind').DOCUMENT
        def factory = planType.Create

        File javaClasses = tempFolder.newFolder('java-classes')
        File javaSource = scriptFile('JavaWriter.java', '''
            package enumfield;
            import com.blackbuild.klum.ast.runtime.KlumObjectSupport;
            import groovy.lang.Closure;
            import java.util.Map;
            import policy.Origin;

            public class JavaWriter {
                public static Plan write() {
                    return Plan.Create.With(Map.of("labels", Map.of("tier", "backend"), "kind", PayloadKind.DOCUMENT, "published", 123L), new Closure<Void>(null) {
                        public Void doCall() {
                            @SuppressWarnings("unchecked")
                            var builder = (Plan_DSL.Builder<Plan>) getDelegate();
                            builder.note(null);
                            builder.labels$(Origin.MANUAL);
                            builder.metadata$(Origin.IMPORTED);
                            return null;
                        }
                    });
                }

                public static Origin read(Plan plan) {
                    return KlumObjectSupport.of(plan).getMetadata().of("labels", Origin.class).orElseThrow();
                }

                public static Plan snapshot(Plan donor) {
                    return Plan.Create.With(Map.of("copyFrom", donor));
                }
            }
        ''')
        String classpath = [schemaJar, policyJar, System.getProperty('klumAnnotationsJar'),
                            System.getProperty('klumRuntimeJar'), GroovyObject.protectionDomain.codeSource.location.toURI().path]
                .join(File.pathSeparator)
        assert ToolProvider.systemJavaCompiler.run(null, null, null, '--release', '17', '-classpath', classpath,
                '-d', javaClasses.path, javaSource.path) == 0

        when:
        def observed = []
        new URLClassLoader([javaClasses.toURI().toURL()] as URL[], artifacts).withCloseable { javaLoader ->
            def javaWriter = javaLoader.loadClass('enumfield.JavaWriter')
            def javaModel = javaWriter.write()
            assert javaWriter.read(javaModel) == origin.MANUAL
            def snapshot = javaWriter.snapshot(javaModel)
            assert snapshot.labels == javaModel.labels
            assert javaWriter.read(snapshot) == origin.MANUAL
            observed << javaModel
        }
        new GroovyClassLoader(artifacts, consumerConfiguration()).withCloseable { consumers ->
            consumers.parseClass(HOLDER_IMPORTS + HOLDER, 'Folder.groovy')
            def staticWriter = consumers.parseClass(STATIC_CLIENT, 'StaticWriter.groovy')
            assert staticWriter.nested().plan.note == 'named helper'
            observed << staticWriter.write()
            observed << consumers.parseClass(DYNAMIC_CLIENT, 'DynamicWriter.groovy').write()
        }

        then:
        builder.getMethod('labels$', origin).returnType == Void.TYPE
        builder.getMethod('metadata$', origin).returnType == Void.TYPE
        planType.protectionDomain.codeSource.location == schemaJar.toURI().toURL()
        origin.protectionDomain.codeSource.location == policyJar.toURI().toURL()
        observed.each { plan ->
            assert payload(plan) == payload(baselineType.Create.With(note: null, labels: [tier: 'backend'], kind: kind, published: 123L))
            def metadata = KlumObjectSupport.of(plan).metadata
            assert metadata.of('note', origin).orElseThrow() == origin.UNSPECIFIED
            assert metadata.of('labels', origin).orElseThrow() == origin.MANUAL
            assert metadata.of('metadata', origin).orElseThrow() == origin.IMPORTED
            assert metadata.of('labels', kind.getDeclaringClass()).empty
            assert metadata.of('kind', origin).empty
        }

        and: 'the same-version completed snapshot preserves both overrides and declaration defaults'
        def restored = roundTrip(observed.first())
        payload(restored) == payload(observed.first())
        KlumObjectSupport.of(restored).metadata.of('note', origin).orElseThrow() == origin.UNSPECIFIED
        KlumObjectSupport.of(restored).metadata.of('labels', origin).orElseThrow() == origin.MANUAL

        and: 'empty, populated and null named values retain the baseline results or dispatch errors'
        [[labels: null], [metadata: null], [note: null],
         [labels: [:], metadata: [], 'helper$': 'helper'],
         [labels: [tier: 'backend'], metadata: ['label'], kind: kind, published: 123L]].each { input ->
            assert namedResult(factory, input) == namedResult(baselineType.Create, input)
        }

        and: 'Struct reads the same enum-valued payload contract and keeps declaration defaults'
        def struct = [labels: [tier: 'backend'], metadata: ['label'], kind: 'DOCUMENT']
        def structured = factory.FromStruct(struct)
        payload(structured) == payload(baselineType.Create.FromStruct(struct))
        KlumObjectSupport.of(structured).metadata.of('labels', origin).orElseThrow() == origin.IMPORTED
        structProperties(planType, builder) == structProperties(baselineType, artifacts.loadClass('enumfield.Baseline_DSL$Builder'))

        when:
        factory.With(['labels$': origin.MANUAL])

        then:
        def failure = thrown(KlumModelException)
        failure.message.contains("Unknown named-map Builder call 'labels\$'")

        when:
        factory.FromStruct(['labels$': 'MANUAL'])

        then:
        def rejected = thrown(KlumModelException)
        rejected.structuredInputFailure.pointer == '/labels$'
    }

    def 'source and jar catalogs reject metadata names while the IDE mirror retains direct methods'() {
        given:
        def type = artifacts.loadClass('enumfield.Plan')
        def factory = type.getField('Create').type
        def keys = namedKeys(factory.getMethod('With', Map).parameters[0])
        def mirrorRoot = tempFolder.newFolder('mirrors').toPath()
        new SourceProjector(ProjectionPolicy.documentation()).projectToDirectory(
                schemaClasses.toPath().resolve('enumfield/Plan_DSL.class'), mirrorRoot)
        String mirror = Files.readString(mirrorRoot.resolve('enumfield/Plan_DSL.java'))

        String illegal = '''
            @CompileStatic
            class Invalid {
                static Folder write() {
                    Folder.Create.With {
                        plan(['labels$': Origin.MANUAL])
                    }
                }
            }
        '''

        expect:
        keys.containsAll(['labels', 'note', 'metadata', 'kind', 'helper$'])
        !keys.intersect(['labels$', 'note$', 'metadata$'])
        mirror.contains('void labels$(Origin ')
        mirror.contains('void metadata$(Origin ')

        when: 'the child Named Map catalog is assembled from a source or JAR Builder interface'
        new GroovyClassLoader(artifacts, consumerConfiguration()).withCloseable { consumers ->
            if (source) {
                consumers.parseClass(SCHEMA + HOLDER + illegal, 'Source.groovy')
            } else {
                consumers.parseClass(HOLDER_IMPORTS + HOLDER, 'Folder.groovy')
                consumers.parseClass(HOLDER_IMPORTS + illegal, 'Invalid.groovy')
            }
        }

        then:
        def failure = thrown(MultipleCompilationErrorsException)
        failure.message.contains("unexpected named arg: labels\$")

        where:
        source << [true, false]
    }

    private Object roundTrip(Object model) {
        def bytes = new ByteArrayOutputStream()
        new ObjectOutputStream(bytes).withCloseable { it.writeObject(model) }
        ClassLoader schemaLoader = artifacts
        new ObjectInputStream(new ByteArrayInputStream(bytes.toByteArray())) {
            @Override
            protected Class<?> resolveClass(ObjectStreamClass descriptor) {
                Class.forName(descriptor.name, false, schemaLoader)
            }
        }.withCloseable { it.readObject() }
    }

    private static List payload(Object model) {
        [model.note, model.labels, model.metadata, model.kind, model.published]
    }

    private static List namedResult(Object factory, Map<String, ?> input) {
        try {
            return payload(factory.With(input))
        } catch (GroovyRuntimeException failure) {
            return [failure.class, failure.message.replace(factory.type.name + '$Builder', 'Builder')]
        }
    }

    private static Map structProperties(Class<?> model, Class<?> builder) {
        def plan = CompiledBuilderSchemaReplacementProbe.read(builder, model.getField('Create').type)
        plan.entries.findAll { it.role == 'PROPERTY' }.collectEntries { entry ->
            [(entry.externalName): [entry.role, entry.descriptors, entry.payload]]
        }
    }

    private static List<String> namedKeys(Parameter parameter) {
        parameter.getAnnotation(NamedParams).value()*.value()
    }

    private static CompilerConfiguration consumerConfiguration() {
        // Groovy 3 can fail rendering a decompiled-class warning without a source location.
        new CompilerConfiguration(warningLevel: WarningMessage.NONE)
    }

    private static Class<?> compileGroovy(File output, ClassLoader parent, String source, String filename) {
        def configuration = new CompilerConfiguration(targetDirectory: output)
        new GroovyClassLoader(parent, configuration).withCloseable { compiler ->
            compiler.parseClass(source, filename)
        }
    }

    private File jar(File classes, String name) {
        def artifact = new File(tempFolder.root, name)
        new JarOutputStream(artifact.newOutputStream()).withCloseable { jar ->
            classes.eachFileRecurse { file ->
                if (!file.file) return
                jar.putNextEntry(new JarEntry(classes.toPath().relativize(file.toPath()).toString()))
                jar.write(file.bytes)
                jar.closeEntry()
            }
        }
        artifact
    }
}
