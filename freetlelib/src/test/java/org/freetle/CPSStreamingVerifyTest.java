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
import org.junit.Test;

import static org.freetle.CPSStreamHelperMethods.isOnlyEmptyPositiveStream;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * These tests are asserting the capability of the transformation to work in streaming mode.
 * TODO : Explore backtracking.
 *
 * JVM Tuning : use a constrained JVM to test -Xmx10m -Xss100k in order to verify that we are streaming.
 */
public class CPSStreamingVerifyTest extends CPSModel<Character, CPSStreamingVerifyTest.TstCPSStreamingContext> {

    record TstCPSStreamingContext(int a) {
        TstCPSStreamingContext() {
            this(0);
        }
    }

    static final int MAX = 100000;
    final CFilterIdentity filterIdentity = new CFilterIdentity();

    private ElementMatcherTaker is(char c) {
        return new ElementMatcherTaker(x -> x == c);
    }

    private static LazyList<CPSTupleElement<Character>> tails(char c, int count) {
        return LazyList.continually(CPSTupleElement.tail(c)).take(count);
    }

    private static LazyList<CPSTupleElement<Character>> createAThenBStream(int count) {
        return tails('a', count).lazyAppendedAll(() -> tails('b', count));
    }

    private static LazyList<CPSTupleElement<Character>> createAaabStream() {
        LazyList<CPSTupleElement<Character>> aaab = LazyList.fromChars("aaab").map(CPSTupleElement::tail);
        return LazyList.continually(aaab).take(MAX).flatMap(x -> x);
    }

    private static void assertAllResults(LazyList<CPSTupleElement<Character>> r) {
        r.forEach(x -> assertTrue(" char : " + x.element(), x.isResult()));
    }

    @Test
    public void testCompose() {
        int localMax = Math.max(MAX, 1000); // This is to prevent OutOfMemory problems.
        ChainedTransformRoot t = is('a').zeroOrMore().then(is('b').zeroOrMore()).andThen(drop);
        LazyList<CPSTupleElement<Character>> r = t.apply(filterIdentity, filterIdentity)
                .apply(createAThenBStream(localMax), new TstCPSStreamingContext());
        assertTrue(isOnlyEmptyPositiveStream(r));
    }

    @Test
    public void testContextFreeCompose() {
        ChainedTransformRoot t = is('a').zeroOrMore().then(is('b').zeroOrMore()).andThenContextFree(drop);
        LazyList<CPSTupleElement<Character>> r = t.apply(filterIdentity, filterIdentity)
                .apply(createAThenBStream(MAX), new TstCPSStreamingContext());
        assertTrue(isOnlyEmptyPositiveStream(r));
    }

    @Test
    public void testChoiceSimple() {
        ChainedTransformRoot t = is('a').or(is('b')).oneOrMore();
        assertAllResults(t.apply(filterIdentity, filterIdentity).apply(createAThenBStream(MAX), null));
    }

    @Test
    public void testChoiceBacktracking() {
        // This transformation does not recognize the stream because there is no backtracking coded in the
        // sequence operator.
        ChainedTransformRoot t = sequence(is('a'), is('a'), is('b'))
                .or(sequence(is('a'), is('a'), is('a'), is('b')))
                .zeroOrMore();
        assertTrue(t.apply(filterIdentity, filterIdentity).apply(createAaabStream(), null)
                .exists(p -> Character.valueOf('b').equals(p.element()) && !p.isResult()));
    }

    @Test
    public void testChoiceBacktrackingWithAdvanced() {
        // This transformation does recognize the stream because there is no need for backtracking.
        ChainedTransformRoot t = sequence(is('b'), is('a'), is('b'))
                .or(sequence(is('a'), is('a'), is('a'), is('b')))
                .zeroOrMore();
        assertAllResults(t.apply(filterIdentity, filterIdentity).apply(createAaabStream(), null));
    }

