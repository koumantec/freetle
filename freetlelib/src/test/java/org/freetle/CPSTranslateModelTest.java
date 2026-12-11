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

import java.util.Map;

import org.freetle.util.Either;
import org.freetle.util.EvText;
import org.freetle.util.LazyList;
import org.freetle.util.PrefixMap;
import org.freetle.util.XMLEvent;
import org.junit.Test;

import static org.freetle.CPSStreamHelperMethods.removeAllEmptyPositive;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Testing the model translation.
 */
public class CPSTranslateModelTest extends CPSTranslateModel<CPSTranslateModelTest.CPSTranslateModelTstContext> {

    record CPSTranslateModelTstContext(String value) {
    }

    private TakeResultToContext takeValueToContext() {
        return new TakeResultToContext() {
            @Override
            public CPSTranslateModelTstContext pushToContext(String text, CPSTranslateModelTstContext context) {
                return new CPSTranslateModelTstContext(text);
            }
        };
    }

    private ChainedTransformRoot headerTransform() {
        return literal("::")
                .then(repeat(takeAnyChar, 8).andThen(takeValueToContext()).then(literal("\n")))
                .andThen(drop.then(pushEvents(c -> LazyList.of(new EvText(c.value())))))
                .zeroOrMore();
    }

    @Test
    public void testPositiveCase() {
        LazyList<CPSTupleElement<Either<Character, XMLEvent>>> input = ResultStreamUtils.convertCharToCPSStream("""
                ::header56
                ::flatfile
                ::footer55
                """);
        headerTransform().apply(new CFilterIdentity(), new CFilterIdentity())
                .apply(input, new CPSTranslateModelTstContext(""))
                .forEach(x -> assertTrue(x.isResult()));
    }

    @Test
    public void testNegativeCase() {
        LazyList<CPSTupleElement<Either<Character, XMLEvent>>> input = ResultStreamUtils.convertCharToCPSStream("""
                <>header56
                ::flatfile
                ::footer55
                """);
        LazyList<CPSTupleElement<Either<Character, XMLEvent>>> result = headerTransform()
                .apply(new CFilterIdentity(), new CFilterIdentity())
                .apply(input, new CPSTranslateModelTstContext(""));
        removeAllEmptyPositive(result).forEach(x -> assertFalse(x.isResult()));
    }

    @Test
    public void testPrefixChoice() {
        ChainedTransformRoot t = constTree(PrefixMap.of(
                Map.entry("aa", literal("hello")),
                Map.entry("aba", literal("help")),
                Map.entry("abb", literal("hello"))));
        CFilter<Either<Character, XMLEvent>, CPSTranslateModelTstContext> filter =
                t.apply(new CFilterIdentity(), new CFilterIdentity());

        filter.apply(ResultStreamUtils.convertCharToCPSStream("aahello"), null).forEach(x -> assertTrue(x.isResult()));
        filter.apply(ResultStreamUtils.convertCharToCPSStream("abahelp"), null).forEach(x -> assertTrue(x.isResult()));
        filter.apply(ResultStreamUtils.convertCharToCPSStream("abbhello"), null).forEach(x -> assertTrue(x.isResult()));
        assertTrue(filter.apply(ResultStreamUtils.convertCharToCPSStream("abbhelp"), null).exists(x -> !x.isResult()));
    }

    @Test
    public void testTakeADigit() {
        assertEquals(LazyList.empty(), LazyList.continually(0).take(0));
        takeADigit.oneOrMore().apply(new CFilterIdentity(), new CFilterIdentity())
                .apply(ResultStreamUtils.convertCharToCPSStream("01234567899"), null)
                .forEach(x -> assertTrue(x.isResult()));
    }
}
