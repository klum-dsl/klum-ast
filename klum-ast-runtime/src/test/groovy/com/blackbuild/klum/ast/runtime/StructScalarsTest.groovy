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
package com.blackbuild.klum.ast.runtime

import com.blackbuild.klum.ast.Struct
import spock.lang.Issue
import spock.lang.Specification

@Issue('1154')
class StructScalarsTest extends Specification {

    def 'returns absence for an unknown exact token #input'() {
        expect:
        StructScalars.findExact(Transport.class, input).isEmpty()

        where:
        input << ['H2C', ' h2c', 'h2c ', 'CLEAR_TEXT_HTTP2', '', 'unknown']
    }

    def 'rejects a null type or token before reading declarations'() {
        when:
        StructScalars.findExact(type, input)

        then:
        thrown(NullPointerException)

        where:
        type            | input
        Transport.class | null
        EmptyName.class | null
        null            | 'h2c'
    }

    def 'checks the whole enum declaration before resolving #input'() {
        when:
        StructScalars.findExact(type, input)

        then:
        def failure = thrown(IllegalArgumentException)
        failure.message.contains(problem)

        where:
        type            | input       | problem
        EmptyName.class | 'OTHER'     | 'requires a nonempty exact String'
        EmptyName.class | 'unknown'   | 'requires a nonempty exact String'
        Collision.class | 'OTHER'     | "Duplicate structured enum token 'OTHER'"
        Collision.class | 'unknown'   | "Duplicate structured enum token 'OTHER'"
    }

    def 'a miss leaves the enum uninitialized and a hit surfaces initialization failure'() {
        when:
        def miss = StructScalars.findExact(FailingInitialization.class, 'unknown')

        then:
        miss.isEmpty()

        when:
        StructScalars.findExact(FailingInitialization.class, 'KNOWN')

        then:
        def failure = thrown(ExceptionInInitializerError)
        failure.cause.message == 'enum initializer ran'
    }

    private enum Transport {
        @Struct.Name('h2c') CLEAR_TEXT_HTTP2
    }

    private enum EmptyName {
        @Struct.Name('') BAD,
        OTHER
    }

    private enum Collision {
        @Struct.Name('OTHER') BAD,
        OTHER
    }

    private enum FailingInitialization {
        KNOWN

        static {
            throw new IllegalStateException('enum initializer ran')
        }
    }
}
