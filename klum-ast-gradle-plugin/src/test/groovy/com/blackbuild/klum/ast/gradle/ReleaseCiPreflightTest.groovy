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

import groovy.json.JsonOutput
import groovy.json.JsonSlurper
import spock.lang.Issue
import spock.lang.Specification
import spock.lang.TempDir
import org.yaml.snakeyaml.Yaml

import java.util.concurrent.TimeUnit

@Issue('903')
class ReleaseCiPreflightTest extends Specification {
    static final String SHA = 'a' * 40
    static final String TIP = 'b' * 40
    static final String REPO = '/repos/klum-dsl/klum-ast'
    File root = new File(System.getProperty('klum.repositoryRoot'))
    Map fixture
    @TempDir File sandbox

    def setup() {
        def repository = [id: 40505913, full_name: 'klum-dsl/klum-ast']
        def run = [id: 100, workflow_id: 23237467, path: '.github/workflows/ci.yml',
                   repository: repository, head_repository: repository, event: 'push', head_branch: 'master',
                   head_sha: SHA, created_at: '2026-10-16T10:00:00Z', run_attempt: 1,
                   status: 'completed', conclusion: 'success']
        def steps = ['Build with Gradle', 'Qualify annotation propagation artifacts',
                     'Publish Test Report', 'Archive compatibility-lane evidence'].withIndex().collect { name, i ->
            [name: name, number: i + 6, status: 'completed', conclusion: 'success']
        }
        fixture = [identity: [repository: 'klum-dsl/klum-ast', sha: SHA, branch: 'master', version: '4.1.0-rc.1'], responses: [
            (REPO): [body: repository],
            (REPO + '/commits/' + SHA): [body: [sha: SHA]],
            (REPO + '/branches/master'): [body: [name: 'master', commit: [sha: TIP]]],
            (REPO + '/compare/' + SHA + '...' + TIP): [body: [status: 'ahead', base_commit: [sha: SHA], merge_base_commit: [sha: SHA]]],
            (REPO + '/actions/workflows/23237467'): [body: [id: 23237467, path: '.github/workflows/ci.yml', state: 'active']],
            (runsPath()): [body: [total_count: 1, workflow_runs: [run]]],
            (REPO + '/actions/runs/100'): [body: run],
            (jobsPath()): [body: [total_count: 1, jobs: [[id: 200, run_id: 100, run_attempt: 1, head_sha: SHA,
                      name: 'build', status: 'completed', conclusion: 'success', steps: steps]]]],
            (suitesPath()): [body: [total_count: 1, check_suites: [[id: 400]]]],
            (checksPath()): [body: [total_count: 1, check_runs: [[id: 300, head_sha: SHA, name: 'SonarCloud Code Analysis',
                      app: [id: 12526, slug: 'sonarqubecloud'], status: 'completed', conclusion: 'success']]]]
        ]]
    }

    def 'admits exact source CI and trusted Sonar and accepts unchanged protected recheck'() {
        when:
        def preflight = verify()
        fixture.identity.expected = [run_id: 100, run_attempt: 1, check_id: 300]
        def recheck = verify()

        then:
        preflight.ok
        preflight.selected == [run_id: 100, run_attempt: 1, check_id: 300]
        recheck.ok
        recheck.selected == preflight.selected
    }

    @Issue('488')
    def 'milestone context requires the reviewed master workflow exact active publish job and complete CI'() {
        given:
        milestone()

        when:
        def result = verify()

        then:
        result.ok
        result.selected == [run_id: 100, run_attempt: 1, check_id: 300]
    }

