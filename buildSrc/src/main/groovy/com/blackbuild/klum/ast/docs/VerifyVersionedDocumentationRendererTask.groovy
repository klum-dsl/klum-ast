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
package com.blackbuild.klum.ast.docs

import groovy.json.JsonOutput
import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.FileSystemOperations
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.MapProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.Nested
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.work.DisableCachingByDefault

import org.commonmark.node.AbstractVisitor
import org.commonmark.node.Link
import org.commonmark.parser.Parser

import javax.inject.Inject
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.security.MessageDigest

/** Hermetic acceptance fixtures and live build/release assertions for the VD-1 renderer contract. */
@DisableCachingByDefault(because = 'Live verification has no outputs and must execute on every invocation')
abstract class VerifyVersionedDocumentationRendererTask extends DefaultTask {

    @Internal abstract DirectoryProperty getRepositoryDirectory()
    @InputFiles @PathSensitive(PathSensitivity.RELATIVE)
    abstract ConfigurableFileCollection getLiveContractFiles()
    @Input abstract Property<String> getHistoricalDocumentationRevision()
    @Input abstract MapProperty<String, List<String>> getContractDependencies()
    @Input abstract ListProperty<String> getExpectedMavenPublicationTasks()
    @Input abstract MapProperty<String, List<String>> getProtectedOperationDependencies()
    @Input abstract MapProperty<String, String> getLocalRenderSettings()
    @Input abstract Property<String> getWikiPublisherDescription()
    @Nested abstract ListProperty<ModuleJavadoc> getStandardJavadocs()
    @Inject abstract FileSystemOperations getFileSystemOperations()

    /** Retain file trees so source membership is inspected after the Javadoc prerequisites execute. */
    abstract static class ModuleJavadoc {
        @Input abstract Property<String> getModule()
        @InputFiles @PathSensitive(PathSensitivity.RELATIVE)
        abstract ConfigurableFileCollection getOutputFiles()
        @InputFiles @PathSensitive(PathSensitivity.RELATIVE)
        abstract ConfigurableFileCollection getSourceFiles()
        @Internal abstract DirectoryProperty getOutputDirectory()
    }

