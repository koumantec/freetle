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

import java.util.function.Supplier;

import org.freetle.util.LazyList;

/**
 * Low-level helper functions on CPS streams.
 */
public final class CPSStreamHelperMethods {

    private CPSStreamHelperMethods() {
    }

    /** Whether {@code tupleElement} is an empty positive. */
    public static boolean isEmptyPositive(CPSTupleElement<?> tupleElement) {
        return tupleElement.isResult() && tupleElement.element() == null;
    }

    /** Whether {@code tupleElement} holds an element. */
    public static boolean isNotEmpty(CPSTupleElement<?> tupleElement) {
        return tupleElement.element() != null;
    }

    /** Whether {@code tupleElement} is not an empty positive. */
    public static boolean isNotEmptyPositive(CPSTupleElement<?> tupleElement) {
        return !isEmptyPositive(tupleElement);
    }

    /** Skips the empty positives at the start of {@code inputStream}. */
    public static <E> LazyList<CPSTupleElement<E>> removeWhileEmptyPositive(LazyList<CPSTupleElement<E>> inputStream) {
        LazyList<CPSTupleElement<E>> currentStream = inputStream;
        while (!currentStream.isEmpty() && isEmptyPositive(currentStream.head())) {
            currentStream = currentStream.tail();
        }
        return currentStream;
    }

    /** Removes all the empty positives in the stream. */
    public static <E> LazyList<CPSTupleElement<E>> removeAllEmptyPositive(LazyList<CPSTupleElement<E>> inputStream) {
        LazyList.Span<CPSTupleElement<E>> span = inputStream.span(CPSTupleElement::isResult);
        return span.prefix().filter(CPSStreamHelperMethods::isNotEmptyPositive).lazyAppendedAll(span::rest);
    }

    /**
     * Whether the stream is positive, that is to say not empty and starting with a result.
     */
    public static boolean isPositive(LazyList<? extends CPSTupleElement<?>> inputStream) {
        return !inputStream.isEmpty() && inputStream.head().isResult();
    }

    /** Whether the stream only holds empty positives (and at least one). */
    public static <E> boolean isOnlyEmptyPositiveStream(LazyList<CPSTupleElement<E>> inputStream) {
        return isPositive(inputStream) && removeWhileEmptyPositive(inputStream).isEmpty();
    }

    /** Makes the stream positive, if it is not already, by putting an empty positive ahead. */
    public static <E> LazyList<CPSTupleElement<E>> appendPositiveStream(LazyList<CPSTupleElement<E>> inputStream) {
        return isPositive(inputStream) ? inputStream : LazyList.cons(CPSTupleElement.emptyPositive(), inputStream);
    }

    /** A filter that passes only a positive stream to the {@code input} continuation. */
    public static <E, C> CFilter<E, C> appendPositive(Supplier<? extends CFilter<E, C>> input) {
        return (inputStream, context) -> input.get().apply(appendPositiveStream(inputStream), context);
    }

    /** Turns any result into a tail, and removes the empty positives. */
    public static <E> LazyList<CPSTupleElement<E>> turnToTail(LazyList<CPSTupleElement<E>> inputStream) {
        return inputStream.filter(CPSStreamHelperMethods::isNotEmpty).map(CPSTupleElement::asTail);
    }
}