    @Issue('488')
    def 'milestone cannot use a flag to bypass workflow source or ordinary CI identity: #scenario'() {
        given:
        milestone()
        mutate(fixture)

        when:
        def result = verify()

        then:
        !result.ok

        where:
        scenario               | mutate
        'absent workflow'      | { f -> f.identity.remove('workflow') }
        'different source'     | { f -> f.identity.workflow.sha = TIP }
        'untrusted ref'        | { f -> f.identity.workflow.ref = 'klum-dsl/klum-ast/.github/workflows/release.yml@refs/heads/topic' }
        'maintenance'          | { f -> f.identity.branch = 'release/4.3.x' }
        'RC relabelled'        | { f -> f.identity.version = '4.3.0-rc.1' }
        'final relabelled'     | { f -> f.identity.version = '4.3.0' }
        'candidate milestone'  | { f -> f.identity.stage = 'candidate' }
        'zero counter'         | { f -> f.identity.version = '4.3.0-m.0' }
        'other workflow'       | { f -> f.responses[REPO + '/actions/runs/500'].body.workflow_id = 99 }
        'fork run'             | { f -> f.responses[REPO + '/actions/runs/500'].body.head_repository = [id: 99, full_name: 'fork/klum-ast'] }
        'PR run'               | { f -> f.responses[REPO + '/actions/runs/500'].body.event = 'pull_request' }
        'stale attempt'        | { f -> f.responses[REPO + '/actions/runs/500'].body.run_attempt = 2 }
        'completed dispatch'   | { f -> f.responses[REPO + '/actions/runs/500'].body.status = 'completed' }
        'unfinished push CI'   | { f -> f.responses[runsPath()].body.workflow_runs[0].status = 'in_progress' }
        'untrusted Sonar'      | { f -> f.responses[checksPath()].body.check_runs[0].app.id = 99 }
        'wrong stage job'      | { f -> f.responses[publishJobsPath()].body.jobs[0].name = 'Publish candidate 4.3.0-rc.1' }
        'wrong version job'    | { f -> f.responses[publishJobsPath()].body.jobs[0].name = 'Publish milestone 4.3.0-m.2' }
        'absent publish job'   | { f -> f.responses[publishJobsPath()].body = [total_count: 0, jobs: []] }
        'waiting for approval' | { f -> f.responses[publishJobsPath()].body.jobs[0].status = 'waiting' }
        'queued publish job'   | { f -> f.responses[publishJobsPath()].body.jobs[0].status = 'queued' }
        'completed job'        | { f -> f.responses[publishJobsPath()].body.jobs[0].status = 'completed' }
        'other attempt job'    | { f -> f.responses[publishJobsPath()].body.jobs[0].run_attempt = 2 }
    }

    private void milestone() {
        fixture.identity += [stage: 'milestone', version: '4.3.0-m.1', requirePublishJob: true,
            workflow: [sha: SHA, ref: 'klum-dsl/klum-ast/.github/workflows/release.yml@refs/heads/master',
                       run_id: 500, run_attempt: 1]]
        fixture.responses[REPO + '/actions/workflows/316955949'] =
            [body: [id: 316955949, path: '.github/workflows/release.yml', state: 'active']]
        def repository = [id: 40505913, full_name: 'klum-dsl/klum-ast']
        fixture.responses[REPO + '/actions/runs/500'] = [body: [id: 500, run_attempt: 1,
            workflow_id: 316955949, path: '.github/workflows/release.yml', repository: repository,
            head_repository: repository, event: 'workflow_dispatch', head_branch: 'master', head_sha: SHA,
            status: 'in_progress']]
        fixture.responses[publishJobsPath()] = [body: [total_count: 1, jobs: [[
            id: 501, run_id: 500, run_attempt: 1, head_sha: SHA,
            name: 'Publish milestone 4.3.0-m.1', status: 'in_progress', conclusion: null]]]]
    }

    static String publishJobsPath() { REPO + '/actions/runs/500/attempts/1/jobs?per_page=100&page=1' }

    def 'reads every run job and check page before admitting evidence'() {
        given:
        def run = fixture.responses[runsPath()].body.workflow_runs[0]
        paginate(runsPath(), 'workflow_runs', (101..200).collect { run + [id: it, created_at: '2025-10-16T10:00:00Z'] }, [run])
        def job = fixture.responses[jobsPath()].body.jobs[0]
        paginate(jobsPath(), 'jobs', (1000..1099).collect { job + [id: it, name: "Auxiliary $it", steps: []] }, [job])
        def check = fixture.responses[checksPath()].body.check_runs[0]
        paginate(checksPath(), 'check_runs', (2000..2099).collect { check + [id: it, app: [id: 15368], name: "Other $it"] }, [check])

        when:
        def result = verify()

        then:
        result.ok
        result.selected == [run_id: 100, run_attempt: 1, check_id: 300]
        result.calls.contains(runsPath().replace('&page=1', '&page=2'))
        result.calls.contains(jobsPath().replace('&page=1', '&page=2'))
        result.calls.contains(checksPath().replace('&page=1', '&page=2'))
    }

