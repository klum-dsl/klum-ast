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

import org.yaml.snakeyaml.Yaml
import groovy.json.JsonSlurper
import groovy.json.JsonOutput
import spock.lang.Issue
import spock.lang.Specification
import spock.lang.TempDir

@Issue('903')
class ReleaseCiWorkflowTest extends Specification {
    File root = new File(System.getProperty('klum.repositoryRoot'))
    Map release = readWorkflow('release.yml')
    @TempDir File sandbox

    @Issue('488')
    def 'failed #failedJob cannot produce a successful publication receipt'() {
        given:
        Map jobs = release.jobs
        Map outcomes = [:]
        Set protectedOperations = []

        when:
        jobs.each { name, job ->
            List needs = job.needs == null ? [] : job.needs instanceof List ? job.needs : [job.needs]
            if (needs.any { outcomes[it] != 'success' }) {
                outcomes[name] = 'skipped'
            } else if (name == failedJob) {
                outcomes[name] = 'failure'
            } else {
                outcomes[name] = 'success'
                if (job.environment || job.uses) {
                    protectedOperations << name
                }
            }
        }

        then:
        outcomes[failedJob] == 'failure'
        outcomes['publish'] == (failedJob == 'publish' ? 'failure' : 'skipped')
        outcomes['publication-receipt'] == 'skipped'
        failedJob != 'verify-release-ci' || protectedOperations.empty
        jobs['verify-release-ci'].permissions == [contents: 'read', actions: 'read', checks: 'read']
        !jobs['verify-release-ci'].environment
        !jobs['verify-release-ci'].env
        !jobs['verify-release-ci'].toString().contains('secrets.')
        jobs['stage-pending-documentation'].uses == './.github/workflows/publish-pending-documentation.yml'
        jobs['stage-pending-documentation'].secrets == 'inherit'
        jobs['stage-pending-documentation'].if == "inputs.stage != 'milestone'"
        jobs['verify-release-ci'].if == "inputs.stage != 'milestone'"
        jobs.publish.if.contains("needs.verify-release-ci.result == 'success'")
        jobs.publish.if.contains("needs.verify-release-identity-available.result == 'success'")
        jobs.publish.if.contains("inputs.stage == 'milestone' && needs.verify-release-ci.result == 'skipped'")
        jobs.publish.if.contains("needs.stage-pending-documentation.result == 'skipped'")
        jobs.publish.if.contains("inputs.stage != 'milestone' && needs.verify-release-ci.result == 'success'")
        jobs.publish.if.contains("needs.stage-pending-documentation.result == 'success'")

        where:
        failedJob << ['verify-release-ci', 'publish']
    }

    @Issue('488')
    def 'protected recheck is the final step before publication and carries no publication credentials'() {
        given:
        Map job = release.jobs.publish
        List steps = job.steps
        Map publication = steps.last()
        Map recheck = steps[-2]

        expect:
        recheck.name == 'Recheck exact-SHA CI and SonarCloud immediately before publication'
        recheck.run.contains('node "$RUNNER_TEMP/verify-release-ci.cjs" --recheck')
        recheck.run.contains('git rev-parse HEAD')
        recheck.run.contains('git status --porcelain=v1')
        recheck.env.keySet() == ['GH_TOKEN', 'EXPECTED_COMMIT', 'SOURCE_BRANCH', 'RELEASE_VERSION',
                                'CI_RUN_ID', 'CI_RUN_ATTEMPT', 'SONAR_CHECK_ID'] as Set
        recheck.if == "inputs.stage != 'milestone'"
        !recheck.containsKey('continue-on-error')
        !job.env
        job.environment.name == '${{ needs.validate-release-input.outputs.environment }}'
        publication.run.startsWith('./gradlew publishCompleteKlumAstProduct')
        publication.env.KLUM_AST_RELEASE_AUTHORIZED == '${{ inputs.stage }}'
        job.permissions == [contents: 'read', actions: 'read', checks: 'read']
        steps[0].with.ref == '${{ github.sha }}'
        steps[1].if == "inputs.stage != 'milestone'"
        steps[1].run.contains('cp .github/scripts/verify-release-ci.cjs "$RUNNER_TEMP/verify-release-ci.cjs"')
        steps[2].with.ref == '${{ inputs.commit }}'
    }

