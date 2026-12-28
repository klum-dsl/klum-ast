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
package com.blackbuild.klum.ast.gradle

import groovy.json.JsonSlurper
import org.gradle.testkit.runner.GradleRunner
import org.gradle.testkit.runner.TaskOutcome
import spock.lang.Issue
import spock.lang.Specification
import spock.lang.TempDir

import java.util.jar.JarFile

@Issue('981')
class CompiledConverterJsonSchemaTest extends Specification {
    private static final String COMPILER_IMPLEMENTATION = 'com.blackbuild.klum.ast.compiler.internal.ast.DSLASTTransformation'
    private static final String PROJECTOR_IMPLEMENTATION = 'com.blackbuild.klum.ast.runtime.internal.JsonSchemaProjection'

    @TempDir File directory
    File producer
    File consumer
    String generation

    @Issue(['981', '952', '953'])
    def 'packaged Groovy #lane producer projects exact converter parameters while preserving field ownership'() {
        given:
        fixture(lane)
        runner(producer, ':schema:jar').build()
        new File(consumer, 'build.gradle').append("\nklumSchema.jsonSchema.bodyRootTypes.add('converterjson.Service')\n")
        ['domain', 'parent', 'schema'].each {
            assert new File(producer, "$it/src").deleteDir()
            assert new File(producer, "$it/build/classes").deleteDir()
        }

        when:
        runner(consumer, 'generateKlumJsonSchema').build()
        def schema = document()
        def body = new JsonSlurper().parse(new File(consumer,
                'build/generated/klum-json-schema/converterjson.Service.builder-body.schema.json'))
        def fields = schema.'$defs'.'converterjson.Service_DSL$Builder'.properties
        File evidence = new File(System.getProperty('schemaValidationDirectory'), 'converter-' + lane)
        evidence.mkdirs()
        new File(evidence, 'converter.schema.json').bytes = output().bytes

        then:
        body == schema
        ['duration', 'natural-duration', 'local', 'adapted', 'overloaded', 'path', 'generic', 'subtype', 'sequence'].every { fields[it].type == 'string' && !fields[it].containsKey('allOf')
                && !fields[it].containsKey('x-klum-converter-constraint-source') }
        ['sequence-values', 'intervals', 'local-values', 'adapted-values', 'inherited-ports', 'generic-values', 'interval-set', 'local-set', 'adapted-set', 'inherited-set', 'generic-set'].every {
            fields[it].type == 'array' && fields[it].items == [type: 'string']
                    && !fields[it].containsKey('allOf') && !fields[it].containsKey('x-klum-converter-constraint-source')
        }
        !fields.containsKey('sequence-set')
        ['interval-set', 'local-set', 'adapted-set', 'inherited-set', 'generic-set'].every {
            !fields[it].containsKey('uniqueItems') && !fields[it].containsKey('minItems') && !fields[it].containsKey('maxItems')
        }
        ['sequence-map', 'map-values', 'map-intervals', 'adapted-map', 'inherited-map', 'generic-map'].every {
            fields[it].type == 'object' && fields[it].additionalProperties == [type: 'string']
                    && !fields[it].containsKey('allOf') && !fields[it].containsKey('x-klum-converter-constraint-source')
        }
        !fields.containsKey('integer-key-map')
        !fields.containsKey('mapped-values')
        fields.duration.description.contains('ISO-8601 duration.')
        fields.local.description.contains('converted domain value')
        fields.adapted.description == 'External adapter prose.'
        fields.'port-number'.type == 'string'
        fields.'port-number'.allOf == [[pattern: '^[0-9]{1,8}$'], [not: [type: 'string', pattern: '[^ -~]']]]
        fields.'port-number'.'x-klum-converter-constraint-source' == 'converterjson.PortNumber#<init>(Ljava/lang/String;)V parameter[0]'
        fields.'port-number'.description.contains('Inherited port prose.')
        fields.'port-number'.examples == ['1234']
        fields.'port-number'.deprecated
        fields.factory.allOf == fields.'port-number'.allOf
        !fields.factory.containsKey('deprecated')
        fields.factory.'x-klum-converter-constraint-source'.contains('#parse(')
        fields.'field-omit'.allOf == fields.factory.allOf
        fields.'field-text'.allOf == fields.factory.allOf
        fields.'domain-pattern'.allOf == fields.factory.allOf
        fields.'domain-pattern'.description.contains('converted domain value')
        fields.'text-only'.type == 'string'
        !fields.'text-only'.containsKey('allOf')
        fields.'text-only'.description.contains('parameter projection policy TEXT_ONLY')
        fields.omitted == [type: 'string', description: 'Retained prose.', examples: ['retained example'], deprecated: true]
        fields.absent == [type: 'string', description: 'Absent constraint.']
        fields.memory.description.contains('unsupported Pattern source syntax')
        !fields.memory.containsKey('allOf')
        fields.flagged.description.contains('nonempty Pattern flags')
        !fields.flagged.containsKey('allOf')
        !fields.'group-redefined'.containsKey('allOf')
        fields.'group-redefined'.description.contains('group redefinition/sequence')
        !fields.containsKey('hidden')
        !fields.containsKey('generic-endpoint')
        !schema.'$defs'.keySet().any { it.contains('PortNumber') || it.contains('FactoryPort') }
        !schema.'$defs'.'converterjson.Service_DSL$Builder'.containsKey('required')
        !new File(directory, 'executed').exists()

        when: 'the unchanged generation is cacheable'
        def repeated = runner(consumer, 'generateKlumJsonSchema').build()

        then:
        repeated.task(':generateKlumJsonSchema').outcome == TaskOutcome.UP_TO_DATE

        when: 'a deliberate control initializes the domain outside generation'
        def initialized = runner(consumer, 'initializationControl').buildAndFail()

        then:
        initialized.output.contains('domain initialized')
        new File(directory, 'executed').text == 'domain'

        where:
        lane << ['3', '4', '5']
    }