    def 'accepts GitHub numeric repository pagination links for the verified repository'() {
        given:
        def run = fixture.responses[runsPath()].body.workflow_runs[0]
        paginate(runsPath(), 'workflow_runs', (101..200).collect { run + [id: it, created_at: '2025-10-16T10:00:00Z'] }, [run])
        def job = fixture.responses[jobsPath()].body.jobs[0]
        paginate(jobsPath(), 'jobs', (1000..1099).collect { job + [id: it, name: "Auxiliary $it", steps: []] }, [job])
        def check = fixture.responses[checksPath()].body.check_runs[0]
        paginate(checksPath(), 'check_runs', (2000..2099).collect { check + [id: it, app: [id: 15368], name: "Other $it"] }, [check])
        [runsPath(), jobsPath(), checksPath()].each { path ->
            fixture.responses[path].headers.link = fixture.responses[path].headers.link.replace(REPO, '/repositories/40505913')
        }

        when:
        def result = verify()

        then:
        result.ok
        result.selected == [run_id: 100, run_attempt: 1, check_id: 300]
    }

    def 'does not accept the check-run endpoint window as a complete suite history'() {
        given:
        fixture.responses[suitesPath()].body.total_count = 1001

        when:
        def result = verify()

        then:
        !result.ok
        result.message.contains('1000 check suites')
        !result.calls.contains(checksPath())
    }

    def 'accepts complete workflow searches at the documented 1000-result ceiling'() {
        given:
        def run = fixture.responses[runsPath()].body.workflow_runs[0]
        paginate(runsPath(), 'workflow_runs', (1000..1998).collect { run + [id: it, created_at: '2025-10-16T10:00:00Z'] } + [run])

        when:
        def result = verify()

        then:
        result.ok
        result.calls.count { it.startsWith(runsPath().split('\\?')[0] + '?') } == 10
    }

    def 'job and check counts above 1000 remain accessible within the page budget: #key #count'() {
        given:
        def required = fixture.responses[path].body[key][0]
        def other = key == 'jobs' ? required + [name: 'Auxiliary', steps: []] : required + [name: 'Other', app: [id: 15368]]
        paginate(path, key, (1..<count).collect { other + [id: 1000 + it] } + [required])
        fixture.responses[suitesPath()].body.total_count = 1000

        when:
        def result = verify()

        then:
        result.ok
        result.calls.count { it.startsWith(path.split('\\?')[0] + '?') } == pages

        where:
        path         | key          | count | pages
        jobsPath()   | 'jobs'       | 1001  | 11
        checksPath() | 'check_runs' | 1001  | 11
        jobsPath()   | 'jobs'       | 10000 | 100
        checksPath() | 'check_runs' | 10000 | 100
    }

    def 'rejects total conflicts and duplicate identities across pages: #key #conflict'() {
        given:
        def record = fixture.responses[path].body[key][0]
        paginate(path, key, (1000..1099).collect { record + [id: it] }, [record])
        def last = fixture.responses[path.replace('&page=1', '&page=2')].body
        if (conflict == 'total') last.total_count = 102
        else last[key][0].id = 1000

        when:
        def result = verify()

        then:
        !result.ok
        result.message.contains(conflict == 'total' ? 'pagination changed' : 'duplicate GitHub identity')

        where:
        [path, key, conflict] << [[runsPath(), 'workflow_runs'], [jobsPath(), 'jobs'], [checksPath(), 'check_runs']].collectMany {
            ['total', 'duplicate'].collect { kind -> it + [kind] }
        }
    }

    def 'rejects missing or malformed continuation links on a later page: #malformed'() {
        given:
        def job = fixture.responses[jobsPath()].body.jobs[0]
        paginate(jobsPath(), 'jobs', (1000..1199).collect { job + [id: it, name: 'Auxiliary', steps: []] } + [job])
        fixture.responses[jobsPath().replace('&page=1', '&page=2')].headers = malformed ? [link: 'next page'] : [:]

        when:
        def result = verify()

        then:
        !result.ok
        !result.calls.contains(jobsPath().replace('&page=1', '&page=3'))

        where:
        malformed << [false, true]
    }