    @Issue('488')
    def 'workflow stage admission preserves RC final gates and limits milestone to master: #stage #version #branch'() {
        given:
        File output = File.createTempFile('milestone-stage-', '.txt')
        String script = release.jobs['validate-release-input'].steps[0].run
        ProcessBuilder builder = new ProcessBuilder('bash', '-c', script).redirectErrorStream(true)
        builder.environment().putAll([RELEASE_STAGE: stage, RELEASE_VERSION: version,
                SOURCE_REF: "refs/heads/$branch".toString(), GITHUB_OUTPUT: output.path,
                DIRECT_PATCH: '', GITHUB_RUN_ATTEMPT: '1',
                EXPECTED_COMMIT: 'a' * 40, WORKFLOW_COMMIT: 'a' * 40,
                SOURCE_REPOSITORY: 'klum-dsl/klum-ast', SOURCE_REPOSITORY_ID: '40505913',
                WORKFLOW_REF: 'klum-dsl/klum-ast/.github/workflows/release.yml@refs/heads/master'])

        when:
        Process process = builder.start()
        String diagnostics = process.inputStream.text
        int exit = process.waitFor()

        then:
        assert (exit == 0) == admitted: diagnostics
        !admitted || output.text.trim() == "name=$environment"

        cleanup:
        output.delete()

        where:
        stage       | version         | branch          | admitted | environment
        'milestone' | '4.3.0-m.1'     | 'master'        | true     | 'release-candidate'
        'milestone' | '4.3.0-m.2'     | 'master'        | true     | 'release-candidate'
        'milestone' | '4.3.0-m.0'     | 'master'        | false    | ''
        'milestone' | '4.3.0-m.01'    | 'master'        | false    | ''
        'milestone' | '4.3.0-m.1'     | 'release/4.3.x' | false    | ''
        'milestone' | '4.3.0-m.1'     | 'topic'         | false    | ''
        'milestone' | '4.3.0-rc.1'    | 'master'        | false    | ''
        'milestone' | '4.3.0'         | 'master'        | false    | ''
        'candidate' | '4.3.0-m.1'     | 'master'        | false    | ''
        'final'     | '4.3.0-m.1'     | 'master'        | false    | ''
        'candidate' | '4.3.0-rc.1'    | 'master'        | true     | 'release-candidate'
        'candidate' | '4.3.0-rc.1'    | 'release/4.3.x' | true     | 'release-candidate'
        'final'     | '4.3.0'         | 'master'        | true     | 'final-release'
        'final'     | '4.3.0'         | 'release/4.3.x' | true     | 'final-release'
        'final'     | '4.3.0'         | 'release/4.2.x' | false    | ''
    }

    @Issue('488')
    def 'direct final admission binds the exception to an exact maintenance patch and first attempt'() {
        given:
        String sha = 'a' * 40
        File output = new File(sandbox, 'outputs')
        ProcessBuilder builder = new ProcessBuilder('bash', '-c', release.jobs['validate-release-input'].steps[0].run)
                .redirectErrorStream(true)
        builder.environment().putAll([RELEASE_STAGE: stage, RELEASE_VERSION: version,
                EXPECTED_COMMIT: sha, WORKFLOW_COMMIT: sha, GITHUB_OUTPUT: output.path,
                SOURCE_REF: "refs/heads/$branch".toString(), GITHUB_RUN_ATTEMPT: attempt,
                SOURCE_REPOSITORY: 'klum-dsl/klum-ast', SOURCE_REPOSITORY_ID: '40505913',
                WORKFLOW_REF: "klum-dsl/klum-ast/.github/workflows/release.yml@refs/heads/$branch".toString(),
                DIRECT_PATCH: approval.replace('SHA', sha)])

        when:
        Process process = builder.start()
        String diagnostics = process.inputStream.text

        then:
        assert (process.waitFor() == 0) == admitted: diagnostics

        where:
        stage       | version        | branch          | approval                 | attempt | admitted
        'final'     | '4.3.2'        | 'release/4.3.x' | '4.3.2@SHA'              | '1'     | true
        'final'     | '4.3.2'        | 'master'        | '4.3.2@SHA'              | '1'     | false
        'final'     | '4.3.2'        | 'release/4.2.x' | '4.3.2@SHA'              | '1'     | false
        'final'     | '4.3.0'        | 'release/4.3.x' | '4.3.0@SHA'              | '1'     | false
        'final'     | '4.0.0'        | 'release/4.0.x' | '4.0.0@SHA'              | '1'     | false
        'final'     | '4.3.02'       | 'release/4.3.x' | '4.3.02@SHA'             | '1'     | false
        'final'     | '4.3.2'        | 'release/4.3.x' | '4.3.1@SHA'              | '1'     | false
        'final'     | '4.3.2'        | 'release/4.3.x' | '4.3.2@short'            | '1'     | false
        'final'     | '4.3.2'        | 'release/4.3.x' | '4.3.2@SHA'              | '2'     | false
        'final'     | '4.3.2'        | 'release/4.3.x' | ''                       | '2'     | false
        'candidate' | '4.3.2-rc.1'   | 'release/4.3.x' | '4.3.2-rc.1@SHA'         | '1'     | false
        'candidate' | '4.3.2-rc.1'   | 'release/4.3.x' | ''                       | '2'     | false
        'milestone' | '4.3.0-m.1'    | 'master'        | '4.3.0-m.1@SHA'          | '1'     | false
        'milestone' | '4.3.0-m.1'    | 'master'        | ''                       | '2'     | true
    }

