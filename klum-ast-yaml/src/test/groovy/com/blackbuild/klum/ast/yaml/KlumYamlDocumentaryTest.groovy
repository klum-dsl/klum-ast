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
package com.blackbuild.klum.ast.yaml

import spock.lang.Issue
import spock.lang.See
import spock.lang.Specification
import spock.lang.Tag

@Issue("1114")
@Tag("documentary")
class KlumYamlDocumentaryTest extends Specification {

    @See("https://github.com/klum-dsl/klum-ast/blob/master/docs/user/Yaml-Parsing.md#parse-a-document")
    def "parse supplied YAML with a caller-selected input limit"() {
        given:
        def limits = KlumYamlLimits.builder().withInputBytes(64 * 1024).build()
        def yaml = KlumYaml.builder().withLimits(limits).build()

        expect:
        yaml.parse('name: catalog\nhost: yes\n', 'service.yaml') == [name: 'catalog', host: 'yes']
    }

    @See("https://github.com/klum-dsl/klum-ast/blob/master/docs/user/Yaml-Parsing.md#emit-an-ordered-tree")
    def "emit an ordered tree and protect String keys and values"() {
        given:
        def limits = KlumYamlLimits.builder().withOutputBytes(64 * 1024).build()
        def yaml = KlumYaml.builder().withLimits(limits).build()
        def tree = [name: 'catalog', 'on': 'true', modes: ['0o10', 'ready']]

        when:
        String document = yaml.emit(tree, 'catalog output')

        then:
        document == 'name: "catalog"\n"on": "true"\nmodes:\n  - "0o10"\n  - "ready"\n'
        yaml.parse(document, 'catalog round trip').keySet().toList() == ['name', 'on', 'modes']
    }
}