    def 'does not admit pagination aliases for another numeric repository'() {
        given:
        def job = fixture.responses[jobsPath()].body.jobs[0]
        paginate(jobsPath(), 'jobs', (1000..1099).collect { job + [id: it] }, [job])
        fixture.responses[jobsPath()].headers.link = fixture.responses[jobsPath()].headers.link.replace(REPO, '/repositories/42')

        when:
        def result = verify()

        then:
        !result.ok
        result.message == 'Untrusted GitHub pagination target'
    }

    def 'does not request page 101 or accept an incomplete list at the traversal budget'() {
        given:
        def job = fixture.responses[jobsPath()].body.jobs[0]
        paginate(jobsPath(), 'jobs', (1000..10998).collect { job + [id: it, name: 'Auxiliary', steps: []] } + [job])
        fixture.responses[jobsPath().replace('&page=1', '&page=100')].headers =
                [link: '<https://api.github.com' + jobsPath().replace('&page=1', '&page=101') + '>; rel="next"']

        when:
        def result = verify()

        then:
        !result.ok
        result.calls.count { it.startsWith(REPO + '/actions/runs/100/attempts/1/jobs?') } == 100
        !result.calls.contains(jobsPath().replace('&page=1', '&page=101'))
    }

    def 'rejects results that cannot fit the operational request budget before traversing them: #key'() {
        given:
        fixture.responses[path].body.total_count = 10001

        when:
        def result = verify()

        then:
        !result.ok
        result.calls.count(path) == 1

        where:
        path         | key
        jobsPath()   | 'jobs'
        checksPath() | 'check_runs'
    }

    def 'unavailable or malformed suite-count evidence fails closed: #scenario'() {
        given:
        mutate(fixture.responses[suitesPath()])

        when:
        def result = verify()

        then:
        !result.ok
        !result.calls.contains(checksPath())

        where:
        scenario        | mutate
        'API failure'   | { response -> response.status = 503 }
        'missing total' | { response -> response.body.remove('total_count') }
        'negative total'| { response -> response.body.total_count = -1 }
        'empty page'    | { response -> response.body.check_suites = [] }
    }

    def 'rejects wrong identity or missing evidence: #scenario'() {
        given:
        mutate(fixture)

        when:
        def result = verify()

        then:
        !result.ok

        where:
        scenario              | mutate
        'caller repository'   | { f -> f.identity.repository = 'fork/klum-ast' }
        'SHA prefix'          | { f -> f.identity.sha = SHA[0..7] }
        'merge ref'           | { f -> f.identity.sha = 'refs/pull/903/merge' }
        'tag ref'             | { f -> f.identity.branch = 'v4.1.0' }
        'wrong line'          | { f -> f.identity.branch = 'release/4.0.x' }
        'repository id'       | { f -> f.responses[REPO].body.id = 42 }
        'repository name'     | { f -> f.responses[REPO].body.full_name = 'fork/klum-ast' }
        'ancestor SHA'        | { f -> f.responses[REPO + '/commits/' + SHA].body.sha = TIP }
        'rewritten branch'    | { f -> f.responses[REPO + '/compare/' + SHA + '...' + TIP].body.status = 'diverged' }
        'wrong merge base'    | { f -> f.responses[REPO + '/compare/' + SHA + '...' + TIP].body.merge_base_commit.sha = TIP }
        'workflow id'         | { f -> f.responses[REPO + '/actions/workflows/23237467'].body.id = 42 }
        'workflow path'       | { f -> f.responses[REPO + '/actions/workflows/23237467'].body.path = '.github/workflows/other.yml' }
        'disabled workflow'   | { f -> f.responses[REPO + '/actions/workflows/23237467'].body.state = 'disabled_manually' }
        'fork head'           | { f -> f.responses[runsPath()].body.workflow_runs[0].head_repository = [id: 42, full_name: 'fork/klum-ast'] }
        'PR run'              | { f -> f.responses[runsPath()].body.workflow_runs[0].event = 'pull_request' }
        'dispatch run'        | { f -> f.responses[runsPath()].body.workflow_runs[0].event = 'workflow_dispatch' }
        'other workflow run'  | { f -> f.responses[runsPath()].body.workflow_runs[0].workflow_id = 42 }
        'wrong run path'      | { f -> f.responses[runsPath()].body.workflow_runs[0].path = '.github/workflows/other.yml' }
        'other branch run'    | { f -> f.responses[runsPath()].body.workflow_runs[0].head_branch = 'release/4.0.x' }
        'other SHA run'       | { f -> f.responses[runsPath()].body.workflow_runs[0].head_sha = TIP }
        'missing attempt'     | { f -> f.responses[REPO + '/actions/runs/100'].body.remove('run_attempt') }
        'mixed attempt job'   | { f -> f.responses[jobsPath()].body.jobs[0].run_attempt = 2 }
        'wrong job SHA'       | { f -> f.responses[jobsPath()].body.jobs[0].head_sha = TIP }
        'missing build'       | { f -> f.responses[jobsPath()].body.jobs[0].name = 'other' }
        'missing steps'       | { f -> f.responses[jobsPath()].body.jobs[0].steps = [] }
        'ambiguous step'      | { f -> f.responses[jobsPath()].body.jobs[0].steps << (f.responses[jobsPath()].body.jobs[0].steps[0] + [number: 99]) }
        'missing Sonar'       | { f -> f.responses[checksPath()].body = [total_count: 0, check_runs: []] }
        'spoofed Sonar name'  | { f -> f.responses[checksPath()].body.check_runs[0].app.id = 15368 }
        'wrong Sonar SHA'     | { f -> f.responses[checksPath()].body.check_runs[0].head_sha = TIP }
        'ambiguous Sonar'     | { f -> f.responses[checksPath()].body.check_runs << (f.responses[checksPath()].body.check_runs[0] + [id: 301]); f.responses[checksPath()].body.total_count = 2 }
        'run changed at read' | { f -> f.responses[REPO + '/actions/runs/100'] = [body: f.responses[runsPath()].body.workflow_runs[0] + [status: 'in_progress', conclusion: null]] }
        'malformed timestamp' | { f -> f.responses[runsPath()].body.workflow_runs[0].created_at = 'yesterday' }
        'truncated timestamp' | { f -> f.responses[runsPath()].body.workflow_runs[0].created_at = '2026' }
        'invalid calendar'    | { f -> f.responses[runsPath()].body.workflow_runs[0].created_at = '2026-02-31T10:00:00Z' }
    }