    @Issue('488')
    def 'direct patch history lookup is repeated after approval and fails closed on #history'() {
        given:
        String pending = 'a' * 40
        String rejected = 'b' * 40
        List ledger = [[path: '.nojekyll', type: 'blob'], [path: 'pending', type: 'tree', sha: pending],
                       [path: 'pending-rejected', type: 'tree', sha: rejected]]
        if (history == 'public RC') ledger << [path: '4.3.2-rc.1', type: 'tree']
        String tags = history == 'tag' ? '[{"ref":"refs/tags/v4.3.2-rc.1"}]' : '[]'
        Closure tree = { String location ->
            JsonOutput.toJson([truncated: history == 'truncated ledger' && location == 'pending', tree: [
                    [path: history == location ? '4.3.2-rc.1' : '4.3.20-rc.1']]])
        }
        File gh = new File(sandbox, 'gh')
        gh.text = """#!/bin/bash
set -eu
case "\$2" in
  */matching-refs/tags/v4.3.2-rc.) echo '$tags' ;;
  */trees/gh-pages) echo '${JsonOutput.toJson([truncated: false, tree: ledger])}' ;;
  */trees/$pending) echo '${tree('pending')}' ;;
  */trees/$rejected) ${history == 'API error' ? 'exit 1' : "echo '${tree('pending-rejected')}'"} ;;
  *) exit 1 ;;
esac
"""
        assert gh.setExecutable(true)
        Map preflight = release.jobs['verify-release-identity-available'].steps.last()
        Map recheck = release.jobs.publish.steps[-3]
        ProcessBuilder builder = new ProcessBuilder('bash', '-c', preflight.run).redirectErrorStream(true)
        builder.environment().putAll([PATH: "$sandbox.path:${System.getenv('PATH')}".toString(),
                RELEASE_VERSION: '4.3.2', GITHUB_REPOSITORY: 'test/repo'])

        when:
        Process process = builder.start()
        String diagnostics = process.inputStream.text

        then:
        assert (process.waitFor() == 0) == admitted: diagnostics
        preflight == recheck
        preflight.if == "inputs.direct_patch != ''"
        release.jobs.publish.name.contains('direct patch {0}')
        release.jobs.publish.steps.find { it.name == 'Verify the authorized source commit' }.run
                .contains('elif [[ "$GITHUB_RUN_ATTEMPT" != 1 ]]')

        where:
        history            | admitted
        'unrelated'        | true
        'tag'              | false
        'public RC'        | false
        'pending'          | false
        'pending-rejected' | false
        'truncated ledger' | false
        'API error'        | false
    }

