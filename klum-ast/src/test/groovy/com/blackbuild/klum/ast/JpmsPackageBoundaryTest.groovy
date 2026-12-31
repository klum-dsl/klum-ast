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

import spock.lang.Issue
import spock.lang.Specification

import java.io.DataInputStream
import java.lang.module.ModuleFinder
import java.lang.module.ModuleDescriptor
import java.lang.reflect.Modifier
import java.net.URLClassLoader
import java.nio.file.Files
import java.nio.file.Path
import java.util.jar.JarFile

import groovyjarjarasm.asm.ClassReader
import groovyjarjarasm.asm.ClassVisitor
import groovyjarjarasm.asm.Handle
import groovyjarjarasm.asm.MethodVisitor
import groovyjarjarasm.asm.Opcodes

@Issue(["391", "658"])
class JpmsPackageBoundaryTest extends Specification {

    private static final Set<String> LEGACY_PREFIXES = [
            'com.blackbuild.groovy.configdsl',
            'com.blackbuild.klum.ast.ast',
            'com.blackbuild.klum.ast.doc',
            'com.blackbuild.klum.ast.util',
            'com.blackbuild.klum.ast.process',
            'com.blackbuild.klum.ast.validation',
            'com.blackbuild.klum.ast.runtime.internal.reflect',
            'com.blackbuild.klum.common'
    ] as Set

    def "migrated artifacts own distinct final package families"() {
        given:
        Map<String, Set<String>> packagesByArtifact = artifacts().collectEntries { name, jar ->
            [(name): packages(jar)]
        }

        expect:
        packagesByArtifact.annotations.contains('com.blackbuild.klum.ast')
        !packagesByArtifact.runtime.contains('com.blackbuild.klum.ast')
        packagesByArtifact.runtime.contains('com.blackbuild.klum.ast.runtime')
        packagesByArtifact.runtime.contains('com.blackbuild.klum.ast.runtime.generated')
        packagesByArtifact.runtime.contains('com.blackbuild.klum.ast.runtime.validation')
        packagesByArtifact.runtime.contains('com.blackbuild.klum.ast.runtime.internal')
        packagesByArtifact.runtime.contains('com.blackbuild.klum.ast.runtime.internal.layer3')
        packagesByArtifact.runtime.contains('com.blackbuild.klum.ast.runtime.internal.process')
        packagesByArtifact.runtime.contains('com.blackbuild.klum.ast.runtime.internal.validation')
        packagesByArtifact.testSupport == ['com.blackbuild.klum.ast.testsupport'] as Set
        packagesByArtifact.compiler.containsAll([
                'com.blackbuild.klum.ast.compiler.internal.ast',
                'com.blackbuild.klum.ast.compiler.internal.ast.converters',
                'com.blackbuild.klum.ast.compiler.internal.ast.mutators',
                'com.blackbuild.klum.ast.compiler.internal.common',
                'com.blackbuild.klum.ast.compiler.internal.doc',
                'com.blackbuild.klum.ast.compiler.internal.layer3',
                'com.blackbuild.klum.ast.compiler.internal.reflect',
                'com.blackbuild.klum.ast.compiler.internal.validation'
        ])
        packagesByArtifact.compiler.every { packageName ->
            packageName.startsWith('com.blackbuild.klum.ast.compiler.internal')
        }
        packagesByArtifact.every { artifact, packageNames ->
            packageNames.every { packageName ->
                LEGACY_PREFIXES.every { prefix ->
                    !packageName.startsWith(prefix) ||
                            artifact == 'beanValidation' && packageName.startsWith('com.blackbuild.klum.ast.validation.bean')
                }
            }
        }
        packageOwners(packagesByArtifact).every { packageName, owners -> owners.size() == 1 }
    }

    def "runtime service resources use final public service names"() {
        expect:
        resourceNames(runtimeJar()) == [
                'META-INF/services/com.blackbuild.klum.ast.runtime.PhaseAction',
                'META-INF/services/com.blackbuild.klum.ast.runtime.validation.InstanceValidator'
        ] as Set
        resourceNames(beanValidationJar()) == [
                'META-INF/services/com.blackbuild.klum.ast.runtime.validation.InstanceValidator'
        ] as Set
    }

    def "artifacts publish the approved explicit module contracts"() {
        given:
        def descriptors = artifacts().collectEntries { name, jar ->
            [(name): ModuleFinder.of(jar).findAll().first().descriptor()]
        }

        expect:
        descriptors.collectEntries { name, descriptor -> [(name): descriptor.name()] } == [
                annotations   : 'com.blackbuild.klum.ast.annotations',
                runtime       : 'com.blackbuild.klum.ast.runtime',
                testSupport   : 'com.blackbuild.klum.ast.test.support',
                compiler      : 'com.blackbuild.klum.ast.compiler',
                jackson       : 'com.blackbuild.klum.ast.jackson',
                beanValidation: 'com.blackbuild.klum.ast.validation.bean'
        ]
        exportedPackages(descriptors.annotations) == [
                'com.blackbuild.klum.ast',
                'com.blackbuild.klum.ast.copy',
                'com.blackbuild.klum.ast.layer3'
        ] as Set
        exportedPackages(descriptors.runtime) == [
                'com.blackbuild.klum.ast.runtime',
                'com.blackbuild.klum.ast.runtime.generated',
                'com.blackbuild.klum.ast.runtime.validation'
        ] as Set
        exportedPackages(descriptors.testSupport) == ['com.blackbuild.klum.ast.testsupport'] as Set
        descriptors.testSupport.requires()*.name().contains('com.blackbuild.klum.ast.runtime')
        exportedPackages(descriptors.compiler).empty
        exportedPackages(descriptors.jackson) == ['com.blackbuild.klum.ast.jackson'] as Set
        exportedPackages(descriptors.beanValidation) == ['com.blackbuild.klum.ast.validation.bean'] as Set
        descriptors.beanValidation.requires()*.name().contains('com.fasterxml.classmate')
        !descriptors.beanValidation.requires().find { it.name() == 'com.fasterxml.classmate' }
                .modifiers().contains(ModuleDescriptor.Requires.Modifier.TRANSITIVE)
        qualifiedOpenTargets(descriptors.compiler) == [
                'com.blackbuild.klum.ast.compiler.internal.ast'           : [
                        'org.apache.groovy',
                        'com.blackbuild.klum.cast.compiler'
                ] as Set,
                'com.blackbuild.klum.ast.compiler.internal.ast.converters': ['org.apache.groovy'] as Set,
                'com.blackbuild.klum.ast.compiler.internal.ast.mutators'  : [
                        'org.apache.groovy',
                        'com.blackbuild.klum.cast.compiler'
                ] as Set,
                'com.blackbuild.klum.ast.compiler.internal.layer3'        : [
                        'org.apache.groovy',
                        'com.blackbuild.klum.cast.compiler'
                ] as Set,
                'com.blackbuild.klum.ast.compiler.internal.validation'    : [
                        'org.apache.groovy',
                        'com.blackbuild.klum.cast.compiler'
                ] as Set
        ]
        qualifiedExportTargets(descriptors.runtime)['com.blackbuild.klum.ast.runtime.internal'] == [
                'com.blackbuild.klum.ast.compiler',
                'com.blackbuild.klum.ast.jackson',
                'com.blackbuild.klum.ast.test.support'
        ] as Set
        !descriptors.compiler.provides().any { it.service() == 'org.codehaus.groovy.transform.ASTTransformation' }
        descriptors.runtime.uses().containsAll([
                'com.blackbuild.klum.ast.runtime.PhaseAction',
                'com.blackbuild.klum.ast.runtime.validation.InstanceValidator'
        ])
        descriptors.beanValidation.provides().any {
            it.service() == 'com.blackbuild.klum.ast.runtime.validation.InstanceValidator' &&
                    it.providers() == ['com.blackbuild.klum.ast.validation.bean.internal.JSR380Validator']
        }
        descriptors.jackson.provides().any {
            it.service() == 'com.fasterxml.jackson.databind.Module' &&
                    it.providers() == ['com.blackbuild.klum.ast.jackson.KlumAstModule']
        }
    }

    @Issue(["890", "1015"])
    def "Groovy 4 and 5 activate local transformations from the named compiler module"() {
        given:
        boolean namedGroovy = GroovySystem.version.startsWith('4.') || GroovySystem.version.startsWith('5.')

        when:
        ProcessResult classpathResult = compileClasspathSchema()
        ProcessResult namedModuleResult = namedGroovy ? compileNamedSchema() : null

        then:
        assert classpathResult.exitCode == 0 : classpathResult.output
        Files.exists(classpathResult.outputDirectory.resolve('NamedRoot.class'))
        assertGeneratedQueryDirectlyInvokesRuntimeHook(classpathResult.outputDirectory)

        and: 'Groovy 3 remains classpath-only while Groovy 4 and 5 also prove the named-module path.'
        !namedGroovy || namedModuleResult.exitCode == 0
        !namedGroovy || Files.exists(namedModuleResult.outputDirectory.resolve('NamedRoot.class'))

        and: 'the class-file owner and descriptor scanner finds no runtime-internal reference in any generated named-schema class'
        if (namedGroovy) {
            assertGeneratedQueryDirectlyInvokesRuntimeHook(namedModuleResult.outputDirectory)
            assertNoRuntimeInternalReferences(namedModuleResult.outputDirectory)
            assertGeneratedHelperContract(namedModuleResult.outputDirectory, 'NamedRoot', '$_Template', true)
            assertGeneratedHelperContract(namedModuleResult.outputDirectory, 'NamedRoot', '$_Factory', false)
        }
    }