    def 'rejects unsuccessful required #target with #outcome'() {
        given:
        Map record = target == 'run' ? fixture.responses[REPO + '/actions/runs/100'].body :
                target == 'job' ? fixture.responses[jobsPath()].body.jobs[0] :
                target == 'Sonar' ? fixture.responses[checksPath()].body.check_runs[0] :
                fixture.responses[jobsPath()].body.jobs[0].steps.find { it.name == target }
        record.conclusion = outcome
        record.status = outcome == null ? 'in_progress' : 'completed'

        when:
        def result = verify()

        then:
        !result.ok

        where:
        [target, outcome] << (['run', 'job', 'Sonar', 'Build with Gradle', 'Qualify annotation propagation artifacts',
                              'Publish Test Report', 'Archive compatibility-lane evidence'].collectMany { target ->
            ['failure', 'skipped', 'neutral', 'cancelled', 'timed_out', null].collect { [target, it] }
        })
    }

    def 'newest run is selected before success filtering including a later page'() {
        given:
        def old = fixture.responses[runsPath()].body.workflow_runs[0]
        def newer = old + [id: 500, created_at: '2026-10-16T11:00:00Z', conclusion: 'failure']
        paginate(runsPath(), 'workflow_runs', (100..199).collect { old + [id: it] }, [newer])
        fixture.responses[REPO + '/actions/runs/500'] = [body: newer]

        when:
        def result = verify()

        then:
        !result.ok
        !result.calls.contains(jobsPath())
    }

    def 'latest failed attempt cannot borrow an earlier successful attempt'() {
        given:
        fixture.responses[runsPath()].body.workflow_runs[0].run_attempt = 2
        fixture.responses[REPO + '/actions/runs/100'].body.conclusion = 'failure'

        when:
        def result = verify()

        then:
        !result.ok
        !result.calls.contains(jobsPath())
    }