    @Issue('488')
    def 'publication eligibility preserves the #stage qualification boundary'() {
        given:
        Map states = ['validate-release-input': 'success', 'verify-release-identity-available': 'success',
                      'verify-release-ci': ci, 'stage-pending-documentation': documentation]
        String condition = release.jobs.publish.if.replace('always()', 'true').replace('cancelled()', 'false')
                .replace('inputs.stage', "'$stage'")
        states.each { name, result -> condition = condition.replace("needs.${name}.result", "'$result'") }
        String preflight = release.jobs['verify-release-ci'].if.replace('inputs.stage', "'$stage'")
        String recheck = release.jobs.publish.steps.find {
            it.name == 'Recheck exact-SHA CI and SonarCloud immediately before publication'
        }.if.replace('inputs.stage', "'$stage'")

        when:
        boolean eligible = new GroovyShell().evaluate(condition)

        then:
        eligible == admitted
        new GroovyShell().evaluate(preflight) == (stage != 'milestone')
        new GroovyShell().evaluate(recheck) == (stage != 'milestone')
        !release.jobs.publish.steps.last().env.containsKey('GH_TOKEN')

        where:
        stage       | ci        | documentation | admitted
        'milestone' | 'skipped' | 'skipped'     | true
        'candidate' | 'failure' | 'skipped'     | false
        'final'     | 'success' | 'success'     | true
    }

    @Issue('488')
    def 'milestone rejects unauthorized source identity: #field'() {
        given:
        Map environment = [RELEASE_STAGE: 'milestone', RELEASE_VERSION: '4.3.0-m.1', SOURCE_REF: 'refs/heads/master',
                EXPECTED_COMMIT: 'a' * 40, WORKFLOW_COMMIT: 'a' * 40,
                SOURCE_REPOSITORY: 'klum-dsl/klum-ast', SOURCE_REPOSITORY_ID: '40505913',
                WORKFLOW_REF: 'klum-dsl/klum-ast/.github/workflows/release.yml@refs/heads/master',
                GITHUB_OUTPUT: new File(sandbox, 'outputs').path]
        environment[field] = invalid
        ProcessBuilder builder = new ProcessBuilder('bash', '-c', release.jobs['validate-release-input'].steps[0].run)
                .redirectErrorStream(true)
        builder.environment().putAll(environment)

        when:
        Process process = builder.start()
        process.inputStream.text
        int exit = process.waitFor()

        then:
        exit != 0
        !new File(sandbox, 'outputs').exists()

        where:
        field                  | invalid
        'EXPECTED_COMMIT'      | 'short'
        'WORKFLOW_COMMIT'      | 'b' * 40
        'SOURCE_REPOSITORY'    | 'fork/klum-ast'
        'SOURCE_REPOSITORY_ID' | '1'
        'WORKFLOW_REF'         | 'klum-dsl/klum-ast/.github/workflows/release.yml@refs/heads/topic'
    }

    @Issue('488')
    def 'successful #stage receipt preserves identity and its actual completion semantics'() {
        given:
        String sha = 'a' * 40
        File summary = new File(sandbox, 'summary')
        ProcessBuilder builder = new ProcessBuilder('bash', '-c', release.jobs['publication-receipt'].steps[0].run)
                .directory(sandbox).redirectErrorStream(true)
        builder.environment().putAll([RELEASE_STAGE: stage, RELEASE_VERSION: version,
                EXPECTED_COMMIT: sha, SOURCE_BRANCH: 'master', WORKFLOW_COMMIT: sha,
                GITHUB_RUN_ID: '123', GITHUB_RUN_ATTEMPT: '1', GITHUB_STEP_SUMMARY: summary.path])

        when:
        Process process = builder.start()
        String diagnostics = process.inputStream.text
        int exit = process.waitFor()

        then:
        assert exit == 0: diagnostics
        Map receipt = new JsonSlurper().parse(new File(sandbox, 'publication-receipt/publication.json')) as Map
        receipt.stage == stage
        receipt.version == version
        receipt.sha == sha
        receipt.workflowSha == sha
        receipt.outcome == outcome
        summary.text.contains('public availability proof pending') == pending
        release.jobs['publication-receipt'].needs == 'publish'
        !release.jobs['publication-receipt'].containsKey('if')

        where:
        stage       | version      | outcome                                         | pending
        'milestone' | '4.3.0-m.1' | 'published; experimental and unqualified'        | false
        'candidate' | '4.3.0-rc.1'| 'published; public availability proof pending'   | true
    }

