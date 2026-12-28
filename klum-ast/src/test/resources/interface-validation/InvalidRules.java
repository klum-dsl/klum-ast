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
package fixture.validation.rules;

import com.blackbuild.klum.ast.Validate;

public final class InvalidRules {
    private InvalidRules() {}

    @Validate
    public interface ForeignHelper {
        default void helper() { throw new AssertionError("foreign default method ran"); }
    }

    public interface WrongReceiver {
        @Validate class Rules {
            public Rules(Object model) {}
        }
    }

    public interface HiddenConstructor {
        @Validate class Rules {
            private Rules(HiddenConstructor model) {}
        }
    }

    public interface ManyConstructors {
        @Validate class Rules {
            public Rules(ManyConstructors model) {}
            public Rules() {}
        }
    }

    public interface AbstractRule {
        @Validate abstract class Rules {
            public Rules(AbstractRule model) {}
        }
    }

    public interface BrokenConstructor {
        IllegalStateException FAILURE = new IllegalStateException("broken constructor");

        @Validate(level = Validate.Level.NONE)
        class Rules {
            public Rules(BrokenConstructor model) { throw FAILURE; }
        }
    }

    public interface BrokenMethodSignature {
        @Validate class Rules {
            public Rules(BrokenMethodSignature model) {}

            public void helper(UnavailableArgument ignored) {}
        }
    }
}

final class UnavailableArgument {}