    def 'packaged projection excludes a converter overridden by an ignored binary descendant method'() {
        given:
        fixture('3')
        write(producer, 'schema/src/main/groovy/converterjson/Overriding.groovy', '''
package converterjson
import com.blackbuild.klum.ast.*
@DSL @Struct.Naming(Struct.Naming.Profile.KEBAB_CASE) class Overriding extends Base {
    @Builder.Method @Struct.Name('other') @Struct.Ignore
    PortNumber port(String raw) { throw new AssertionError('authored override executed') }
}
''')
        runner(producer, ':schema:jar').build()
        new File(consumer, 'build.gradle').append("\nklumSchema.jsonSchema.rootTypes.set(['converterjson.Overriding'])\n")

        when:
        runner(consumer, 'generateKlumJsonSchema').build()
        def schema = new JsonSlurper().parse(new File(consumer,
                'build/generated/klum-json-schema/converterjson.Overriding.schema.json'))
        def root = schema.'$defs'.'converterjson.Overriding_DSL$Builder'

        then:
        !root.properties.containsKey('port-number')
        !root.properties.containsKey('other')
        root.additionalProperties == false
        !new File(directory, 'executed').exists()
    }

    def 'changed domain followed by Schema recompilation fails atomically even through omitted owned input'() {
        given:
        fixture('3')
        runner(producer, ':schema:jar').build()
        runner(consumer, 'generateKlumJsonSchema').build()
        def previous = output().parentFile.listFiles().collectEntries { [(it.name): it.bytes.toList()] }
        File domain = new File(producer, 'domain/src/main/java/converterjson/ChildOnly.java')
        domain.text = domain.text.replace('[0-9]{1,8}', '[')

        when:
        runner(producer, ':schema:jar', '--rerun-tasks').build()
        def failed = runner(consumer, 'generateKlumJsonSchema').buildAndFail()

        then:
        failed.output.contains('Unclosed character class')
        failed.output.contains('parameter[0]')
        failed.output.contains('ChildOnly')
        output().parentFile.listFiles().collectEntries { [(it.name): it.bytes.toList()] } == previous
        !new File(directory, 'executed').exists()
    }