    @Issue('1072')
    def 'reviewed CI execution contract preserves the single job commands actions and worker limits'() {
        given:
        Map ci = readWorkflow('ci.yml')
        List steps = ci.jobs.build.steps

        expect:
        ci.jobs.keySet() == ['build'] as Set
        !ci.jobs.build.strategy
        ci.jobs.build.'runs-on' == 'ubuntu-latest'
        steps.collect { it.name ?: it.uses } == ['actions/checkout@v7', 'Set up JDK 17', 'Setup Gradle',
                'Cache SonarCloud packages', 'Build with Gradle', 'Qualify annotation propagation artifacts',
                'Publish Test Report', 'Archive compatibility-lane evidence',
                'Verify published documentation landing routes', 'Archive test classes']
        steps[1].with.'java-version'.trim() == '17'
        steps[1].uses == 'actions/setup-java@v5'
        steps[2].uses == 'gradle/actions/setup-gradle@v6'
        steps[3].uses == 'actions/cache@v6'
        steps[4].run.trim() == './gradlew check --scan sonar --info'
        steps[5].run.trim() == './gradlew :klum-ast:annotationPropagationArtifactsGroovy3 ' +
                ':klum-ast:annotationPropagationArtifactsGroovy4 :klum-ast:annotationPropagationArtifactsGroovy5 --no-parallel --max-workers=2'
        steps[6].uses == 'mikepenz/action-junit-report@v6'
        steps[7].uses == 'actions/upload-artifact@v7'
        steps[7].with.'if-no-files-found' == 'error'
        steps[8].run == 'bash .github/scripts/test-write-documentation-landing.sh'
        steps[9].if == 'failure()'
        !release.toString().contains('annotationPropagationArtifacts')
        !release.toString().contains('./gradlew check')
    }

    @Issue('1127')
    def 'metadata gate cannot emit a skipped qualification context or cancel meaningful work'() {
        when:
        Map workflow = readWorkflow('pr-qualification.yml')
        Map gate = workflow.jobs.event
        Map qualification = workflow.jobs.qualification

        then:
        !workflow.concurrency
        gate.name == 'PR event classification'
        gate.if == "github.event_name == 'pull_request'"
        gate.permissions == [contents: 'read', 'pull-requests': 'read']
        !gate.concurrency
        gate.steps[0].with.ref == '${{ github.event.pull_request.base.sha }}'
        gate.steps[0].with.'persist-credentials' == false
        gate.steps[0].'continue-on-error'
        gate.steps[1].run == 'node .github/scripts/pr-qualification.cjs event'
        gate.steps[1].env == [GH_TOKEN: '${{ github.token }}']
        gate.steps[1].if == "steps.tooling.outcome == 'success'"
        gate.steps[1].'continue-on-error'
        gate.steps[2].if == "steps.event.outcome != 'success'"
        gate.outputs.metadata_only == "\${{ steps.event.outcome == 'success' && steps.event.outputs.metadata_only || 'false' }}"
        gate.outputs.concurrency_group == "\${{ steps.event.outcome == 'success' && steps.event.outputs.concurrency_group || '' }}"
        qualification.needs == 'event'
        qualification.name == "\${{ needs.event.result == 'success' && needs.event.outputs.metadata_only == 'true' && 'Metadata edit (no qualification)' || needs.event.result == 'success' && needs.event.outputs.draft_preview == 'true' && 'Draft deferred (no qualification)' || 'PR qualification' }}"
        qualification.if == "always() && (needs.event.result != 'success' || (needs.event.outputs.metadata_only != 'true' && needs.event.outputs.draft_preview != 'true'))"
        qualification.concurrency.group == "\${{ needs.event.outputs.concurrency_group || format('klum-pr-qualification-ready-run-{0}-{1}', github.run_id, github.run_attempt) }}"
        qualification.concurrency.'cancel-in-progress' == false
        !readWorkflow('ci.yml').concurrency
        !readWorkflow('ci.yml').jobs.build.concurrency
        release.concurrency == [group: 'publish-${{ inputs.version }}', 'cancel-in-progress': false]
    }

