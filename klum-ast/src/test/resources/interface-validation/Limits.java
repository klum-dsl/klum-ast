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

import java.io.IOException;
import java.util.concurrent.atomic.AtomicInteger;

interface ForeignHelper {
    default void helper() { throw new AssertionError("foreign default method ran"); }
}

public interface Limits {
    AtomicInteger CONSTRUCTIONS = new AtomicInteger();
    AtomicInteger CALLS = new AtomicInteger();
    IOException CHECKED = new IOException("checked finding");
    IllegalStateException UNCHECKED = new IllegalStateException("unchecked finding");
    LinkageError FATAL = new LinkageError("fatal rule");

    String getMode();

    @Validate(level = Validate.Level.WARNING)
    class Rules implements ForeignHelper {
        private final Limits model;

        public Rules(Limits model) {
            CONSTRUCTIONS.incrementAndGet();
            this.model = model;
        }

        public boolean check() throws IOException {
            CALLS.incrementAndGet();
            switch (model.getMode()) {
                case "checked": throw CHECKED;
                case "unchecked": throw UNCHECKED;
                case "assertion": throw new AssertionError("assertion finding");
                case "fatal": throw FATAL;
                default: return false;
            }
        }

        @Validate(level = Validate.Level.INFO)
        public void advise() {
            if (model.getMode().equals("advice")) throw new AssertionError("advisory finding");
        }
    }
}
