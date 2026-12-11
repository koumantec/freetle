 /*
  * Copyright 2010-2013 Lucas Bruand
  *
  * Licensed under the Apache License, Version 2.0 (the "License");
  * you may not use this file except in compliance with the License.
  * You may obtain a copy of the License at
  *
  *     http://www.apache.org/licenses/LICENSE-2.0
  *
  * Unless required by applicable law or agreed to in writing, software
  * distributed under the License is distributed on an "AS IS" BASIS,
  * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
  * See the License for the specific language governing permissions and
  * limitations under the License.
  */
package org.freetle.util;

import java.util.Random;

/**
 * Helps to build random data.
 */
public class RandomUtils extends Random {
    private static final long serialVersionUID = 1L;

    /** A random printable ASCII character (from 33 to 126). */
    public char nextPrintableChar() {
        return (char) (33 + nextInt(94));
    }

    /** Appends {@code count} random letters or digits to {@code sb}. */
    public void nextStringLetterOrDigit(StringBuilder sb, int count) {
        for (int i = 0; i < count; i++) {
            char c = nextPrintableChar();
            while (!Character.isLetterOrDigit(c)) {
                c = nextPrintableChar();
            }
            sb.append(c);
        }
    }
}