    def 'fails closed on API errors and malformed or incomplete lists: #scenario'() {
        given:
        mutate(fixture)

        when:
        def result = verify()

        then:
        !result.ok
        if (scenario == 'API search cap') {
            assert result.message.contains('1000 results')
            assert result.calls.count(runsPath()) == 1
        }

        where:
        scenario               | mutate
        'API forbidden'        | { f -> f.responses[REPO] = [status: 403] }
        'API unavailable'      | { f -> f.responses[REPO] = [status: 503] }
        'timeout'              | { f -> f.responses[REPO] = [error: 'timeout'] }
        'malformed JSON'       | { f -> f.responses[REPO] = [malformed: true] }
        'null response'        | { f -> f.responses[REPO] = [body: null] }
        'missing count'        | { f -> f.responses[runsPath()].body.remove('total_count') }
        'missing next page'    | { f -> f.responses[runsPath()].body.total_count = 2 }
        'API search cap'       | { f -> f.responses[runsPath()].body.total_count = 2500 }
        'duplicate run id'     | { f -> f.responses[runsPath()].body.workflow_runs *= 2; f.responses[runsPath()].body.total_count = 2 }
        'duplicate job id'     | { f -> f.responses[jobsPath()].body.jobs *= 2; f.responses[jobsPath()].body.total_count = 2 }
        'duplicate check id'   | { f -> f.responses[checksPath()].body.check_runs *= 2; f.responses[checksPath()].body.total_count = 2 }
        'foreign next target'  | { f -> f.responses[runsPath()].headers = [link: '<https://evil.invalid/>; rel="next"'] }
        'malformed link'       | { f -> f.responses[runsPath()].headers = [link: 'page two'] }
        'conflicting last page'| { f -> f.responses[runsPath()].headers = [link: '<https://api.github.com' + runsPath().replace('&page=1', '&page=2') + '>; rel="last"'] }
    }

    def 'bounds transient retries and admits only a successful complete response'() {
        given:
        def success = fixture.responses[REPO]
        fixture.responses[REPO] = [[status: 503], [error: 'timeout'], success]

        when:
        def result = verify()

        then:
        result.ok
        result.calls.count(REPO) == 3

        when:
        fixture.responses[REPO] = [status: 503]
        def failed = verify()

        then:
        !failed.ok
        failed.calls == [REPO, REPO, REPO]
    }

    def 'publication recheck rejects changed evidence: #scenario'() {
        given:
        def preflight = verify()
        assert preflight.ok
        fixture.identity.expected = preflight.selected
        mutate(fixture)

        when:
        def result = verify()

        then:
        !result.ok

        where:
        scenario            | mutate
        'Sonar identity'    | { f -> f.responses[checksPath()].body.check_runs[0].id = 301 }
        'Sonar result'      | { f -> f.responses[checksPath()].body.check_runs[0].conclusion = 'failure' }
        'CI result'         | { f -> f.responses[REPO + '/actions/runs/100'].body.status = 'in_progress' }
        'branch ancestry'   | { f -> f.responses[REPO + '/compare/' + SHA + '...' + TIP].body.merge_base_commit.sha = TIP }
        'missing CI result' | { f -> f.responses[jobsPath()] = [status: 404] }
    }

    def 'rejects changing run status or latest attempt while reading required results: #scenario'() {
        given:
        Map original = fixture.responses[REPO + '/actions/runs/100'].body
        fixture.responses[REPO + '/actions/runs/100'] = [[body: original], [body: original + changed]]

        when:
        def result = verify()

        then:
        !result.ok

        where:
        scenario         | changed
        'failed result'  | [conclusion: 'failure']
        'latest attempt' | [run_attempt: 2, status: 'in_progress', conclusion: null]
    }

    def 'a failed selected run cannot become convenient green evidence during the read'() {
        given:
        Map original = fixture.responses[runsPath()].body.workflow_runs[0]
        fixture.responses[REPO + '/actions/runs/100'] = [body: original + [conclusion: 'success']]
        original.conclusion = 'failure'

        when:
        def result = verify()

        then:
        !result.ok
    }