    @Issue(['952', '953'])
    def 'packaged binary selection projects selected Strings and closed zero-argument commands with Groovy #lane'() {
        given:
        fixture(lane)
        File base = new File(producer, 'parent/src/main/groovy/converterjson/Base.groovy')
        base.text = base.text.replace('@DSL class Base {', '@DSL class Base { @Key String name')
        write(producer, 'parent/src/main/groovy/converterjson/SelectedBase.groovy', '''
package converterjson
import com.blackbuild.klum.ast.*
@DSL class SelectedBase extends Base {
    @Builder.Method @PostCreate void created() { throw new AssertionError('lifecycle helper executed') }
    @PostApply @Builder.Method void applied() { throw new AssertionError('lifecycle helper executed') }
    /** Restore the domain timeout. */
    @Builder.Method void resetTimeout() { throw new AssertionError('command executed during generation') }
    @Builder.Method @Struct.Name('old-command') void refresh() { throw new AssertionError('parent command executed') }
    @Builder.Method @Struct.Name('hidden-command') void hiddenCommand() { throw new AssertionError('ignored command executed') }

    @Struct.Name('legacy-label') @Struct.Examples(['wrong label example']) String label
    /** Selected endpoint prose. */
    @Struct.Operation @Struct.Name('external-endpoint') @Struct.Examples(['api.internal'])
    @Builder.Method void endpoint(String value) { throw new AssertionError('operation executed during generation') }
    @Struct.Name('external-endpoint') @Struct.Examples(['wrong example'])
    @Builder.Method void alternate(String value) { throw new AssertionError('unselected operation') }
    @Builder.Method void configureName(String value) { throw new AssertionError('inherited operation') }
    @Struct.Name('configureName') @Builder.Method
    void literalName(String value) { throw new AssertionError('surviving operation') }
}
''')
        write(producer, 'schema/src/main/groovy/converterjson/SelectedService.groovy', '''
package converterjson
import com.blackbuild.klum.ast.*
@DSL class SelectedService extends SelectedBase {
    @Struct.Operation @Struct.Name('renamed-name') @Builder.Method
    void configureName(String value) { throw new AssertionError('renamed operation') }
    @Builder.Method @Struct.Name('current-command') void refresh() { throw new AssertionError('override executed') }
    @Builder.Method @Struct.Ignore void hiddenCommand() { throw new AssertionError('ignored override executed') }

    /** Selected label prose. */
    @Struct.Operation @Struct.Name('current-label') @Builder.Method
    String label(String value) { throw new AssertionError('overriding field operation executed') }
    static { throw new AssertionError('Schema initialized during generation') }
    /** Wrapper owns its own grammar. */
    @Struct.Operation @Struct.Name('port-number')
    @Builder.Method void selectedPort(String value) { throw new AssertionError('wrapper executed during generation') }
}
''')
        runner(producer, ':schema:jar').build()
        new File(consumer, 'build.gradle').append("\nklumSchema.jsonSchema { rootTypes.set(['converterjson.SelectedService']); bodyRootTypes.set(['converterjson.SelectedService']) }\n")

        when:
        runner(consumer, 'generateKlumJsonSchema').build()
        def schema = new JsonSlurper().parse(new File(consumer,
                'build/generated/klum-json-schema/converterjson.SelectedService.schema.json'))
        def bodyFile = new File(consumer, 'build/generated/klum-json-schema/converterjson.SelectedService.builder-body.schema.json')
        def body = new JsonSlurper().parse(bodyFile)
        def properties = body.'$defs'.'converterjson.SelectedService_DSL$Builder::keyless'.properties
        File evidence = new File(System.getProperty('schemaValidationDirectory'), 'body-command-' + lane)
        evidence.mkdirs()
        new File(evidence, 'command.builder-body.schema.json').bytes = bodyFile.bytes
        new File(evidence, 'command.self-contained.schema.json').bytes = new File(consumer,
                'build/generated/klum-json-schema/converterjson.SelectedService.schema.json').bytes

        then:
        schema.'$defs'.'converterjson.SelectedService_DSL$Builder'.required == ['name']
        schema.'$defs'.'converterjson.SelectedService_DSL$Builder'.properties.findAll { key, value -> key != 'name' } == properties
        !body.'$defs'.'converterjson.SelectedService_DSL$Builder::keyless'.containsKey('required')
        properties.keySet() == ['external-endpoint', 'port-number', 'current-label', 'configureName', 'renamed-name', 'naturalDuration', 'resetTimeout', 'current-command', 'inheritedPorts', 'inheritedMap', 'inheritedSet'] as Set
        properties.inheritedSet.type == 'array'
        properties.inheritedSet.items == [type: 'string']
        !properties.inheritedSet.containsKey('uniqueItems')
        properties.inheritedPorts.type == 'array'
        properties.inheritedPorts.items == [type: 'string']
        properties.inheritedMap.type == 'object'
        properties.inheritedMap.additionalProperties == [type: 'string']
        properties.naturalDuration.type == 'string'
        !properties.naturalDuration.containsKey('allOf')
        !properties.naturalDuration.containsKey('x-klum-converter-constraint-source')
        properties.configureName == [type: 'string']
        properties.'renamed-name' == [type: 'string']
        properties.resetTimeout == [type: 'object', properties: [:], additionalProperties: false, description: 'Restore the domain timeout.']
        properties.'current-command' == [type: 'object', properties: [:], additionalProperties: false]
        properties.'current-label' == [type: 'string', description: 'Selected label prose.']
        properties.'external-endpoint' == [type: 'string', description: 'Selected endpoint prose.', examples: ['api.internal']]
        properties.'port-number' == [type: 'string', description: 'Wrapper owns its own grammar.']
        !new File(directory, 'executed').exists()

        where:
        lane << ['3', '4', '5']
    }

