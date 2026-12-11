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
package org.freetle;

import org.freetle.util.LazyList;

import static org.junit.Assert.assertTrue;

/**
 * Test helper methods on CPS streams.
 */
public final class TestHelperMethods {

    private TestHelperMethods() {
    }

    /** Asserts that there are only results in the stream. */
    public static <E> void assertAllResult(LazyList<CPSTupleElement<E>> r) {
        assertAllResult(r, null);
    }

    /** Asserts that there are only results in the stream. */
    public static <E> void assertAllResult(LazyList<CPSTupleElement<E>> r, String str) {
        r.forEach(x -> assertTrue(str, x.isResult()));
    }

    /** Asserts that there are only tails in the stream. */
    public static <E> void assertAllTail(LazyList<CPSTupleElement<E>> r) {
        r.forEach(x -> assertTrue(!x.isResult()));
    }

    /** The longest substream that begins with a tail. */
    public static <E> LazyList<CPSTupleElement<E>> findFirstTail(LazyList<CPSTupleElement<E>> r) {
        LazyList<CPSTupleElement<E>> current = r;
        while (current.head().isResult()) {
            current = current.tail();
        }
        return current;
    }

    /** Asserts that after the first tail, there are only tails. */
    public static <E> void constraintResultsThenTails(LazyList<CPSTupleElement<E>> x) {
        assertAllTail(findFirstTail(x));
    }

    /** Number of results in the stream. */
    public static <E> int lengthResult(LazyList<CPSTupleElement<E>> r) {
        return r.filter(CPSTupleElement::isResult).length();
    }
}
