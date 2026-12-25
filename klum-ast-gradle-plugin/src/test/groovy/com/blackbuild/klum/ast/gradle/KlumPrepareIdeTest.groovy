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

import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.internal.GradleInternal
import org.gradle.testfixtures.ProjectBuilder
import spock.lang.Issue
import spock.lang.Specification

@Issue('1196')
class KlumPrepareIdeTest extends Specification {

    def "Schema contributes the existing aggregate and only selected JSON producers in either plugin order"() {
        given:
        Project root = ProjectBuilder.builder().build()
        Project schema = ProjectBuilder.builder().withName('schema').withParent(root).build()
        if (hostFirst) {
            root.pluginManager.apply('com.blackbuild.takt.ide')
        }
        schema.pluginManager.apply(KlumAstSchemaPlugin)
        if (!hostFirst) {
            root.pluginManager.apply('com.blackbuild.takt.ide')
        }
        def prepareIde = root.tasks.named('prepareIde').get()

        when:
        schema.klumSchema.jsonSchema.rootTypes.addAll(schema.provider { roots })
        schema.klumSchema.jsonSchema.bodyRootTypes.addAll(schema.provider { bodies })

        then:
        prepareIde.taskDependencies.getDependencies(prepareIde)*.path as Set == expected as Set
        !schema.tasks.names.contains('prepareIde')
        schema.tasks.names.contains('generateKlumJsonSchema')

        where:
        hostFirst | roots               | bodies              | expected
        true      | []                  | []                  | [':generateAllKlumDslSourceMirrors']
        true      | ['example.Service'] | []                  | [':generateAllKlumDslSourceMirrors', ':schema:generateKlumJsonSchema']
        false     | []                  | ['example.Service'] | [':generateAllKlumDslSourceMirrors', ':schema:generateKlumJsonSchema']
    }

    def "Schema leaves preparation to the explicitly applied root host"() {
        given:
        Project root = ProjectBuilder.builder().build()
        Project schema = ProjectBuilder.builder().withParent(root).build()

        when:
        schema.pluginManager.apply(KlumAstSchemaPlugin)

        then:
        !root.tasks.names.contains('prepareIde')
        !root.pluginManager.hasPlugin('com.blackbuild.takt.ide')
        root.tasks.names.contains('generateAllKlumDslSourceMirrors')
    }

    def "binary Model contributes GDSL materialization only when enabled (#enabled)"() {
        given:
        Project root = ProjectBuilder.builder().build()
        Project model = ProjectBuilder.builder().withName('model').withParent(root).build()
        root.pluginManager.apply('com.blackbuild.takt.ide')
        model.pluginManager.apply(KlumAstModelPlugin)
        model.klumModel.gdsl.enabled.set(enabled)
        model.dependencies.add('schemas', 'example:environment-schema:1.0')
        model.dependencies.add('klumGdsl', 'example:environment-schema')
        model.configurations.configureEach { configuration ->
            configuration.incoming.beforeResolve {
                throw new AssertionError("Unexpected resolution of ${configuration.name}")
            }
        }

        when:
        // ProjectBuilder does not fire the build-wide lifecycle event.
        GradleInternal gradle = root.gradle as GradleInternal
        gradle.buildListenerBroadcaster.projectsEvaluated(gradle)
        def prepareIde = root.tasks.named('prepareIde').get()

        then:
        prepareIde.taskDependencies.getDependencies(prepareIde)*.path == expected

        where:
        enabled | expected
        false   | []
        true    | [':materializeKlumDslGdsl']
    }

    // Test double for the plugin ID/task-name boundary. The public plugin is qualified in a separate consumer.
    static class TestHostPlugin implements Plugin<Project> {
        @Override
        void apply(Project project) {
            project.tasks.register('prepareIde')
        }
    }
}