    private static void assertGeneratedQueryDirectlyInvokesRuntimeHook(Path classes) {
        List<String> calls = []
        Files.newInputStream(classes.resolve('NamedRoot$Builder.class')).withCloseable { input ->
            new ClassReader(input).accept(new ClassVisitor(Opcodes.ASM7) {
                @Override
                MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
                    new MethodVisitor(Opcodes.ASM7) {
                        @Override
                        void visitMethodInsn(int opcode, String owner, String methodName, String methodDescriptor,
                                             boolean isInterface) {
                            if (name == 'summary' && methodName == '$klum$completedModelOrNull') calls.add(owner)
                        }
                    }
                }
            }, 0)
        }
        assert calls == ['com/blackbuild/klum/ast/runtime/generated/GeneratedKlumBuilder'] * 2
    }

    private static void assertNoRuntimeInternalReferences(Path classes) {
        assert !Files.walk(classes).withCloseable { paths ->
            paths.filter { Files.isRegularFile(it) && it.fileName.toString().endsWith('.class') }
                    .any(this::hasRuntimeInternalReference)
        }
    }

    private static void assertGeneratedHelperContract(Path classes, String modelName, String suffix, boolean synthetic) {
        new URLClassLoader([classes.toUri().toURL()] as URL[], JpmsPackageBoundaryTest.classLoader).withCloseable { loader ->
            Class<?> helper = Class.forName(modelName + suffix, false, loader)
            assert Modifier.isPublic(helper.modifiers)
            assert Modifier.isStatic(helper.modifiers)
            assert Modifier.isFinal(helper.modifiers)
            assert helper.synthetic == synthetic
            assert Modifier.isPublic(helper.getDeclaredConstructor().modifiers)
        }
    }

    private static void assertProtectedLifecycleContract(Path classes) {
        new URLClassLoader([classes.toUri().toURL()] as URL[], JpmsPackageBoundaryTest.classLoader).withCloseable { loader ->
            Class<?> builder = Class.forName('fixture.schema.Station$Builder', false, loader)
            ['recordCreate', 'recordTree'].each { methodName ->
                assert Modifier.isProtected(builder.getDeclaredMethod(methodName).modifiers)
            }
        }
    }

    private static void assertGeneratedSetterDirectlyInvokesRuntimeHook(Path classes) {
        List<String> unresolvedSetters = []
        List<String> directlyLinkedSetters = []
        Path builderClass = classes.resolve('fixture/schema/Station$Builder.class')

        Files.newInputStream(builderClass).withCloseable { input ->
            new ClassReader(input).accept(new ClassVisitor(Opcodes.ASM7) {
                @Override
                MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
                    new MethodVisitor(Opcodes.ASM7) {
                        @Override
                        void visitInvokeDynamicInsn(String methodName, String methodDescriptor, Handle bootstrapMethodHandle,
                                                    Object... bootstrapMethodArguments) {
                            if (bootstrapMethodArguments.any { it in ['$setSingleField', '$setSingleFieldViaStringConverter', '$setSingleFieldViaCharSequenceConverter', '$addElementToCollectionViaStringConverter', '$addElementToMapViaStringConverter', '$addElementToCollectionViaCharSequenceConverter', '$addElementToMapViaCharSequenceConverter'] })
                                unresolvedSetters << "$name$descriptor"
                        }

                        @Override
                        void visitMethodInsn(int opcode, String owner, String methodName, String methodDescriptor,
                                             boolean isInterface) {
                            if (owner == 'com/blackbuild/klum/ast/runtime/generated/GeneratedKlumBuilder' &&
                                    methodName in ['$setSingleField', '$setSingleFieldViaStringConverter', '$setSingleFieldViaCharSequenceConverter', '$addElementToCollectionViaStringConverter', '$addElementToMapViaStringConverter', '$addElementToCollectionViaCharSequenceConverter', '$addElementToMapViaCharSequenceConverter'])
                                directlyLinkedSetters << "$name$descriptor"
                        }
                    }
                }
            }, 0)
        }

        assert directlyLinkedSetters.any { it.toString() == 'timeout(Ljava/lang/String;)Ljava/time/Duration;' }:
                "Generated String converter must directly link its runtime hook: $directlyLinkedSetters"
        assert directlyLinkedSetters.any { it.toString() == 'pause(Ljava/lang/String;)Ljava/time/Duration;' }:
                "Generated Set-element converter must directly link its runtime hook: $directlyLinkedSetters"
        assert directlyLinkedSetters.any { it.toString() == 'interval(Ljava/lang/CharSequence;)Ljava/time/Duration;' }:
                "Generated CharSequence converter must directly link its runtime hook: $directlyLinkedSetters"
        assert directlyLinkedSetters.any { it.toString() == 'delay(Ljava/lang/CharSequence;)Ljava/time/Duration;' }:
                "Generated List-element converter must directly link its runtime hook: $directlyLinkedSetters"
        assert directlyLinkedSetters.any { it.toString() == 'duration(Ljava/lang/String;Ljava/lang/CharSequence;)Ljava/time/Duration;' }:
                "Generated Map-value converter must directly link its runtime hook: $directlyLinkedSetters"
        assert unresolvedSetters.empty: "Generated setters must not use invokedynamic for \$setSingleField: $unresolvedSetters"
        assert directlyLinkedSetters.any { it.toString() == 'name(Ljava/lang/String;)Ljava/lang/String;' }:
                "Generated setter must directly link \$setSingleField: $directlyLinkedSetters"
    }

    private static void assertGeneratedRelationshipHooksDirectlyInvokeRuntimeHooks(Path classes) {
        Set<String> relationshipHooks = [
                '$createSingleChild',
                '$addNewDslElementToCollection',
                '$addNewDslElementToMap',
                '$assignMaterializedRelationship'
        ] as Set
        Set<String> unresolvedHooks = [] as Set
        Set<String> directlyLinkedHooks = [] as Set
        Path builderClass = classes.resolve('fixture/schema/Deployment$Builder.class')

        Files.newInputStream(builderClass).withCloseable { input ->
            new ClassReader(input).accept(new ClassVisitor(Opcodes.ASM7) {
                @Override
                MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
                    new MethodVisitor(Opcodes.ASM7) {
                        @Override
                        void visitInvokeDynamicInsn(String methodName, String methodDescriptor, Handle bootstrapMethodHandle,
                                                    Object... bootstrapMethodArguments) {
                            unresolvedHooks.addAll(relationshipHooks.findAll { bootstrapMethodArguments.contains(it) })
                        }

                        @Override
                        void visitMethodInsn(int opcode, String owner, String methodName, String methodDescriptor,
                                             boolean isInterface) {
                            if (owner == 'com/blackbuild/klum/ast/runtime/generated/GeneratedKlumBuilder' &&
                                    relationshipHooks.contains(methodName))
                                directlyLinkedHooks << methodName
                        }
                    }
                }
            }, 0)
        }

        assert unresolvedHooks.empty: "Generated relationship hooks must not use invokedynamic: $unresolvedHooks"
        assert directlyLinkedHooks.containsAll(relationshipHooks):
                "Generated relationship hooks must directly link the generated runtime bridge: $directlyLinkedHooks"
    }

    private static boolean hasRuntimeInternalReference(Path classFile) {
        classFileConstants(classFile).any { constant ->
            constant.contains('com/blackbuild/klum/ast/runtime/internal')
        }
    }

    private static Set<String> classFileConstants(Path classFile) {
        Files.newInputStream(classFile).withCloseable { input ->
            DataInputStream data = new DataInputStream(input)
            assert data.readInt() == (int) 0xCAFEBABE
            data.readUnsignedShort()
            data.readUnsignedShort()
            int constantPoolCount = data.readUnsignedShort()
            Set<String> constants = new LinkedHashSet<>()
            for (int index = 1; index < constantPoolCount; index++) {
                switch (data.readUnsignedByte()) {
                    case 1:
                        constants << data.readUTF()
                        break
                    case 3:
                    case 4:
                        data.readInt()
                        break
                    case 5:
                    case 6:
                        data.readLong()
                        index++
                        break
                    case 7:
                    case 8:
                    case 16:
                    case 19:
                    case 20:
                        data.readUnsignedShort()
                        break
                    case 9:
                    case 10:
                    case 11:
                    case 12:
                    case 17:
                    case 18:
                        data.readUnsignedShort()
                        data.readUnsignedShort()
                        break
                    case 15:
                        data.readUnsignedByte()
                        data.readUnsignedShort()
                        break
                    default:
                        assert false: "Unexpected class-file constant tag"
                }
            }
            constants
        }
    }

    @Issue(["529", "620", "622", "626", "693", "729", "799", "925", "932"])
    @Issue(["391", "658", "954", "959", "952", "953", "1015", "1030", "1055", "1132", "1154"])
    def "a real schema and consumer prove the classpath and named-module contracts"() {
        given:
        boolean namedGroovy = GroovySystem.version.startsWith('4.') || GroovySystem.version.startsWith('5.')

        when:
        ProcessResult classpathResult = executeRealSchemaFixture(false)
        ProcessResult namedModuleResult = namedGroovy ? executeRealSchemaFixture(true) : null

        then: 'all supported Groovy generations retain the ordinary classpath consumer contract'
        assert classpathResult.exitCode == 0 : classpathResult.output
        assertFixtureOutput(classpathResult)

        and: 'only Groovy 4 and 5 prove the user-owned schema on the module path'
        if (namedGroovy) {
            assert namedModuleResult.exitCode == 0 : namedModuleResult.output
            assertFixtureOutput(namedModuleResult)
            assert namedModuleResult.output.readLines().contains('groovy-enum=closed-initializer-rejected')
            assert namedModuleResult.output.readLines().contains('groovy-enum=qualified-open-hit')
        }
    }

    @Issue(["1137", "1132", "1195"])
    def "generated property assignment and policy scope work on the classpath and module path"() {
        when:
        Map<String, ProcessResult> results = executeGeneratedHelperFixture(propertyAssignmentSource(),
                ['assignment', 'inherited', 'fluent', 'relationship', 'guards'], ['$setInstanceAttribute'] as Set)

        then:
        results.each { scenario, result ->
            assert result.exitCode == 0 : "$scenario: $result.output"
            assert result.output.readLines().contains('helper=true') : "$scenario: $result.output"
        }
    }

    @Issue("1137")
    def "ordinary numeric converters preserve arguments on the classpath and module path"() {
        when:
        Map<String, ProcessResult> results = executeGeneratedHelperFixture(numericConverterSource(),
                ['scalar', 'list', 'map', 'overloads', 'arguments', 'guards'],
                ['$setSingleFieldViaConverter', '$addElementToCollectionViaConverter', '$addElementToMapViaConverter'] as Set)

        then:
        results.each { scenario, result ->
            assert result.exitCode == 0 : "$scenario: $result.output"
            assert result.output.readLines().contains('helper=true') : "$scenario: $result.output"
        }
    }

    @Issue('1111')
    def 'generated metadata links from a packaged Schema and stays outside Jackson properties'() {
        given:
        String schema = '''
            package fixture.schema

            import com.blackbuild.klum.ast.DSL
            import com.blackbuild.klum.ast.FieldMetadata
            import com.blackbuild.klum.ast.Validate.Level
            import com.blackbuild.klum.ast.jackson.KlumJacksonImporter
            import com.blackbuild.klum.ast.jackson.KlumJacksonInput
            import com.blackbuild.klum.ast.runtime.KlumModelException
            import com.blackbuild.klum.ast.runtime.KlumObjectSupport
            import com.fasterxml.jackson.databind.ObjectMapper
            import groovy.transform.CompileStatic
            import java.util.concurrent.TimeUnit

            @FieldMetadata(Level)
            @interface ReviewLevel {
                Level value() default Level.INFO
            }

            @DSL
            class Inspection {
                @ReviewLevel String note
                @ReviewLevel(Level.WARNING) Map<String, String> labels
                TimeUnit unit
            }

            @CompileStatic
            class HelperMain {
                static void main(String[] args) {
                    Inspection authored = Inspection.Create.With {
                        note(null)
                        labels$(Level.ERROR)
                    }
                    assert KlumObjectSupport.of(authored).metadata.of('labels', Level).orElseThrow() == Level.ERROR

                    def mapper = new ObjectMapper().findAndRegisterModules()
                    def jackson = KlumJacksonImporter.using(mapper)
                    def input = [note: null, labels: [tier: 'backend'], unit: 'SECONDS']
                    Inspection imported = jackson.readRoot(Inspection, KlumJacksonInput.map(input))
                    assert imported.note == null
                    assert imported.labels == [tier: 'backend']
                    assert imported.unit == TimeUnit.SECONDS
                    assert KlumObjectSupport.of(imported).metadata.of('labels', Level).orElseThrow() == Level.WARNING
                    assert !mapper.readTree(mapper.writeValueAsString(authored)).has('labels$')
                    try {
                        jackson.readRoot(Inspection, KlumJacksonInput.map(['labels$': 'ERROR']))
                        throw new AssertionError('Expected Jackson to reject the metadata operation key')
                    } catch (KlumModelException rejected) {
                        assert rejected.message.contains('/input(#/labels$)')
                    }
                    println 'helper=true'
                }
            }
        '''

        when:
        def results = executeGeneratedHelperFixture(schema, ['metadata'], ['$klum$writeFieldMetadata'] as Set)

        then:
        results.each { scenario, result ->
            assert result.exitCode == 0 : "$scenario: $result.output"
            assert result.output.readLines().contains('helper=true') : "$scenario: $result.output"
        }
    }

    @Issue('1237')
    def 'packaged Jackson rejects Apply on the initializing receiver across the qualified runtime boundary'() {
        given:
        String schema = '''
            package fixture.schema

            import com.blackbuild.klum.ast.DSL
            import com.blackbuild.klum.ast.PostCreate
            import com.blackbuild.klum.ast.jackson.KlumJacksonImporter
            import com.blackbuild.klum.ast.jackson.KlumJacksonInput
            import com.blackbuild.klum.ast.runtime.KlumConstruction
            import com.blackbuild.klum.ast.runtime.KlumModelException
            import com.fasterxml.jackson.databind.ObjectMapper
            import groovy.transform.CompileStatic

            @DSL class Service {
                String region = 'source'
                String initialRegion

                @PostCreate void rememberRegion() { initialRegion = region }
            }

            @CompileStatic class HelperMain {
                static void main(String[] args) {
                    def jackson = KlumJacksonImporter.using(new ObjectMapper().findAndRegisterModules())
                    def input = KlumJacksonInput.map([region: 'imported'])
                    Service ordinary = KlumConstruction.withRootInitializer(Service.Create, { root ->
                        root.region('host')
                        try {
                            jackson.applyToBuilder(root, input)
                            throw new AssertionError('Expected Jackson Apply to reject the initializing receiver')
                        } catch (KlumModelException expected) {
                            assert expected.message.contains('initializing root fixture.schema.Service before PostCreate')
                        }
                    }) {
                        Service imported = jackson.readRoot(Service, input)
                        assert imported.initialRegion == 'source'
                        Service applied = Service.Create.With {
                            def receiver = Service.Create.narrowBuilder(delegate)
                            assert jackson.applyToBuilder(receiver, input).is(receiver)
                        }
                        assert applied.initialRegion == 'host'
                        assert applied.region == 'imported'
                        Service.Create.FromStruct([region: 'authored'])
                    }
                    assert ordinary.initialRegion == 'host'
                    assert ordinary.region == 'authored'
                    println 'root-initializer-jackson=true'
                }
            }
        '''

        when:
        def results = executeGeneratedHelperFixture(schema, ['root-initializer'], [] as Set)

        then:
        results.each { scenario, result ->
            assert result.exitCode == 0 : "$scenario: $result.output"
            assert result.output.readLines().contains('root-initializer-jackson=true') : "$scenario: $result.output"
        }
    }

    @Issue('1206')
    def 'ignored default argument overrides reject Struct from a packaged Schema'() {
        given:
        String schema = '''
            package fixture.schema
            import com.blackbuild.klum.ast.*
            import com.blackbuild.klum.ast.runtime.KlumModelException
            import groovy.transform.CompileStatic

            @DSL class Base { String text; String label }
            @DSL class Child extends Base {
                static List<String> calls = []

                @Struct.Ignore @Builder.Method
                String text(String value, int n = 0) {
                    Child.getCalls().add(value)
                    setText('child:' + n + ':' + value)
                    value
                }
            }
            @CompileStatic class HelperMain {
                static void main(String[] args) {
                    assert Child.Create.With { text('groovy') }.text == 'child:0:groovy'
                    assert Child.Create.FromStruct([label: 'visible']).label == 'visible'
                    try {
                        Child.Create.FromStruct([text: 'struct'])
                        throw new AssertionError('ignored input was accepted')
                    } catch (KlumModelException expected) {
                        assert expected.message.contains('text')
                    }
                    assert Child.getCalls() == ['groovy']
                }
            }
        '''.stripIndent()

        when:
        def results = executeGeneratedHelperFixture(schema, ['ignore'], [] as Set)

        then:
        results.each { scenario, result ->
            assert result.exitCode == 0 : "$scenario: $result.output"
        }
    }

    @Issue('1107')
    def 'fixed defaults work from packaged classpath and named-module Schemas'() {
        given:
        String domain = '''
            package fixture.schema
            import com.blackbuild.klum.ast.layer3.DefaultValues
            import java.lang.annotation.*
            @Retention(RetentionPolicy.RUNTIME) @Target([ElementType.TYPE, ElementType.FIELD])
            @DefaultValues(fixed = true)
            public @interface FixedReplicas { int replicas() default 1 }
        '''.stripIndent()
        String schema = '''
            package fixture.schema
            import com.blackbuild.klum.ast.*
            import com.blackbuild.klum.ast.runtime.KlumObjectSupport
            import com.blackbuild.klum.ast.runtime.validation.KlumValidationException

            @DSL class Base { @Struct.Name('replica-count') Integer replicas }
            @DSL @FixedReplicas class Fixed extends Base {}
            @DSL class Late extends Fixed { @PostTree void mutate() { replicas = 3 } }

            @DSL class Placements { @FixedReplicas Base placed; Base free }

            class HelperMain {
                static void main(String[] args) {
                    def model = Fixed.Create.FromStruct(['replica-count': 2])
                    assert model.replicas == 1
                    assert KlumObjectSupport.of(model).validation.result.issues*.level == [Validate.Level.WARNING]
                    try {
                        Late.Create.FromStruct([:])
                        throw new AssertionError('late mutation passed completed validation')
                    } catch (KlumValidationException expected) {
                        assert expected.message.contains('Completed value differs from the fixed value')
                    }
                    def placements = Placements.Create.FromStruct([placed: ['replica-count': 2], free: ['replica-count': 2]])
                    assert placements.placed.replicas == 1
                    assert placements.free.replicas == 2
                    println 'fixed=true'
                }
            }
        '''.stripIndent()

        when:
        def results = executeGeneratedHelperFixture(schema, ['fixed'], [] as Set, domain)

        then:
        results.each { scenario, result ->
            assert result.exitCode == 0 : "$scenario: $result.output"
            assert result.output.readLines().contains('fixed=true') : "$scenario: $result.output"
        }
    }

    @Issue('1107')
    def 'fixed defaults diagnose an inaccessible named-module annotation package'() {
        given:
        String domain = '''
            package fixture.hidden
            import com.blackbuild.klum.ast.layer3.DefaultValues
            import java.lang.annotation.*
            @Retention(RetentionPolicy.RUNTIME) @Target(ElementType.TYPE)
            @DefaultValues(fixed = true)
            public @interface HiddenFixed { int replicas() default 1 }
        '''.stripIndent()
        String schema = '''
            package fixture.schema
            import com.blackbuild.klum.ast.DSL
            import com.blackbuild.klum.ast.runtime.KlumException
            import fixture.hidden.HiddenFixed

            @DSL @HiddenFixed class Application { Integer replicas }

            class HelperMain {
                static void main(String[] args) {
                    boolean named = HelperMain.class.module.named
                    try {
                        assert Application.Create.One().replicas == 1
                        assert !named
                    } catch (KlumException failure) {
                        assert named
                        assert failure.cause.message.contains('Fixed default annotation @fixture.hidden.HiddenFixed on fixture.schema.Application')
                        assert failure.cause.message.contains('must be public and in a package accessible to the KlumAST runtime')
                        assert failure.cause.cause instanceof IllegalAccessException
                    }
                    println 'access-checked=true'
                }
            }
        '''.stripIndent()

        when:
        def results = executeGeneratedHelperFixture(schema, ['access'], [] as Set, domain)

        then:
        results.each { scenario, result ->
            assert result.exitCode == 0 : "$scenario: $result.output"
            assert result.output.readLines().contains('access-checked=true') : "$scenario: $result.output"
        }
    }

    private static Map<String, ProcessResult> executeGeneratedHelperFixture(String source, List<String> scenarios,
                                                                            Set<String> expectedHooks, String domain = null) {
        boolean namedGroovy = !GroovySystem.version.startsWith('3.')
        Path fixture = Files.createTempDirectory('klum-generated-helper')
        Path sources = fixture.resolve('sources')
        Path classes = fixture.resolve('classes')
        Files.createDirectories(sources.resolve('fixture/schema'))
        Files.createDirectories(classes)
        if (domain != null) {
            Files.writeString(sources.resolve('fixture/schema/Domain.groovy'), domain)
            ProcessResult domainCompilation = compileGroovySchema(sources, classes, namedGroovy, 'Domain.groovy')
            assert domainCompilation.exitCode == 0 : domainCompilation.output
        }
        Files.writeString(sources.resolve('fixture/schema/Station.groovy'), source)
        ProcessResult compilation = compileGroovySchema(sources, classes, namedGroovy)
        assert compilation.exitCode == 0 : compilation.output
        assertGeneratedHelperDirectLinkage(classes, expectedHooks)
        assertNoRuntimeInternalReferences(classes)
        Path archive
        if (namedGroovy) {
            archive = compileAndPackageNamedSchema(sources, classes)
        } else {
            archive = fixture.resolve('fixture.schema.jar')
            ProcessResult packaging = execute([
                    jarExecutable(), '--create', '--file', archive.toString(), '-C', classes.toString(), '.'
            ], fixture)
            assert packaging.exitCode == 0 : packaging.output
        }
        assert sources.toFile().deleteDir()
        assert classes.toFile().deleteDir()

        // Compare identical Schema bytes with only the application JVM's module/classpath placement changed.
        List<String> runtimeEntries = modulePathEntries().findAll { entry ->
            entry != jarPath('klumCompilerJar').toString()
        }
        Map<String, ProcessResult> results = [:]
        [false, true].findAll { !it || namedGroovy }.each { named ->
            scenarios.each { scenario ->
                List<String> command = named ? [
                        javaExecutable(), '--module-path', [archive, *runtimeEntries].join(File.pathSeparator),
                        '-m', 'fixture.schema/fixture.schema.HelperMain', scenario
                ] : [
                        javaExecutable(), '--class-path', [archive, *runtimeEntries].join(File.pathSeparator),
                        'fixture.schema.HelperMain', scenario
                ]
                assertNoPortabilityWorkarounds(command)
                results["${named ? 'module' : 'classpath'}/$scenario".toString()] = execute(command, fixture)
            }
        }
        results
    }

    private static void assertGeneratedHelperDirectLinkage(Path classes, Set<String> expectedHooks) {
        Set<String> directHooks = []
        Set<String> dynamicHooks = []
        Files.walk(classes).withCloseable { paths ->
            paths.filter { it.fileName.toString().endsWith('$Builder.class') }.forEach { builder ->
                Files.newInputStream(builder).withCloseable { input ->
                    new ClassReader(input).accept(helperLinkageVisitor(expectedHooks, directHooks, dynamicHooks), 0)
                }
            }
        }
        assert dynamicHooks.empty : "Generated helpers must not dispatch dynamically: $dynamicHooks"
        assert directHooks == expectedHooks
    }

    private static ClassVisitor helperLinkageVisitor(Set<String> expectedHooks, Set<String> directHooks, Set<String> dynamicHooks) {
        new ClassVisitor(Opcodes.ASM7) {
            @Override
            MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
                new MethodVisitor(Opcodes.ASM7) {
                    @Override
                    void visitInvokeDynamicInsn(String methodName, String methodDescriptor, Handle bootstrap,
                                                Object... bootstrapArguments) {
                        bootstrapArguments.findAll { it in expectedHooks || ('$' + it) in expectedHooks }
                                .each { dynamicHooks.add(it.toString()) }
                    }

                    @Override
                    void visitMethodInsn(int opcode, String owner, String methodName, String methodDescriptor,
                                         boolean isInterface) {
                        if (owner == 'com/blackbuild/klum/ast/runtime/generated/GeneratedKlumBuilder' &&
                                methodName in expectedHooks) {
                            directHooks.add(methodName)
                        }
                    }
                }
            }
        }
    }

    private static String propertyAssignmentSource() {
        '''
            package fixture.schema
            import com.blackbuild.klum.ast.AssignmentStrategy
            import com.blackbuild.klum.ast.Builder
            import com.blackbuild.klum.ast.DSL
            import com.blackbuild.klum.ast.Field
            import com.blackbuild.klum.ast.FieldType
            import com.blackbuild.klum.ast.Struct
            import groovy.transform.CompileStatic
            import java.lang.annotation.*
            import com.blackbuild.klum.ast.runtime.KlumModelException

            @Struct.RawData @Retention(RetentionPolicy.RUNTIME)
            @Target([ElementType.FIELD, ElementType.METHOD])
            @interface ExternalValue {}
            @DSL @Builder.Assignment(AssignmentStrategy.SKIP_NULL_OR_NEUTRAL)
            class Parent {
                int count
                @Builder.Assignment String stationName = 'seeded'
                @ExternalValue Map<String, Object> configuration = [initial: true]

                @ExternalValue @Builder.Method
                void settings(Map<String, Object> value) { configuration = value }

                @Builder.Method @Builder.Assignment
                void replaceSettings(Map<String, Object> value) { configuration = value }
            }
            @DSL class Container {
                Parent owned
                @Field(FieldType.LINK) Parent linked
            }
            @DSL class Child extends Parent {
                @Builder.Method void assign(Integer input) { count = input }
            }
            class HelperMain {
                @CompileStatic
                static Child scopedChild() {
                    Child.Create.With {
                        withAssignmentPolicy(AssignmentStrategy.SKIP_NULL) {
                            assign(7)
                            stationName('')
                            replaceSettings([:])
                        }
                    }
                }

                static void assertRejected(Closure action) {
                    try {
                        action()
                        throw new AssertionError('Builder mutation was accepted')
                    } catch (KlumModelException expected) {
                        assert expected.message.contains('Construction session') || expected.message.contains('sealed')
                    }
                }

                static void main(String[] args) {
                    switch (args[0]) {
                        case 'assignment':
                            assert Parent.Create.With { count = 7 }.count == 7
                            def assigned = Parent.Create.With {
                                assert stationName('') == ''
                                assert stationName == 'seeded'
                                stationName(AssignmentStrategy.SET, '')
                                replaceSettings([:])
                                assert configuration == [initial: true]
                                replaceSettings(AssignmentStrategy.SET, [:])
                            }
                            assert assigned.stationName == ''
                            assert assigned.configuration == [:]
                            break
                        case 'inherited':
                            assert Child.Create.With { assign 7 }.count == 7
                            Child scoped = scopedChild()
                            assert scoped.count == 7
                            assert scoped.stationName == ''
                            assert scoped.configuration == [:]
                            def tree = ['literal.key': [false, null, 0, ['$ref': 'literal']]]
                            def root = Child.Create.FromStruct([configuration: tree], 'raw.json')
                            assert root.configuration == ['literal.key': [false, null, BigInteger.ZERO, ['$ref': 'literal']]]
                            assert !root.configuration.is(tree)
                            def applied = Child.Create.With {
                                applyStruct([configuration: tree])
                                applyStruct([settings: [:]])
                            }
                            assert applied.configuration == [:]
                            try {
                                Child.Create.FromStruct([configuration: [nested: new Object()]], 'invalid.json')
                                throw new AssertionError('RawData accepted an arbitrary object')
                            } catch (KlumModelException failure) {
                                assert failure.message.contains('invalid.json')
                                assert failure.message.contains('/configuration/nested')
                            }
                            break
                        case 'fluent':
                            assert Parent.Create.With { count 7 }.count == 7
                            break
                        case 'relationship':
                            Parent completed = Parent.Create.With { count 5 }
                            Container result = Container.Create.With {
                                linked = completed
                                def child = Parent.Create.AsBuilder().With { count 7 }
                                owned = child
                            }
                            assert result.linked.is(completed)
                            assert result.owned.count == 7
                            break
                        case 'guards':
                            def retained
                            Parent completed = Parent.Create.With { retained = delegate; count = 7 }
                            assertRejected { retained.count = 8 }
                            Container.Create.With {
                                linked = completed
                                def sealed = linked
                                HelperMain.assertRejected { sealed.count = 8 }
                            }
                            assert completed.count == 7
                            break
                        default: throw new AssertionError(args[0])
                    }
                    println 'helper=true'
                }
            }
        '''.stripIndent()
    }

    private static String numericConverterSource() {
        '''
            package fixture.schema
            import com.blackbuild.klum.ast.Converters
            import com.blackbuild.klum.ast.DSL
            import com.blackbuild.klum.ast.Field
            import com.blackbuild.klum.ast.runtime.KlumModelException
            import groovy.transform.CompileStatic

            @DSL class Converted {
                @Field(converters = [{ Integer input -> input.toString() }]) String address
                @Converters(AddressConverters) String encoded
                @Field(converters = [{ Integer input -> input.toString() }]) List<String> numbers
                @Field(converters = [{ Integer input -> input.toString() }]) Map<String, String> entries
            }
            class AddressConverters {
                static int calls
                static String fromInteger(Integer input) { calls++; input == null ? 'null' : "integer:$input" }
                static String fromLong(Long input) { "long:$input" }
                static String fromPair(int first, int second) { "$first:$second" }
                static String fromArray(Integer[] input) { input.join(',') }
                static String fromEmpty() { 'empty' }
            }
            class HelperMain {
                @CompileStatic
                static Converted withNull() {
                    Converted.Create.With { encoded((Integer) null) }
                }

                static void main(String[] args) {
                    switch (args[0]) {
                        case 'scalar':
                            assert Converted.Create.With { address 8080 }.address == '8080'
                            break
                        case 'list':
                            assert Converted.Create.With { number 7; number 8 }.numbers == ['7', '8']
                            break
                        case 'map':
                            assert Converted.Create.With { entry 'primary', 9 }.entries == [primary: '9']
                            break
                        case 'overloads':
                            assert Converted.Create.With { encoded 9L }.encoded == 'long:9'
                            assert Converted.Create.With { encoded 9 }.encoded == 'integer:9'
                            break
                        case 'arguments':
                            assert Converted.Create.With { encoded() }.encoded == 'empty'
                            assert Converted.Create.With { encoded 2, 3 }.encoded == '2:3'
                            Integer[] values = [2, 3]
                            assert Converted.Create.With { encoded values }.encoded == '2,3'
                            assert withNull().encoded == 'null'
                            break
                        case 'guards':
                            def retained
                            Converted completed = Converted.Create.With { retained = delegate; encoded 7 }
                            int calls = AddressConverters.calls
                            try {
                                retained.encoded(8)
                                throw new AssertionError('Builder mutation was accepted')
                            } catch (KlumModelException expected) {
                                assert expected.message.contains('Construction session')
                            }
                            assert AddressConverters.calls == calls
                            assert completed.encoded == 'integer:7'
                            break
                        default: throw new AssertionError(args[0])
                    }
                    println 'helper=true'
                }
            }
        '''.stripIndent()
    }

    private static Map<String, Set<String>> packageOwners(Map<String, Set<String>> packagesByArtifact) {
        Map<String, Set<String>> owners = new LinkedHashMap<>()
        packagesByArtifact.each { artifact, packageNames ->
            packageNames.each { packageName ->
                owners.computeIfAbsent(packageName) { new LinkedHashSet<String>() }.add(artifact)
            }
        }
        owners
    }

    private static Set<String> packages(Path jar) {
        ModuleFinder.of(jar).findAll().first().descriptor().packages()
    }

    private static Set<String> exportedPackages(def descriptor) {
        descriptor.exports().findAll { !it.isQualified() }.collect { it.source() } as Set
    }

    private static Map<String, Set<String>> qualifiedOpenTargets(def descriptor) {
        descriptor.opens().collectEntries { opened ->
            [(opened.source()): opened.targets()]
        }
    }

    private static Map<String, Set<String>> qualifiedExportTargets(def descriptor) {
        descriptor.exports().findAll { it.isQualified() }.collectEntries { exported ->
            [(exported.source()): exported.targets()]
        }
    }

    private static Set<String> resourceNames(Path jar) {
        new JarFile(jar.toFile()).withCloseable { archive ->
            archive.entries().findAll { entry ->
                entry.name.startsWith('META-INF/services/') && !entry.directory
            }.collect { it.name } as Set
        }
    }

    private static void assertFixtureOutput(ProcessResult result) {
        assert result.output.readLines().contains(
                'java=true;station=Java;events=create,tree,validate;phase=true;validator=true;json=true') : result.output
        assert result.output.readLines().last() == 'static=true' : result.output
    }

    private static Map<String, Path> artifacts() {
        [
                annotations   : jarPath('klumAnnotationsJar'),
                runtime       : runtimeJar(),
                testSupport   : jarPath('klumTestSupportJar'),
                compiler      : jarPath('klumCompilerJar'),
                jackson       : jarPath('klumJacksonJar'),
                beanValidation: beanValidationJar()
        ]
    }

    private static Path runtimeJar() {
        jarPath('klumRuntimeJar')
    }

    private static Path beanValidationJar() {
        jarPath('klumBeanValidationJar')
    }

    private static Path jarPath(String property) {
        Path.of(System.getProperty(property))
    }

    private static ProcessResult compileNamedSchema() {
        List<String> command = [
                '--module-path', modulePathEntries().join(File.pathSeparator),
                '--add-modules', 'ALL-MODULE-PATH',
                '-m', 'org.apache.groovy/org.codehaus.groovy.tools.FileSystemCompiler',
                '--classpath', modulePathEntries().join(File.pathSeparator)
        ]
        assertNamedModuleCommand(command)
        compileSchema(command)
    }

    private static ProcessResult compileClasspathSchema() {
        compileSchema([
                '--class-path', modulePathEntries().join(File.pathSeparator),
                'org.codehaus.groovy.tools.FileSystemCompiler'
        ])
    }

    private static ProcessResult executeRealSchemaFixture(boolean named) {
        Path fixture = Files.createTempDirectory(named ? 'klum-jpms-named-schema' : 'klum-classpath-schema')
        Path schemaSources = fixture.resolve('schema-sources')
        Path schemaClasses = fixture.resolve('schema-classes')
        Path consumerSources = fixture.resolve('consumer-sources')
        Path consumerClasses = fixture.resolve('consumer-classes')
        Files.createDirectories(schemaSources.resolve('fixture/schema'))
        Files.createDirectories(schemaClasses)
        Files.createDirectories(consumerSources.resolve('fixture/consumer'))
        Files.createDirectories(consumerClasses)
        Files.writeString(schemaSources.resolve('fixture/schema/Station.groovy'), realSchemaSource())
        Files.writeString(consumerSources.resolve('fixture/consumer/StaticConsumer.groovy'), staticGroovyConsumerSource())

        ProcessResult schemaCompilation = compileGroovySchema(schemaSources, schemaClasses, named)
        if (schemaCompilation.exitCode != 0)
            return schemaCompilation

        if (named)
            assertProtectedLifecycleContract(schemaClasses)
        if (named)
            assertGeneratedSetterDirectlyInvokesRuntimeHook(schemaClasses)
        if (named)
            assertGeneratedRelationshipHooksDirectlyInvokeRuntimeHooks(schemaClasses)

        Path schemaArtifact = named ? compileAndPackageNamedSchema(schemaSources, schemaClasses) :
                packageClasses(schemaClasses, 'fixture.schema.jar')
        Path schemaOpenedToGroovy = null
        if (named) {
            compileNamedSchemaDescriptor(schemaSources, schemaClasses, namedSchemaDescriptor(true))
            schemaOpenedToGroovy = packageClasses(schemaClasses, 'fixture.schema.groovy-open.jar')
            assert schemaSources.toFile().deleteDir()
            assert schemaClasses.toFile().deleteDir()
            assert !Files.exists(schemaSources) && !Files.exists(schemaClasses)
        }

        if (named)
            assertRuntimeModuleCanReadCompiledInput(schemaArtifact, fixture)

        ProcessResult staticConsumerCompilation = compileStaticGroovyConsumer(
                schemaArtifact, consumerSources, consumerClasses, named)
        if (staticConsumerCompilation.exitCode != 0)
            return staticConsumerCompilation

        Files.writeString(consumerSources.resolve('fixture/consumer/Main.java'), realConsumerSource())
        if (named)
            Files.writeString(consumerSources.resolve('module-info.java'), namedConsumerDescriptor())

        ProcessResult consumerCompilation = compileConsumer(schemaArtifact, consumerSources, consumerClasses, named)
        if (consumerCompilation.exitCode != 0)
            return consumerCompilation
        runConsumer(schemaArtifact, consumerClasses, named, schemaOpenedToGroovy)
    }

    private static ProcessResult compileGroovySchema(Path sources, Path output, boolean named, String file = 'Station.groovy') {
        String compilationClasspath = [output, *modulePathEntries()].join(File.pathSeparator)
        List<String> compilerCommand = named ? [
                '--module-path', modulePathEntries().join(File.pathSeparator),
                '--add-modules', 'ALL-MODULE-PATH',
                '-m', 'org.apache.groovy/org.codehaus.groovy.tools.FileSystemCompiler',
                '--classpath', compilationClasspath
        ] : [
                '--class-path', compilationClasspath,
                'org.codehaus.groovy.tools.FileSystemCompiler'
        ]
        if (named)
            assertNamedModuleCommand(compilerCommand)
        List<String> command = [javaExecutable()]
        command.addAll(compilerCommand)
        command.addAll([
                '-d', output.toString(),
                sources.resolve("fixture/schema/$file").toString()
        ])
        execute(command, output)
    }

    private static Path compileAndPackageNamedSchema(Path sources, Path classes) {
        compileNamedSchemaDescriptor(sources, classes, namedSchemaDescriptor())
        Path archive = packageClasses(classes, 'fixture.schema.jar')
        assertNamedSchemaDescriptor(archive)
        assertNoRuntimeInternalReferences(classes)
        archive
    }

    private static void compileNamedSchemaDescriptor(Path sources, Path classes, String descriptor) {
        Files.writeString(sources.resolve('module-info.java'), descriptor)
        List<String> descriptorArguments = [
                '--module-path', modulePathEntries().join(File.pathSeparator),
                '-d', classes.toString(),
                sources.resolve('module-info.java').toString()
        ]
        assertNoPortabilityWorkarounds(descriptorArguments)
        ProcessResult descriptorCompilation = compileJava(descriptorArguments, classes)
        assert descriptorCompilation.exitCode == 0 : descriptorCompilation.output
    }

    private static Path packageClasses(Path classes, String archiveName) {
        Path archive = classes.parent.resolve(archiveName)
        ProcessResult packaging = execute([
                jarExecutable(), '--create', '--file', archive.toString(), '-C', classes.toString(), '.'
        ], classes)
        assert packaging.exitCode == 0 : packaging.output
        archive
    }

    private static ProcessResult compileStaticGroovyConsumer(Path schemaArtifact, Path sources, Path output, boolean named) {
        List<String> compilerCommand = named ? [
                '--module-path', modulePath(schemaArtifact),
                '--add-modules', 'ALL-MODULE-PATH',
                '-m', 'org.apache.groovy/org.codehaus.groovy.tools.FileSystemCompiler',
                '--classpath', modulePath(schemaArtifact)
        ] : [
                '--class-path', classpath(schemaArtifact),
                'org.codehaus.groovy.tools.FileSystemCompiler'
        ]
        if (named)
            assertNamedModuleCommand(compilerCommand)
        List<String> command = [javaExecutable()]
        command.addAll(compilerCommand)
        command.addAll([
                '-d', output.toString(),
                sources.resolve('fixture/consumer/StaticConsumer.groovy').toString()
        ])
        execute(command, output)
    }

    private static ProcessResult compileConsumer(Path schemaArtifact, Path sources, Path output, boolean named) {
        List<String> arguments = named ? [
                '--module-path', modulePath(schemaArtifact),
                '-d', output.toString(),
                sources.resolve('module-info.java').toString(),
                sources.resolve('fixture/consumer/Main.java').toString()
        ] : [
                '--class-path', classpath(schemaArtifact),
                '-d', output.toString(),
                sources.resolve('fixture/consumer/Main.java').toString()
        ]
        if (named)
            assertNoPortabilityWorkarounds(arguments)
        compileJava(arguments, output)
    }

    private static ProcessResult runConsumer(Path schemaArtifact, Path consumerClasses, boolean named,
                                             Path schemaOpenedToGroovy) {
        Path consumerArtifact = packageClasses(consumerClasses, 'fixture.consumer.jar')
        List<String> javaCommand = named ? [
                javaExecutable(),
                '--module-path', modulePath(schemaArtifact, consumerArtifact),
                '-m', 'fixture.consumer/fixture.consumer.Main'
        ] : [
                javaExecutable(),
                '--class-path', [consumerArtifact, schemaArtifact, *modulePathEntries()].join(File.pathSeparator),
                'fixture.consumer.Main'
        ]
        if (named)
            assertNoPortabilityWorkarounds(javaCommand)
        ProcessResult javaConsumer = execute(javaCommand, consumerClasses)
        if (javaConsumer.exitCode != 0)
            return javaConsumer

        String output = javaConsumer.output
        if (named) {
            List<String> openedModuleCommand = [
                    javaExecutable(), '--module-path', modulePath(schemaOpenedToGroovy, consumerArtifact),
                    '-m', 'fixture.consumer/fixture.consumer.Main', 'enum-only'
            ]
            assertNoPortabilityWorkarounds(openedModuleCommand)
            ProcessResult openedModule = execute(openedModuleCommand, consumerClasses)
            if (openedModule.exitCode != 0)
                return openedModule
            output += openedModule.output
        }

        List<String> staticGroovyCommand = named ? [
                javaExecutable(),
                '--module-path', modulePath(schemaArtifact, consumerArtifact),
                '-m', 'fixture.consumer/fixture.consumer.StaticConsumer'
        ] : [
                javaExecutable(),
                '--class-path', [consumerArtifact, schemaArtifact, *modulePathEntries()].join(File.pathSeparator),
                'fixture.consumer.StaticConsumer'
        ]
        if (named)
            assertNoPortabilityWorkarounds(staticGroovyCommand)
        ProcessResult staticConsumer = execute(staticGroovyCommand, consumerClasses)
        new ProcessResult(staticConsumer.exitCode, output + staticConsumer.output, consumerClasses)
    }

    @Issue('1232')
    def 'constructs Models with interface rules from separate Java and Groovy artifacts'() {
        given:
        Path root = Files.createTempDirectory('klum-interface-validation')
        Path sources = Files.createDirectory(root.resolve('sources'))
        ['Limits.java', 'InvalidRules.java', 'GroovyLimits.groovy', 'Policies.groovy', 'Main.java'].each { name ->
            getClass().getResourceAsStream("/interface-validation/$name").withCloseable { source ->
                Files.copy(source, sources.resolve(name))
            }
        }
        List<String> compiler = modulePathEntries()
        List<String> annotationDependencies = ['anno-docimal-annotations-', 'klum-cast-annotations-', 'jspecify-']
        List<String> javaInputs = compiler.findAll { entry ->
            entry == artifacts().annotations.toString() ||
                    annotationDependencies.any { Path.of(entry).fileName.toString().startsWith(it) }
        }
        Path javaRules = Files.createDirectory(root.resolve('java-rules'))
        def result = compileJava(['--release', '17', '-classpath', javaInputs.join(File.pathSeparator),
                                  '-d', javaRules.toString(), sources.resolve('Limits.java').toString(),
                                  sources.resolve('InvalidRules.java').toString()], javaRules)
        assert result.exitCode == 0 : result.output
        Files.delete(javaRules.resolve('fixture/validation/rules/UnavailableArgument.class'))
        Path javaJar = packageClasses(javaRules, 'java-rules.jar')

        Path groovyRules = Files.createDirectory(root.resolve('groovy-rules'))
        compileValidationFixture(compiler, sources.resolve('GroovyLimits.groovy'), groovyRules)
        Path groovyJar = packageClasses(groovyRules, 'groovy-rules.jar')

        List<String> schemaInputs = [javaJar.toString(), groovyJar.toString(), *compiler]
        Path schema = Files.createDirectory(root.resolve('schema'))
        compileValidationFixture(schemaInputs, sources.resolve('Policies.groovy'), schema)
        result = compileJava(['-classpath', [schema, *schemaInputs].join(File.pathSeparator), '-d',
                              schema.toString(), sources.resolve('Main.java').toString()], schema)
        assert result.exitCode == 0 : result.output
        Path schemaJar = packageClasses(schema, 'schema.jar')
        Set<String> compilerOnly = ['anno-docimal-global-ast-', 'anno-docimal-ast-', 'klum-cast-compile-', 'klum-cast-spi-']
        List<String> runtime = compiler.findAll { entry ->
            entry != artifacts().compiler.toString() && !compilerOnly.any { Path.of(entry).fileName.toString().startsWith(it) }
        }

        when:
        runValidationFixture('classpath', [schemaJar, javaJar, groovyJar].collect { it.toString() } + runtime, root)
        if (!GroovySystem.version.startsWith('3.')) {
            qualifyNamedValidationRules(sources, schema, [javaRules, groovyRules], runtime)
        }

        then:
        noExceptionThrown()

        cleanup:
        root?.toFile()?.deleteDir()
    }

    private static void qualifyNamedValidationRules(Path sources, Path schema, List<Path> producers, List<String> runtime) {
        producers.each { classes ->
            Files.walk(classes).withCloseable { files ->
                files.filter { Files.isRegularFile(it) }.forEach { file ->
                    Path target = schema.resolve(classes.relativize(file))
                    Files.createDirectories(target.parent)
                    Files.copy(file, target)
                }
            }
        }
        // Use the same rule and Model bytecode with and without the qualified rule package export.
        ['qualified', 'unexported'].each { mode ->
            Path descriptor = sources.resolve('module-info.java')
            Files.writeString(descriptor, """
                module fixture.validation {
                    requires com.blackbuild.klum.ast.annotations;
                    requires com.blackbuild.klum.ast.runtime;
                    requires org.apache.groovy;
                    exports fixture.validation.model;
                    opens fixture.validation.model to com.blackbuild.klum.ast.runtime;
                    ${mode == 'qualified' ? 'exports fixture.validation.rules to com.blackbuild.klum.ast.runtime;' : ''}
                }
            """.stripIndent())
            def result = compileJava(['--module-path', runtime.join(File.pathSeparator),
                    '-d', schema.toString(), descriptor.toString()], schema)
            assert result.exitCode == 0 : result.output
            Path module = packageClasses(schema, "fixture-validation-${mode}.jar")
            runValidationFixture(mode, [module.toString(), *runtime], schema.parent)
        }
    }

    private static void compileValidationFixture(List<String> classpath, Path source, Path classes) {
        String paths = classpath.join(File.pathSeparator)
        def result = execute([javaExecutable(), '-classpath', paths, 'org.codehaus.groovy.tools.FileSystemCompiler',
                              '--classpath', paths, '-d', classes.toString(), source.toString()], classes)
        assert result.exitCode == 0 : result.output
    }

    private static void runValidationFixture(String mode, List<String> paths, Path root) {
        String main = 'fixture.validation.consumer.Main'
        List<String> command = [javaExecutable(), '-ea']
        command += mode == 'classpath' ? ['-classpath', paths.join(File.pathSeparator), main] :
                ['--module-path', paths.join(File.pathSeparator), '-m', "fixture.validation/$main".toString()]
        command.add(mode)
        assertNoPortabilityWorkarounds(command)
        def result = execute(command, root)
        assert result.exitCode == 0 : result.output
        assert result.output.readLines().last() == "interface-rules-${mode}=true"
    }

    private static ProcessResult compileJava(List<String> arguments, Path output) {
        List<String> command = [javacExecutable()]
        command.addAll(arguments)
        execute(command, output)
    }

    private static void assertRuntimeModuleCanReadCompiledInput(Path schemaArtifact, Path fixture) {
        Path probeSource = fixture.resolve('probe-source/com/blackbuild/klum/ast/runtime/CompiledInputProbe.java')
        Path probeClasses = fixture.resolve('probe-classes')
        Path runtimeWithProbe = fixture.resolve('klum-runtime-with-compiled-input-probe.jar')
        Files.createDirectories(probeSource.parent)
        Files.createDirectories(probeClasses)
        Files.writeString(probeSource, '''
            package com.blackbuild.klum.ast.runtime;

            import java.lang.reflect.Constructor;
            import java.lang.reflect.Method;
            import java.util.Map;

            public final class CompiledInputProbe {
                public static String read() throws Exception {
                    Module schema = ModuleLayer.boot().findModule("fixture.schema").orElseThrow();
                    Class<?> model = Class.forName(schema, "fixture.schema.Station");
                    Class<?> resolver = Class.forName(CompiledInputProbe.class.getModule(),
                            "com.blackbuild.klum.ast.runtime.internal.InputContractResolver");
                    Class<?> contract = Class.forName(CompiledInputProbe.class.getModule(),
                            "com.blackbuild.klum.ast.runtime.internal.CompiledBuilderSchema");
                    Constructor<?> constructor = resolver.getDeclaredConstructor();
                    Method read = resolver.getDeclaredMethod("read", Class.class);
                    Method entries = contract.getDeclaredMethod("entries");
                    if (!constructor.trySetAccessible() || !read.trySetAccessible() || !entries.trySetAccessible())
                        throw new IllegalStateException("Cannot call the private resolver from its own runtime module");
                    Object plan = read.invoke(constructor.newInstance(), model);
                    Map<?, ?> facts = (Map<?, ?>) entries.invoke(plan);
                    Object slot = facts.get("slot");
                    Method rawInputRequired = slot.getClass().getDeclaredMethod("rawInputRequired");
                    if (!rawInputRequired.trySetAccessible())
                        throw new IllegalStateException("Cannot read presence from the runtime module");
                    if (!Boolean.TRUE.equals(rawInputRequired.invoke(facts.get("station-name")))
                            || !Boolean.TRUE.equals(rawInputRequired.invoke(facts.get("publicAccess")))
                            || !Boolean.FALSE.equals(rawInputRequired.invoke(slot)))
                        throw new AssertionError("Direct/domain presence facts were lost");
                    Method fixedKey = slot.getClass().getDeclaredMethod("fixedChildKey");
                    if (!fixedKey.trySetAccessible())
                        throw new IllegalStateException("Cannot read the private fixed child key fact");
                    Method profiles = contract.getDeclaredMethod("constraintProfiles");
                    if (!profiles.trySetAccessible())
                        throw new IllegalStateException("Cannot read constraint profiles");
                    Map<?, ?> profileMap = (Map<?, ?>) profiles.invoke(plan);
                    Object policy = null;
                    for (Object profile : profileMap.values()) {
                        Method fields = profile.getClass().getDeclaredMethod("fields");
                        if (!fields.trySetAccessible())
                            throw new IllegalStateException("Cannot read field constraints");
                        Object capacity = ((Map<?, ?>) fields.invoke(profile)).get("capacity");
                        if (capacity != null) {
                            Method policyMethod = capacity.getClass().getDeclaredMethod("policy");
                            if (!policyMethod.trySetAccessible())
                                throw new IllegalStateException("Cannot read constraint policy");
                            policy = policyMethod.invoke(capacity);
                        }
                    }
                    return "RUNTIME_READER:" + facts.keySet()
                            + "\\nFIXED_CHILD_KEY:" + fixedKey.invoke(slot)
                            + "\\nCONSTRAINT_POLICY:" + policy
                            + "\\nRAW_INPUT_REQUIRED:direct,domain";
                }
            }
        '''.stripIndent())

        ProcessResult compilation = compileJava([
                '-d', probeClasses.toString(), probeSource.toString()
        ], probeClasses)
        assert compilation.exitCode == 0 : compilation.output

        Files.copy(runtimeJar(), runtimeWithProbe)
        ProcessResult packaging = execute([
                jarExecutable(), '--update', '--file', runtimeWithProbe.toString(),
                '-C', probeClasses.toString(), 'com/blackbuild/klum/ast/runtime/CompiledInputProbe.class'
        ], probeClasses)
        assert packaging.exitCode == 0 : packaging.output

        Path consumerSource = fixture.resolve('probe-consumer-source')
        Path consumerClasses = fixture.resolve('probe-consumer-classes')
        Files.createDirectories(consumerSource.resolve('fixture/probe'))
        Files.createDirectories(consumerClasses)
        Files.writeString(consumerSource.resolve('module-info.java'), '''
            module fixture.wireplanprobe {
                requires com.blackbuild.klum.ast.runtime;
                requires fixture.schema;
            }
        '''.stripIndent())
        Files.writeString(consumerSource.resolve('fixture/probe/Main.java'), '''
            package fixture.probe;

            import com.blackbuild.klum.ast.runtime.CompiledInputProbe;

            public final class Main {
                public static void main(String[] arguments) throws Exception {
                    System.out.println(CompiledInputProbe.read());
                }
            }
        '''.stripIndent())

        List<String> moduleEntries = modulePathEntries().collect { entry ->
            entry == runtimeJar().toString() ? runtimeWithProbe.toString() : entry
        }
        String modulePath = [schemaArtifact, *moduleEntries].join(File.pathSeparator)
        ProcessResult consumerCompilation = compileJava([
                '--module-path', modulePath,
                '-d', consumerClasses.toString(),
                consumerSource.resolve('module-info.java').toString(),
                consumerSource.resolve('fixture/probe/Main.java').toString()
        ], consumerClasses)
        assert consumerCompilation.exitCode == 0 : consumerCompilation.output

        List<String> command = [
                javaExecutable(), '--module-path', [consumerClasses, *modulePath.tokenize(File.pathSeparator)].join(File.pathSeparator),
                '-m', 'fixture.wireplanprobe/fixture.probe.Main'
        ]
        assertNoPortabilityWorkarounds(command)
        ProcessResult extraction = execute(command, fixture)
        assert extraction.exitCode == 0 : extraction.output
        assert extraction.output.contains('RUNTIME_READER:')
        assert extraction.output.contains('FIXED_CHILD_KEY:slot')
        assert extraction.output.contains('CONSTRAINT_POLICY:TEXT_ONLY')
        assert extraction.output.contains('RAW_INPUT_REQUIRED:direct,domain')
    }

    private static ProcessResult execute(List<String> command, Path output) {
        ProcessBuilder builder = new ProcessBuilder(command).redirectErrorStream(true)
        builder.environment().remove('CLASSPATH')
        Process process = builder.start()
        new ProcessResult(process.waitFor(), process.inputStream.text, output)
    }

    private static String modulePath(Path... additionalEntries) {
        [*additionalEntries, *modulePathEntries()].join(File.pathSeparator)
    }

    private static String classpath(Path schemaArtifact) {
        [schemaArtifact, *modulePathEntries()].join(File.pathSeparator)
    }

    private static String realSchemaSource() {
        '''
            package fixture.schema

            import com.blackbuild.klum.ast.Builder
            import com.blackbuild.klum.ast.Converters
            import com.blackbuild.klum.ast.Struct
            import com.blackbuild.klum.ast.runtime.KlumModelException
            import com.blackbuild.klum.ast.DSL
            import com.blackbuild.klum.ast.layer3.Cluster
            import com.blackbuild.klum.ast.RelationshipConstraint
            import com.blackbuild.klum.ast.Key
            import com.blackbuild.klum.ast.Owner
            import com.blackbuild.klum.ast.PostCreate
            import com.blackbuild.klum.ast.PostTree
            import com.blackbuild.klum.ast.Field
            import com.blackbuild.klum.ast.Validate
            import com.blackbuild.klum.ast.runtime.KlumBuilder
            import org.codehaus.groovy.runtime.InvokerHelper
            import static com.blackbuild.klum.ast.runtime.KlumSchemaSupport.klumValidation
            import jakarta.validation.constraints.Min

            import java.lang.annotation.ElementType
            import java.lang.annotation.Retention
            import java.lang.annotation.RetentionPolicy
            import java.lang.annotation.Target
            import java.util.List
            import java.util.Set
            import java.time.Duration

            @Retention(RetentionPolicy.RUNTIME)
            @Target(ElementType.ANNOTATION_TYPE)
            public @interface CallbackProbe { Class<?> value() }

            @CallbackProbe({ EndpointBounds bounds, Endpoint endpoint ->
                assert endpoint.capacity >= bounds.minimum()
            })
            @RelationshipConstraint({ EndpointBounds bounds, Endpoint endpoint ->
                assert endpoint.capacity >= bounds.minimum() : 'endpoint capacity below minimum'
            })
            @Retention(RetentionPolicy.RUNTIME)
            @Target(ElementType.FIELD)
            public @interface EndpointBounds { int minimum() }

            @Struct.Required
            @Retention(RetentionPolicy.RUNTIME)
            @Target([ElementType.FIELD, ElementType.ANNOTATION_TYPE])
            public @interface AuthorValue {}

            enum Transport {
                @Struct.Name('http/1.1') HTTP_1_1,
                AUTO
            }

            @DSL class VirtualEndpoint { String host }

            @DSL
            class Station {
                @Struct.RawData Map<String, Object> configuration
                @Struct.RawData @Builder.Method void settings(Map<String, Object> value) { configuration = value }
                static final List<String> EVENTS = []

                @Converters(excludeMethods=['parse'])
                @Field(converters = [{ String value -> Duration.parse(value) }]) Duration timeout
                Duration interval
                List<Duration> delays
                @Converters(excludeMethods = ['parse'])
                @Field(converters = [{ String value -> Duration.parse(value) }]) Set<Duration> pauses
                Map<String, Duration> durations
                List<VirtualEndpoint> routeSequence
                Set<VirtualEndpoint> routeSet
                String virtualHost
                @Field void route(VirtualEndpoint config) { virtualHost = config.host }
                @Struct.Required @Struct.Name('station-name') String name = 'North'
                @AuthorValue boolean publicAccess
                @Struct.Operation @Builder.Method
                void endpoint(String value) { name = 'selected:' + value }
                @Builder.Method void resetTimeout() { capacity = 30 }
                @Struct.Name('endpoint') @Builder.Method
                void backupEndpoint(String value) { throw new AssertionError('unselected operation') }
                StationSlot slot
                @Cluster(fixedKeys = true) Map<String, StationSlot> getSlots() {}

                @Min(1L)
                @Struct.ConstraintProjection(Struct.ConstraintProjection.Policy.TEXT_ONLY)
                int capacity = 4

                @PostCreate
                void recordCreate() {
                    assert this instanceof KlumBuilder
                    Station.EVENTS << 'create'
                    klumValidation.issue('early lifecycle diagnostic', Validate.Level.INFO)
                }

                @PostTree
                void recordTree() {
                    assert this instanceof KlumBuilder
                    Station.EVENTS << 'tree'
                }

                @Validate
                void recordValidation() {
                    assert !(this instanceof KlumBuilder)
                    Station.EVENTS << 'validate'
                }

                static List<String> eventLog() {
                    EVENTS
                }
            }

            @DSL class StationSlot { @Key String name; String description }
            @DSL abstract class Element { @Key String name; @Owner Object owner; String value }
            @DSL class ConcreteElement extends Element {}
            @DSL class RollingElement extends Element {}
            @DSL class StructuredRoot {
                @Key String name
                StationSlot direct
                Map<String, StationSlot> slots
                @Field(alternatives = { [fixed: ConcreteElement, rolling: RollingElement] }) Map<String, Element> elements
            }

            @DSL
            class Deployment {
                private static int CALLBACKS

                HttpEndpoint endpoint
                List<HttpEndpoint> routes
                Map<String, KeyedEndpoint> keyedEndpoints
                @EndpointBounds(minimum = 5) Endpoint classEndpoint
                List<Endpoint> classRoutes
                Map<String, KeyedEndpoint> classKeyedEndpoints

                @Validate
                void probeCompletedTarget() {
                    if (classEndpoint == null) return
                    def bounds = Deployment.class.getDeclaredField('classEndpoint').getAnnotation(EndpointBounds)
                    Class<?> callbackType = EndpointBounds.getAnnotation(CallbackProbe).value()
                    assert Closure.isAssignableFrom(callbackType)
                    Closure callback = (Closure) InvokerHelper.invokeConstructorOf(
                            callbackType, [null, null] as Object[])
                    callback.call(bounds, classEndpoint)
                    CALLBACKS++
                }

                static int callbackCount() { CALLBACKS }

                @PostCreate
                void addOwnedRelationships() {
                    endpoint(HttpEndpoint.Create) {
                        url 'https://direct.example.test'
                    }
                    routes {
                        route(HttpEndpoint.Create) {
                            url 'https://list.example.test'
                        }
                    }
                    keyedEndpoints {
                        keyedEndpoint(NamedHttpEndpoint.Create, 'named') {
                            url 'https://map.example.test'
                        }
                    }
                }
            }

            @DSL
            class HttpEndpoint {
                String url
            }

            @DSL
            abstract class Endpoint {
                @Builder.Method abstract int adjustedCapacity(int increment)
                int capacity
            }

            @DSL
            class DynamicHttpEndpoint extends Endpoint {
                @Builder.Method int adjustedCapacity(int increment) { capacity + increment }
                String url
            }

            @DSL
            abstract class KeyedEndpoint {
                @Key String name
            }

            @DSL
            class NamedHttpEndpoint extends KeyedEndpoint {
                String url
            }

            class DynamicSchemaConsumer {
                static void verifyAbstractTemplates() {
                    def recipe = Endpoint.Create.Template.With(capacity: 6)
                    def model = DynamicHttpEndpoint.Create.With {
                        copyFrom(recipe)
                        assert adjustedCapacity(2) == 8
                    }
                    assert model.capacity == 6
                    assert !recipe.metaClass.respondsTo(recipe, 'adjustedCapacity', Integer.TYPE)
                    try {
                        Endpoint.Create.Template.With { adjustedCapacity(2) }
                        throw new AssertionError('Expected abstract Template operation rejection')
                    } catch (KlumModelException expected) {
                        assert expected.message.contains('define the Template on a concrete subtype')
                    }
                }

                static Deployment create() {
                    Deployment.Create.With {
                        classEndpoint(DynamicHttpEndpoint) {
                            url 'https://class-direct.example.test'
                            capacity 8
                        }
                        classRoutes {
                            classRoute(DynamicHttpEndpoint) {
                                url 'https://class-list.example.test'
                            }
                        }
                        classKeyedEndpoints {
                            classKeyedEndpoint(NamedHttpEndpoint, 'class-named') {
                                url 'https://class-map.example.test'
                            }
                        }
                    }
                }

                static Deployment createBelowMinimum() {
                    Deployment.Create.With {
                        classEndpoint(DynamicHttpEndpoint) { capacity 2 }
                    }
                }
            }
        '''.stripIndent()
    }

    private static String namedSchemaDescriptor(boolean openToGroovy = false) {
        String groovyOpening = openToGroovy ? ', org.apache.groovy' : ''
        """
            module fixture.schema {
                requires com.blackbuild.klum.ast.annotations;
                requires com.blackbuild.klum.ast.runtime;
                requires static com.blackbuild.klum.ast.compiler;
                requires com.blackbuild.klum.ast.jackson;
                requires com.blackbuild.klum.ast.validation.bean;
                requires org.apache.groovy;

                exports fixture.schema;
                opens fixture.schema to com.blackbuild.klum.ast.runtime, com.fasterxml.jackson.databind, org.hibernate.validator${groovyOpening};
            }
        """.stripIndent()
    }

    private static String namedConsumerDescriptor() {
        '''
            module fixture.consumer {
                requires fixture.schema;
                requires com.blackbuild.klum.ast.annotations;
                requires com.blackbuild.klum.ast.runtime;
                requires com.blackbuild.klum.ast.jackson;
                requires com.blackbuild.klum.ast.validation.bean;
                requires com.fasterxml.jackson.databind;
                requires org.apache.groovy;

                uses com.blackbuild.klum.ast.runtime.PhaseAction;
                uses com.blackbuild.klum.ast.runtime.validation.InstanceValidator;
            }
        '''.stripIndent()
    }

    private static String realConsumerSource() {
        '''
            package fixture.consumer;

            import com.blackbuild.klum.ast.Struct;
            import com.blackbuild.klum.ast.Validate;
            import com.blackbuild.klum.ast.RelationshipConstraint;
            import com.blackbuild.klum.ast.runtime.PhaseAction;
            import com.blackbuild.klum.ast.runtime.StructScalars;
            import com.blackbuild.klum.ast.runtime.KlumFactory.BuilderFactoryProvider;
            import com.blackbuild.klum.ast.runtime.KlumObjectSupport;
            import com.blackbuild.klum.ast.runtime.KlumSchemaSupport;
            import com.blackbuild.klum.ast.runtime.validation.InstanceValidator;
            import com.blackbuild.klum.ast.runtime.validation.KlumValidationException;
            import com.fasterxml.jackson.databind.ObjectMapper;
            import groovy.lang.Closure;
            import groovy.lang.GroovyObject;
            import groovy.lang.GroovyRuntimeException;
            import org.codehaus.groovy.runtime.InvokerHelper;
            import fixture.schema.Deployment;
            import fixture.schema.CallbackProbe;
            import fixture.schema.DynamicHttpEndpoint;
            import fixture.schema.DynamicSchemaConsumer;
            import fixture.schema.Endpoint;
            import fixture.schema.EndpointBounds;
            import fixture.schema.HttpEndpoint;
            import fixture.schema.HttpEndpoint_DSL;
            import fixture.schema.Station;
            import fixture.schema.StructuredRoot;
            import fixture.schema.Station_DSL;
            import fixture.schema.Transport;

            import java.math.BigInteger;
            import java.util.ArrayList;
            import java.lang.annotation.Annotation;
            import java.lang.reflect.Field;
            import java.util.List;
            import java.util.Set;
            import java.util.Map;
            import java.time.Duration;
            import java.util.ServiceLoader;
            import java.util.Set;

            public class Main {
                private enum WireProtocol {
                    @Struct.Name("h2c") CLEAR_TEXT_HTTP2
                }

                private static void verifyEnumLookup() {
                    if (StructScalars.findExact(WireProtocol.class, "h2c").orElseThrow() != WireProtocol.CLEAR_TEXT_HTTP2)
                        throw new AssertionError("Java enum lookup failed in the consumer's unexported package");
                    if (StructScalars.findExact(Transport.class, "HTTP_1_1").isPresent())
                        throw new AssertionError("Groovy enum lookup ignored the packaged declaration");
                    Module schema = Transport.class.getModule();
                    boolean openToGroovy = schema.isOpen("fixture.schema", GroovyObject.class.getModule());
                    if (schema.isNamed() && !openToGroovy) {
                        try {
                            Transport.valueOf("HTTP_1_1");
                            throw new AssertionError("Closed-module Groovy enum construction unexpectedly succeeded");
                        } catch (ExceptionInInitializerError failure) {
                            if (!(failure.getCause() instanceof GroovyRuntimeException cause)
                                    || !cause.getMessage().contains("Could not find matching constructor for: fixture.schema.Transport"))
                                throw new AssertionError("Unexpected Groovy initializer failure", failure);
                        }
                        System.out.println("groovy-enum=closed-initializer-rejected");
                        return;
                    }
                    if (StructScalars.findExact(Transport.class, "http/1.1").orElseThrow() != Transport.HTTP_1_1)
                        throw new AssertionError("Groovy enum lookup failed across the Schema artifact boundary");
                    if (schema.isNamed())
                        System.out.println("groovy-enum=qualified-open-hit");
                }

                public static void main(String[] arguments) throws Exception {
                    verifyEnumLookup();
                    if (arguments.length == 1 && arguments[0].equals("enum-only"))
                        return;
                    DynamicSchemaConsumer.verifyAbstractTemplates();
                    Station_DSL.Factory factory = Station.Create;
                    BuilderFactoryProvider<HttpEndpoint, HttpEndpoint_DSL.Builder<HttpEndpoint>> endpointFactory =
                            HttpEndpoint.Create;
                    if (endpointFactory.AsBuilder().getModelType() != HttpEndpoint.class)
                        throw new AssertionError("Generated typed relationship provider did not link through JPMS");
                    Station station = factory.With(Map.of("name", "Java"));
                    if (!"Java".equals(station.getName()))
                        throw new AssertionError("Generated factory did not apply the Java map value");
                    if (station.getCapacity() != 4)
                        throw new AssertionError("Bean Validation schema value was not materialized");
                    if (!Station.eventLog().equals(List.of("create", "tree", "validate")))
                        throw new AssertionError("Builder lifecycle and model validation did not run in order");
                    if (KlumObjectSupport.of(station).getValidation().getResult().getIssues().stream()
                            .noneMatch(issue -> issue.getMessage().equals("early lifecycle diagnostic")))
                        throw new AssertionError("Named schema could not retain the reporter diagnostic");
                    if (KlumSchemaSupport.klumValidationForObject(station).getFailLevel() != Validate.Level.ERROR)
                        throw new AssertionError("Named Java consumer could not access the validation reporter");
                    Station template = Station.Create.Template.FromStruct(Map.of("station-name", "Java template"));
                    Station namedTemplate = Station.Create.Template.FromStruct(Map.of("station-name", "Named template"), "template.yaml");
                    if (!"Java template".equals(template.getName()) || !"Named template".equals(namedTemplate.getName()))
                        throw new AssertionError("Template Factory structured input did not link");
                    Station selected = Station.Create.FromStruct(Map.of("endpoint", "Java"), "selected.json");
                    Station directSelected = factory.With(new Closure<Object>(null) {
                        @Override public Object call() {
                            ((Station_DSL.Builder<Station>) getDelegate()).endpoint("Java");
                            return null;
                        }
                    });
                    if (!selected.getName().equals("selected:Java") || !selected.getName().equals(directSelected.getName()))
                        throw new AssertionError("Selected public String operation differs from direct Java dispatch");
                    Station raw = Station.Create.FromStruct(Map.of("configuration", Map.of("literal.key", List.of(false, 0))));
                    if (!raw.getConfiguration().get("literal.key").equals(List.of(false, BigInteger.ZERO)))
                        throw new AssertionError("Named Java RawData did not retain literal keys/exact values");
                    Station rawApplied = Station.Create.With(new Closure<Object>(null) {
                        @Override public Object call() {
                            Station_DSL.Builder<Station> builder = (Station_DSL.Builder<Station>) getDelegate();
                            builder.applyStruct(Map.of("configuration", Map.of("first", true)));
                            builder.applyStruct(Map.of("settings", Map.of()));
                            return null;
                        }
                    });
                    if (!rawApplied.getConfiguration().isEmpty())
                        throw new AssertionError("Named Java RawData did not replace through the authored method");
                    Station converted = Station.Create.FromStruct(Map.of("timeout", "PT30S", "interval", "PT45S", "delays", List.of("PT5S", "PT2S"), "pauses", List.of("PT5S", "PT2S", "PT5S"), "durations", Map.of("primary", "PT7S")), "converter.json");
                    if (converted.getTimeout().getSeconds() != 30 || converted.getInterval().getSeconds() != 45)
                        throw new AssertionError("Field converter failed through the public named-module contract");
                    if (converted.getDelays().size() != 2 || converted.getDelays().get(0).getSeconds() != 5 || converted.getDelays().get(1).getSeconds() != 2)
                        throw new AssertionError("List-element converter lost supplied order");
                    if (!converted.getPauses().equals(Set.of(Duration.ofSeconds(5), Duration.ofSeconds(2))))
                        throw new AssertionError("Set-element converter lost ordinary equality semantics");
                    if (!converted.getDurations().equals(Map.of("primary", Duration.ofSeconds(7))))
                        throw new AssertionError("Map-value converter lost literal key or value");
                    Station commanded = Station.Create.FromStruct(Map.of("resetTimeout", Map.of()), "command.json");
                    Station directCommand = factory.With(new Closure<Object>(null) {
                        @Override public Object call() {
                            ((Station_DSL.Builder<Station>) getDelegate()).resetTimeout();
                            return null;
                        }
                    });
                    if (commanded.getCapacity() != 30 || commanded.getCapacity() != directCommand.getCapacity())
                        throw new AssertionError("Command differs from direct Builder dispatch");
                    Station sequences = Station.Create.FromStruct(Map.of("routeSequence", List.of(Map.of("host", "z"), Map.of("host", "a")),
                            "routeSet", List.of(Map.of("host", "same"), Map.of("host", "same"))), "sequence.json");
                    if (sequences.getRouteSequence().size() != 2 || !sequences.getRouteSequence().get(0).getHost().equals("z")
                            || sequences.getRouteSet().size() != 1)
                        throw new AssertionError("Owned sequence failed through named-module Factory contract");
                    Station scoped = Station.Create.FromStruct(Map.of("route", Map.of("host", "scope")), "scope.json");
                    if (!"scope".equals(scoped.getVirtualHost()))
                        throw new AssertionError("Virtual scope failed through the public named-module contract");
                    Station structured = Station.Create.FromStruct(Map.of("station-name", "Structured Java", "capacity", 6, "slot", Map.of("description", "named")), "station.json");
                    if (!"Structured Java".equals(structured.getName()) || structured.getCapacity() != 6
                            || !"slot".equals(structured.getSlot().getName()))
                        throw new AssertionError("Named Java structured-input consumer did not link or populate");
                    StructuredRoot keyed = StructuredRoot.Create.FromStruct(Map.of("name", "root", "direct", Map.of("name", "direct"),
                                    "slots", Map.of("outer", Map.of("description", "body"))), "keyed.json");
                    if (!"root".equals(keyed.getName()) || !"direct".equals(keyed.getDirect().getName())
                            || !"outer".equals(keyed.getSlots().get("outer").getName()))
                        throw new AssertionError("Named Java key-member consumer did not link or populate");
                    StructuredRoot literal = StructuredRoot.Create.FromStruct("literal", Map.of("elements", Map.of("fixed", Map.of("primary", Map.of("value", "configured")), "rolling", Map.of("secondary", Map.of("value", "rolling")))));
                    if (!"rolling".equals(literal.getElements().get("secondary").getValue())
                            || literal.getElements().get("secondary").getOwner() != literal)
                        throw new AssertionError("Java multi-alias structured input failed");
                    if (!"primary".equals(literal.getElements().get("primary").getName())
                            || !"configured".equals(literal.getElements().get("primary").getValue())
                            || literal.getElements().get("primary").getOwner() != literal)
                        throw new AssertionError("Literal alternative input did not preserve key/body/owner");
                    StructuredRoot explicit = StructuredRoot.Create.FromStruct("external", Map.of("direct", Map.of("name", "child")));
                    StructuredRoot namedExplicit = StructuredRoot.Create.FromStruct("named", Map.of(), "opaque://label");
                    if (!"external".equals(explicit.getName()) || !"named".equals(namedExplicit.getName()))
                        throw new AssertionError("Explicit-key Factory did not preserve identity");
                    Station applied = factory.With(new Closure<Object>(null) {
                        @Override public Object call() {
                            Station_DSL.Builder<Station> builder = (Station_DSL.Builder<Station>) getDelegate();
                            builder.applyStruct(Map.of("capacity", 7));
                            builder.applyStruct(Map.of("station-name", "Applied Java"), "request");
                            return null;
                        }
                    });
                    if (applied.getCapacity() != 7 || !"Applied Java".equals(applied.getName()))
                        throw new AssertionError("Inherited Java Builder application did not link");
                    Deployment deployment = Deployment.Create.One();
                    if (!"https://direct.example.test".equals(deployment.getEndpoint().getUrl()) ||
                            !"https://list.example.test".equals(deployment.getRoutes().get(0).getUrl()) ||
                            !"named".equals(deployment.getKeyedEndpoints().get("named").getName()))
                        throw new AssertionError("Owned relationships did not materialize");
                    List<String> endpointPaths = new ArrayList<>();
                    KlumObjectSupport.of(deployment).getStructure().visit(HttpEndpoint.class,
                            (path, endpoint) -> endpointPaths.add(path));
                    if (!KlumObjectSupport.of(deployment).getStructure().findAll(HttpEndpoint.class).keySet()
                            .equals(Set.copyOf(endpointPaths)))
                        throw new AssertionError("Named Java consumer could not use typed Structure traversal");
                    Deployment dynamicDeployment = DynamicSchemaConsumer.create();
                    if (!"https://class-direct.example.test".equals(((DynamicHttpEndpoint) dynamicDeployment.getClassEndpoint()).getUrl()) ||
                            !"https://class-list.example.test".equals(((DynamicHttpEndpoint) dynamicDeployment.getClassRoutes().get(0)).getUrl()) ||
                            !"class-named".equals(dynamicDeployment.getClassKeyedEndpoints().get("class-named").getName()))
                        throw new AssertionError("Dynamic Class relationship selection did not materialize");
                    if (Deployment.callbackCount() != 1)
                        throw new AssertionError("Callback did not run during completed-Model validation");
                    Field constrainedField = Deployment.class.getDeclaredField("classEndpoint");
                    Annotation bounds = constrainedField.getAnnotation(EndpointBounds.class);
                    if (bounds == null || EndpointBounds.class
                            .getAnnotation(CallbackProbe.class) == null)
                        throw new AssertionError("Schema field and meta-annotation were not retained");
                    if (!CallbackProbe.class.getDeclaredMethod("value").getGenericReturnType()
                            .getTypeName().equals("java.lang.Class<?>"))
                        throw new AssertionError("Probe annotation member acquired a Groovy type dependency");
                    Class<?> callbackType = EndpointBounds.class
                            .getAnnotation(CallbackProbe.class).value();
                    if (!Closure.class.isAssignableFrom(callbackType))
                        throw new AssertionError("Callback member did not contain a Groovy closure class");
                    if (callbackType.getModule() != Deployment.class.getModule() ||
                            bounds.annotationType().getModule() != Deployment.class.getModule() ||
                            callbackType.getClassLoader() != Deployment.class.getClassLoader())
                        throw new AssertionError("Callback and concrete annotation left the Schema module/loader");
                    Closure<?> callback = (Closure<?>) InvokerHelper.invokeConstructorOf(callbackType,
                            new Object[] { null, null });
                    if (callback.getParameterTypes().length != 2 ||
                            callback.getParameterTypes()[0] != EndpointBounds.class ||
                            callback.getParameterTypes()[1] != Endpoint.class ||
                            !callback.getParameterTypes()[1].isAssignableFrom(constrainedField.getType()) ||
                            dynamicDeployment.getClassEndpoint().getClass() != DynamicHttpEndpoint.class)
                        throw new AssertionError("Callback did not preserve the declared completed Model signature");
                    callback.call(bounds, dynamicDeployment.getClassEndpoint());
                    RelationshipConstraint marker = EndpointBounds.class.getAnnotation(RelationshipConstraint.class);
                    if (marker == null || marker.value() == null ||
                            ((EndpointBounds) bounds).minimum() != 5)
                        throw new AssertionError("Public constraint marker and concrete bound were not retained");
                    try {
                        DynamicSchemaConsumer.createBelowMinimum();
                        throw new AssertionError("External consumer expected the runtime constraint to fail");
                    } catch (KlumValidationException expected) {
                        if (!expected.getMessage().contains("#classEndpoint:") ||
                                !expected.getMessage().contains("endpoint capacity below minimum"))
                            throw new AssertionError("Constraint failure lost its source field or message", expected);
                    }
                    boolean phaseActionLoaded = ServiceLoader.load(PhaseAction.class).stream()
                            .anyMatch(provider -> provider.type().getName()
                                    .equals("com.blackbuild.klum.ast.runtime.internal.validation.ValidationPhase"));
                    if (!phaseActionLoaded)
                        throw new AssertionError("Runtime phase action was not discovered");
                    boolean beanValidatorLoaded = ServiceLoader.load(InstanceValidator.class).stream()
                            .anyMatch(provider -> provider.type().getName()
                                    .equals("com.blackbuild.klum.ast.validation.bean.internal.JSR380Validator"));
                    if (!beanValidatorLoaded)
                        throw new AssertionError("Bean Validation provider was not discovered");
                    String json = new ObjectMapper().findAndRegisterModules().writeValueAsString(station);
                    if (!json.contains("\\\"name\\\":\\\"Java\\\"") || !json.contains("\\\"capacity\\\":4"))
                        throw new AssertionError("Jackson did not export the opened schema package: " + json);
                    System.out.println("java=true;station=Java;events=create,tree,validate;phase=true;validator=true;json=true");
                }
            }
        '''.stripIndent()
    }

    private static String staticGroovyConsumerSource() {
        '''
            package fixture.consumer

            import fixture.schema.Deployment
            import fixture.schema.HttpEndpoint
            import fixture.schema.HttpEndpoint_DSL
            import fixture.schema.Station
            import fixture.schema.StructuredRoot
            import fixture.schema.Station_DSL
            import com.blackbuild.klum.ast.Validate
            import com.blackbuild.klum.ast.runtime.KlumObjectSupport
            import groovy.transform.CompileStatic
            import java.util.Map
            import java.time.Duration
            import java.util.Set
            import static com.blackbuild.klum.ast.runtime.KlumSchemaSupport.klumValidation

            @CompileStatic
            class StaticConsumer {
                static Deployment createTypedEndpoint() {
                    Deployment.Create.With {
                        HttpEndpoint_DSL.Builder<HttpEndpoint> selected = endpoint(HttpEndpoint.Create) {
                            url 'https://example.test/health'
                        }
                        assert selected != null
                    }
                }

                static void main(String[] arguments) {
                    Station raw = Station.Create.FromStruct([configuration: ['literal.key': [false, null, 0]]])
                    assert raw.configuration == ['literal.key': [false, null, BigInteger.ZERO]]
                    Station rawApplied = Station.Create.With {
                        applyStruct([configuration: [first: true]])
                        applyStruct([settings: [:]])
                    }
                    assert rawApplied.configuration.isEmpty()
                    Station station = Station.Create.One()
                    assert station.name == 'North'
                    assert station.capacity == 4
                    Station template = Station.Create.Template.FromStruct(['station-name': 'static template'])
                    Station namedTemplate = Station.Create.Template.FromStruct(['station-name': 'named template'], 'template.yaml')
                    assert template.name == 'static template'
                    assert namedTemplate.name == 'named template'
                    Station selected = Station.Create.FromStruct([endpoint: 'static'], 'selected.json')
                    Station directSelected = Station.Create.With { endpoint 'static' }
                    assert selected.name == 'selected:static'
                    assert selected.name == directSelected.name
                    Station converted = Station.Create.FromStruct([timeout: 'PT30S', interval: 'PT45S', delays: ['PT5S', 'PT2S'], pauses: ['PT5S', 'PT2S', 'PT5S'], durations: [primary: 'PT7S']], 'converter.json')
                    Station directConverted = Station.Create.With { timeout 'PT30S'; interval 'PT45S'; delay 'PT5S'; delay 'PT2S'; pause 'PT5S'; pause 'PT2S'; pause 'PT5S'; duration 'primary', 'PT7S' }
                    assert converted.timeout.seconds == 30
                    assert converted.timeout == directConverted.timeout
                    assert converted.pauses == directConverted.pauses
                    assert converted.pauses*.seconds == [5L, 2L]
                    assert converted.interval == directConverted.interval
                    assert converted.interval.seconds == 45
                    assert converted.delays == directConverted.delays
                    assert converted.delays*.seconds == [5L, 2L]
                    assert converted.durations == directConverted.durations
                    assert converted.durations == [primary: Duration.ofSeconds(7)]
                    Station commanded = Station.Create.FromStruct([resetTimeout: [:]], 'command.json')
                    Station directCommand = Station.Create.With { resetTimeout() }
                    assert commanded.capacity == 30
                    assert commanded.capacity == directCommand.capacity
                    Station sequences = Station.Create.FromStruct([routeSequence: [[host: 'z'], [host: 'a']], routeSet: [[host: 'same'], [host: 'same']]], 'sequence.json')
                    assert sequences.routeSequence*.host == ['z', 'a']
                    assert sequences.routeSet*.host == ['same']
                    Station scoped = Station.Create.FromStruct([route: [host: 'scope']], 'scope.json')
                    Station directScope = Station.Create.With { route { host 'scope' } }
                    assert scoped.virtualHost == 'scope'
                    assert scoped.virtualHost == directScope.virtualHost
                    Station structured = Station.Create.FromStruct(['station-name': 'Structured static', capacity: 6, slot: [description: 'static']], 'station.json')
                    assert structured.name == 'Structured static'
                    assert structured.capacity == 6
                    assert structured.slot.name == 'slot'
                    StructuredRoot keyed = StructuredRoot.Create.FromStruct([name: 'root', direct: [name: 'direct'], slots: [outer: [description: 'body']]], 'keyed.json')
                    assert keyed.name == 'root'
                    assert keyed.direct.name == 'direct'
                    assert keyed.slots.get('outer').name == 'outer'
                    StructuredRoot literal = StructuredRoot.Create.FromStruct('literal', [elements: [fixed: [primary: [value: 'configured']], rolling: [secondary: [value: 'rolling']]]])
                    assert literal.elements.secondary.value == 'rolling'
                    assert literal.elements.secondary.owner.is(literal)
                    assert literal.elements.primary.name == 'primary'
                    assert literal.elements.primary.value == 'configured'
                    assert literal.elements.primary.owner.is(literal)
                    StructuredRoot explicit = StructuredRoot.Create.FromStruct('external', [direct: [name: 'child']])
                    StructuredRoot namedExplicit = StructuredRoot.Create.FromStruct('named', [:], 'opaque://label')
                    assert explicit.name == 'external'
                    assert namedExplicit.name == 'named'
                    Station applied = Station.Create.With {
                        Station_DSL.Builder<Station> builder = (Station_DSL.Builder<Station>) delegate
                        builder.applyStruct([capacity: 7])
                        builder.applyStruct(['station-name': 'Active static', slot: [description: 'active']], 'station.json')
                    }
                    assert applied.name == 'Active static'
                    assert applied.slot.name == 'slot'
                    assert klumValidation.failLevel == Validate.Level.ERROR
                    Deployment deployment = Deployment.Create.One()
                    Map<String, HttpEndpoint> endpoints = KlumObjectSupport.of(deployment).structure.findAll(HttpEndpoint)
                    assert endpoints.keySet() == ['<root>.endpoint', '<root>.routes[0]'] as Set<String>
                    println 'static=true'
                }
            }
        '''.stripIndent()
    }

    private static void assertNamedSchemaDescriptor(Path archive) {
        def descriptor = ModuleFinder.of(archive).findAll().first().descriptor()
        assert descriptor.name() == 'fixture.schema'
        assert descriptor.requires()*.name().containsAll([
                'com.blackbuild.klum.ast.annotations',
                'com.blackbuild.klum.ast.runtime',
                'com.blackbuild.klum.ast.compiler',
                'com.blackbuild.klum.ast.jackson',
                'com.blackbuild.klum.ast.validation.bean',
                'org.apache.groovy'
        ])
        assert exportedPackages(descriptor) == ['fixture.schema'] as Set
        assert qualifiedOpenTargets(descriptor) == [
                'fixture.schema': [
                        'com.blackbuild.klum.ast.runtime',
                        'com.fasterxml.jackson.databind',
                        'org.hibernate.validator'
                ] as Set
        ]
    }

    private static ProcessResult compileSchema(List<String> compilerCommand) {
        Path fixture = Files.createTempDirectory('klum-jpms-schema')
        Path source = fixture.resolve('NamedSchema.groovy')
        Path output = fixture.resolve('classes')
        Files.createDirectories(output)
        Files.writeString(source, '''
            import com.blackbuild.klum.ast.Builder
            import com.blackbuild.klum.ast.DSL
            import com.blackbuild.klum.ast.Required
            import com.blackbuild.klum.ast.layer3.Cluster

            @DSL class NamedRoot {
                @Required String name
                @Builder.Query String summary() { name.toUpperCase() }
                @Cluster Map<String, NamedChild> children
                NamedChild child
            }

            @DSL class NamedChild {
                static NamedChild fromString(String value) {
                    return materialize(value)
                }

                private static NamedChild materialize(String value) {
                    return NamedChild.Create.With()
                }
            }
        '''.stripIndent())

        List<String> command = [Path.of(System.getProperty('java.home'), 'bin', 'java').toString()]
        command.addAll(compilerCommand)
        command.addAll([
                '-d', output.toString(),
                source.toString()
        ])
        ProcessBuilder builder = new ProcessBuilder(command).redirectErrorStream(true)
        builder.environment().remove('CLASSPATH')
        Process process = builder.start()
        new ProcessResult(process.waitFor(), process.inputStream.text, output)
    }

    private static void assertNamedModuleCommand(List<String> command) {
        assert command.containsAll([
                '--module-path',
                '--add-modules', 'ALL-MODULE-PATH',
                '-m', 'org.apache.groovy/org.codehaus.groovy.tools.FileSystemCompiler'
        ])
        assertNoPortabilityWorkarounds(command)
    }

    private static void assertNoPortabilityWorkarounds(Collection<String> command) {
        assert !command.any { option ->
            ['--add-reads', '--add-exports', '--add-opens', '--patch-module'].any { forbidden ->
                option == forbidden || option.startsWith("${forbidden}=")
            }
        }
    }

    private static String javaExecutable() {
        Path.of(System.getProperty('java.home'), 'bin', 'java').toString()
    }

    private static String javacExecutable() {
        Path.of(System.getProperty('java.home'), 'bin', 'javac').toString()
    }

    private static String jarExecutable() {
        Path.of(System.getProperty('java.home'), 'bin', 'jar').toString()
    }

    private static List<String> modulePathEntries() {
        List<String> paths = artifacts().values()*.toString()
        Set<String> adapterPaths = System.getProperty('jpmsAdapterModulePath').split(File.pathSeparator) as Set
        paths.addAll((System.getProperty('java.class.path') + File.pathSeparator +
                System.getProperty('jpmsAdapterModulePath')).split(File.pathSeparator).findAll { entry ->
            String name = Path.of(entry).fileName.toString()
            // Parser transitives must not choose a different Jackson version for adapter qualification.
            if (name.startsWith('jackson-') && !adapterPaths.contains(entry)) return false
            [
                    'groovy-3.', 'groovy-4.', 'groovy-5.',
                    'anno-docimal-annotations-', 'anno-docimal-ast-', 'anno-docimal-global-ast-',
                    'klum-cast-annotations-', 'klum-cast-compile-', 'klum-cast-spi-', 'jspecify-',
                    // Only the shipped adapter's Jackson modules belong to this fixture, not the test YAML backend.
                    'jackson-core-', 'jackson-databind-', 'jackson-annotations-',
                    'jakarta.validation-api-', 'hibernate-validator-', 'jboss-logging-', 'classmate-'
            ].any { marker -> name.startsWith(marker) }
        })
        paths.unique()
    }

    private static class ProcessResult {
        int exitCode
        String output
        Path outputDirectory

        ProcessResult(int exitCode, String output, Path outputDirectory) {
            this.exitCode = exitCode
            this.output = output
            this.outputDirectory = outputDirectory
        }
    }
}