    @TaskAction
    void verifyRendererContract() {
        assertNoAuthoredPresentationHtml(repositoryDirectory.get().asFile, historicalDocumentationRevision.get())
        assertNoLegacyKlumVersionPlaceholder(repositoryDirectory.get().asFile)
        assertNoWikiStyleLinksOutsideCode(repositoryDirectory.get().asFile)
        String readme = new File(repositoryDirectory.get().asFile, 'README.md').text
        assertContains(readme, 'https://klum-dsl.github.io/klum-ast/',
                'README must use the canonical versioned documentation entry point')
        assertTrue(!containsCurrentAuthoringDocumentationLink(readme),
                'README must not present repository authoring files as current public documentation')
        assertTrue(!containsCurrentAuthoringDocumentationLink('![Season lockup](docs/user/img/season-4/klumast-season-4-documentation.svg)'),
                'README protection must allow local Markdown images from the authoring tree')
        assertTrue(containsCurrentAuthoringDocumentationLink('[Current documentation](docs/user/Home.md)'),
                'README protection must reject ordinary Markdown links to current authoring documentation')
        assertContains(readme, 'https://klum-dsl.github.io/klum-ast/3.0.1/',
                'README must retain intentional exact historical documentation links')
        File fixture = Files.createTempDirectory(temporaryDir.toPath(), 'documentation-renderer-').toFile()
        File outputs = new File(temporaryDir, 'outputs')
        fileSystemOperations.delete { delete(outputs) }
        outputs.mkdirs()
        initializeFixture(fixture)
        Map<String, File> moduleJavadocs = initializeModuleJavadocs(fixture)
        String beforeGdslMetadata = git(fixture, ['rev-parse', 'HEAD']).trim()
        File gdslMetadataBuild = new File(fixture, 'klum-ast-gdsl-metadata/build.gradle')
        gdslMetadataBuild.parentFile.mkdirs()
        gdslMetadataBuild.text = '// GDSL metadata module in this source revision\n'
        git(fixture, ['add', 'klum-ast-gdsl-metadata/build.gradle'])
        git(fixture, ['commit', '-m', 'fixture GDSL metadata module'])
        String beforeYaml = git(fixture, ['rev-parse', 'HEAD']).trim()
        new File(fixture, 'klum-ast-yaml/build.gradle').text = '// YAML module in this source revision\n'
        git(fixture, ['add', 'klum-ast-yaml/build.gradle'])
        git(fixture, ['commit', '-m', 'fixture YAML module'])
        String revision = git(fixture, ['rev-parse', 'HEAD']).trim()

        File beforeGdslOutput = new File(outputs, 'before-gdsl-metadata')
        git(fixture, ['checkout', '--detach', beforeGdslMetadata])
        render(fixture, beforeGdslOutput, beforeGdslMetadata, '4.0.0-rc.1', 'public-rc', moduleJavadocs)
        assertTrue(!new File(beforeGdslOutput, '4.0.0-rc.1/api/klum-ast-gdsl-metadata').exists(),
                'a pre-GDSL-metadata revision must omit the GDSL metadata API files even when their build output is present')
        assertTrue(!new File(beforeGdslOutput, '4.0.0-rc.1/api/index.html').text.contains('klum-ast-gdsl-metadata'),
                'a pre-GDSL-metadata revision must omit the GDSL metadata API index link')

        File beforeYamlOutput = new File(outputs, 'before-yaml')
        git(fixture, ['checkout', '--detach', beforeYaml])
        render(fixture, beforeYamlOutput, beforeYaml, '4.0.0-rc.1', 'public-rc', moduleJavadocs)
        git(fixture, ['checkout', '--detach', revision])
        assertTrue(!new File(beforeYamlOutput, '4.0.0-rc.1/api/klum-ast-yaml').exists(),
                'a pre-YAML revision must omit the YAML API files even when their build output is present')
        assertTrue(!new File(beforeYamlOutput, '4.0.0-rc.1/api/index.html').text.contains('klum-ast-yaml'),
                'a pre-YAML revision must omit the YAML API index link')

        File currentOne = new File(outputs, 'output-one')
        File currentTwo = new File(outputs, 'output-two')
        render(fixture, currentOne, revision, '4.0.0-rc.1', 'public-rc', moduleJavadocs)
        Map<String, File> reversedJavadocs = moduleJavadocs.entrySet().toList().reverse().collectEntries { [(it.key): it.value] }
        render(fixture, currentTwo, revision, '4.0.0-rc.1', 'public-rc', reversedJavadocs)
        assertEqual(treeDigest(currentOne), treeDigest(currentTwo), 'Repeated exact-revision rendering must be deterministic')
        File exactLanding = new File(currentOne, '4.0.0-rc.1/index.html')
        File nestedPage = new File(currentOne, '4.0.0-rc.1/Guide/Nested/index.html')
        File changelog = new File(currentOne, '4.0.0-rc.1/Changelog/index.html')
        assertContains(exactLanding.text, 'is a prerelease, not stable', 'RC chrome')
        assertContains(exactLanding.text, 'href="status/"', 'RC status link must remain inside the exact tree')
        assertContains(nestedPage.text, 'href="../../status/"', 'nested RC status link must remain inside the exact tree')
        assertContains(exactLanding.text, 'href="Guide/Nested/">Nested guide</a>',
                'authored labelled Markdown links must resolve to directory URLs')
        assertContains(exactLanding.text, 'href="Gradle-Onboarding/">Gradle Onboarding</a>',
                'current navigation must use the canonical Gradle Onboarding route and visible label')
        assertContains(exactLanding.text, 'href="Changelog/">Changelog</a>',
                'current navigation must expose the rendered Changelog route')
        assertContains(exactLanding.text, 'href="#same-heading"', 'same-page Markdown fragments must use rendered heading slugs')
        assertContains(nestedPage.text, 'href="../../"', 'nested pages must link relatively to the exact landing')
        assertContains(nestedPage.text, 'href="../../#same-heading">Current documentation</a>',
                'labelled cross-page Markdown fragments must use rendered heading slugs')
        assertContains(nestedPage.text, "id 'com.blackbuild.klum-ast-schema' version '4.0.0-rc.1'",
                'public RC rendering must substitute the portable KlumAST plugin version token')
        assertContains(nestedPage.text, 'com.blackbuild.klum.ast:klum-ast-runtime:4.0.0-rc.1',
                'public RC rendering must substitute the portable KlumAST dependency version token')
        assertTrue(!nestedPage.text.contains('&lt;klum-version&gt;') && !nestedPage.text.contains('&lt;matching-klum-version&gt;'),
                'public RC rendering must not retain a portable or legacy KlumAST version placeholder')
        assertContains(new File(fixture, 'docs/user/Guide/Nested.md').text, '<klum-version>',
                'source documentation must remain portable after rendering an exact version')
        assertContains(new File(repositoryDirectory.get().asFile, 'docs/user/assets/migrate-3x-to-4x-builder-first.sh').text, 'if [[ -n',
                'the migration script must retain literal double-bracket syntax')
        assertContains(nestedPage.text, "github.com/klum-dsl/klum-ast/blob/$revision/agent-skills/example/SKILL.md",
                'authoring-root escapes must become immutable repository-source links')
        assertContains(changelog.text, 'href="../Builder-First-Migration/"',
                'repository-root changelog links into the authoring tree must become site links')
        assertTrue(changelog.file, 'the exact tree must render the repository Changelog at its public route')
        assertContains(exactLanding.text, 'id="same-heading-1"', 'duplicate GitHub-compatible heading ids')
        assertContains(exactLanding.text, 'id="überblick"', 'Unicode heading ids')
        assertContains(exactLanding.text, '&lt;unsafe-card&gt;', 'authored raw HTML must be escaped')
        assertContains(exactLanding.text, '<table>', 'GFM tables must render as HTML')
        assertContains(exactLanding.text, '<picture class="season-lockup">', 'season lockup must use a responsive picture')
        assertContains(exactLanding.text, 'media="(max-width: 1000px)" srcset="img/klumast-season-4-documentation-compact.svg"',
                'season lockup must select the compact asset before the desktop content column becomes too narrow')
        assertContains(exactLanding.text, '<img src="img/klumast-season-4-documentation.svg" alt="Season lockup">',
                'season lockup must retain its authored alternate text')
        assertContains(exactLanding.text, 'media="(max-width: 1000px)" srcset="img/season-4.2/klumast-4.2-documentation-compact.svg"',
                'the 4.2 lockup must select its own compact asset')
        assertContains(exactLanding.text, '<img src="img/season-4.2/klumast-4.2-documentation.svg" alt="Struct/YAML and Groovy">',
                'the 4.2 lockup must preserve accessible text')
        assertTrue(new File(currentOne, '4.0.0-rc.1/img/season-4.2/klumast-4.2-documentation-compact.svg').file,
                'the implicit 4.2 compact source must be copied into the exact tree')
        assertContains(exactLanding.text, '&lt;dependencies&gt;', 'XML code examples must remain escaped code')
        assertTrue(!new File(currentOne, '4.0.0-rc.1/Home').exists(), 'the landing source must not produce a second public page')
        File migrationPage = new File(currentOne, '4.0.0-rc.1/Builder-First-Migration/index.html')
        assertContains(migrationPage.text, 'href="../assets/migrate-3x-to-4x-builder-first.sh"',
                'the migration page must link to the exact-tree migration script')
        assertTrue(new File(currentOne, '4.0.0-rc.1/assets/migrate-3x-to-4x-builder-first.sh').file,
                'the exact tree must contain the migration script asset')
        File legacyOnboarding = new File(currentOne, '4.0.0-rc.1/Getting-Started/index.html')
        assertTrue(legacyOnboarding.file, 'legacy onboarding route must remain available in the exact tree')
        assertContains(legacyOnboarding.text, 'href="../Gradle-Onboarding/"', 'legacy onboarding route must point to the canonical route')
        String rootLanding = new File(currentOne, 'index.html').text
        assertContains(rootLanding, 'href="4.0.0-rc.1/"', 'root landing must use a site-relative exact-version link')
        assertContains(rootLanding, '<link rel="icon" type="image/svg+xml" href="4.0.0-rc.1/assets/branding/klumfavicon.svg">',
                'root landing must use the manifest-approved exact-tree favicon')
        assertTrue(!new File(currentOne, '4.0.0-rc.1/Legacy').exists(), '4.x render must not select wiki/')
        assertContains(new File(currentOne, '4.0.0-rc.1/site-manifest.json').text, 'Season 4: The Makeover', 'branding manifest capture')
        assertContains(new File(currentOne, '4.0.0-rc.1/site-manifest.json').text, 'commonmark-java-static-html-v1', 'pinned static HTML renderer contract')
        assertContains(new File(currentOne, '4.0.0-rc.1/site-manifest.json').text, 'img/klumlogo.png', 'authored assets must be manifest-covered')
        assertTrue(!containsFileEnding(new File(currentOne, '4.0.0-rc.1'), '.md'), 'authored Markdown must not be deployed')
        assertTrue(new File(currentOne, '4.0.0-rc.1/assets/branding/klumlogo.svg').file, 'logo must be local to the exact tree')
        assertTrue(new File(currentOne, '4.0.0-rc.1/assets/branding/klumfavicon.svg').file, 'favicon must be local to the exact tree')
        assertContains(exactLanding.text, '<link rel="icon" type="image/svg+xml" href="assets/branding/klumfavicon.svg">',
                'the manifest-approved local branding asset must be the exact-tree favicon')
        assertContains(new File(currentOne, '4.0.0-rc.1/site-manifest.json').text, '"favicon"',
                'site manifest must record the exact favicon asset')
        assertTrue(new File(currentOne, '4.0.0-rc.1/img/klumlogo.png').file, 'authored local assets must be copied')
        String apiLanding = new File(currentOne, '4.0.0-rc.1/api/index.html').text
        assertContains(apiLanding, 'distinct Javadoc base', 'API landing policy')
        assertContains(apiLanding, 'href="../"', 'API landing must link back to the exact documentation landing')
        assertContains(apiLanding, '<link rel="icon" type="image/svg+xml" href="../assets/branding/klumfavicon.svg">',
                'generated API pages must use the manifest-approved exact-tree favicon')
        assertTrue(VersionedDocumentationRenderer.MODULE_REPRESENTATIVE_JAVADOCS['klum-ast-gdsl-metadata'] ==
                'com/blackbuild/klum/ast/gdsl/KlumGdslMetadata.html',
                'the public GDSL metadata contract must have its own current Javadoc base')
        VersionedDocumentationRenderer.MODULE_REPRESENTATIVE_JAVADOCS.each { String module, String representativeType ->
            File moduleOutput = new File(currentOne, "4.0.0-rc.1/api/$module")
            VerifyVersionedDocumentationRendererTask.assertTrue(new File(moduleOutput, representativeType).file, "representative public type must be reachable for $module")
            VerifyVersionedDocumentationRendererTask.assertContains(new File(moduleOutput, 'index.html').text, module, "isolated API base must retain $module")
            VerifyVersionedDocumentationRendererTask.assertContains(apiLanding, "href=\"$module/\"", "API landing must link to $module relative to its own base")
        }
        assertTrue(!new File(currentOne, '4.0.0-rc.1/api/klum-ast-bom').exists(), 'BOM must not have an API output')
        assertTrue(!new File(currentOne, '4.0.0-rc.1/api/klum-ast-json-schema-tool').exists(),
                'the version-pinned JSON Schema adapter must not have a public API output')
        DocumentationSiteServer siteServer = new DocumentationSiteServer(currentOne)
        try {
            siteServer.verify()
        } finally {
            siteServer.close()
        }

        File pending = new File(outputs, 'pending')
        VersionedDocumentationRenderer.render([
                objectDirectory      : fixture,
                outputDirectory      : pending,
                revision             : revision,
                rendererRevision     : revision,
                version              : '4.0.0-rc.1',
                status               : 'pending',
                releaseStage         : 'candidate',
                brandingManifestPath : 'docs/branding/season-4-klumast.json',
                moduleJavadocs       : moduleJavadocs])
        assertContains(new File(pending, '4.0.0-rc.1/index.html').text, 'Pending release evidence', 'pending chrome')
        assertContains(new File(pending, '4.0.0-rc.1/status/index.html').text, 'does not establish a public release', 'pending status boundary')
        expectFailure('final pending documentation requires an approval') {
            VersionedDocumentationRenderer.render([
                    objectDirectory      : fixture,
                    outputDirectory      : new File(outputs, 'unapproved-final'),
                    revision             : revision,
                    rendererRevision     : revision,
                    version              : '4.0.0',
                    status               : 'pending',
                    releaseStage         : 'final',
                    brandingManifestPath : 'docs/branding/season-4-klumast.json',
                    moduleJavadocs       : moduleJavadocs])
        }
        File brandingManifest = new File(fixture, 'docs/branding/season-4-klumast.json')
        new File(fixture, 'docs/branding/final-approval.json').text = JsonOutput.prettyPrint(JsonOutput.toJson([
                schemaVersion          : 1,
                approval               : 'approved-final',
                owner                  : 'Branding owner',
                brandingManifest       : 'docs/branding/season-4-klumast.json',
                brandingManifestSha256 : sha256(brandingManifest.bytes)
        ])) + '\n'
        git(fixture, ['add', '.'])
        git(fixture, ['commit', '-m', 'fixture final branding approval'])
        String finalRevision = git(fixture, ['rev-parse', 'HEAD']).trim()
        VersionedDocumentationRenderer.render([
                objectDirectory            : fixture,
                outputDirectory            : new File(outputs, 'approved-final'),
                revision                   : finalRevision,
                rendererRevision           : finalRevision,
                version                    : '4.0.0',
                status                     : 'pending',
                releaseStage               : 'final',
                brandingManifestPath       : 'docs/branding/season-4-klumast.json',
                finalBrandingApprovalPath  : 'docs/branding/final-approval.json',
                moduleJavadocs             : moduleJavadocs])
        assertContains(new File(outputs, 'approved-final/4.0.0/site-manifest.json').text, 'final-approval.json', 'final approval must be captured')
        brandingManifest.text = brandingManifest.text.replace('Season 4: The Makeover', 'Changed Season')
        git(fixture, ['add', '.'])
        git(fixture, ['commit', '-m', 'fixture changed final branding'])
        String changedBrandingRevision = git(fixture, ['rev-parse', 'HEAD']).trim()
        expectFailure('changed final branding manifest invalidates approval') {
            VersionedDocumentationRenderer.render([
                    objectDirectory            : fixture,
                    outputDirectory            : new File(outputs, 'changed-final-branding'),
                    revision                   : changedBrandingRevision,
                    rendererRevision           : changedBrandingRevision,
                    version                    : '4.0.0',
                    status                     : 'pending',
                    releaseStage               : 'final',
                    brandingManifestPath       : 'docs/branding/season-4-klumast.json',
                    finalBrandingApprovalPath  : 'docs/branding/final-approval.json',
                    moduleJavadocs             : moduleJavadocs])
        }
        git(fixture, ['checkout', '--detach', revision])
        git(fixture, ['update-ref', 'refs/remotes/origin/master', revision])
        PreparePendingDocumentationStageTask.validateIdentity(fixture, 'candidate', '4.0.0-rc.1', revision, '4.0.0-rc.1', 'master')
        assertTrue(PreparePendingDocumentationStageTask.validateRenderedManifest(pending, 'candidate', '4.0.0-rc.1', revision).exactPath ==
                "pending/4.0.0-rc.1/$revision/", 'pending handoff must bind stage, version, and SHA to its immutable path')
        expectFailure('missing pending site manifest') {
            PreparePendingDocumentationStageTask.validateRenderedManifest(new File(outputs, 'missing-pending-manifest'), 'candidate', '4.0.0-rc.1', revision)
        }
        expectFailure('malformed pending stage') {
            PreparePendingDocumentationStageTask.validateIdentity(fixture, 'preview', '4.0.0-rc.1', revision, '4.0.0-rc.1', 'master')
        }
        expectFailure('malformed pending SHA') {
            PreparePendingDocumentationStageTask.validateIdentity(fixture, 'candidate', '4.0.0-rc.1', 'A' * 40, '4.0.0-rc.1', 'master')
        }
        expectFailure('pending stage/version mismatch') {
            PreparePendingDocumentationStageTask.validateIdentity(fixture, 'candidate', '4.0.0', revision, '4.0.0', 'master')
        }
        expectFailure('pending off-master revision') {
            VerifyVersionedDocumentationRendererTask.git(fixture, ['update-ref', '-d', 'refs/remotes/origin/master'])
            PreparePendingDocumentationStageTask.validateIdentity(fixture, 'candidate', '4.0.0-rc.1', revision, '4.0.0-rc.1', 'master')
        }
        git(fixture, ['update-ref', 'refs/remotes/origin/master', revision])

        File historical = new File(outputs, 'historical')
        render(fixture, historical, revision, '3.0.1', 'archived', moduleJavadocs, '/archive/', '', 'Home.md')
        assertContains(new File(historical, '3.0.1/Legacy/index.html').text, 'Archived (legacy)', 'archived chrome')
        assertContains(new File(historical, '3.0.1/Legacy/index.html').text, '&lt;klum-version&gt;',
                'historical wiki content must retain its portable text without current-documentation substitution')
        assertContains(new File(historical, '3.0.1/Legacy/index.html').text, 'href="../"', 'historical navigation must use extensionless relative links')
        assertTrue(new File(historical, '3.0.1/index.html').file, 'exact version must expose its authoritative landing page')
        assertContains(new File(historical, '3.0.1/site-manifest.json').text, 'not-applicable', 'historical branding exclusion')
        assertContains(new File(historical, 'archive/index.html').text, 'href="../2.2.0/"', 'archive index must use a site-relative exact-version link')
        assertContains(new File(historical, '3.0.1/index.html').text, 'Historical home', 'historical render must select wiki/')
        assertTrue(new File(historical, '3.0.1').directory, 'historical exact versions must live at the root version path')
        assertContains(RenderHistoricalDocumentationTask.apiIndex('3.0.1', [
                'klum-ast': [availability: 'imported', output: 'klum-ast/index.html'],
                'klum-ast-bean-validation': [availability: 'unavailable', reason: 'No released Javadoc JAR exists for this module and version.']
        ]), '[Documentation landing](../)', 'historical API landing back-link')
        assertEqual(GenerateGitHubWikiMigrationStubsTask.destinationFor('Retired.md', [] as Set),
                "${GenerateGitHubWikiMigrationStubsTask.CANONICAL_BASE}/archive/", 'legacy page fallback')
        assertContains(GenerateGitHubWikiMigrationStubsTask.stubContent('Basics.md',
                "${GenerateGitHubWikiMigrationStubsTask.CANONICAL_BASE}/stable/Basics/"),
                'does not configure or claim an HTTP redirect', 'wiki-stub redirect boundary')

        expectFailure('dirty input') {
            new File(fixture, 'dirty.txt').text = 'dirty'
            VerifyVersionedDocumentationRendererTask.render(fixture, new File(outputs, 'dirty-output'), revision, '4.0.0-rc.1', 'public-rc', moduleJavadocs)
        }
        new File(fixture, 'dirty.txt').delete()
        expectFailure('unresolved revision') {
            VerifyVersionedDocumentationRendererTask.render(fixture, new File(outputs, 'missing-revision'), '0' * 40, '4.0.0-rc.1', 'public-rc', moduleJavadocs)
        }
        expectFailure('public-rc must be an RC') {
            VerifyVersionedDocumentationRendererTask.render(fixture, new File(outputs, 'not-an-rc'), revision, '4.0.0', 'public-rc', moduleJavadocs)
        }
        expectFailure('development aliases are forbidden') {
            VerifyVersionedDocumentationRendererTask.render(fixture, new File(outputs, 'development'), revision, '4.0.0-rc.1', 'development', moduleJavadocs)
        }

        new File(fixture, 'docs/user/status/index.html').with { parentFile.mkdirs(); text = 'collision\n' }
        git(fixture, ['add', '.'])
        git(fixture, ['commit', '-m', 'fixture duplicate path'])
        String duplicateRevision = git(fixture, ['rev-parse', 'HEAD']).trim()
        expectFailure('renderer-owned path collision') {
            VerifyVersionedDocumentationRendererTask.render(fixture, new File(outputs, 'duplicate'), duplicateRevision, '4.0.0-rc.1', 'public-rc', moduleJavadocs)
        }

        File missingRoot = Files.createTempDirectory(temporaryDir.toPath(), 'documentation-missing-root-').toFile()
        git(missingRoot, ['init'])
        git(missingRoot, ['config', 'user.email', 'fixtures@example.invalid'])
        git(missingRoot, ['config', 'user.name', 'Documentation fixtures'])
        new File(missingRoot, 'wiki').mkdirs()
        new File(missingRoot, 'wiki/Legacy.md').text = '# legacy\n'
        git(missingRoot, ['add', '.'])
        git(missingRoot, ['commit', '-m', 'fixture missing current root'])
        String missingRootRevision = git(missingRoot, ['rev-parse', 'HEAD']).trim()
        expectFailure('missing current source root') {
            VerifyVersionedDocumentationRendererTask.render(missingRoot, new File(outputs, 'missing-root'), missingRootRevision, '4.0.0-rc.1', 'public-rc', moduleJavadocs)
        }

        File malformedBranding = Files.createTempDirectory(temporaryDir.toPath(), 'documentation-malformed-branding-').toFile()
        initializeFixture(malformedBranding)
        new File(malformedBranding, 'docs/branding/season-4-klumast.json').text = '{}\n'
        git(malformedBranding, ['add', '.'])
        git(malformedBranding, ['commit', '-m', 'fixture malformed branding'])
        String malformedRevision = git(malformedBranding, ['rev-parse', 'HEAD']).trim()
        expectFailure('malformed branding manifest') {
            VerifyVersionedDocumentationRendererTask.render(malformedBranding, new File(outputs, 'malformed-branding'), malformedRevision, '4.0.0-rc.1', 'public-rc', moduleJavadocs)
        }

        File missingResponsiveAsset = Files.createTempDirectory(temporaryDir.toPath(), 'documentation-missing-responsive-asset-').toFile()
        initializeFixture(missingResponsiveAsset)
        new File(missingResponsiveAsset, 'docs/user/img/klumast-season-4-documentation-compact.svg').delete()
        git(missingResponsiveAsset, ['add', '-u'])
        git(missingResponsiveAsset, ['commit', '-m', 'fixture missing responsive asset'])
        String missingResponsiveAssetRevision = git(missingResponsiveAsset, ['rev-parse', 'HEAD']).trim()
        expectFailure('missing compact Season 4 lockup asset') {
            VerifyVersionedDocumentationRendererTask.render(missingResponsiveAsset, new File(outputs, 'missing-responsive-asset'),
                    missingResponsiveAssetRevision, '4.0.0-rc.1', 'public-rc', moduleJavadocs)
        }

        Map<String, File> missingModule = new LinkedHashMap<>(moduleJavadocs)
        missingModule.remove('klum-ast-runtime')
        File failedOutput = new File(outputs, 'missing-module-javadoc')
        expectFailure('missing module Javadoc output') {
            VerifyVersionedDocumentationRendererTask.render(fixture, failedOutput, revision, '4.0.0-rc.1', 'public-rc', missingModule)
        }
        assertTrue(!failedOutput.exists(), 'A failed Javadoc input must not produce a partial exact-version render')

        File mirror = new File(moduleJavadocs['klum-ast'], 'com/example/Example_DSL.html')
        mirror.parentFile.mkdirs()
        mirror.text = 'mirror'
        expectFailure('IDE source mirror exclusion') {
            VerifyVersionedDocumentationRendererTask.render(fixture, new File(outputs, 'mirror'), revision, '4.0.0-rc.1', 'public-rc', moduleJavadocs)
        }
        mirror.delete()

        Map<String, File> bom = new LinkedHashMap<>(moduleJavadocs)
        bom['klum-ast-bom'] = new File(temporaryDir, 'bom-javadocs')
        bom['klum-ast-bom'].mkdirs()
        expectFailure('BOM exclusion') {
            VerifyVersionedDocumentationRendererTask.render(fixture, new File(outputs, 'bom'), revision, '4.0.0-rc.1', 'public-rc', bom)
        }

        Map<String, File> merged = new LinkedHashMap<>(moduleJavadocs)
        merged['klum-ast-runtime'] = merged['klum-ast']
        expectFailure('isolated module outputs') {
            VerifyVersionedDocumentationRendererTask.render(fixture, new File(outputs, 'merged'), revision, '4.0.0-rc.1', 'public-rc', merged)
        }

        Map<String, List<String>> dependencies = contractDependencies.get()
        Set<String> directDependencies = dependencies['renderVersionedDocumentation'] as Set
        Set<String> expectedDependencies = VersionedDocumentationRenderer.MODULE_REPRESENTATIVE_JAVADOCS.keySet().collect { ":$it:javadoc".toString() } as Set
        if (!directDependencies.containsAll(expectedDependencies))
            throw new GradleException("Exact-version rendering must depend on every allowed module Javadoc task; actual direct dependencies: $directDependencies")
        assertTrue(!directDependencies.contains(':klum-ast-bom:javadoc'), 'BOM must not be wired into exact-version API rendering')

        Set<String> mavenPublicationDependencies = dependencies['publishMavenProductToSonatype'] as Set
        Set<String> expectedMavenPublicationDependencies = expectedMavenPublicationTasks.get() as Set
        assertTrue(!expectedMavenPublicationDependencies.empty,
                'the protected Maven publication aggregate must discover at least one Sonatype publication task')
        assertTrue(mavenPublicationDependencies.containsAll(expectedMavenPublicationDependencies),
                "the protected Maven publication aggregate must depend on every Sonatype publication task; actual direct dependencies: $mavenPublicationDependencies")
        assertTrue(mavenPublicationDependencies.contains(':klum-ast-gradle-plugin:assemble'),
                'the protected Maven publication aggregate must assemble Gradle plugins before staging')
        assertTrue(dependencies['closeSonatypeStagingRepository'].contains(':publishMavenProductToSonatype'),
                'closing the protected Sonatype staging repository must require Maven publication first')
        Map<String, List<String>> protectedOperations = protectedOperationDependencies.get()
        String authorization = ':verifyProtectedReleaseAuthorization'
        assertTrue(protectedOperations[authorization].containsAll([
                ':verifyReleaseVersion', ':verifyVersionedDocumentationRenderer', ':check']),
                'protected authorization must require successful local version and documentation validation')
        for (operation in protectedOperations.entrySet()) {
            if (operation.key != authorization)
                assertTrue(operation.value.contains(authorization),
                        "${operation.key} must have a real dependency on protected release authorization")
        }
        assertTrue(protectedOperations[':releaseSonatypeStagingRepository'].contains(':closeSonatypeStagingRepository'),
                'staging release must require successful staging close, including under --continue')
        assertTrue(protectedOperations[':klum-ast-gradle-plugin:publishPlugins'].contains(':closeAndReleaseSonatypeStagingRepository'),
                'Portal publication must require successful Sonatype close/release, including under --continue')
        String baseConventions = new File(repositoryDirectory.get().asFile, 'buildSrc/src/main/groovy/klum-ast.base-conventions.gradle').text
        assertContains(baseConventions, 'gradle.taskGraph.hasTask(":publishCompleteKlumAstProduct")',
                'protected complete-product publication must require Maven signatures')
        assertContains(baseConventions, 'useInMemoryPgpKeys(signingKey, signingPassword)',
                'protected in-memory signing credentials must configure a Gradle signatory')

        Map<String, List<String>> dependencyNames = dependencies.collectEntries { name, paths ->
            [(name): paths.collect { it.tokenize(':').last() }]
        }
        Set<String> localRenderDependencies = dependencies['renderLocalDocumentationFiles'] as Set
        assertTrue(dependencyNames['renderLocalDocumentation'].contains('verifyLocalDocumentationSite'),
                'local documentation entry point must verify the rendered site')
        assertTrue(dependencyNames['verifyLocalDocumentationSite'].contains('renderLocalDocumentationFiles'),
                'local documentation verification must require the local render')
        assertTrue(dependencyNames['previewLocalDocumentation'].contains('renderLocalDocumentationFiles'),
                'local documentation preview must require the same local render')
        assertTrue(localRenderDependencies.contains(':cleanLocalDocumentationOutput'),
                'local documentation rendering must clear its dedicated output first')
        assertTrue(localRenderDependencies.containsAll(expectedDependencies),
                'local documentation rendering must include every allowed module Javadoc task')
        Map<String, String> localSettings = localRenderSettings.get()
        assertTrue(localSettings['version'] == '4.3.0-tracer', 'local documentation version must default to 4.3.0-tracer')
        assertTrue(localSettings['status'] == 'tracer', 'local documentation status must default to tracer')
        assertTrue(localSettings['brandingManifest'] == 'docs/branding/season-4.3-klumast.json',
                'local documentation must default to the Season 4.3 branding manifest')
        assertTrue(localSettings['objectDirectory'] == repositoryDirectory.get().asFile.canonicalPath,
                'local documentation must default to the repository object directory')
        assertTrue(localSettings['outputDirectory'] == localSettings['expectedOutputDirectory'],
                'local documentation must default to its dedicated review output')
        assertTrue(localSettings['revision'] == git(repositoryDirectory.get().asFile, ['rev-parse', 'HEAD']).trim(),
                'local documentation revision must default to the full current HEAD')
        assertTrue(localSettings['rendererRevision'] == localSettings['revision'],
                'local renderer revision must default to the rendered revision')
        standardJavadocs.get().each { ModuleJavadoc javadoc ->
            String module = javadoc.module.get()
            String representativeType = VersionedDocumentationRenderer.MODULE_REPRESENTATIVE_JAVADOCS[module]
            VerifyVersionedDocumentationRendererTask.assertTrue(new File(javadoc.outputDirectory.get().asFile, representativeType).file, "standard $module Javadocs must expose a representative public type")
            VerifyVersionedDocumentationRendererTask.assertTrue(javadoc.sourceFiles.files.every { !it.name.endsWith('_DSL.java') }, "standard $module Javadocs must exclude IDE source mirrors")
        }

        assertTrue(wikiPublisherDescription.get().contains('fails closed'),
                'Former mutable wiki publisher must be registered as a fail-closed task')
        assertTrue(dependencyNames['preparePendingDocumentationStage'].contains('verifyRenderedDocumentationSite'),
                'protected pending preparation must require the HTTP presentation and link crawl')
        String pagesWorkflow = new File(repositoryDirectory.get().asFile, '.github/workflows/publish-pending-documentation.yml').text
        assertContains(pagesWorkflow, 'name: "_REL-1a: Stage pending documentation (reusable)"',
                'the pending Pages workflow must remain visibly distinct as the reusable REL-1 stage')
        int workflowCallStart = pagesWorkflow.indexOf('  workflow_call:\n')
        int workflowCallInputs = pagesWorkflow.indexOf('    inputs:\n', workflowCallStart)
        assertTrue(workflowCallStart >= 0 && workflowCallInputs > workflowCallStart,
                'the reusable Pages workflow must declare a workflow_call input contract')
        String pagesWorkflowCallContract = pagesWorkflow.substring(workflowCallStart, workflowCallInputs)
        assertContains(pagesWorkflow, 'pending/$RELEASE_VERSION/$EXPECTED_COMMIT/', 'pending Pages path must be version and SHA scoped')
        assertContains(pagesWorkflow, 'test ! -e "pages/$expected_path"', 'existing immutable pending Pages paths must be rejected')
        assertContains(pagesWorkflow, 'DOCUMENTATION_PAGES_READY', 'pending Pages must fail closed before the rehearsal/configuration gate')
        assertContains(pagesWorkflow, 'test -f pages/.nojekyll', 'protected Pages ledger must be pre-initialized for static HTML')
        assertContains(pagesWorkflow, 'actions/upload-pages-artifact@7b1f4a764d45c48632c6b24a0339c27f5614fb0b', 'read-back-verified gh-pages bytes must become the Pages artifact')
        assertContains(pagesWorkflow, 'actions/deploy-pages@cd2ce8fcbc39b97be8ca5fce6e763baed58fa128', 'official Pages deployment must precede artifact publication')
        assertContains(pagesWorkflow, 'deployment_commit', 'gh-pages commit identity must remain separate from Pages deployment identity')
        assertContains(pagesWorkflow, 'name: documentation-pages-writer', 'only the protected Pages writer environment may receive writer credentials')
        assertContains(pagesWorkflow, 'name: documentation-pages', 'the Pages deployment environment must remain separate from the writer')
        assertTrue(!pagesWorkflowCallContract.contains('PAGES_WRITER_APP_ID') &&
                !pagesWorkflowCallContract.contains('PAGES_WRITER_APP_PRIVATE_KEY'),
                'environment-owned writer secrets must not be required from the reusable workflow caller')
        assertContains(pagesWorkflow, 'actions/create-github-app-token@d72941d797fd3113feb6b93fd0dec494b13a2547', 'gh-pages writes must use the dedicated Pages writer App')
        assertContains(pagesWorkflow, 'PAGES_WRITER_TOKEN', 'the dedicated App token must be used only for gh-pages writes')
        assertTrue(!pagesWorkflow.contains('git push origin HEAD:gh-pages'), 'the workflow token must not write the Pages ledger directly')
        assertContains(pagesWorkflow, '"-Prelease.stage=$RELEASE_STAGE"', 'pending documentation must configure its exact protected release stage without Nebula tagging')
        assertContains(pagesWorkflow, '"-Prelease.version=$RELEASE_VERSION"', 'pending documentation must configure its exact protected release version without Nebula tagging')
        assertTrue(!pagesWorkflow.contains('./gradlew "$RELEASE_STAGE"'), 'pending documentation must not invoke Nebula tag-producing lifecycle tasks')
        String stagedCopy = 'cp -a "build/pending-documentation/$RELEASE_VERSION/." "pages/$EXACT_PATH"'
        String stagedManifest = 'staged_manifest="build/pending-documentation/$RELEASE_VERSION/site-manifest.json"'
        String fetchedManifest = 'git -C pages show "FETCH_HEAD:${EXACT_PATH}site-manifest.json" > "$written_manifest"'
        String manifestComparison = 'cmp -- "$staged_manifest" "$written_manifest"'
        assertContains(pagesWorkflow, stagedCopy, 'the rendered pending snapshot must be copied into the ledger')
        assertContains(pagesWorkflow, fetchedManifest, 'the manifest comparison must read the fetched ledger commit')
        assertTrue(!pagesWorkflow.contains('mv "build/pending-documentation/$RELEASE_VERSION/."'),
                'the staged pending snapshot must remain available for read-back verification')
        assertTrue(pagesWorkflow.indexOf(stagedCopy) < pagesWorkflow.indexOf(stagedManifest),
                'the staged snapshot must be copied before its manifest is retained for read-back')
        assertTrue(pagesWorkflow.indexOf('test "$(git -C pages rev-parse FETCH_HEAD)" = "$DEPLOYMENT_COMMIT"') < pagesWorkflow.indexOf(manifestComparison),
                'the fetched ledger identity must be verified before its manifest is compared')
        assertTrue(pagesWorkflow.indexOf(fetchedManifest) < pagesWorkflow.indexOf(manifestComparison),
                'the manifest comparison must use bytes read from the fetched ledger')
        assertTrue(pagesWorkflow.indexOf(stagedManifest) < pagesWorkflow.indexOf(manifestComparison),
                'the staged manifest must remain available until post-push byte comparison completes')
        assertTrue(!pagesWorkflow.contains('publishCompleteKlumAstProduct'), 'Pages workflow must not publish artifacts')
        assertContains(pagesWorkflow, 'git/ref/tags/v$RELEASE_VERSION',
                'the pending Pages workflow must check release tags through the authoritative remote API')
        assertContains(pagesWorkflow, 'releases/tags/v$RELEASE_VERSION',
                'the pending Pages workflow must check GitHub releases through the authoritative remote API')
        assertTrue(!pagesWorkflow.contains('git show-ref --verify'),
                'the pending Pages workflow must not decide release identity from runner-local Git refs')
        assertContains(pagesWorkflow, 'maintenance_branch="release/${BASH_REMATCH[1]}.${BASH_REMATCH[2]}.x"',
                'pending Pages must derive the only allowed maintenance line from the exact release version')
        assertContains(pagesWorkflow, 'git merge-base --is-ancestor "$EXPECTED_COMMIT" "origin/$SOURCE_BRANCH"',
                'pending Pages must bind the exact source SHA to its allowed source line')
        assertContains(pagesWorkflow, '"-PdocumentationSourceBranch=$SOURCE_BRANCH"',
                'pending documentation must pass the selected source branch into the Gradle identity gate')
        String pendingRenderStep = pagesWorkflow.substring(pagesWorkflow.indexOf('      - name: Render and validate the immutable pending snapshot'),
                pagesWorkflow.indexOf('      - id: handoff'))
        assertContains(pendingRenderStep, 'SOURCE_BRANCH: ${{ github.ref_name }}',
                'the pending render must bind its source branch to the protected dispatch ref')
        String releaseWorkflow = new File(repositoryDirectory.get().asFile, '.github/workflows/release.yml').text
        assertContains(releaseWorkflow, 'name: "REL-1: Publish protected release"',
                'protected publication must retain the manually dispatched REL-1 display name')
        int identityPreflightStart = releaseWorkflow.indexOf('  verify-release-identity-available:\n')
        int pendingStageStart = releaseWorkflow.indexOf('  stage-pending-documentation:\n')
        int publishStageStart = releaseWorkflow.indexOf('  publish:\n', pendingStageStart)
        assertTrue(identityPreflightStart >= 0 && pendingStageStart > identityPreflightStart && publishStageStart > pendingStageStart,
                'artifact workflow must preflight remote release identity before pending documentation and publication')
        String identityPreflight = releaseWorkflow.substring(identityPreflightStart, pendingStageStart)
        String pendingDocumentationStage = releaseWorkflow.substring(pendingStageStart, publishStageStart)
        String publicationStage = releaseWorkflow.substring(publishStageStart)
        assertContains(identityPreflight, 'git/ref/tags/v$RELEASE_VERSION',
                'the preflight must check release tags through the authoritative remote API')
        assertContains(identityPreflight, 'releases/tags/v$RELEASE_VERSION',
                'the preflight must check GitHub releases through the authoritative remote API')
        assertTrue(!identityPreflight.contains('git show-ref --verify'),
                'the preflight must not decide release identity from runner-local Git refs')
        assertContains(pendingDocumentationStage, 'uses: ./.github/workflows/publish-pending-documentation.yml',
                'the pending documentation stage must call the reusable Pages workflow')
        assertContains(pendingDocumentationStage, 'needs: [validate-release-input, verify-release-identity-available, verify-release-ci]',
                'the pending documentation stage must remain unreachable before remote identity preflight succeeds')
        assertContains(pendingDocumentationStage, 'secrets: inherit',
                'the pending documentation stage must forward the reusable Pages workflow secret contract')
        assertContains(releaseWorkflow, 'contents: read', 'the reusable Pages workflow caller must not receive ledger-write authority')
        assertContains(releaseWorkflow, 'pages: write', 'reusable Pages workflow caller must grant Pages deployment authority')
        assertContains(releaseWorkflow, 'id-token: write', 'reusable Pages workflow caller must grant OIDC authority')
        assertContains(releaseWorkflow, 'DOCUMENTATION_MANIFEST_SHA256', 'artifact workflow must recheck the pending manifest handoff')
        assertContains(releaseWorkflow, 'Release workflows may run only from master or $maintenance_branch.',
                'REL-1 must reject source lines other than master or the version-matching maintenance branch')
        assertContains(releaseWorkflow, 'git merge-base --is-ancestor "$actual_commit" "origin/$SOURCE_BRANCH"',
                'REL-1 must bind the authorized SHA to the selected allowed source line')
        assertContains(releaseWorkflow, './gradlew publishCompleteKlumAstProduct', 'artifact publication must use the guarded complete-product task without Nebula tagging')
        assertContains(releaseWorkflow, '-Prelease.version=${{ inputs.version }}', 'artifact publication must configure the exact protected release version')
        assertContains(releaseWorkflow, '-Prelease.stage=${{ inputs.stage }}', 'artifact publication must configure the exact protected release stage')
        assertTrue(!releaseWorkflow.contains('./gradlew ${{ inputs.stage }}'), 'artifact publication must not invoke Nebula tag-producing lifecycle tasks')
        assertContains(publicationStage, 'git/ref/tags/v$RELEASE_VERSION',
                'publication must recheck release tags through the authoritative remote API')
        assertContains(publicationStage, 'releases/tags/v$RELEASE_VERSION',
                'publication must recheck GitHub releases through the authoritative remote API')
        assertTrue(!publicationStage.contains('git show-ref --verify'),
                'publication must not decide release identity from runner-local Git refs')
        assertTrue(releaseWorkflow.indexOf('needs: [validate-release-input, verify-release-identity-available, verify-release-ci, stage-pending-documentation]') <
                releaseWorkflow.indexOf('publishCompleteKlumAstProduct'), 'RC/final publication must retain the pending-documentation dependency')
        assertTrue(!releaseWorkflow.contains('  verify-public-gradle-plugins:') &&
                !releaseWorkflow.contains('  await-public-maven-product:') && !releaseWorkflow.contains('sleep '),
                'REL-1 must end without public registry polling or an idle runner')
        assertContains(releaseWorkflow, '  publication-receipt:',
                'REL-1 must retain a publication handoff after protected publication')
        assertContains(releaseWorkflow, "outcome='published; public availability proof pending'",
                'RC/final publication must retain pending public proof')
        assertContains(releaseWorkflow, "outcome='published; experimental and unqualified'",
                'milestone publication must complete without a public-proof claim')

        String pluginConsumerSettings = new File(repositoryDirectory.get().asFile, 'release/plugin-consumer/settings.gradle').text
        String mavenConsumerSettings = new File(repositoryDirectory.get().asFile, 'release/maven-consumer/settings.gradle').text
        assertContains(pluginConsumerSettings, 'gradlePluginPortal()',
                'the Plugin Portal fixture must resolve plugin markers from the real Plugin Portal')
        assertTrue(!pluginConsumerSettings.contains('mavenCentral()'),
                'the Plugin Portal fixture must not permit Maven Central fallback')
        assertContains(mavenConsumerSettings, 'mavenCentral()',
                'the Maven fixture must resolve the product from Maven Central')
        assertTrue(!mavenConsumerSettings.contains('gradlePluginPortal()'),
                'the Maven fixture must not resolve plugin markers')

        String publicProofWorkflow = new File(repositoryDirectory.get().asFile, '.github/workflows/verify-public-release.yml').text
        assertContains(publicProofWorkflow, 'name: "REL-2: Verify public release"',
                'public proof must retain the manually dispatched REL-2 display name')
        int proofDispatchStart = publicProofWorkflow.indexOf('  workflow_dispatch:\n')
        int proofPermissionsStart = publicProofWorkflow.indexOf('permissions:\n')
        assertTrue(proofDispatchStart >= 0 && proofPermissionsStart > proofDispatchStart,
                'unified verification must retain one explicit manual-dispatch input contract')
        String proofDispatch = publicProofWorkflow.substring(proofDispatchStart, proofPermissionsStart)
        assertContains(publicProofWorkflow, 'stage:', 'public proof must bind the protected release stage')
        assertContains(publicProofWorkflow, 'commit:', 'public proof must bind the full source SHA')
        assertContains(publicProofWorkflow, 'Release workflows may run only from master or $maintenance_branch.',
                'REL-2 must reject source lines other than master or the version-matching maintenance branch')
        assertContains(publicProofWorkflow, 'git merge-base --is-ancestor "$EXPECTED_COMMIT" "origin/$SOURCE_BRANCH"',
                'REL-2 must bind its exact release SHA to the selected allowed source line')
        assertContains(proofDispatch, 'version:', 'unified verification dispatch must bind the exact release version')
        assertTrue(!proofDispatch.contains('proof_run:') && !proofDispatch.contains('proof_attempt:'),
                'unified verification dispatch must not ask maintainers to copy a proof identity')
        assertContains(publicProofWorkflow, 'public-release-proof-${{ github.run_id }}.${{ github.run_attempt }}',
                'public proof must retain its immutable run and attempt identity')
        assertContains(publicProofWorkflow, 'outcome: "publicly-resolved"',
                'public proof must name its successful public-resolution outcome')
        assertContains(publicProofWorkflow, 'proof_identity: ${{ steps.proof-handoff.outputs.proof_identity }}',
                'the credential-free proof job must expose its retained immutable identity to downstream jobs')
        assertContains(publicProofWorkflow, 'uses: ./.github/workflows/promote-public-documentation.yml',
                'the unified verification workflow must call proof-gated documentation promotion itself')
        assertTrue(!publicProofWorkflow.contains('PAGES_WRITER_'),
                'the unified caller must not name or receive the Pages writer credentials')
        assertContains(publicProofWorkflow, 'proof_run: ${{ needs.resolve.outputs.proof_run }}',
                'documentation promotion must receive the proof run internally from the completed proof job')
        assertContains(publicProofWorkflow, 'proof_attempt: ${{ needs.resolve.outputs.proof_attempt }}',
                'documentation promotion must receive the proof attempt internally from the completed proof job')
        assertContains(publicProofWorkflow, '  validate-release-record:',
                'verification must validate the maintainer-created release record before public proof')
        assertContains(publicProofWorkflow, 'needs: [validate-identity, validate-release-record]',
                'public proof must wait for exact tag and release validation')
        assertContains(publicProofWorkflow, 'select(.object.type == "tag") | .object.sha',
                'verification must reject lightweight tags')
        assertContains(publicProofWorkflow, '.tag_name == $tag and .prerelease == $prerelease and .draft == false',
                'verification must verify the matching GitHub release name and candidate flag')
        assertTrue(!publicProofWorkflow.contains('target_commitish'),
                'the annotated tag, not GitHub\'s display-oriented release target, must bind the release to the commit')
        assertTrue(!publicProofWorkflow.contains('SONATYPE_') && !publicProofWorkflow.contains('SIGNING_') && !publicProofWorkflow.contains('GRADLE_PUBLISH_'),
                'unified verification must not receive artifact-publishing credentials')
        assertTrue(!publicProofWorkflow.contains('contents: write') && !publicProofWorkflow.contains('git push ') && !publicProofWorkflow.contains('--request POST'),
                'verification must validate rather than create a tag or GitHub release')
        int proofJobStart = publicProofWorkflow.indexOf('  resolve:\n')
        int promotionJobStart = publicProofWorkflow.indexOf('  promote-public-documentation:\n')
        assertTrue(proofJobStart >= 0 && promotionJobStart > proofJobStart,
                'unified verification must order credential-free proof before documentation promotion')
        String proofJob = publicProofWorkflow.substring(proofJobStart, promotionJobStart)
        String promotionJob = publicProofWorkflow.substring(promotionJobStart)
        assertTrue(!proofJob.contains('contents: write') && !proofJob.contains('pages: write') && !proofJob.contains('id-token: write'),
                'the public proof job itself must remain credential-free')
        assertContains(promotionJob, 'pages: write',
                'only the promotion call may receive Pages deployment authority')
        assertTrue(!promotionJob.contains('contents: write'),
                'documentation promotion must not receive repository-record write authority')
        assertContains(promotionJob, 'secrets: inherit',
                'the reusable promotion caller must preserve the called writer job\'s environment secret context')

        String promotionWorkflow = new File(repositoryDirectory.get().asFile, '.github/workflows/promote-public-documentation.yml').text
        assertContains(promotionWorkflow, 'name: "_REL-2a: Promote proven public documentation (reusable)"',
                'documentation promotion must remain visibly distinct as the reusable REL-2 stage')
        assertContains(promotionWorkflow, 'workflow_call:', 'documentation promotion must be callable only from the unified verification workflow')
        assertTrue(!promotionWorkflow.contains('workflow_dispatch:'),
                'documentation promotion must not expose a second manual dispatch requiring copied proof identity')
        assertContains(promotionWorkflow, 'group: pending-documentation-gh-pages',
                'promotion must serialize gh-pages mutations with the pending-stage writer')

        String recoveryWorkflow = new File(repositoryDirectory.get().asFile, '.github/workflows/recover-public-release-record.yml').text
        assertContains(recoveryWorkflow, 'name: "REC-1: Recover incomplete public release record"',
                'exceptional record recovery must retain the manually dispatched REC-1 display name')
        assertContains(recoveryWorkflow, 'workflow_dispatch:',
                'exceptional release-record recovery must retain its explicit manual dispatch contract')
        assertContains(recoveryWorkflow, 'verification_run:',
                'recovery must bind the exact failed REL-2 run')
        assertContains(recoveryWorkflow, 'verification_attempt:',
                'recovery must bind the exact successful proof attempt')
        assertContains(recoveryWorkflow, '.conclusion == "failure"',
                'recovery must accept only a failed parent verification run')
        assertContains(recoveryWorkflow, 'Publish proven public documentation" and .conclusion == "success"',
                'recovery must require the completed public documentation promotion')
        assertContains(recoveryWorkflow, 'Deploy the promoted public documentation" and .conclusion == "success"',
                'recovery must require the completed Pages deployment')
        assertContains(recoveryWorkflow, 'Validate the manually created release record',
                'recovery must validate, rather than create, the maintainer-created record')
        assertContains(recoveryWorkflow, 'select(.object.type == "tag") | .object.sha',
                'recovery must reject lightweight tags')
        assertTrue(!recoveryWorkflow.contains('target_commitish'),
                'recovery must bind the release to the verified annotated tag rather than GitHub\'s display target')
        assertTrue(!recoveryWorkflow.contains('name: release-record') && !recoveryWorkflow.contains('contents: write') &&
                !recoveryWorkflow.contains('git push ') && !recoveryWorkflow.contains('--request POST'),
                'recovery must be read-only and must not require a release-record writer environment')
        assertTrue(!recoveryWorkflow.contains('PAGES_WRITER_') && !recoveryWorkflow.contains('pages: write') && !recoveryWorkflow.contains('id-token: write'),
                'release-record recovery must not receive Pages writer or deployment authority')
        assertTrue(!recoveryWorkflow.contains('SONATYPE_') && !recoveryWorkflow.contains('SIGNING_') && !recoveryWorkflow.contains('GRADLE_PUBLISH_'),
                'release-record recovery must not receive artifact-publishing credentials')
        assertContains(recoveryWorkflow, 'Release recovery may run only from master or $maintenance_branch.',
                'recovery must reject source lines other than master or the version-matching maintenance branch')
        assertContains(recoveryWorkflow, 'git merge-base --is-ancestor "$EXPECTED_COMMIT" "origin/$SOURCE_BRANCH"',
                'recovery must bind its exact release SHA to the selected allowed source line')
        assertContains(promotionWorkflow, 'Documentation promotion may run only from master or $maintenance_branch.',
                'documentation promotion must reject a dispatch outside its allowed release lines')
        assertContains(promotionWorkflow, '(.head_branch == "master" or .head_branch == $maintenanceBranch)',
                'promotion must accept only a REL-2 proof run from master or the version-matching maintenance branch')
        assertContains(promotionWorkflow, 'git merge-base --is-ancestor "$EXPECTED_COMMIT" "origin/$SOURCE_BRANCH"',
                'documentation promotion must bind its exact source SHA to the selected allowed source line')
        assertContains(promotionWorkflow, 'name: documentation-pages-writer',
                'only the protected Pages writer environment may receive documentation writer credentials')
        assertContains(promotionWorkflow, 'secrets.PAGES_WRITER_APP_ID',
                'the writer app identifier must resolve inside the protected writer job')
        assertContains(promotionWorkflow, 'secrets.PAGES_WRITER_APP_PRIVATE_KEY',
                'the writer app private key must resolve inside the protected writer job')
        assertContains(promotionWorkflow,
                'Its reusable-workflow caller must retain secrets: inherit; do not move these environment credentials to repository scope.',
                'an empty writer secret must fail closed while preserving its environment boundary')
        assertContains(promotionWorkflow, 'name: documentation-pages',
                'public documentation deployment must remain separate from the writer environment')
        assertContains(promotionWorkflow, 'public-release-proof-$PROOF_RUN.$PROOF_ATTEMPT',
                'promotion must consume the exact public-proof run and attempt artifact')
        assertContains(promotionWorkflow, 'actions/runs/$PROOF_RUN/attempts/$PROOF_ATTEMPT/jobs?per_page=100',
                'promotion must validate the completed exact proof job rather than wait for its parent workflow to finish')
        assertContains(promotionWorkflow, '.path == ".github/workflows/verify-public-release.yml"',
                'promotion must accept the documented API path of its manually dispatched parent run')
        assertTrue(!promotionWorkflow.contains('endswith("/.github/workflows/verify-public-release.yml@refs/heads/master")'),
                'promotion must not confuse its parent run API path with a reusable-workflow ref')
        assertContains(promotionWorkflow, '.name == "Resolve Maven modules and Gradle plugin markers" and',
                'promotion must require the credential-free public resolve-back job')
        assertContains(promotionWorkflow, '.status == "completed" and .conclusion == "success"',
                'promotion must require a successful completed exact proof job')
        assertTrue(!promotionWorkflow.contains('.conclusion == "success" and .run_attempt == $attempt'),
                'promotion must not reject an in-progress parent workflow or a retained earlier proof attempt on retry')
        assertContains(promotionWorkflow, 'pending/$RELEASE_VERSION/$EXPECTED_COMMIT',
                'promotion must require matching immutable pending-stage evidence')
        assertContains(promotionWorkflow, 'documentationStatus=$public_status',
                'promotion must re-render public status chrome rather than expose pending content')
        int releaseSourceCheckout = promotionWorkflow.indexOf('          ref: ${{ needs.validate-proof.outputs.commit }}\n')
        int landingWriterCheckout = promotionWorkflow.indexOf('          path: landing-writer\n')
        int cleanSourceCheck = promotionWorkflow.indexOf('          test -z "$(git status --porcelain=v1)"\n')
        int publicRenderStart = promotionWorkflow.indexOf('      - name: Render and verify the public exact-version tree\n')
        int trustedLandingWriterCheck = promotionWorkflow.indexOf('      - name: Prove the current landing writer is trusted\n')
        int landingScriptInvocation = promotionWorkflow.indexOf('bash landing-writer/.github/scripts/write-documentation-landing.sh pages')
        assertTrue(releaseSourceCheckout >= 0 && cleanSourceCheck > releaseSourceCheckout && publicRenderStart > cleanSourceCheck &&
                landingWriterCheckout > publicRenderStart && trustedLandingWriterCheck > landingWriterCheckout && landingScriptInvocation > trustedLandingWriterCheck,
                'promotion must render the clean exact source before checking out the landing writer and verify that helper before use')
        assertContains(promotionWorkflow, 'test "$(git -C landing-writer rev-parse HEAD)" = "$EXPECTED_HELPER_COMMIT"',
                'promotion must verify that the helper comes from the current trusted workflow revision')
        assertContains(promotionWorkflow, 'test "$(git status --porcelain=v1)" = \'?? landing-writer/\'',
                'the helper checkout must be the only source-worktree change allowed after source verification')
        int pagesCheckout = promotionWorkflow.indexOf('          ref: gh-pages\n')
        int pendingEvidenceStart = promotionWorkflow.indexOf('      - name: Verify the immutable pending-stage evidence\n')
        assertTrue(publicRenderStart >= 0 && pagesCheckout > publicRenderStart && pendingEvidenceStart > pagesCheckout,
                'promotion must render the clean source worktree before checking out and validating the gh-pages ledger')
        assertContains(promotionWorkflow, 'aliases=\'["preview"]\'',
                'candidate promotion without a stable selector must record only the preview selector')
        assertContains(promotionWorkflow, 'aliases=\'["preview","stable"]\'',
                'candidate promotion must record the stable selector when it is present')
        assertContains(promotionWorkflow, 'aliases="[\\"stable\\",\\"$line\\",\\"preview\\"]"',
                'final promotion must record its stable, maintained-line and preview selector updates')
        assertContains(promotionWorkflow, 'git add -- "$RELEASE_VERSION" promotions index.html preview/index.html',
                'both stages must stage the root and preview selector produced by the landing writer')
        assertContains(promotionWorkflow, 'git add -- stable/index.html',
                'both stages must stage the stable selector when it is present')
        assertContains(promotionWorkflow, 'path: landing-writer',
                'promotion must retain the reviewed landing writer even while it renders an older exact source')
        assertContains(promotionWorkflow, 'bash landing-writer/.github/scripts/write-documentation-landing.sh pages',
                'promotion must render the mutable root and alias landings through one canonical shell')
        String landingScript = new File(repositoryDirectory.get().asFile, '.github/scripts/write-documentation-landing.sh').text
        assertContains(landingScript, 'write_landing_page()',
                'root and alias landings must be rendered through one canonical shell')
        assertContains(landingScript, '"$pages_directory/index.html"',
                'promotion must publish a root Pages landing rather than leave the canonical URL at 404')
        assertContains(landingScript, '<header class=\\"site-header\\">',
                'root and alias landings must use the documentation header chrome')
        assertContains(landingScript, 'assets/site.css',
                'root and alias landings must use the exact version CSS')
        assertContains(landingScript, '.branding.outputAsset',
                'root and alias landings must use the verified exact version logo asset')
        assertContains(promotionWorkflow, 'promotions/$RELEASE_VERSION/$EXPECTED_COMMIT/$PROOF_IDENTITY.json',
                'promotion must retain an immutable auditable record')
        assertContains(promotionWorkflow, 'already_promoted=true',
                'an identical completed promotion must be accepted without mutation')
        assertContains(promotionWorkflow, 'if [[ -e "$promotion" ]]',
                'a recovery retry must recognize the exact existing promotion record')
        assertContains(promotionWorkflow, 'test ! -e "pages/$RELEASE_VERSION"',
                'a new proof identity encountering an existing public tree must fail closed')
        assertTrue(promotionWorkflow.indexOf('already_promoted == \'false\'') <
                promotionWorkflow.indexOf('Upload the read-back-verified promoted ledger'),
                'an identical promotion must upload the existing ledger for a safe Pages redeployment')
        assertContains(promotionWorkflow, 'test ! -e "pages/$RELEASE_VERSION"',
                'an existing public exact tree without a matching record must fail closed')
        assertTrue(!promotionWorkflow.contains('publishCompleteKlumAstProduct'),
                'documentation promotion must not publish artifacts')
        assertTrue(!promotionWorkflow.contains('SONATYPE_') && !promotionWorkflow.contains('SIGNING_') && !promotionWorkflow.contains('GRADLE_PUBLISH_'),
                'documentation promotion must not receive artifact-publishing credentials')

        assertContains(promotionWorkflow, 'value: ${{ jobs.validate-proof.outputs.proof_identity }}',
                'the reusable documentation path must return its validated public-proof identity')
    }

