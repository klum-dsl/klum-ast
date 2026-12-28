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
package fixture.validation.model

import com.blackbuild.klum.ast.DSL
import fixture.validation.rules.GroovyLimits
import fixture.validation.rules.InvalidRules
import fixture.validation.rules.Limits

@DSL class JavaPolicy implements Limits {
    String mode
}

@DSL class GroovyPolicy implements GroovyLimits {
    int minimum
}

@DSL class WrongPolicy implements InvalidRules.WrongReceiver {}
@DSL class HiddenPolicy implements InvalidRules.HiddenConstructor {}
@DSL class ManyPolicy implements InvalidRules.ManyConstructors {}
@DSL class AbstractPolicy implements InvalidRules.AbstractRule {}
@DSL class BrokenPolicy implements InvalidRules.BrokenConstructor {}
@DSL class MissingArgumentPolicy implements InvalidRules.BrokenMethodSignature {}