    @Test
    public void testChoiceNoBacktracking() {
        ChainedTransformRoot t = sequence(is('a'), is('a'), is('a'), is('b'))
                .or(sequence(is('a'), is('a'), is('b')))
                .zeroOrMore();
        assertAllResults(t.apply(filterIdentity, filterIdentity).apply(createAaabStream(), null));
    }

    @Test
    public void testSequence() {
        LazyList<CPSTupleElement<Character>> stream = LazyList.of(CPSTupleElement.tail('a'), CPSTupleElement.tail('b'));
        ChainedTransformRoot t = is('a').then(is('b'));
        assertAllResults(t.apply(filterIdentity, filterIdentity).apply(stream, null));
    }

    @Test
    public void testSequenceWithZeroOrMore() {
        ChainedTransformRoot t = is('a').zeroOrMore().then(is('b').zeroOrMore());
        assertAllResults(t.apply(filterIdentity, filterIdentity).apply(createAThenBStream(MAX), null));
    }

    @Test
    public void testSequenceWithOneOrMore() {
        ChainedTransformRoot t = is('a').oneOrMore().then(is('b').oneOrMore());
        assertAllResults(t.apply(filterIdentity, filterIdentity).apply(createAThenBStream(MAX), null));
    }

    /** Proves how one can count the number of occurrences of a rule. */
    @Test
    public void testCounting() {
        LazyList<CPSTupleElement<Character>> stream = tails('a', MAX).appendedAll(LazyList.of(CPSTupleElement.tail('b')));
        ChainedTransformRoot counter = new ContextWritingTransform() {
            @Override
            public ChainedTransformRoot metaProcess(MetaProcessor metaProcessor) {
                return metaProcessSelf(metaProcessor);
            }

            @Override
            public CPSResult<Character, TstCPSStreamingContext> transform(LazyList<CPSTupleElement<Character>> s,
                                                                         TstCPSStreamingContext c) {
                return new CPSResult<>(s, new TstCPSStreamingContext(c.a() + 1));
            }
        };
        ChainedTransformRoot t = is('a').andThen(counter).oneOrMore().then(is('b'));

        CFilterIdentityWithContext filterIdentityWithContext = new CFilterIdentityWithContext();
        t.apply(filterIdentityWithContext, filterIdentityWithContext)
                .apply(stream, new TstCPSStreamingContext(0)).force();
        assertEquals(new TstCPSStreamingContext(MAX), filterIdentityWithContext.currentContext());
    }

    @Test
    public void testTaker() {
        ChainedTransformRoot t = is('a').oneOrMore();

        t.apply(filterIdentity, filterIdentity).apply(tails('a', MAX), null).forEach(x -> {
            assertTrue(x.isResult());
            if (x.element() != null) {
                assertEquals(Character.valueOf('a'), x.element());
            }
        });

        LazyList<CPSTupleElement<Character>> withFinalB = tails('a', MAX).appendedAll(LazyList.of(CPSTupleElement.tail('b')));
        t.apply(filterIdentity, filterIdentity).apply(withFinalB, null).zipWithIndex().forEach(xi -> {
            CPSTupleElement<Character> x = xi.value();
            if (xi.index() == MAX) {
                assertTrue(x.isResult());
                assertNull(x.element());
            } else if (xi.index() == MAX + 1) {
                assertFalse(x.isResult());
                assertEquals(Character.valueOf('b'), x.element());
            } else {
                assertTrue(x.isResult());
                assertEquals(Character.valueOf('a'), x.element());
            }
        });
    }

    final ElementMatcherTaker takeAnyChar = new ElementMatcherTaker(x -> true);

    @Test
    public void testSort() {
        LazyList<CPSTupleElement<Character>> a = LazyList.fromChars("zyx").map(CPSTupleElement::tail);
        LazyList<CPSTupleElement<Character>> result = new SortOperator(takeAnyChar, takeAnyChar)
                .apply(new CFilterIdentity(), new FailsCFilter())
                .apply(a, new TstCPSStreamingContext());
        assertEquals("xyz", result.map(CPSTupleElement::element).mkString());
    }
}
