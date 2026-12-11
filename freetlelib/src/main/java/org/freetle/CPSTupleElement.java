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

import java.util.Optional;

/**
 * An item of a {@link org.freetle.util.LazyList CPS stream}: an optional element and a flag telling whether it
 * is a <em>result</em> (already recognized by the transformation, {@code result == true}) or part of the
 * <em>tail</em> (not processed yet, {@code result == false}).
 *
 * <p>A result without element ({@code element == null}) is an <em>empty positive</em>: it marks a success that
 * produced nothing.</p>
 *
 * <p>A property not enforceable with the type system: up to a certain rank of the stream all items are results
 * (there can possibly be none), and all the items after it are tails.</p>
 *
 * @param element the element, or {@code null} for an empty positive.
 * @param isResult whether this item is a result (true) or a tail (false).
 * @param <E> the type of the elements.
 */
public record CPSTupleElement<E>(E element, boolean isResult) {

    private static final CPSTupleElement<Object> EMPTY_POSITIVE = new CPSTupleElement<>(null, true);

    /** The empty positive: a result without element. */
    @SuppressWarnings("unchecked")
    public static <E> CPSTupleElement<E> emptyPositive() {
        return (CPSTupleElement<E>) EMPTY_POSITIVE;
    }

    /** A result holding {@code element} (an empty positive if {@code element} is null). */
    public static <E> CPSTupleElement<E> result(E element) {
        return element == null ? emptyPositive() : new CPSTupleElement<>(element, true);
    }

    /** A tail item holding {@code element}. */
    public static <E> CPSTupleElement<E> tail(E element) {
        return new CPSTupleElement<>(element, false);
    }

    /** Whether there is an element. */
    public boolean hasElement() {
        return element != null;
    }

    /** The element, if any. */
    public Optional<E> optionalElement() {
        return Optional.ofNullable(element);
    }

    /** This element as a result. */
    public CPSTupleElement<E> asResult() {
        return isResult ? this : result(element);
    }

    /** This element as a tail item. */
    public CPSTupleElement<E> asTail() {
        return isResult ? new CPSTupleElement<>(element, false) : this;
    }

    /** Same format as the Scala tuple {@code (Some(element),true)} it replaces; the sort operator relies on it. */
    @Override
    public String toString() {
        return "(" + (element == null ? "None" : "Some(" + element + ")") + "," + isResult + ")";
    }
}