    @Issue('1127')
    def 'draft preview has a bounded advisory scope and no product or credential-bearing commands'() {
        given:
        Map workflow = readWorkflow('pr-qualification.yml')
        Map preview = workflow.jobs['draft-preview']
        Map triggers = workflow.on ?: workflow[true]
        List steps = preview.steps

        expect:
        triggers.pull_request.types == ['opened', 'synchronize', 'reopened', 'edited', 'ready_for_review']
        triggers.merge_group.types == ['checks_requested']
        workflow.permissions == [contents: 'read', actions: 'read', checks: 'write', 'pull-requests': 'read']
        preview.name == 'KlumAST draft preview (advisory)'
        preview.needs == 'event'
        preview.'timeout-minutes' == 3
        preview.permissions == [contents: 'read']
        preview.concurrency.group.contains('needs.event.outputs.concurrency_group')
        preview.concurrency.group.contains('klum-pr-qualification-preview-run-')
        preview.concurrency.'cancel-in-progress' == false
        steps.take(2).every { it.uses == 'actions/checkout@v7' && it.with.'persist-credentials' == false && it.with.'fetch-depth' == 0 }
        steps[1].with.ref == '${{ github.event.pull_request.base.sha }}'
        !steps.any { it.env }
        steps.find { it.name == 'Advisory whitespace and base Node checks' }.run ==
                'node "${{ steps.tooling.outputs.script }}" preview'
        steps.size() == 4
        !preview.toString().contains('secrets.')
        !steps.any { it.uses?.contains('junit') || it.uses?.contains('upload-artifact') || it.run?.contains('./gradlew') }
        !steps.any { it.get('continue-on-error') }
        workflow.jobs.qualification.steps.find { it.name == 'Check live ready identity' }.if ==
                "github.event_name == 'pull_request' && needs.event.outputs.timing_policy == 'draft-preview-v1'"
        !workflow.jobs.qualification.steps.find { it.name == 'Check live ready identity' }.get('continue-on-error')
        workflow.jobs.qualification.steps.findIndexOf { it.name == 'Check live ready identity' } <
                workflow.jobs.qualification.steps.findIndexOf { it.name == 'Build with Gradle' }
    }

    @Issue('1127')
    def 'actual event predicates keep omitted jobs truthfully named in one expression control'() {
        given:
        Map workflow = readWorkflow('pr-qualification.yml')
        Map qualification = workflow.jobs.qualification
        Map preview = workflow.jobs['draft-preview']
        Map expressions = [qualificationName: qualification.name[3..-3], qualification: qualification.if, preview: preview.if]
        List cases = [
                ['success', 'true', 'false', 'Metadata edit (no qualification)', false, false],
                ['success', 'false', 'true', 'Draft deferred (no qualification)', false, true],
                ['success', 'false', 'false', 'PR qualification', true, false],
                ['success', '', '', 'PR qualification', true, false],
                ['failure', 'true', 'true', 'PR qualification', true, false],
                ['skipped', '', '', 'PR qualification', true, false]]
        List inputs = cases.collect { row ->
            [event: [result: row[0], outputs: [metadata_only: row[1], draft_preview: row[2]]]]
        }
        List expected = cases.collect { row ->
            [qualificationName: row[3], qualification: row[4], preview: row[5]]
        }
        // Evaluate this workflow's actual &&/|| expressions with Node operand semantics in one process.
        Process process = new ProcessBuilder('node', '-e',
                'const cases=JSON.parse(process.argv[1]),expressions=JSON.parse(process.argv[2]); const always=()=>true;' +
                'console.log(JSON.stringify(cases.map(needs=>Object.fromEntries(Object.entries(expressions).map(([k,v])=>[k,eval(v)])))))',
                JsonOutput.toJson(inputs), JsonOutput.toJson(expressions)).redirectErrorStream(true).start()

        when:
        String output = process.inputStream.text
        int exit = process.waitFor()

        then:
        assert exit == 0: output
        new JsonSlurper().parseText(output) == expected
    }

    @Issue('1127')
    def 'PR full qualification preserves the push producers and reporting contracts'() {
        given:
        List push = readWorkflow('ci.yml').jobs.build.steps
        List pullRequest = readWorkflow('pr-qualification.yml').jobs.qualification.steps
        List names = ['Build with Gradle', 'Qualify annotation propagation artifacts', 'Publish Test Report',
                      'Archive compatibility-lane evidence', 'Verify published documentation landing routes']

        when:
        boolean producersMatch = names.every { name ->
            Map producer = push.find { it.name == name }
            List matches = pullRequest.findAll { it.name == name }
            matches.size() == 1 && matches[0].run == producer.run && matches[0].uses == producer.uses &&
                    matches[0].with == producer.with && matches[0].env == producer.env &&
                    matches[0].if.contains("steps.route.outputs.lane != 'docs'") &&
                    !matches[0].get('continue-on-error')
        }

        then:
        producersMatch
        pullRequest.find { it.name == 'Build with Gradle' }.run.contains('check --scan sonar')
        pullRequest.find { it.name == 'Qualify annotation propagation artifacts' }.run.contains('--no-parallel --max-workers=2')
        ['junit', 'compatibility'].every { id ->
            pullRequest.find { it.id == id }.if ==
                    "(success() || failure()) && (steps.route.outcome != 'success' || steps.route.outputs.lane != 'docs') && " +
                    "(steps.build.outcome == 'success' || steps.build.outcome == 'failure')"
        }
        pullRequest.find { it.name == 'Confirm selected validation' }.if == 'always()'
    }