    @Issue('488')
    def 'real gate CLI and workflow shell contain failures before a protected marker: #mode #failure'() {
        given:
        if (stage == 'milestone') milestone()
        if (failure) fixture.responses[checksPath()].body.check_runs[0].conclusion = 'failure'
        new File(sandbox, 'fixture.json').text = JsonOutput.toJson(fixture)
        new File(sandbox, 'verify-release-ci.cjs').bytes = new File(root, '.github/scripts/verify-release-ci.cjs').bytes
        File bin = new File(sandbox, 'bin')
        bin.mkdirs()
        File git = new File(bin, 'git')
        git.text = '#!/bin/sh\nif [ "$1" = rev-parse ]; then echo "$EXPECTED_COMMIT"; fi\n'
        git.setExecutable(true)
        Map workflow = new Yaml().load(new File(root, '.github/workflows/release.yml').text)
        String script = mode == 'preflight' ? workflow.jobs['verify-release-ci'].steps.last().run : workflow.jobs.publish.steps[-2].run
        // This is a direct verifier CLI control; actual Gradle -> executable wiring is covered in ProtectedPublicationTest.
        if (mode == 'milestone-recheck') script = 'node "$RUNNER_TEMP/verify-release-ci.cjs" --milestone-recheck'
        if (mode == 'preflight') script = script.replace('.github/scripts/verify-release-ci.cjs', new File(sandbox, 'verify-release-ci.cjs').path)
        def process = new ProcessBuilder('bash', '-e', '-c', script + '\ntouch protected-marker').directory(sandbox).redirectErrorStream(true)
        process.environment().putAll([
            PATH: bin.path + File.pathSeparator + System.getenv('PATH'),
            NODE_OPTIONS: '--require=' + new File(root, 'klum-ast-gradle-plugin/src/test/resources/release-ci/preload-fixture.cjs').path,
            RELEASE_CI_FIXTURE: new File(sandbox, 'fixture.json').path,
            RUNNER_TEMP: sandbox.path, GITHUB_OUTPUT: new File(sandbox, 'outputs').path,
            GITHUB_REPOSITORY: 'klum-dsl/klum-ast', GH_TOKEN: 'fixture-token',
            EXPECTED_COMMIT: SHA, SOURCE_BRANCH: 'master', RELEASE_VERSION: fixture.identity.version,
            RELEASE_STAGE: stage, KLUM_AST_RELEASE_AUTHORIZED: stage,
            GITHUB_SHA: SHA, GITHUB_RUN_ID: '500', GITHUB_RUN_ATTEMPT: '1',
            GITHUB_WORKFLOW_REF: 'klum-dsl/klum-ast/.github/workflows/release.yml@refs/heads/master',
            CI_RUN_ID: '100', CI_RUN_ATTEMPT: '1', SONAR_CHECK_ID: '300'
        ])

        when:
        def running = process.start()
        String output = running.inputStream.getText('UTF-8')
        assert running.waitFor(20, TimeUnit.SECONDS): output

        then:
        (running.exitValue() == 0) == !failure
        new File(sandbox, 'protected-marker').exists() == !failure
        if (failure) assert !new File(sandbox, 'outputs').exists()

        where:
        mode                | failure | stage
        'preflight'         | true    | 'candidate'
        'recheck'           | true    | 'candidate'
        'preflight'         | false   | 'candidate'
        'recheck'           | false   | 'candidate'
        'preflight'         | true    | 'milestone'
        'recheck'           | true    | 'milestone'
        'milestone-recheck' | true    | 'milestone'
        'preflight'         | false   | 'milestone'
        'recheck'           | false   | 'milestone'
        'milestone-recheck' | false   | 'milestone'
    }

    def 'missing or ambiguous required job or step is rejected: #scenario'() {
        given:
        Map body = fixture.responses[jobsPath()].body
        if (scenario == 'ambiguous build') {
            body.jobs << (body.jobs[0] + [id: 201])
            body.total_count = 2
        } else body.jobs[0].steps.removeAll { it.name == scenario }

        when:
        def result = verify()

        then:
        !result.ok

        where:
        scenario << ['ambiguous build', 'Build with Gradle', 'Qualify annotation propagation artifacts',
                     'Publish Test Report', 'Archive compatibility-lane evidence']
    }

    def 'later-page API failure closes every relevant list: #key'() {
        given:
        List first = (1000..1099).collect { fixture.responses[path].body[key][0] + [id: it] }
        paginate(path, key, first, [fixture.responses[path].body[key][0] + [id: 2000]])
        fixture.responses[path.replace('&page=1', '&page=2')] = [status: 503]

        when:
        def result = verify()

        then:
        !result.ok
        result.calls.count(path.replace('&page=1', '&page=2')) == 3

        where:
        path         | key
        runsPath()   | 'workflow_runs'
        jobsPath()   | 'jobs'
        checksPath() | 'check_runs'
    }

