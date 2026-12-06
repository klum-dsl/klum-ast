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

import com.fasterxml.jackson.databind.ObjectMapper
import com.networknt.schema.SchemaRegistry
import com.networknt.schema.SpecificationVersion
import org.gradle.testfixtures.ProjectBuilder
import spock.lang.Issue
import spock.lang.See
import spock.lang.Specification
import spock.lang.Tag
import spock.lang.TempDir

import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.TimeUnit

@Issue('1114')
@Tag('documentary')
class YamlArtifactDocumentaryTest extends Specification {
    @TempDir Path root

    @See('https://github.com/klum-dsl/klum-ast/blob/master/docs/user/Structured-Input.md#adopt-yaml-for-a-schema')
    def 'an explicit schema validator checks the parsed body for Struct.Required'() {
        given:
        Path groovy = Path.of(System.getProperty('gdslGroovy3'))
        List<Path> compiler = paths('gdslCompilerClasspath') + [groovy]
        List<Path> runtime = paths('gdslRuntimeClasspath') + [groovy]
        Path schema = packageArtifact('schema', compiler, runtime, ['Service.groovy'], [], null)
        def project = ProjectBuilder.builder().withProjectDir(root.toFile()).build()
        def projectSchema = project.tasks.create('generateKlumJsonSchema', GenerateKlumJsonSchema)
        projectSchema.toolClasspath.setFrom(System.getProperty('schemaPluginJar'))
        projectSchema.classpath.from((runtime + [schema])*.toFile())
        projectSchema.rootTypes.set([] as Set)
        projectSchema.bodyRootTypes.set(['fixture.yaml.schema.Service'] as Set)
        projectSchema.outputDirectory.set(root.resolve('json-schema').toFile())
        projectSchema.generate()
        String document = Files.readString(root.resolve('json-schema/fixture.yaml.schema.Service.builder-body.schema.json'))
        def validator = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12).getSchema(document)
        def mapper = new ObjectMapper()

