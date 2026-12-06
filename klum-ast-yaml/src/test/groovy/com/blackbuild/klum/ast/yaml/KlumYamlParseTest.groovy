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
import spock.lang.Specification

import java.nio.charset.StandardCharsets
import java.util.concurrent.Callable
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

import static com.blackbuild.klum.ast.yaml.KlumYamlException.Reason.ENCODING
import static com.blackbuild.klum.ast.yaml.KlumYamlException.Reason.LIMIT
import static com.blackbuild.klum.ast.yaml.KlumYamlException.Reason.POLICY
import static com.blackbuild.klum.ast.yaml.KlumYamlException.Reason.SYNTAX
import static com.blackbuild.klum.ast.yaml.KlumYamlException.Reason.VALUE

@Issue("1114")
class KlumYamlParseTest extends Specification {
    private final KlumYaml yaml = KlumYaml.builder().build()

    def "parses Core values exactly in recursive mapping order"() {
        when:
        def result = yaml.parse('''
            yes: [{z: on, a: 2026-12-06}, {b: True, a: 'true'}]
            exact: [9007199254740993123456789, 9007199254740993.25, 012, 0o10, 0x10, 0b10, ~]
            <<: text
            env: ${NEUTRAL}
            ''', 'fixture')

        then:
        result instanceof LinkedHashMap
        result.keySet().toList() == ['yes', 'exact', '<<', 'env']
        result.yes instanceof ArrayList
        result.yes == [[z: 'on', a: '2026-12-06'], [b: true, a: 'true']]
        result.yes*.keySet()*.toList() == [['z', 'a'], ['b', 'a']]
        result.exact == [9007199254740993123456789G, 9007199254740993.25G, 12G, 8G, 16G, '0b10', null]
        result.exact.take(5)*.class == [BigInteger, BigDecimal, BigInteger, BigInteger, BigInteger]
        result['<<'] == 'text'
        result.env == '${NEUTRAL}'
    }

    def "admits document root #text"() {
        when:
        def value = yaml.parse(text, 'value')

        then:
        value == expected
        value?.class == expected?.class

        where:
        text                                      | expected
        '---\n...\n# suffix'                     | null
        '~'                                       | null
        '!!null ""'                               | null
        '!!str True'                              | 'True'
        '!!bool "True"'                           | true
        '!<tag:yaml.org,2002:int> "+15"'           | 15G
        '!!float 15'                              | new BigDecimal('15')
        '!!map {x: 1}'                            | [x: 1G]
        '!!seq [1, 2]'                            | [1G, 2G]
        '|-\n  a\n  b'                           | 'a\nb'
        '"😀"'                                    | '😀'
        'sales: 50%'                             | [sales: '50%']
        '"sales at 50%!"'                         | 'sales at 50%!'
        '"x\uFEFFy"'                              | 'x\uFEFFy'
        "'x\uFEFFy'"                              | 'x\uFEFFy'
    }

    def "rejects #text with a structured #reason diagnostic"() {
        when:
        yaml.parse(text, 'example')

        then:
        def ex = thrown(KlumYamlException)
        ex.reason == reason
        ex.pointer.orElse(null) == pointer
        ex.line.present
        ex.column.present

        where:
        text                                       | reason | pointer
        ''                                         | POLICY | null
        '# comment only\n'                          | POLICY | null
        '---\nx\n---\n'                            | POLICY | null
        'a: x\n...\n[tail'                         | SYNTAX | null
        'a: x\n...\n%CUSTOM source-token\n---\n'     | POLICY | null
        '%CUSTOM source-token\n---\nx'               | POLICY | null
        '%YAML 1.9\n---\nx'                         | POLICY | null
        '%TAG !n! tag:example.org,2026:\n---\nx'     | POLICY | null
        '%YAML malformed-source-token\n---\nx'       | SYNTAX | null
        '%YAML 99999999999.0\n---\nx'                | SYNTAX | null
        'a: &unused x'                             | POLICY | '/a'
        'a: *unbound'                              | POLICY | '/a'
        'a: !opaque value'                         | POLICY | '/a'
        'a: !!binary dGVzdA=='                     | POLICY | '/a'
        'a: !!set {x: null}'                       | POLICY | '/a'
        'a: !!map [x]'                             | POLICY | '/a'
        'a: !!seq x'                               | POLICY | '/a'
        'a: !!int "1.5"'                           | VALUE  | '/a'
        'a: !!bool "yes"'                          | VALUE  | '/a'
        'a: !!null " "'                            | VALUE  | '/a'
        'a: -.Inf'                                 | VALUE  | '/a'
        'a: .nan'                                  | VALUE  | '/a'
        'true: a'                                  | POLICY | ''
        '? [x]\n: y'                               | POLICY | ''
        'a: {"a/b~": null, "a/b~": &bad 2}'         | POLICY | '/a/a~1b~0'
        'a: {x: 1, "\\u0078": 2}'                  | POLICY | '/a/x'
        '<<: 1\n"<<": 2'                           | POLICY | '/<<'
        '"\\UFFFFFFFF"'                            | SYNTAX | null
        '"\\uD800"'                                | SYNTAX | ''
    }

