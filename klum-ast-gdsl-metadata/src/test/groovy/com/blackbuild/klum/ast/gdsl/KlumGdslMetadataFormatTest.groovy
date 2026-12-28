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
package com.blackbuild.klum.ast.gdsl

import com.blackbuild.klum.ast.gdsl.KlumGdslMetadata.Mapping
import groovy.json.JsonSlurper
import spock.lang.Issue
import spock.lang.Specification
import spock.lang.Unroll

import java.nio.charset.StandardCharsets
import java.security.MessageDigest

@Issue('1123')
class KlumGdslMetadataFormatTest extends Specification {
    private static final String ENVELOPE = 'META-INF/klum-ide/gdsl/v1/'
    private static final String CATALOG = ENVELOPE + 'mappings.json'
    private static final String ORIGIN = 'org.example:environment-schema:1.2.0'

    def "v1 catalog is canonical sorted data and contributors resolve only real Builders"() {
        when:
        def mappings = [new Mapping('zulu', '.zulu.groovy', 'example.Zulu'),
                        new Mapping('environment', '.environment.groovy', 'example.Environment')]
        def entries = generate(mappings)
        def payload = entries[ENVELOPE + 'environment.gdsl']
        def catalog = entries[CATALOG]

        then:
        entries.keySet().toList() == [CATALOG, ENVELOPE + 'environment.gdsl', ENVELOPE + 'zulu.gdsl']
        entries == generate(mappings.reverse())
        payload == '''contributor(context(scope: scriptScope())) {
    if (place.containingFile.name.endsWith('.environment.groovy')) {
        def model = findClass('example.Environment')
        if (!model?.modifierList?.findAnnotation('com.blackbuild.klum.ast.DSL')) return
        def builder = findClass(model.qualifiedName + '_DSL.Builder')
        if (builder != null) delegatesTo(builder)
    }
}
'''
        catalog == '{"mappings":[{"id":"environment","fileNameSuffix":".environment.groovy","modelType":"example.Environment","payloadSha256":"' +
                sha256(payload) +
                '"},{"id":"zulu","fileNameSuffix":".zulu.groovy","modelType":"example.Zulu","payloadSha256":"' +
                sha256(entries[ENVELOPE + 'zulu.gdsl']) + '"}]}\n'
        new JsonSlurper().parseText(catalog).mappings*.modelType == ['example.Environment', 'example.Zulu']

        when:
        entries.put(CATALOG, 'replacement')

        then:
        thrown(UnsupportedOperationException)
    }

    @Unroll
    def "rejects invalid declaration #id #suffix #model"() {
        when:
        generate([new Mapping(id, suffix, model)])

        then:
        def error = thrown(IllegalArgumentException)
        error.message.contains('org.example:environment-schema:1.2.0')
        error.message.contains(reason)

        where:
        id            | suffix                   | model                             | reason
        '../escape'   | '.environment.groovy'    | 'example.Environment'             | 'mapping ID'
        'Upper'       | '.environment.groovy'    | 'example.Environment'             | 'mapping ID'
        'environment' | ''                       | 'example.Environment'             | 'fileNameSuffix'
        'environment' | '.environment.Groovy'    | 'example.Environment'             | 'fileNameSuffix'
        'environment' | '/environment.groovy'    | 'example.Environment'             | 'fileNameSuffix'
        'environment' | '\\environment.groovy'  | 'example.Environment'             | 'fileNameSuffix'
        'environment' | '\nenvironment.groovy'  | 'example.Environment'             | 'fileNameSuffix'
        'environment' | '.environment.groovy'    | ''                                | 'modelType'
        'environment' | '.environment.groovy'    | 'example..Environment'            | 'modelType'
        'environment' | '.environment.groovy'    | 'example.Environment_DSL.Builder' | 'modelType'
        'environment' | '.environment.groovy'    | 'example.class'                   | 'modelType'
        'environment' | '.environment.groovy'    | "'); throw new Exception('x')"    | 'modelType'
    }

    @Unroll
    def "rejects overlapping suffixes including normalized duplicates #left and #right"() {
        when:
        generate([new Mapping('left', left, 'example.Environment'), new Mapping('right', right, 'example.Environment')])

        then:
        def error = thrown(IllegalArgumentException)
        error.message.contains('Overlapping GDSL mappings')
        error.message.contains('left')
        error.message.contains('right')
        error.message.contains('witness filename:')

        where:
        left                   | right
        '.groovy'              | '.environment.groovy'
        '.environment.groovy'  | '.groovy'
        '.environment.groovy'  | '.environment.groovy'
        '.cafe\u0301.groovy'    | '.caf\u00e9.groovy'
    }

    def "duplicate IDs fail and case-sensitive disjoint suffixes remain distinct"() {
        when:
        generate([new Mapping('same', '.a.groovy', 'example.A'), new Mapping('same', '.b.groovy', 'example.B')])

        then:
        thrown(IllegalArgumentException)

        when:
        def disjoint = generate([new Mapping('lower', '.a.groovy', 'example.A'), new Mapping('upper', '.A.groovy', 'example.A')])

        then:
        new JsonSlurper().parseText(disjoint[CATALOG]).mappings*.fileNameSuffix == ['.a.groovy', '.A.groovy']
    }

    def "suffixes are escaped literal data rather than supplied executable code"() {
        given:
        String suffix = "e\u0301.'; throw new Exception('supplied'); \$.groovy"

        when:
        def entries = generate([new Mapping('literal', suffix, 'example.Environment')])
        String payload = entries[ENVELOPE + 'literal.gdsl']
        def parsed = new JsonSlurper().parseText(entries[CATALOG])

        then:
        payload.contains("endsWith('\u00e9.\\'; throw new Exception(\\'supplied\\'); \$.groovy')")
        parsed.mappings.first().fileNameSuffix == suffix.replace("e\u0301", "\u00e9")
    }

    def "empty enabled metadata has an explicit empty catalog"() {
        when:
        def entries = generate([])

        then:
        entries == [(CATALOG): '{"mappings":[]}\n']
    }

    private static Map<String, String> generate(List<Mapping> mappings) {
        KlumGdslMetadata.generate(ORIGIN, mappings)
    }

    private static String sha256(String text) {
        MessageDigest.getInstance('SHA-256').digest(text.getBytes(StandardCharsets.UTF_8)).encodeHex().toString()
    }
}