    @Issue('1132')
    def 'packaged RawData hierarchy supports root body and independent consumers with Groovy #lane'() {
        given:
        assertCompilerAndProjectorArtifacts()
        rawDataFixture(lane)
        runner(producer, ':schema:jar').build()
        ['domain', 'parent', 'schema'].each {
            assert new File(producer, "$it/src").deleteDir()
            assert new File(producer, "$it/build/classes").deleteDir()
        }

        when: 'projection sees only JARs and never initializes the Schema'
        runner(consumer, 'generateKlumJsonSchema').build()
        def root = new JsonSlurper().parse(new File(consumer,
                'build/generated/klum-json-schema/converterjson.RawService.schema.json'))
        def body = new JsonSlurper().parse(new File(consumer,
                'build/generated/klum-json-schema/converterjson.RawService.builder-body.schema.json'))
        def properties = root.'$defs'.'converterjson.RawService_DSL$Builder'.properties
        File evidence = new File(System.getProperty('schemaValidationDirectory'), 'raw-artifacts-' + lane)
        evidence.mkdirs()
        ['domain', 'parent', 'schema'].each { module ->
            new File(evidence, "${module}.jar").bytes = new File(producer, "$module/build/libs/${module}.jar").bytes
        }
        ['schema.json', 'builder-body.schema.json'].each { suffix ->
            new File(evidence, suffix).bytes = new File(consumer,
                    "build/generated/klum-json-schema/converterjson.RawService.$suffix").bytes
        }

        then:
        !new File(directory, 'executed').exists()
        root.'$defs'.'converterjson.RawService_DSL$Builder'.required == ['configuration', 'service-id']
        body.'$defs'.'converterjson.RawService_DSL$Builder::keyless'.required == ['configuration']
        !body.'$defs'.'converterjson.RawService_DSL$Builder::keyless'.properties.containsKey('service-id')
        properties.keySet() == ['service-id', 'configuration', 'settings', 'display-name', 'local-data'] as Set
        ['configuration', 'settings', 'local-data'].every {
            properties[it].type == 'object' && properties[it].additionalProperties == ['$ref': '#/$defs/klum%3A%3ARawDataValue']
        }
        properties.configuration.description == 'Inherited configuration prose.'
        properties.settings.description == 'Inherited operation prose.'
        properties.'local-data'.description == 'Local configuration prose.'
        root.'$defs'.keySet().count { it == 'klum::RawDataValue' } == 1
        body.'$defs'.'klum::RawDataValue' == root.'$defs'.'klum::RawDataValue'

        when: 'Java and separately compiled static and dynamic Groovy clients use packaged contracts'
        def result = runner(consumer, 'javaConsumer', 'staticConsumer', 'dynamicConsumer').build()

        then:
        ['JAVA-RAW-OK', 'STATIC-RAW-OK', 'DYNAMIC-RAW-OK'].every { result.output.contains(it) }
        new File(directory, 'executed').exists()
        ['domain', 'parent', 'schema'].every {
            !new File(producer, "$it/src").exists() && !new File(producer, "$it/build/classes").exists()
        }

        where:
        lane << ['3', '4', '5']
    }

    private static void assertCompilerAndProjectorArtifacts() {
        String compilerEntry = COMPILER_IMPLEMENTATION.replace('.', '/') + '.class'
        assert System.getProperty('gdslCompilerClasspath').split(File.pathSeparator)
                .collect { new File(it) }.findAll { it.isFile() && it.name.endsWith('.jar') }.any { artifact ->
                    new JarFile(artifact).withCloseable { archive -> archive.getJarEntry(compilerEntry) != null }
                } : 'The compiler absence control must name a class in the current compiler artifacts'
        new JarFile(System.getProperty('schemaToolJar')).withCloseable { archive ->
            assert archive.getJarEntry(PROJECTOR_IMPLEMENTATION.replace('.', '/') + '.class') != null :
                    'The projector absence control must name a class in the current projection tool artifact'
        }
    }