    private static void initializeFixture(File repository) {
        git(repository, ['init'])
        git(repository, ['config', 'user.email', 'fixtures@example.invalid'])
        git(repository, ['config', 'user.name', 'Documentation fixtures'])
        new File(repository, 'docs/user/img').mkdirs()
        new File(repository, 'docs/user/Guide').mkdirs()
        new File(repository, 'docs/branding').mkdirs()
        new File(repository, 'wiki').mkdirs()
        new File(repository, '.gitignore').text = '*/build/\n'
        new File(repository, 'docs/user/Home.md').text = '''# Current documentation

[Nested guide](Guide/Nested.md), [Gradle onboarding](Gradle-Onboarding.md), [same-page heading](#Same%20heading), and [Changelog](Changelog.md).

![Local logo](img/klumlogo.png)

![Season lockup](img/klumast-season-4-documentation.svg "season-lockup")

![Struct/YAML and Groovy](img/season-4.2/klumast-4.2-documentation.svg "season-lockup")

| Name | Value |
| --- | --- |
| Renderer | static |

## Same heading

## Same heading

## Überblick!

<unsafe-card>must not become markup</unsafe-card>

```xml
<dependencies><dependency /></dependencies>
```
'''
        new File(repository, 'docs/user/Guide/Nested.md').text = '''# Nested current documentation

[Home](../Home.md), [home heading](../Home.md#Same%20heading), [Current documentation](../Home.md#same-heading), and [source skill](../../../agent-skills/example/SKILL.md).

```groovy
plugins {
    id 'com.blackbuild.klum-ast-schema' version '<klum-version>'
}

dependencies {
    api 'com.blackbuild.klum.ast:klum-ast-runtime:<klum-version>'
}
```
'''
        new File(repository, 'docs/user/Gradle-Onboarding.md').text = '# Gradle onboarding\n\nCurrent setup guidance.\n'
        new File(repository, 'docs/user/Builder-First-Migration.md').text = '# Builder-first migration\n\n[Migration starter](assets/migrate-3x-to-4x-builder-first.sh).\n'
        new File(repository, 'docs/user/_Sidebar.md').text = '* [Home](Home.md)\n* [Gradle Onboarding](Gradle-Onboarding.md)\n* [Nested](Guide/Nested.md)\n* [Changelog](Changelog.md)\n'
        new File(repository, 'docs/user/_Footer.md').text = '*KlumAST* — fixture footer\n'
        new File(repository, 'docs/user/_Aliases.json').text = JsonOutput.prettyPrint(JsonOutput.toJson([
                'Getting-Started.md': 'Gradle-Onboarding.md'
        ])) + '\n'
        new File(repository, 'CHANGES.md').text = '# Changelog\n\nFixture changes. See [migration](docs/user/Builder-First-Migration.md).\n'
        byte[] logo = 'fixture-logo'.getBytes(StandardCharsets.UTF_8)
        new File(repository, 'docs/user/img/klumlogo.png').bytes = logo
        byte[] svgLogo = '<svg xmlns="http://www.w3.org/2000/svg"/>'.getBytes(StandardCharsets.UTF_8)
        new File(repository, 'docs/user/img/klumlogo.svg').bytes = svgLogo
        byte[] svgFavicon = '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 64 64"/>'.getBytes(StandardCharsets.UTF_8)
        new File(repository, 'docs/user/img/klumfavicon.svg').bytes = svgFavicon
        new File(repository, 'docs/user/assets/migrate-3x-to-4x-builder-first.sh').with {
            parentFile.mkdirs()
            text = '#!/usr/bin/env bash\n# fixture migration starter\n'
        }
        new File(repository, 'docs/user/img/klumast-season-4-documentation.svg').text = '<svg xmlns="http://www.w3.org/2000/svg"/>'
        new File(repository, 'docs/user/img/klumast-season-4-documentation-compact.svg').text = '<svg xmlns="http://www.w3.org/2000/svg"/>'
        new File(repository, 'docs/user/img/season-4.2').mkdirs()
        new File(repository, 'docs/user/img/season-4.2/klumast-4.2-documentation.svg').text = '<svg xmlns="http://www.w3.org/2000/svg"/>'
        new File(repository, 'docs/user/img/season-4.2/klumast-4.2-documentation-compact.svg').text = '<svg xmlns="http://www.w3.org/2000/svg"/>'
        new File(repository, 'wiki/Home.md').text = '# Historical home\n\nHistorical landing content.\n'
        new File(repository, 'wiki/Legacy.md').text = '# Legacy documentation\n\nHistorical content for <klum-version>.\n'
        new File(repository, 'wiki/_Sidebar.md').text = '* [[Home]]\n* [[Legacy]]\n* [[Changelog]]\n'
        new File(repository, 'docs/branding/season-4-klumast.json').text = JsonOutput.prettyPrint(JsonOutput.toJson([
                season  : 'Season 4: The Makeover',
                logo    : 'docs/user/img/klumlogo.svg',
                altText : 'KlumAST logo for Season 4: The Makeover',
                sha256  : sha256(svgLogo),
                favicon       : 'docs/user/img/klumfavicon.svg',
                faviconSha256: sha256(svgFavicon),
                approval: 'candidate'
        ])) + '\n'
        git(repository, ['add', '.'])
        git(repository, ['commit', '-m', 'fixture documentation input'])
    }