    def "exposes source coordinates and reason without library diagnostic text"() {
        when:
        yaml.parse(text, 'example\nlabel')

        then:
        def ex = thrown(KlumYamlException)
        ex.operation == KlumYamlException.Operation.PARSE
        ex.reason == reason
        ex.sourceName == 'example\nlabel'
        ex.line.asInt == line
        ex.column.asInt == column
        ex.message.contains('example\\u000alabel')
        !ex.toString().contains('neutralToken')
        ex.cause == null
        !ex.suppressed

        where:
        text                              | reason | line | column
        '%CUSTOM neutralToken\n---\nx'    | POLICY | 1    | 1
        '[😀, !neutralToken x]'           | POLICY | 1    | 5
        'a: "\\qneutralToken"'           | SYNTAX | 1    | 6
        'a: neutralToken\n...\n['          | SYNTAX | 3    | 1
        'a\n\uFEFFb'                      | SYNTAX | 2    | 1
        "a: '😀' # \uFEFF"                 | SYNTAX | 1    | 10
        '|-\n  x\uFEFFy'                   | SYNTAX | 2    | 4
        "['x\uFEFF', !neutralToken x]"     | POLICY | 1    | 8
    }

    def "sanitizes malformed tag URI diagnostics with source coordinates"() {
        when:
        yaml.parse(text, 'uri fixture')

        then:
        def ex = thrown(KlumYamlException)
        ex.reason == SYNTAX
        ex.line.asInt == line
        ex.column.asInt == column
        !ex.toString().contains('neutralToken')
        !ex.toString().contains('expected URI')
        ex.cause == null
        !ex.suppressed

        where:
        text                                                         | line | column
        'a: !<tag:example.org,2026:neutralToken%C3%28> x'              | 1    | 39
        'a: !<tag:example.org,2026:neutralToken%A> x'                  | 1    | 40
        'a: !<tag:example.org,2026:neutralToken%G7> x'                 | 1    | 40
        'a: !<tag:example.org,2026:neutralToken%'                      | 1    | 40
        '!neutralToken%A'                                            | 1    | 14
        '!neutralToken%+1 x'                                         | 1    | 14
        '!<tag:yaml.org,2002:%７３tr> neutralToken'                   | 1    | 21
        '!!%٧٣tr neutralToken'                                       | 1    | 3
        "a: ['😀', !!%73tr x]\nb: !!%٧٣tr neutralToken"              | 2    | 6
        '%TAG !e! tag:example.org,2026:neutralToken%C3%28\n---\nx'   | 1    | 43
    }

    def "reports raw reader rejection coordinates through #interpretation input"() {
        given:
        def input = interpretation == 'UTF-8' ? text.getBytes(StandardCharsets.UTF_8) : text

        when:
        yaml.parse(input, 'example')

        then:
        def ex = thrown(KlumYamlException)
        ex.reason == SYNTAX
        ex.line.asInt == line
        ex.column.asInt == column
        !ex.pointer.present
        !ex.toString().contains('neutralToken')
        !ex.message.contains('\u0001')
        ex.cause == null

        where:
        interpretation | text                                               | line | column
        'text'         | '\u0001neutralToken'                              | 1    | 1
        'text'         | '\uFEFF"😀\u0001neutralToken"'                   | 1    | 3
        'UTF-8'        | '# neutralToken\r\n# neutralToken\r"😀\u0001"' | 3    | 3
        'UTF-8'        | '"' + ('😀' * 600) + '\u0001neutralToken"'          | 1    | 602
        'text'         | '# neutralToken\n"é\u0001"'                      | 2    | 3
    }

    def "checks strict encoding for both input overloads"() {
        when:
        def value = yaml.parse('é'.getBytes(StandardCharsets.UTF_8), 'bytes')
        def bomValue = yaml.parse([0xef, 0xbb, 0xbf, 0x31] as byte[], 'bytes')

        then:
        value == 'é'
        bomValue == 1G

        when:
        yaml.parse(input, 'invalid')

        then:
        def ex = thrown(KlumYamlException)
        ex.reason == ENCODING
        !ex.line.present
        !ex.column.present
        !ex.pointer.present
        ex.cause == null

        where:
        input << [[0xc3, 0x28] as byte[], [0xed, 0xa0, 0x80] as byte[], Character.toString((char) 0xd800)]
    }