    @Issue('488')
    def 'REL-1 retains a truthful receipt before starting its isolated initial observation'() {
        given:
        Map receipt = release.jobs['publication-receipt']
        Map observer = release.jobs['prove-public-availability']
        List publicationSteps = release.jobs.publish.steps

        expect:
        release.jobs.keySet() == ['validate-release-input', 'verify-release-identity-available',
                'verify-release-ci', 'stage-pending-documentation', 'publish', 'publication-receipt',
                'prove-public-availability'] as Set
        release.jobs.publish.needs == ['validate-release-input', 'verify-release-identity-available',
                'verify-release-ci', 'stage-pending-documentation']
        receipt.needs == 'publish'
        !receipt.containsKey('if')
        !receipt.environment
        receipt.permissions == [contents: 'read']
        receipt.'timeout-minutes' == 5
        receipt.steps.size() == 2
        receipt.steps[0].run.contains("outcome='published; public availability proof pending'")
        receipt.steps[0].run.contains("outcome='published; experimental and unqualified'")
        receipt.steps[0].env.EXPECTED_COMMIT == '${{ inputs.commit }}'
        receipt.steps[0].env.RELEASE_STAGE == '${{ inputs.stage }}'
        receipt.steps[0].env.RELEASE_VERSION == '${{ inputs.version }}'
        receipt.steps[0].env.SOURCE_BRANCH == '${{ github.ref_name }}'
        receipt.steps[0].run.contains('$GITHUB_RUN_ID.$GITHUB_RUN_ATTEMPT')
        receipt.steps[0].run.contains('$GITHUB_STEP_SUMMARY')
        receipt.steps[1].with.name == 'publication-receipt-${{ github.run_id }}.${{ github.run_attempt }}'
        receipt.steps[1].with.'if-no-files-found' == 'error'
        !receipt.toString().contains('secrets.')
        observer.needs == 'publication-receipt'
        observer.if == "inputs.stage != 'milestone'"
        !observer.env
        !observer.environment
        observer.permissions == [contents: 'read']
        !observer.toString().contains('secrets.')
        !observer.toString().contains('github.token')
        !observer.toString().contains('setup-gradle')
        observer.'timeout-minutes' > 120
        receipt.outputs.artifact_id == '${{ steps.upload.outputs.artifact-id }}'
        observer.steps[0].run.contains('"$GITHUB_RUN_ATTEMPT" != 1')
        observer.steps[1].with.'artifact-ids' == '${{ needs.publication-receipt.outputs.artifact_id }}'
        observer.steps.findAll { it.uses?.startsWith('actions/checkout@') }*.with*.ref ==
                ['${{ github.sha }}', '${{ inputs.commit }}']
        observer.steps.findAll { it.uses?.startsWith('actions/checkout@') }.every {
            it.with.'persist-credentials' == false
        }
        observer.steps.find { it.id == 'proof' }.run.contains('--timeout-seconds 7200 --poll-seconds 600')
        observer.steps.find { it.id == 'proof' }.run.contains('.receiptRun == $run')
        observer.steps.find { it.id == 'evidence' }.if.startsWith('always()')
        observer.steps.find { it.id == 'evidence' }.with.name == 'public-availability-${{ github.run_id }}.${{ github.run_attempt }}'
        observer.steps.find { it.id == 'evidence' }.with.'if-no-files-found' == 'error'
        observer.steps.last().run.contains('"$PROOF" == success && "$EVIDENCE" == success')
        observer.steps.last().run.contains('Do not tag or create a release')
        !release.toString().contains('sleep ')
        !release.toString().contains('seq 1 12')
        !release.toString().contains('release/maven-consumer')
        !release.toString().contains('release/plugin-consumer')
        publicationSteps.any { it.name == 'Require every protected credential before publication' }
        publicationSteps.any { it.name == 'Recheck the pending documentation handoff' }
        publicationSteps.any { it.name == 'Recheck remote release identity availability' }
        publicationSteps.last().env.keySet() == ['KLUM_AST_RELEASE_AUTHORIZED',
                'ORG_GRADLE_PROJECT_sonatypeUsername', 'ORG_GRADLE_PROJECT_sonatypePassword',
                'ORG_GRADLE_PROJECT_signingKey', 'ORG_GRADLE_PROJECT_signingPassword',
                'GRADLE_PUBLISH_KEY', 'GRADLE_PUBLISH_SECRET'] as Set
    }