    private static void assertNoAuthoredPresentationHtml(File repository, String historicalRevision) {
        new File(repository, 'docs/user').eachFileRecurse { File file ->
            if (file.file && file.name.endsWith('.md') && StaticDocumentationPageRenderer.containsAuthoredHtml(file.getText(StandardCharsets.UTF_8.name())))
                throw new GradleException("Current user documentation contains authored presentation HTML: ${repository.toPath().relativize(file.toPath())}")
        }
        git(repository, ['ls-tree', '-r', '--name-only', historicalRevision, '--', 'wiki']).readLines().findAll { it.endsWith('.md') }.each { String path ->
            String content = git(repository, ['show', "$historicalRevision:$path"])
            List<String> html = StaticDocumentationPageRenderer.authoredHtmlLiterals(content)
            if (html.any { !(it ==~ /<[A-Z][A-Za-z0-9]*>/) })
                throw new GradleException("v3.0.1 documentation contains authored presentation HTML beyond generic type notation: $path")
        }
    }

    private static void assertNoLegacyKlumVersionPlaceholder(File repository) {
        new File(repository, 'docs/user').eachFileRecurse { File file ->
            if (file.file && file.name.endsWith('.md') && file.text.contains('<matching-klum-version>'))
                throw new GradleException("Current user documentation retains the legacy KlumAST version token: ${repository.toPath().relativize(file.toPath())}")
        }
    }