    private void rawDataFixture(String lane) {
        producerFixture(lane)
        write(producer, 'domain/src/main/groovy/converterjson/ExternalValue.groovy', '''
package converterjson
import com.blackbuild.klum.ast.Struct
import java.lang.annotation.*
@Struct.RawData @Retention(RetentionPolicy.RUNTIME)
@Target([ElementType.FIELD, ElementType.METHOD, ElementType.ANNOTATION_TYPE])
@interface RawValue {}
@RawValue @Retention(RetentionPolicy.RUNTIME)
@Target([ElementType.FIELD, ElementType.METHOD])
@interface ExternalValue {}
''')
        write(producer, 'parent/src/main/groovy/converterjson/RawBase.groovy', '''
package converterjson
import com.blackbuild.klum.ast.*
@DSL abstract class RawBase {
    @Key @Struct.Name('service-id') String name
    /** Inherited configuration prose. */
    @ExternalValue @Struct.Required Map<String, Object> configuration = [initial: true]
    /** Inherited operation prose. */
    @ExternalValue @Builder.Method void settings(Map<String, Object> value) { configuration = value }
}
''')
        write(producer, 'schema/src/main/groovy/converterjson/RawService.groovy', """
package converterjson
import com.blackbuild.klum.ast.*
@DSL @Struct.Naming(Struct.Naming.Profile.KEBAB_CASE)
class RawService extends RawBase {
    static { new File(${quote(new File(directory, 'executed').path)}).text = 'initialized' }
    String displayName
    /** Local configuration prose. */
    @Struct.RawData Map<String, Object> localData
}
""")
        consumerFixture(['converterjson.RawService'])
        String groovy = quote(System.getProperty('gdslGroovy' + lane))
        String runtime = classpath(System.getProperty('gdslRuntimeClasspath'))
        String artifacts = ['domain', 'parent', 'schema'].collect { quote(new File(producer, "${it}/build/libs/${it}.jar").path) }.join(', ')
        new File(consumer, 'build.gradle') << """
dependencies { implementation files($artifacts, $runtime, $groovy) }
tasks.withType(GroovyCompile).configureEach { groovyClasspath = files($groovy) }
klumSchema.jsonSchema.bodyRootTypes.add('converterjson.RawService')
['Java', 'Static', 'Dynamic'].each { kind ->
    tasks.register(kind.toLowerCase() + 'Consumer', JavaExec) {
        dependsOn classes
        classpath = sourceSets.main.runtimeClasspath
        mainClass = 'converterjson.' + kind + 'RawConsumer'
    }
}
"""
        write(consumer, 'src/main/java/converterjson/JavaRawConsumer.java', """
package converterjson;
import groovy.lang.Closure;
import java.math.BigInteger;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
public class JavaRawConsumer {
    public static void main(String[] args) {
        Map<String, Object> tree = new LinkedHashMap<>();
        tree.put("literal.dotted.key", Arrays.asList(false, null, 0));
        RawService root = RawService.Create.FromStruct(Map.of("service-id", "root", "configuration", tree, "local-data", tree));
        if (!root.getName().equals("root") || root.getConfiguration() == tree
                || !root.getConfiguration().get("literal.dotted.key").equals(Arrays.asList(false, null, BigInteger.ZERO)))
            throw new AssertionError("JAR-only root lost RawData shape or numeric canonicalization");
        if (!root.getLocalData().equals(root.getConfiguration()) || root.getLocalData() == tree)
            throw new AssertionError("JAR-only direct local RawData field lost its supplied value");
        RawService applied = RawService.Create.With("body", new Closure<Object>(null) {
            @Override public Object call() {
                RawService_DSL.Builder<RawService> builder = (RawService_DSL.Builder<RawService>) getDelegate();
                builder.applyStruct(Map.of("configuration", tree), "java.json");
                builder.applyStruct(Map.of("settings", Map.of()), "empty.json");
                return null;
            }
        });
        if (!applied.getName().equals("body") || !applied.getConfiguration().isEmpty())
            throw new AssertionError("JAR-only active RawData method did not replace the field");
        for (String implementation : Arrays.asList("${COMPILER_IMPLEMENTATION}",
                "${PROJECTOR_IMPLEMENTATION}")) {
            try {
                Class.forName(implementation);
                throw new AssertionError("Compiler/projector leaked into the application: " + implementation);
            } catch (ClassNotFoundException expected) {
                // Applications consume the runtime and Schema artifacts only.
            }
        }
        System.out.println("JAVA-RAW-OK");
    }
}
""")
        ['Static', 'Dynamic'].each { kind ->
            write(consumer, "src/main/groovy/converterjson/${kind}RawConsumer.groovy", """
package converterjson
import groovy.transform.CompileStatic
${kind == 'Static' ? '@CompileStatic' : ''}
class ${kind}RawConsumer {
    static void main(String[] args) {
        Map<String, Object> tree = ['literal.dotted.key': [false, null, 0]]
        RawService root = RawService.Create.FromStruct(['service-id': 'root', configuration: tree, 'local-data': tree])
        assert root.name == 'root'
        assert root.configuration == ['literal.dotted.key': [false, null, BigInteger.ZERO]]
        assert !root.configuration.is(tree)
        assert root.localData == root.configuration
        assert !root.localData.is(tree)
        RawService applied = RawService.Create.With('body') {
            applyStruct([configuration: tree], 'groovy.json')
            applyStruct([settings: [:]], 'empty.json')
        }
        assert applied.name == 'body'
        assert applied.configuration.isEmpty()
        println '${kind.toUpperCase()}-RAW-OK'
    }
}
""")
        }
    }