        expect:
        new URLClassLoader(paths('yamlConsumerClasspath').collect { it.toUri().toURL() } as URL[],
                getClass().classLoader).withCloseable { artifacts ->
            def yaml = artifacts.loadClass('com.blackbuild.klum.ast.yaml.KlumYaml').builder().build()
            def omitted = validator.validate(mapper.valueToTree(yaml.parse('{}', 'service.yaml')))
            assert omitted*.keyword == ['required']
            assert omitted*.property == ['host']
            assert validator.validate(mapper.valueToTree(yaml.parse('host: yes', 'service.yaml'))).empty
            true
        }
    }

    @See(['https://github.com/klum-dsl/klum-ast/blob/master/docs/user/Yaml-Parsing.md#construct-a-model-from-yaml',
          'https://github.com/klum-dsl/klum-ast/blob/master/docs/user/Jackson-Integration.md#in-memory-effective-value-projection'])
    def 'separately packaged Java and Groovy #generation YAML consumers preserve construction boundaries'() {
        given:
        Path groovy = Path.of(System.getProperty("gdslGroovy$generation"))
        List<Path> compiler = paths('gdslCompilerClasspath') + [groovy]
        List<Path> runtime = paths('gdslRuntimeClasspath') + [groovy]
        List<Path> yaml = paths('yamlConsumerClasspath')
        Path codec = yaml.find { it.fileName.toString().startsWith('klum-ast-yaml-') }
        List<Path> engine = yaml - [codec]
        boolean named = generation != '3'
        Path schema = packageArtifact('schema', compiler, runtime, ['Service.groovy'], [],
                named ? '''
                module fixture.yaml.schema {
                    requires com.blackbuild.klum.ast.runtime;
                    exports fixture.yaml.schema;
                    opens fixture.yaml.schema to com.blackbuild.klum.ast.runtime, org.apache.groovy;
                }
                '''.stripIndent() : null)
        List<Path> clientApi = runtime + [schema, codec]
        Path client = packageArtifact('client', clientApi, clientApi, ['GroovyClient.groovy'], ['Main.java'],
                named ? '''
                module fixture.yaml.client {
                    requires fixture.yaml.schema;
                    requires com.blackbuild.klum.ast.runtime;
                    requires com.blackbuild.klum.ast.yaml;
                    opens fixture.yaml.client to org.apache.groovy;
                }
                '''.stripIndent() : null)
        List<Path> launch = clientApi + engine + [client]

        expect:
        (compiler + launch).every { it.fileName.toString().endsWith('.jar') }
        runtime.every { !it.fileName.toString().startsWith('snakeyaml') && !it.fileName.toString().startsWith('klum-ast-yaml') }
        engine*.fileName*.toString() == ['snakeyaml-engine-3.2.jar']
        execute('java', ['-cp', pathString(launch), 'fixture.yaml.client.Main']).trim() == 'yaml-consumer=passed'

        and:
        !named || execute('java', ['--module-path', pathString(launch),
                '-m', 'fixture.yaml.client/fixture.yaml.client.Main']).trim() == 'yaml-consumer=passed'
        !named || execute('java', ['--module-path', pathString(clientApi + [client]),
                '-m', 'fixture.yaml.client/fixture.yaml.client.Main'], false).contains('Module org.snakeyaml.engine not found')

        when:
        List<Path> jackson = paths('yamlJacksonClasspath')
        Path descriptor = packageArtifact('descriptor', compiler, runtime, ['Descriptor.groovy'], [], null)
        List<Path> descriptorApi = launch + jackson + [descriptor, Path.of(System.getProperty('yamlClassicReaderJar'))]
        Path producer = packageArtifact('producer', descriptorApi, descriptorApi, [], ['DescriptorClient.java'], null)
        String result = execute('java', ['-cp', pathString(descriptorApi + [producer]),
                'fixture.yaml.client.DescriptorClient', root.resolve('package.yaml').toString()])

        then:
        result.trim() == 'descriptor-consumer=passed'

        where:
        generation << ['3', '4', '5']
    }

    private Path packageArtifact(String name, List<Path> compiler, List<Path> modulePath, List<String> groovySources,
                                 List<String> javaSources, String descriptor) {
        Path sources = Files.createDirectory(root.resolve(name + '-sources'))
        Path output = Files.createDirectory(root.resolve(name + '-classes'))
        List<String> groovyInputs = groovySources.collect { copyFixture(sources, it) }
        if (groovyInputs) {
            execute('java', ['-cp', pathString(compiler), 'org.codehaus.groovy.tools.FileSystemCompiler',
                    '-cp', pathString(compiler), '--encoding', 'UTF-8', '-d', output.toString()] + groovyInputs)
        }
        List<String> javaInputs = javaSources.collect { copyFixture(sources, it) }
        if (descriptor != null) {
            Path moduleInfo = Files.writeString(sources.resolve('module-info.java'), descriptor)
            execute('javac', ['--release', '17', '-encoding', 'UTF-8', '--module-path', pathString(modulePath),
                    '-d', output.toString(), moduleInfo.toString()] + javaInputs)
        } else if (javaInputs) {
            execute('javac', ['--release', '17', '-encoding', 'UTF-8', '-cp', pathString(modulePath + [output]),
                    '-d', output.toString()] + javaInputs)
        }
        Path archive = root.resolve("fixture.yaml.${name}.jar")
        execute('jar', ['--create', '--file', archive.toString(), '-C', output.toString(), '.'])
        archive
    }

    private String copyFixture(Path directory, String name) {
        Path target = directory.resolve(name)
        getClass().getResourceAsStream("/yaml-consumer/$name").withCloseable { Files.copy(it, target) }
        target.toString()
    }

    private static List<Path> paths(String property) {
        System.getProperty(property).split(File.pathSeparator).collect { Path.of(it) }
    }

    private static String pathString(List<Path> inputs) {
        inputs*.toString().join(File.pathSeparator)
    }

    private String execute(String tool, List<String> arguments, boolean success = true) {
        List<String> command = [Path.of(System.getProperty('java.home'), 'bin', tool).toString()] + arguments
        Path log = Files.createTempFile(root, tool, '.log')
        def builder = new ProcessBuilder(command).redirectErrorStream(true).redirectOutput(log.toFile())
        builder.environment().remove('CLASSPATH')
        Process process = builder.start()
        if (!process.waitFor(45, TimeUnit.SECONDS)) {
            process.destroyForcibly()
            throw new AssertionError((Object) "Timed out: $command\n${Files.readString(log)}")
        }
        String output = Files.readString(log)
        assert (process.exitValue() == 0) == success: "$command\n$output"
        output
    }
}