    private static boolean containsCurrentAuthoringDocumentationLink(String markdown) {
        boolean[] found = [false]
        Parser.builder().build().parse(markdown).accept(new AbstractVisitor() {
            @Override
            void visit(Link link) {
                found[0] = found[0] || (link.destination?.startsWith('docs/user/') ?: false)
                visitChildren(link)
            }
        })
        found[0]
    }

    private static void assertNoWikiStyleLinksOutsideCode(File repository) {
        new File(repository, 'docs/user').eachFileRecurse { File file ->
            if (!file.file || !file.name.endsWith('.md')) return
            String fenceDelimiter
            file.readLines().eachWithIndex { String line, int index ->
                def fence = line =~ /^ {0,3}(`{3,}|~{3,})/
                if (fence.find()) {
                    String delimiter = fence.group(1)
                    if (!fenceDelimiter) fenceDelimiter = delimiter
                    else if (delimiter[0] == fenceDelimiter[0] && delimiter.length() >= fenceDelimiter.length()) fenceDelimiter = null
                } else if (!fenceDelimiter && line.replaceAll(/`+[^`]*`+/, '').contains('[[')) {
                    throw new GradleException("Current user documentation retains a wiki-style link outside code: ${repository.toPath().relativize(file.toPath())}:${index + 1}")
                }
            }
        }
    }