    private void producerFixture(String lane) {
        generation = lane
        producer = new File(directory, 'producer')
        consumer = new File(directory, 'consumer')
        producer.mkdirs()
        consumer.mkdirs()
        String groovy = quote(System.getProperty('gdslGroovy' + lane))
        String compiler = classpath(System.getProperty('gdslCompilerClasspath'))
        String api = quote(System.getProperty('schemaValidationApi'))
        write(producer, 'settings.gradle', "include 'domain', 'parent', 'schema'")
        write(producer, 'build.gradle', """
subprojects {
    apply plugin: 'groovy'
    dependencies { implementation files($groovy, $compiler, $api) }
    tasks.withType(GroovyCompile).configureEach {
        groovyClasspath = files($groovy)
        groovyOptions.optimizationOptions.groovydoc = true
    }
}
project(':parent') {
    dependencies { implementation files(project(':domain').tasks.named('jar')) }
}
project(':schema') {
    dependencies {
        implementation files(project(':domain').tasks.named('jar'), project(':parent').tasks.named('jar'))
    }
}
""")
    }

    private void fixture(String lane) {
        producerFixture(lane)
        domain('PortNumber', '@Pattern(regexp="[0-9]{1,8}")')
        domain('TextOnly', '@Pattern(regexp="[0-9]{1,8}") @Struct.ConstraintProjection(Struct.ConstraintProjection.Policy.TEXT_ONLY)')
        domain('Omitted', '@Pattern(regexp="[0-9]{1,8}") @Struct.ConstraintProjection(Struct.ConstraintProjection.Policy.OMIT)')
        domain('ChildOnly', '@Pattern(regexp="[0-9]{1,8}") @Struct.ConstraintProjection(Struct.ConstraintProjection.Policy.OMIT)')
        domain('GroupRedefined', '@Pattern(regexp="[0-9]{1,8}")', '@GroupSequence({GroupRedefined.class})')
        domain('Absent', '')
        domain('Memory', '@Pattern(regexp="[0-9]+(?:\\\\.[0-9]+)?(?:[kMGTPE]|[KMGTPE]i)?")')
        domain('Flagged', '@Pattern(regexp="[0-9]{1,8}", flags=Pattern.Flag.CASE_INSENSITIVE)')
        write(producer, 'domain/src/main/groovy/converterjson/FactoryPort.groovy', '''
package converterjson
import jakarta.validation.constraints.Pattern
class FactoryPort {
    private FactoryPort() {}
    /** Factory prose must not become field prose. */
    @Deprecated
    static FactoryPort parse(@Pattern(regexp='[0-9]{1,8}') String raw) { throw new AssertionError('converter body') }
}
''')
        write(producer, 'domain/src/main/groovy/converterjson/DurationAdapter.groovy', '''
package converterjson
import java.time.Duration
import jakarta.validation.constraints.Pattern
class DurationAdapter {
    static { throw new AssertionError('adapter initialized') }
    static Duration fromString(@Pattern(regexp='[0-9]{1,8}') String value) { throw new AssertionError('adapter executed') }
    static Duration fromString(int value) { throw new AssertionError('wrong adapter overload') }
}
''')
        write(producer, 'domain/src/main/groovy/converterjson/StructuralValues.groovy', '''
package converterjson
import jakarta.validation.constraints.Pattern
interface Endpoint {}
class ConcreteEndpoint implements Endpoint {}
class EndpointAdapter {
    static ConcreteEndpoint fromString(@Pattern(regexp='[0-9]{1,8}') String value) {
        throw new AssertionError('subtype adapter executed')
    }
}
class GenericValue<T extends CharSequence> {
    GenericValue(@Pattern(regexp='[0-9]{1,8}') String value) { throw new AssertionError('generic constructor executed') }
}
''')
        write(producer, 'parent/src/main/groovy/converterjson/Base.groovy', '''
package converterjson
import com.blackbuild.klum.ast.*
import java.time.Duration
@DSL class Base {
    Duration naturalDuration
    @Converters(includeConstructors=true) Set<PortNumber> inheritedSet
    @Converters(includeConstructors=true) List<PortNumber> inheritedPorts
    @Converters(includeConstructors=true) Map<String, PortNumber> inheritedMap
    /** Inherited port prose. */
    @Struct.Name('port-number') @Struct.Examples(['1234']) @Deprecated
    @Converters(includeConstructors=true) PortNumber port
}
''')
        write(producer, 'schema/src/main/groovy/converterjson/Service.groovy', '''
package converterjson
import com.blackbuild.klum.ast.*
import jakarta.validation.constraints.Pattern
import java.time.Duration
import java.nio.file.Path
@DSL @Struct.Naming(Struct.Naming.Profile.KEBAB_CASE) class Service extends Base {
    static { throw new AssertionError('Schema initialized') }
    /** ISO-8601 duration. */
    @Converters(excludeMethods=['parse'])
    @Field(converters = [{ String value -> throw new AssertionError('closure executed') }]) Duration duration
    @Converters(excludeMethods=['parse'])
    @Field(converters = [{ String value -> throw new AssertionError('element closure executed') }]) List<Duration> intervals
    List<LocalValue> localValues
    @Converters(value=[DurationAdapter], excludeMethods=['parse']) List<Duration> adaptedValues
    List<Duration> sequenceValues
    @Converters(excludeMethods=['parse'])
    @Field(converters = [{ String value -> throw new AssertionError('Set closure executed') }]) Set<Duration> intervalSet
    Set<LocalValue> localSet
    @Converters(value=[DurationAdapter], excludeMethods=['parse']) Set<Duration> adaptedSet
    @Converters(includeConstructors=true) Set<GenericValue<String>> genericSet
    Set<Duration> sequenceSet
    Map<String, LocalValue> mapValues
    @Converters(excludeMethods=['parse'])
    @Field(converters = [{ String value -> throw new AssertionError('Map closure executed') }]) Map<String, Duration> mapIntervals
    @Converters(value=[DurationAdapter], excludeMethods=['parse']) Map<String, Duration> adaptedMap
    Map<String, Duration> sequenceMap
    Map<Integer, LocalValue> integerKeyMap
    @Field(keyMapping={ LocalValue value -> throw new AssertionError('key mapping executed') }) Map<String, LocalValue> mappedValues
    @Converters(includeConstructors=true) Map<String, GenericValue<String>> genericMap
    @Struct.Operation @Builder.Method void sequence(CharSequence value) { throw new AssertionError('CharSequence operation executed') }
    @Builder.Method void sequence(String value) { throw new AssertionError('String peer executed') }
    @Struct.Operation @Builder.Method
    <T extends CharSequence & Cloneable> void genericEndpoint(T value) { throw new AssertionError('generic operation executed') }
    @Pattern(regexp='[A-Z]{2}') LocalValue local
    /** External adapter prose. */
    @Converters(value=[DurationAdapter], excludeMethods=['parse']) Duration adapted
    @Converters(includeConstructors=true) OverloadedValue overloaded
    @Field(converters = [{ String value -> throw new AssertionError('Path closure executed') }]) Path path
    @Converters(includeConstructors=true) GenericValue<String> generic
    @Converters(includeConstructors=true) List<GenericValue<String>> genericValues
    @Converters([EndpointAdapter]) Endpoint subtype
    FactoryPort factory
    @Struct.ConstraintProjection(Struct.ConstraintProjection.Policy.OMIT) FactoryPort fieldOmit
    @Struct.ConstraintProjection(Struct.ConstraintProjection.Policy.TEXT_ONLY) FactoryPort fieldText
    @Pattern(regexp='[A-Z]{2}') FactoryPort domainPattern
    @Converters(includeConstructors=true) TextOnly textOnly
    /** Retained prose. */
    @Struct.Examples(['retained example']) @Deprecated
    @Converters(includeConstructors=true) Omitted omitted
    /** Absent constraint. */
    @Converters(includeConstructors=true) Absent absent
    @Converters(includeConstructors=true) Memory memory
    @Converters(includeConstructors=true) Flagged flagged
    @Converters(includeConstructors=true) GroupRedefined groupRedefined
    @Struct.Ignore @Converters(includeConstructors=true) PortNumber hidden
    Child child
    String calculated = { throw new AssertionError('initializer executed') }()
    @Default(code={ throw new AssertionError('default executed') }) String computed
    @PostCreate void created() { throw new AssertionError('lifecycle executed') }
    @Validate void validate() { throw new AssertionError('validator executed') }
}
class OverloadedValue {
    OverloadedValue(@Pattern(regexp='[0-9]{1,8}') String value) { throw new AssertionError('constructor executed') }
    OverloadedValue(int value) { throw new AssertionError('wrong constructor overload') }
}
class LocalValue {
    static { throw new AssertionError('local domain initialized') }
    static LocalValue fromString(@Pattern(regexp='[0-9]{1,8}') String value) {
        throw new AssertionError('local converter executed')
    }
}
@DSL class Child { @Converters(includeConstructors=true) ChildOnly childValue }
class InitializationControl {
    static void main(String[] args) { Class.forName('converterjson.PortNumber', true, InitializationControl.classLoader) }
}
''')
        consumerFixture(['converterjson.Service'])
    }