    @Issue('488')
    def 'REL-2 independently validates the manual record before a fresh proof and Pages promotion'() {
        given:
        Map proof = readWorkflow('verify-public-release.yml')
        Map resolve = proof.jobs.resolve
        String policy = new File(root, 'RELEASING.md').text

        expect:
        proof.jobs['validate-release-record'].needs == 'validate-identity'
        resolve.needs == ['validate-identity', 'validate-release-record']
        resolve.steps.find { it.name == 'Resolve the complete public product with clean caches' }.run
                .contains('-p release/consumer verifyPublicProduct')
        resolve.steps.find { it.name == 'Resolve the complete public product with clean caches' }.env
                .GRADLE_USER_HOME == '${{ runner.temp }}/gradle-user-home'
        proof.jobs['promote-public-documentation'].needs == 'resolve'
        proof.jobs['promote-public-documentation'].with.proof_run == '${{ needs.resolve.outputs.proof_run }}'
        !resolve.toString().contains('publication-receipt')
        policy.indexOf('### Local public availability proof') < policy.indexOf('After that proof succeeds')
        policy.replaceAll(/\s+/, ' ').contains('Only `public-availability-proved` permits the next manual record step')
    }

    @Issue(['488', '1114', '1123'])
    def 'isolated consumers retain all public coordinates and Portal markers without local fallback'() {
        given:
        String portal = new File(root, 'release/plugin-consumer/settings.gradle').text
        List<Set> inventories = ['maven-consumer', 'consumer'].collect {
            String build = new File(root, "release/$it/build.gradle").text
            (build =~ /com\.blackbuild\.klum\.ast:([a-z-]+):/).collect { match -> match[1] } as Set
        }
        Set expectedCoordinates = ['klum-ast-bom', 'klum-ast-annotations', 'klum-ast', 'klum-ast-runtime',
                                   'klum-ast-json-schema-tool', 'klum-ast-gdsl-metadata', 'klum-ast-test-support',
                                   'klum-ast-jackson', 'klum-ast-yaml', 'klum-ast-bean-validation',
                                   'klum-ast-gradle-plugin'] as Set
        Set markers = (portal =~ /id "([a-z.-]+)" version releaseVersion/).collect { it[1] } as Set
        List settings = ['maven-consumer', 'plugin-consumer'].collect {
            new File(root, "release/$it/settings.gradle").text
        }

        expect:
        inventories == [expectedCoordinates, expectedCoordinates]
        markers ==
                ['com.blackbuild.klum-ast-schema', 'com.blackbuild.klum-ast-model', 'com.blackbuild.convention.groovy'] as Set
        settings[0].count('mavenCentral()') == 1
        !settings[0].contains('gradlePluginPortal()')
        settings[1].count('gradlePluginPortal()') == 1
        !settings[1].contains('mavenCentral()')
        settings.every { !it.contains('mavenLocal') && !it.contains('includeBuild') && !it.contains('url') }
    }

    @Issue('488')
    def 'local public availability monitor handles failures deadlines and clean consumer isolation'() {
        when:
        Process process = new ProcessBuilder('node', '--test', '--test-reporter=tap', '.github/scripts/prove-public-availability.test.cjs')
                .directory(root).redirectErrorStream(true).start()
        String output = process.inputStream.text
        int result = process.waitFor()

        then:
        result == 0
        output.contains('# fail 0')
    }

    Map readWorkflow(String name) {
        new Yaml().load(new File(root, '.github/workflows/' + name).text) as Map
    }
}
