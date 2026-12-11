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

import org.apache.log4j.BasicConfigurator;
import org.apache.log4j.ConsoleAppender;
import org.apache.log4j.PatternLayout;
import org.freetle.util.EvCommentTypeMatcher;
import org.freetle.util.EvElemStart;
import org.freetle.util.EvText;
import org.freetle.util.LazyList;
import org.freetle.util.LoggingWithConstructorLocation;
import org.freetle.util.SpaceOrCommentMatcher;
import org.freetle.util.XMLEvent;
import org.freetle.util.Xml;
import org.junit.BeforeClass;
import org.junit.Test;

import static org.freetle.CPSStreamHelperMethods.removeAllEmptyPositive;
import static org.freetle.TestHelperMethods.assertAllResult;
import static org.freetle.TestHelperMethods.constraintResultsThenTails;
import static org.freetle.TestHelperMethods.lengthResult;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class CPSXMLModelTest extends XMLTestSupport<CPSXMLModelTest.TstXMLContext>
        implements LoggingWithConstructorLocation {

    record TstXMLContext(String name, int totalSum, int currentSum) {
        TstXMLContext() {
            this("name", 0, 0);
        }

        TstXMLContext withName(String newName) {
            return new TstXMLContext(newName, totalSum, currentSum);
        }

        TstXMLContext withTotalSum(int newTotalSum) {
            return new TstXMLContext(name, newTotalSum, currentSum);
        }

        TstXMLContext withCurrentSum(int newCurrentSum) {
            return new TstXMLContext(name, totalSum, newCurrentSum);
        }
    }

    @BeforeClass
    public static void configureLogging() {
        BasicConfigurator.resetConfiguration();
        BasicConfigurator.configure(new ConsoleAppender(new PatternLayout("%r (%l) [%t] %p %c %x - %m%n")));
    }

    @Override
    public String info() {
        return CPSXMLModelTest.class.getName();
    }

    /** A TakeTextToContext that stores the text as the name of the context. */
    private TakeTextToContext nameTaker() {
        return new TakeTextToContext() {
            @Override
            public TstXMLContext pushToContext(String text, TstXMLContext context) {
                return context.withName(text);
            }
        };
    }

    private static boolean isValueStart(CPSTupleElement<XMLEvent> x) {
        return x.element() instanceof EvElemStart start && "value".equals(start.name().localPart());
    }

    @Test
    public void testDeepFilter() {
        LazyList<CPSTupleElement<XMLEvent>> s = LazyList.<XMLEvent>of(
                createStartElem("body"),
                createStartElem("body"),
                createStartElem("a"),
                createStartElem("a"),
                createEndElem("a"),
                createEndElem("a"),
                createStartElem("a"),
                createEndElem("a"),
                createEndElem("body"),
                createEndElem("body")
        ).map(CPSTupleElement::tail);

        ChainedTransformRoot t = sequence(start("body"), start("body"), new DeepFilter());
        LazyList<CPSTupleElement<XMLEvent>> r = t.apply(filterIdentity, filterIdentity).apply(s, new TstXMLContext());
        assertEquals(9, lengthResult(r));
        ChainedTransformRoot t2 = sequence(start("body"), start("body"), start("a"), new DeepFilter());
        LazyList<CPSTupleElement<XMLEvent>> r2 = t2.apply(filterIdentity, filterIdentity).apply(s, new TstXMLContext());
        assertEquals(serializeWithResult(r2), 6, lengthResult(r2));
    }

    @Test
    public void testDropFilter() {
        LazyList<CPSTupleElement<XMLEvent>> evStream = loadStreamFromResource.apply("/org/freetle/input.xml");

        ChainedTransformRoot t = start("input")
                .then(start("message")
                        .then(sequence(start("value"), takeText, end("value")).andThen(drop))
                        .then(end("message"))
                        .oneOrMore())
                .then(end("input"));
        ChainedTransformRoot tmeta = t.metaProcess(new SpaceSkipingMetaProcessor());
        LazyList<CPSTupleElement<XMLEvent>> r = removeAllEmptyPositive(
                tmeta.apply(filterIdentity, filterIdentity).apply(evStream, new TstXMLContext()));
        assertAllResult(r, "Result : [" + serializeWithResult(r) + "]");
        assertEquals("Result : [" + serializeWithResult(r) + "]", evStream.length() - 8, r.length());
        assertFalse(r.exists(CPSXMLModelTest::isValueStart));
    }

    @Test
    public void testPushToContext() {
        CFilterIdentityWithContext success = new CFilterIdentityWithContext();
        CFilterIdentityWithContext failure = new CFilterIdentityWithContext();
        TstXMLContext c = new TstXMLContext().withName("before");
        LazyList<CPSTupleElement<XMLEvent>> s = LazyList.<XMLEvent>of(new EvText("after"), new EvText(" night"))
                .map(CPSTupleElement::tail);
        LazyList<CPSTupleElement<XMLEvent>> r = nameTaker().apply(success, failure).apply(s, c);
        r.force();
        assertEquals("after", success.currentContext().name());
    }

    @Test
    public void testTakeSpace() {
        XMLEvent ev = createStartElem("a");
        assertFalse(new EvCommentTypeMatcher().test(ev));
        assertFalse(new SpaceOrCommentMatcher().test(ev));
        ElementMatcherTaker t = takeSpace;
        assertEquals("EvElemStart", 0, lengthResult(t.apply(filterIdentity, filterIdentity)
                .apply(LazyList.of(CPSTupleElement.tail(ev)), null)));
        assertEquals(0, lengthResult(t.apply(filterIdentity, filterIdentity)
                .apply(LazyList.of(CPSTupleElement.<XMLEvent>tail(new EvText("p"))), null)));
        assertEquals(1, lengthResult(t.apply(filterIdentity, filterIdentity)
                .apply(LazyList.of(CPSTupleElement.<XMLEvent>tail(new EvText("        \t        "))), null)));
    }

    @Test
    public void testChoice() {
        LazyList<CPSTupleElement<XMLEvent>> evStream = loadStreamFromResource.apply("/org/freetle/input.xml");

        ChainedTransformRoot t = start("input")
                .then(start("myMessage")
                        .then(sequence(start("value"), takeText, end("value")).andThen(drop))
                        .then(end("myMessage"))
                        .or(start("message")
                                .then(sequence(start("value"), takeText, end("value")).andThen(drop))
                                .then(end("message")))
                        .oneOrMore())
                .then(end("input"));

        ChainedTransformRoot tmeta = t.metaProcess(new SpaceSkipingMetaProcessor());
        LazyList<CPSTupleElement<XMLEvent>> r = removeAllEmptyPositive(
                tmeta.apply(filterIdentity, filterIdentity).apply(evStream, new TstXMLContext()));
        assertAllResult(r, "Result : [" + serializeWithResult(r) + "]");
        assertEquals("Result : [" + serializeWithResult(r) + "]", evStream.length() - 8, r.length());
        assertFalse(r.exists(CPSXMLModelTest::isValueStart));
    }

    private static final String EMPTY_TEXT_INPUT = """

            <input>
                <text></text>
            </input>


            """;

    private static final String HELLO_INPUT = """

            <input>
                <text>   hello  </text>
            </input>


            """;

    @Test
    public void testEmptyString() {
        logger().info("testEmptyString");
        ChainedTransformRoot t = sequence(start("input"), start("text"), takeText, end("text"), end("input"));
        assertAllResult(runTransform(t, EMPTY_TEXT_INPUT, new TstXMLContext()).result());
    }

    @Test
    public void testTakeTextHello() {
        logger().info("testTakeTextHello");
        ChainedTransformRoot t = sequence(start("input"), start("text"), takeText, end("text"), end("input"));
        assertAllResult(runTransform(t, HELLO_INPUT, new TstXMLContext()).result());
    }

    @Test
    public void testTakeTextHelloToContext() {
        logger().info("testTakeTextHelloToContext");
        ChainedTransformRoot t = sequence(start("input"), start("text"), nameTaker(), end("text"), end("input"));
        TransformRun run = runTransform(t, HELLO_INPUT, new TstXMLContext());
        assertAllResult(run.result());
        assertEquals("   hello  ", run.success().currentContext().name());
    }

    @Test
    public void testTakeTextEmptyToContext() {
        logger().info("testTakeTextEmptyToContext");
        ChainedTransformRoot t = sequence(start("input"), start("text"), nameTaker(), end("text"), end("input"));
        TransformRun run = runTransform(t, EMPTY_TEXT_INPUT, new TstXMLContext());
        assertAllResult(run.result());
        assertEquals("", run.success().currentContext().name());
    }

    @Test
    public void testTakeTextSecondEmptyToContext() {
        logger().info("testTakeTextSecondEmptyToContext");
        String input = """

                <input>
                    <text/>
                </input>


                """;
        ChainedTransformRoot t = sequence(start("input"), start("text"), nameTaker(), end("text"), end("input"));
        TransformRun run = runTransform(t, input, new TstXMLContext());
        assertAllResult(run.result());
        assertEquals("", run.success().currentContext().name());
    }

    @Test
    public void testTakeTextWhiteSpaceToContext() {
        logger().info("testTakeTextWhiteSpaceToContext");
        String input = """

                <input>
                    <text>  </text>
                </input>


                """;
        ChainedTransformRoot t = sequence(start("input"), start("text"), nameTaker(), end("text"), end("input"));
        TransformRun run = runTransform(t, input, new TstXMLContext());
        assertAllResult(run.result());
        assertEquals("  ", run.success().currentContext().name());
    }

    @Test
    public void testNoTagText() {
        logger().info("testNoTagText");
        String input = """

                <input>
                </input>


                """;
        ChainedTransformRoot t = sequence(start("input"), start("text"), takeText, end("text"), end("input"));
        constraintResultsThenTails(runTransform(t, input, new TstXMLContext()).result());
    }

    record TransformRun(CPSModel<XMLEvent, TstXMLContext>.CFilterIdentityWithContext success,
                        CPSModel<XMLEvent, TstXMLContext>.CFilterIdentityWithContext failure,
                        LazyList<CPSTupleElement<XMLEvent>> result) {
    }

    TransformRun runTransform(ChainedTransformRoot t, String input, TstXMLContext c) {
        LazyList<CPSTupleElement<XMLEvent>> evStream = XMLResultStreamUtils.loadXMLResultStream(input);
        ChainedTransformRoot tmeta = t.metaProcess(new SpaceSkipingMetaProcessor());
        CFilterIdentityWithContext success = new CFilterIdentityWithContext();
        CFilterIdentityWithContext failure = new CFilterIdentityWithContext();
        LazyList<CPSTupleElement<XMLEvent>> result = tmeta.apply(success, failure).apply(evStream, c);
        result.force();
        return new TransformRun(success, failure, result);
    }

    @Test
    public void testSumming() {
        logger().info("testSumming");
        LazyList<CPSTupleElement<XMLEvent>> evStream = loadStreamFromResource.apply("/org/freetle/input2.xml");
        TakeTextToContext totalSumTaker = new TakeTextToContext() {
            @Override
            public TstXMLContext pushToContext(String text, TstXMLContext context) {
                return context.withTotalSum(Integer.parseInt(text));
            }
        };
        TakeTextToContext sumTaker = new TakeTextToContext() {
            @Override
            public TstXMLContext pushToContext(String text, TstXMLContext context) {
                return context.withCurrentSum(context.currentSum() + Integer.parseInt(text));
            }
        };

        ChainedTransformRoot t = sequence(
                start("input"),
                sequence(start("groupheader"), start("totalSum"), totalSumTaker, end("totalSum"), end("groupheader")),
                sequence(start("message"), start("value"), sumTaker, end("value"), end("message")).zeroOrMore(),
                end("input"));
        ChainedTransformRoot tmeta = t.metaProcess(new SpaceSkipingMetaProcessor());
        CFilterIdentityWithContext success = new CFilterIdentityWithContext();
        CFilterIdentityWithContext failure = new CFilterIdentityWithContext();
        LazyList<CPSTupleElement<XMLEvent>> r = tmeta.apply(success, failure).apply(evStream, new TstXMLContext());
        assertAllResult(r);
        TstXMLContext cout = success.currentContext();
        assertEquals(20030, cout.totalSum());
        assertEquals(20030, cout.currentSum());
    }

    @Test
    public void testPushNode() {
        PushNode p = new PushNode(context -> context != null
                ? Xml.elem("hello", Xml.attrs("v", "helloA"), Xml.text("hello"))
                : Xml.elem("hello"));
        LazyList<CPSTupleElement<XMLEvent>> resultS = p.apply(new CFilterIdentity(), new CFilterIdentity())
                .apply(LazyList.empty(), new TstXMLContext());
        XMLEvent head = resultS.head().element();
        assertTrue(head instanceof EvElemStart);
        assertEquals("helloA", ((EvElemStart) head).attributes().values().iterator().next());
    }

    /** A recursive rule: an element "a" holding any number of "a" elements. */
    ChainedTransformRoot nestedA() {
        return start("a").then(ref(this::nestedA).zeroOrMore()).then(end("a"));
    }

    @Test
    public void testRecursiveRule() {
        ChainedTransformRoot t = nestedA().metaProcess(new SpaceSkipingMetaProcessor());
        LazyList<CPSTupleElement<XMLEvent>> ok = t.apply(filterIdentity, filterIdentity).apply(
                XMLResultStreamUtils.loadXMLResultStream("<a> <a><a/><a/></a> <a/> </a>"), new TstXMLContext());
        assertAllResult(ok);
        LazyList<CPSTupleElement<XMLEvent>> ko = t.apply(filterIdentity, filterIdentity).apply(
                XMLResultStreamUtils.loadXMLResultStream("<a><a><b/></a></a>"), new TstXMLContext());
        assertTrue(ko.exists(x -> !x.isResult()));
    }

    @Test
    public void testRecursiveRuleWithSupplier() {
        ChainedTransformRoot t = start("a").then(() -> nestedA().optional()).then(end("a"));
        assertAllResult(t.apply(filterIdentity, filterIdentity).apply(
                XMLResultStreamUtils.loadXMLResultStream("<a><a><a/></a></a>"), new TstXMLContext()));
    }
}