    private void consumerFixture(List<String> roots) {
        String groovy = quote(System.getProperty('gdslGroovy' + generation))
        String runtime = classpath(System.getProperty('gdslRuntimeClasspath'))
        String api = quote(System.getProperty('schemaValidationApi'))
        write(consumer, 'settings.gradle', "rootProject.name = 'converter-consumer'")
        String artifacts = ['domain', 'parent', 'schema'].collect { quote(new File(producer, "${it}/build/libs/${it}.jar").path) }.join(', ')
        write(consumer, 'build.gradle', """
plugins { id 'com.blackbuild.klum-ast-schema' }
['api', 'implementation', 'compileOnly', 'testImplementation', 'groovy'].each { configurations[it].dependencies.clear() }
repositories { maven { url = '${System.getProperty('schemaToolRepository')}' } }
klumSchema.jsonSchema {
    rootTypes.set([${roots.collect { quote(it) }.join(", ")}])
    classpath.setFrom(files($artifacts, $runtime, $groovy, $api))
}
tasks.register('initializationControl', JavaExec) {
    classpath = klumSchema.jsonSchema.classpath
    mainClass = 'converterjson.InitializationControl'
}
""")
    }

    private void domain(String name, String annotations, String classAnnotation = '') {
        write(producer, "domain/src/main/java/converterjson/${name}.java", """
package converterjson;
import com.blackbuild.klum.ast.Struct;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.GroupSequence;
import java.nio.file.Files;
import java.nio.file.Path;
import java.io.IOException;
$classAnnotation
public class $name {
    static {
        try { Files.writeString(Path.of(${quote(new File(directory, 'executed').path).replace("'", '"')}), "domain"); }
        catch (IOException error) { throw new AssertionError(error); }
        if (Boolean.parseBoolean("true")) throw new AssertionError("domain initialized");
    }
    public $name($annotations String raw) { throw new AssertionError("constructor executed"); }
}
""")
    }

    private File output() { new File(consumer, 'build/generated/klum-json-schema/converterjson.Service.schema.json') }
    private Map document() { (Map) new JsonSlurper().parse(output()) }
    private static void write(File root, String path, String text) {
        File file = new File(root, path)
        file.parentFile.mkdirs()
        file.text = text
    }
    private static String quote(String path) { "'" + path.replace('\\', '\\\\').replace("'", "\\'") + "'" }
    private static String classpath(String value) { value.split(File.pathSeparator).collect { quote(it) }.join(', ') }
    private GradleRunner runner(File project, String... arguments) {
        Properties metadata = new Properties()
        getClass().classLoader.getResourceAsStream('plugin-under-test-metadata.properties').withCloseable { metadata.load(it) }
        List<File> dependencies = metadata.getProperty('implementation-classpath').split(File.pathSeparator)
                .collect { new File(it) }.findAll { it.isFile() }
        GradleRunner.create().withProjectDir(project)
                .withPluginClasspath(dependencies + new File(System.getProperty('schemaPluginJar')))
                .withDebug(true).withArguments(arguments.toList() + ['--stacktrace', '--console=plain', '--max-workers=2'])
    }
}