    private static Map<String, File> initializeModuleJavadocs(File repository) {
        VersionedDocumentationRenderer.MODULE_REPRESENTATIVE_JAVADOCS.collectEntries { String module, String representativeType ->
            File moduleRoot = new File(repository, "$module/build/docs/javadoc")
            new File(moduleRoot, 'index.html').with {
                parentFile.mkdirs()
                text = "<html><a href=\"$representativeType#%3Cinit%3E()\">$module</a>" +
                        '<a href="constant-values.html#com.example">constants</a></html>'
            }
            new File(moduleRoot, representativeType).with {
                parentFile.mkdirs()
                text = "<html><section id=\"&lt;init&gt;()\">$module representative public type</section></html>"
            }
            new File(moduleRoot, 'constant-values.html').text =
                    '<html><section id="com.example.fixture">fixture constants</section></html>'
            [(module): moduleRoot]
        }
    }

    static void render(File repository, File output, String revision, String version, String status, Map<String, File> moduleJavadocs, String archiveLink = '/archive/', String navigationMarkdown = '', String landingSourcePath = '') {
        Map<String, Object> inputs = [
                objectDirectory      : repository,
                outputDirectory      : output,
                revision             : revision,
                rendererRevision     : revision,
                version              : version,
                status               : status,
                archiveLink          : archiveLink,
                navigationMarkdown   : navigationMarkdown,
                landingSourcePath    : landingSourcePath,
                archivedVersions     : ['2.2.0'],
                moduleJavadocs       : moduleJavadocs]
        if (status != 'archived')
            inputs.brandingManifestPath = 'docs/branding/season-4-klumast.json'
        VersionedDocumentationRenderer.render(inputs)
    }