    def "checks #guard before constructing the over-budget value"() {
        given:
        def codec = KlumYaml.builder().withLimits(KlumYamlLimits.builder()."${setting}"(limit).build()).build()

        expect:
        codec.parse(accepted, 'at limit') == expected

        when:
        codec.parse(rejected, 'above limit')

        then:
        def ex = thrown(KlumYamlException)
        ex.reason == LIMIT
        ex.message.startsWith(guard)

        where:
        setting                 | limit | accepted    | expected                | rejected             | guard
        'withInputBytes'        | 6     | '"😀"'      | '😀'                    | '"😀x"'              | 'Input'
        'withInputBytes'        | 6     | '"😀"'      | '😀'                    | new byte[7]          | 'Input'
        'withDepth'             | 2     | '[1]'       | [1G]                    | '[[1]]'              | 'Node depth'
        'withNodes'             | 4     | '[1,2,3]'   | [1G, 2G, 3G]            | '[1,2,3,4]'          | 'Node count'
        'withNodes'             | 5     | 'a: 1\nb: 2' | [a: 1G, b: 2G]         | 'a: 1\nb: 2\nc: 3'   | 'Node count'
        'withScalarCodePoints'  | 3     | '"😀xy"'    | '😀xy'                  | '"😀xyz"'            | 'Scalar size'
        'withScalarCodePoints'  | 3     | '123'       | 123G                    | '1234'               | 'Scalar size'
        'withScalarCodePoints'  | 5     | '0xFFF'     | 4095G                   | '0xFFFF'             | 'Scalar size'
        'withScalarCodePoints'  | 5     | '1234.'     | new BigDecimal('1234')  | '12345.'             | 'Scalar size'
        'withScalarCodePoints'  | 5     | '1e5'       | new BigDecimal('1e5')   | '1e6'                | 'Decimal exponent'
        'withScalarCodePoints'  | 5     | '.1e-4'     | new BigDecimal('1e-5')  | '.1e-5'              | 'Decimal scale'
        'withScalarCodePoints'  | 5     | '10e4'      | new BigDecimal('10e4')  | '10e5'               | 'Decimal magnitude'
    }

    def "captures immutable limits and resets budgets and result ownership on every call"() {
        given:
        def limits = KlumYamlLimits.builder().withNodes(3)
        def factory = KlumYaml.builder().withLimits(limits.build())
        def small = factory.build()
        def large = factory.withLimits(limits.withNodes(4).build()).build()

        when:
        def first = small.parse('[1,2]', 'first')
        first.clear()

        then:
        small.parse('[1,2]', 'second') == [1G, 2G]
        large.parse('[1,2,3]', 'large') == [1G, 2G, 3G]

        when:
        small.parse('[1,2,3]', 'small')

        then:
        thrown(KlumYamlException)
        small.parse('[1,2]', 'retry') == [1G, 2G]
    }

    def "converts large radix and decimal scalars without losing sign, place or scale"() {
        given:
        String digits = '1234567890' * 513
        String hex = 'f001a' * 513
        String octal = '70123456' * 513
        String decimal = "-${digits}.0050e-27"

        when:
        def integer = yaml.parse("-${digits}", 'integer')
        def hexadecimal = yaml.parse("0x${hex}", 'hex')
        def octalInteger = yaml.parse("0o${octal}", 'octal')
        def exactDecimal = yaml.parse(decimal, 'decimal')

        then:
        integer == new BigInteger("-${digits}")
        hexadecimal == new BigInteger(hex, 16)
        octalInteger == new BigInteger(octal, 8)
        exactDecimal.equals(new BigDecimal(decimal))
    }

    def "parses escaped Core tag URIs across concurrent codec instances"() {
        given:
        int workers = 8
        def pool = Executors.newFixedThreadPool(workers)
        def start = new CyclicBarrier(workers)

        when:
        def futures = (1..workers).collect {
            KlumYaml codec = KlumYaml.builder().build()
            pool.submit({
                start.await(10, TimeUnit.SECONDS)
                200.times {
                    assert codec.parse('!<tag:yaml.org,2002:%73%74%72> x', 'tagged') == 'x'
                }
                true
            } as Callable<Boolean>)
        }

        then:
        futures.every { it.get(15, TimeUnit.SECONDS) }

        cleanup:
        pool?.shutdownNow()
    }

    def "rejects unsupported limit settings"() {
        when:
        configure(KlumYamlLimits.builder())

        then:
        thrown(IllegalArgumentException)

        where:
        configure << [
                { it.withInputBytes(0) }, { it.withInputBytes(8_388_609) },
                { it.withDepth(0) }, { it.withDepth(129) },
                { it.withNodes(-1) }, { it.withNodes(200_001) },
                { it.withScalarCodePoints(0) }, { it.withScalarCodePoints(524_289) }
        ]
    }
}