    def 'protected recheck refuses rebinding to a newer successful run or attempt: #change'() {
        given:
        def preflight = verify()
        assert preflight.ok
        fixture.identity.expected = preflight.selected
        Map previous = fixture.responses[runsPath()].body.workflow_runs[0]
        Map replacement = previous + (change == 'run' ? [id: 500, created_at: '2026-10-16T11:00:00Z'] : [run_attempt: 2])
        fixture.responses[runsPath()].body.workflow_runs = [replacement]
        fixture.responses[REPO + '/actions/runs/' + replacement.id] = [body: replacement]
        fixture.responses[REPO + '/actions/runs/' + replacement.id + '/attempts/' + replacement.run_attempt + '/jobs?per_page=100&page=1'] =
                [body: [total_count: 1, jobs: [fixture.responses[jobsPath()].body.jobs[0] + [run_id: replacement.id, run_attempt: replacement.run_attempt]]]]

        when:
        def result = verify()

        then:
        !result.ok
        result.message.contains('repeat preflight and approval')

        where:
        change << ['run', 'attempt']
    }

    def 'run ID breaks a creation-time tie before filtering on success'() {
        given:
        Map old = fixture.responses[runsPath()].body.workflow_runs[0]
        fixture.responses[runsPath()].body = [total_count: 2, workflow_runs: [old, old + [id: 101, status: 'in_progress', conclusion: null]]]

        when:
        def result = verify()

        then:
        !result.ok
        !result.calls.contains(jobsPath())
    }

    def 'admits the exact version-matching maintenance line using proof from that line'() {
        given:
        fixture.identity.branch = 'release/4.1.x'
        fixture.responses[runsPath()].body.workflow_runs[0].head_branch = 'release/4.1.x'
        fixture.responses[runsPath().replace('branch=master', 'branch=release%2F4.1.x')] = fixture.responses.remove(runsPath())
        fixture.responses[REPO + '/branches/release%2F4.1.x'] = fixture.responses.remove(REPO + '/branches/master')
        fixture.responses[REPO + '/branches/release%2F4.1.x'].body.name = 'release/4.1.x'

        when:
        def result = verify()

        then:
        result.ok
    }

    def 'trusted numeric Sonar App origin remains authoritative when the display name changes'() {
        given:
        fixture.responses[checksPath()].body.check_runs[0].name = 'Renamed analysis check'

        when:
        def result = verify()

        then:
        result.ok
    }

    def paginate(String path, String key, List first, List last) {
        paginate(path, key, first + last)
    }

    def paginate(String path, String key, List records) {
        def pages = records.collate(100)
        pages.eachWithIndex { page, index ->
            String current = path.replace('&page=1', '&page=' + (index + 1))
            String next = path.replace('&page=1', '&page=' + (index + 2))
            fixture.responses[current] = [body: [total_count: records.size(), (key): page],
                    headers: index + 1 < pages.size() ? [link: "<https://api.github.com$next>; rel=\"next\""] : [:]]
        }
    }

    Map verify() {
        def process = new ProcessBuilder('node', new File(root, 'klum-ast-gradle-plugin/src/test/resources/release-ci/run-fixture.cjs').path,
                new File(root, '.github/scripts/verify-release-ci.cjs').path).redirectErrorStream(true).start()
        process.outputStream.withWriter('UTF-8') { it << JsonOutput.toJson(fixture) }
        String output = process.inputStream.getText('UTF-8')
        assert process.waitFor(20, TimeUnit.SECONDS)
        assert process.exitValue() == 0: output
        new JsonSlurper().parseText(output) as Map
    }

    static String runsPath() { REPO + '/actions/workflows/23237467/runs?head_sha=' + SHA + '&event=push&branch=master&per_page=100&page=1' }
    static String jobsPath() { REPO + '/actions/runs/100/attempts/1/jobs?per_page=100&page=1' }
    static String suitesPath() { REPO + '/commits/' + SHA + '/check-suites?per_page=1&page=1' }
    static String checksPath() { REPO + '/commits/' + SHA + '/check-runs?filter=all&per_page=100&page=1' }
}