    private static void expectFailure(String description, Closure action) {
        try {
            action.call()
        } catch (IllegalArgumentException ignored) {
            return
        } catch (GradleException ignored) {
            return
        }
        throw new GradleException("Expected renderer rejection: $description")
    }

    private static void assertContains(String actual, String expected, String description) {
        if (!actual.contains(expected)) throw new GradleException("Fixture failed ($description): expected $expected")
    }

    private static void assertEqual(String left, String right, String description) {
        if (left != right) throw new GradleException("Fixture failed: $description")
    }

    private static void assertTrue(boolean condition, String description) {
        if (!condition) throw new GradleException("Fixture failed: $description")
    }

    private static String treeDigest(File directory) {
        MessageDigest digest = MessageDigest.getInstance('SHA-256')
        List<File> files = []
        directory.eachFileRecurse { File file -> if (file.file) files << file }
        files.sort { left, right ->
            directory.toPath().relativize(left.toPath()).toString() <=> directory.toPath().relativize(right.toPath()).toString()
        }.each { File file ->
            digest.update(directory.toPath().relativize(file.toPath()).toString().getBytes(StandardCharsets.UTF_8))
            digest.update(file.bytes)
        }
        digest.digest().encodeHex().toString()
    }

    private static boolean containsFileEnding(File directory, String suffix) {
        boolean found = false
        directory.eachFileRecurse { File file -> if (file.file && file.name.endsWith(suffix)) found = true }
        found
    }

    private static String sha256(byte[] content) {
        MessageDigest.getInstance('SHA-256').digest(content).encodeHex().toString()
    }

    private static String git(File directory, List<String> arguments) {
        List<String> command = (['git'] + arguments).collect { it.toString() }
        Process process = new ProcessBuilder(command).directory(directory).redirectErrorStream(true).start()
        String output = process.inputStream.getText(StandardCharsets.UTF_8.name())
        if (process.waitFor() != 0) throw new GradleException("Fixture Git command failed (${command.join(' ')}): $output")
        output
    }
}
