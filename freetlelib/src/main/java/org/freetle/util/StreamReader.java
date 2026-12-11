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

import java.io.Reader;

/**
 * Reads a lazy list of characters as a {@link Reader}.
 */
public class StreamReader extends Reader {
    private LazyList<Character> src;

    public StreamReader(LazyList<Character> stream) {
        this.src = stream;
    }

    @Override
    public int read(char[] buffer, int start, int size) {
        int i = start;
        while (!src.isEmpty() && i - start < size) {
            buffer[i] = src.head();
            src = src.tail();
            i++;
        }
        if (i - start == 0 && src.isEmpty()) {
            return -1;
        }
        return i - start;
    }

    @Override
    public void close() {
        // Nothing to close.
    }
}
