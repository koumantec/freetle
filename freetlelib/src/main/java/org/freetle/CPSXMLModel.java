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
import java.util.Objects;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;

import org.freetle.util.EvElemEnd;
import org.freetle.util.EvElemStart;
import org.freetle.util.EvText;
import org.freetle.util.EvTextTypeMatcher;
import org.freetle.util.LazyList;
import org.freetle.util.QName;
import org.freetle.util.SpaceOrCommentMatcher;
import org.freetle.util.XMLEvent;
import org.freetle.util.XMLEventMatcher;
import org.freetle.util.Xml;

import static org.freetle.CPSStreamHelperMethods.removeWhileEmptyPositive;

/**
 * A streaming Continuation Passing Transformation model over XML events.
 *
 * <p>CPSXMLModel specializes {@link CPSModel} for an {@link XMLEvent} alphabet. It lets you define
 * transformations by writing expressions using a small number of unit transforms and operators that combine
 * sub-expressions. For example, you can extend CPSXMLModel to define a specific parser:</p>
 *
 * <pre>{@code
 * class TransformSampleParser extends CPSXMLModel<TransformSampleContext> {
 *     ChainedTransformRoot header()   { return start("catalog"); }
 *     ChainedTransformRoot footer()   { return end("catalog"); }
 *     ChainedTransformRoot element()  { return start("cd").then(end("cd")); }
 *     ChainedTransformRoot document() { return header().then(element().oneOrMore()).then(footer()); }
 *     ChainedTransformRoot transform() { return document().metaProcess(new SpaceSkipingMetaProcessor()); }
 * }
 * }</pre>
 *
 * <p>{@code transform} is a base rule. It uses a meta-processor that decorates the transformation to skip all
 * whitespace characters. {@code document} recognizes a {@code header} (a catalog opening tag), one or more
 * {@code element}s and a {@code footer} (a catalog closing tag). {@code element} recognizes an opening tag
 * followed by a closing tag.</p>
 *
 * @param <C> the type of the context.
 */
public class CPSXMLModel<C> extends CPSModelSerializable<XMLEvent, C> {

    /** Builds a ParsingFailure that reports the position of the first offending XML event. */
    @Override
    protected ParsingFailure parsingFailure(LazyList<CPSTupleElement<XMLEvent>> inputStream) {
        LazyList<CPSTupleElement<XMLEvent>> inputStreamNoEmptyPositive = removeWhileEmptyPositive(inputStream);
        if (inputStreamNoEmptyPositive.isEmpty()) {
            return new ParsingFailure("Parsing failed");
        }
        XMLEvent x = inputStreamNoEmptyPositive.head().element();
        if (x == null || x.getLocation() == null) {
            return new ParsingFailure("Parsing failed");
        }
        return new ParsingFailure("Parsing failed offset [" + x.getLocation().getCharacterOffset()
                + "] (" + x.getLocation().getColumnNumber() + ":" + x.getLocation().getLineNumber()
                + ") token " + x);
    }

    private static int depthChange(XMLEvent element) {
        if (element instanceof EvElemStart) {
            return 1;
        } else if (element instanceof EvElemEnd) {
            return -1;
        }
        return 0;
    }

    /**
     * Takes all the underlying nodes of the current element.
     * The DeepFilter does return the matching end tag.
     */
    public class DeepFilter extends StatefulSelector<Integer> {
        @Override
        public ChainedTransformRoot metaProcess(MetaProcessor metaProcessor) {
            return metaProcessor.processTransform(this, DeepFilter::new);
        }

        @Override
        public boolean conditionToStop(Integer depth) {
            return depth <= 0;
        }

        @Override
        public Integer accumulate(Integer depth, XMLEvent element) {
            return depth + depthChange(element);
        }

        @Override
        public Integer initialState() {
            return 1;
        }
    }

    /**
     * Takes all the underlying nodes of the current element.
     * The DeepFilterUntil does not return the matching end tag.
     */
    public class DeepFilterUntil extends StatefulSelectorUntil<Integer> {
        @Override
        public ChainedTransformRoot metaProcess(MetaProcessor metaProcessor) {
            return metaProcessor.processTransform(this, DeepFilterUntil::new);
        }

        @Override
        public boolean conditionToStop(Integer depth) {
            return depth <= 0;
        }

        @Override
        public Integer accumulate(Integer depth, XMLEvent element) {
            return depth + depthChange(element);
        }

        @Override
        public Integer initialState() {
            return 1;
        }
    }

    /** A base class to load text tokens into the context. */
    public abstract class TakeTextToContext extends ContextWritingTransform {
        @Override
        public ChainedTransformRoot metaProcess(MetaProcessor metaProcessor) {
            return metaProcessSelf(metaProcessor);
        }

        @Override
        public CPSResult<XMLEvent, C> transform(LazyList<CPSTupleElement<XMLEvent>> inputStream, C context) {
            if (inputStream.isEmpty()) {
                return new CPSResult<>(inputStream, context);
            }
            LazyList<CPSTupleElement<XMLEvent>> sr = removeWhileEmptyPositive(inputStream);
            XMLEvent head = Objects.requireNonNull(sr.head().element(), "no element to take");
            if (head instanceof EvText text) {
                return new CPSResult<>(LazyList.cons(CPSTupleElement.result(head), sr.tail()),
                        pushToContext(text.text(), context));
            }
            return new CPSResult<>(LazyList.cons(CPSTupleElement.emptyPositive(), sr), pushToContext("", context));
        }

        /** The context after reading {@code text} (an empty string if there was no text). */
        public abstract C pushToContext(String text, C context);
    }

    /** A base class to load the attribute values of a matching opening tag into the context. */
    public abstract class TakeAttributesToContext extends ContextWritingTransform {
        private final Predicate<? super XMLEvent> matcher;

        protected TakeAttributesToContext(Predicate<? super XMLEvent> matcher) {
            this.matcher = Objects.requireNonNull(matcher, "matcher");
        }

        @Override
        public ChainedTransformRoot metaProcess(MetaProcessor metaProcessor) {
            return metaProcessSelf(metaProcessor);
        }

        @Override
        public CPSResult<XMLEvent, C> transform(LazyList<CPSTupleElement<XMLEvent>> inputStream, C context) {
            if (inputStream.isEmpty()) {
                return new CPSResult<>(inputStream, context);
            }
            LazyList<CPSTupleElement<XMLEvent>> inputStreamNoEmptyPositive = removeWhileEmptyPositive(inputStream);
            XMLEvent elem = Objects.requireNonNull(inputStreamNoEmptyPositive.head().element(), "no element to take");
            if (matcher.test(elem) && elem instanceof EvElemStart start) {
                return new CPSResult<>(
                        LazyList.cons(CPSTupleElement.result(elem), inputStreamNoEmptyPositive.tail()),
                        pushToContext(start.name(), start.attributes(), start.namespaces(), context));
            }
            return new CPSResult<>(inputStream, context);
        }

        /** The context after reading an opening tag. */
        public abstract C pushToContext(QName name, Map<QName, String> attributes, Map<String, String> namespaces,
                                        C context);
    }

    /** Pushes XML content, built from the context, down the pipeline. */
    public class PushNode extends PushFromContext {
        public PushNode(Function<? super C, ? extends Xml.Node> nodes) {
            super(context -> nodes.apply(context).toEvents());
        }
    }

    /** Pushes a text formatted from the context down the pipeline. */
    public class PushFormattedText extends PushFromContext {
        public PushFormattedText(Function<? super C, String> formatter) {
            super(context -> LazyList.of(new EvText(formatter.apply(context))));
        }
    }

    /** Pushes a text down the pipeline. */
    public class PushText extends PushFromContext {
        public PushText(String text) {
            super(context -> LazyList.of(new EvText(text)));
        }
    }

    /** Pushes a text formatted from the context (Scala: {@code >(formatter)}). */
    public final PushFormattedText push(Function<? super C, String> formatter) {
        return new PushFormattedText(formatter);
    }

    /** Pushes a text (Scala: {@code >("text")}). */
    public final PushText push(String text) {
        return new PushText(text);
    }

    /** Pushes an event. */
    public final PushFromContext push(XMLEvent event) {
        return new PushFromContext(context -> LazyList.of(event));
    }

    /** Pushes events. */
    public final PushFromContext push(LazyList<XMLEvent> events) {
        return new PushFromContext(context -> events);
    }

    /** Pushes XML content built from the context. */
    public final PushNode pushNode(Function<? super C, ? extends Xml.Node> nodes) {
        return new PushNode(nodes);
    }

    /** Checks the namespace of a qualified name. */
    @FunctionalInterface
    public interface NameSpaceMatcher extends Predicate<QName> {
    }

    /** A NameSpaceMatcher that does no check at all (the default one). */
    public static final NameSpaceMatcher DEFAULT_NAMESPACE_MATCHER = name -> true;

    /** A matcher for opening and closing tags. */
    public abstract static class EvTagMatcher implements XMLEventMatcher {
    }

    /** Matches an opening tag. */
    public abstract static class EvStartMatcher extends EvTagMatcher {
        protected final NameSpaceMatcher nameSpaceMatcher;

        protected EvStartMatcher(NameSpaceMatcher nameSpaceMatcher) {
            this.nameSpaceMatcher = Objects.requireNonNull(nameSpaceMatcher, "nameSpaceMatcher");
        }

        /** Whether the opening tag is the one we are looking for. */
        public abstract boolean testElem(QName name, Map<QName, String> attributes, Map<String, String> namespaces);

        @Override
        public boolean test(XMLEvent event) {
            return event instanceof EvElemStart start && testElem(start.name(), start.attributes(), start.namespaces());
        }
    }

    /** Matches the opening tags with a given local part. */
    public static class LocalPartEvStartMatcher extends EvStartMatcher {
        private final String localPart;

        public LocalPartEvStartMatcher(String localPart) {
            this(localPart, DEFAULT_NAMESPACE_MATCHER);
        }

        public LocalPartEvStartMatcher(String localPart, NameSpaceMatcher nameSpaceMatcher) {
            super(nameSpaceMatcher);
            this.localPart = localPart;
        }

        @Override
        public boolean testElem(QName name, Map<QName, String> attributes, Map<String, String> namespaces) {
            return localPart.equals(name.localPart()) && nameSpaceMatcher.test(name);
        }
    }

    /** Matches a closing tag. */
    public abstract static class EvEndMatcher extends EvTagMatcher {
        protected final NameSpaceMatcher nameSpaceMatcher;

        protected EvEndMatcher(NameSpaceMatcher nameSpaceMatcher) {
            this.nameSpaceMatcher = Objects.requireNonNull(nameSpaceMatcher, "nameSpaceMatcher");
        }

        /** Whether the closing tag is the one we are looking for. */
        public abstract boolean testElem(QName name);

        @Override
        public boolean test(XMLEvent event) {
            return event instanceof EvElemEnd end && testElem(end.name());
        }
    }

    /** Matches the closing tags with a given local part. */
    public static class LocalPartEvEndMatcher extends EvEndMatcher {
        private final String localPart;

        public LocalPartEvEndMatcher(String localPart) {
            this(localPart, DEFAULT_NAMESPACE_MATCHER);
        }

        public LocalPartEvEndMatcher(String localPart, NameSpaceMatcher nameSpaceMatcher) {
            super(nameSpaceMatcher);
            this.localPart = localPart;
        }

        @Override
        public boolean testElem(QName name) {
            return localPart.equals(name.localPart()) && nameSpaceMatcher.test(name);
        }
    }

    /** Takes an opening tag (Scala: {@code <(matcher)}). */
    public final ElementMatcherTaker start(EvStartMatcher matcher) {
        return new ElementMatcherTaker(matcher);
    }

    /** Takes an opening tag by local part (Scala: {@code <("name")}). */
    public final ElementMatcherTaker start(String localPart) {
        return start(localPart, DEFAULT_NAMESPACE_MATCHER);
    }

    /** Takes an opening tag by local part, checking its namespace. */
    public final ElementMatcherTaker start(String localPart, NameSpaceMatcher nameSpaceMatcher) {
        return start(new LocalPartEvStartMatcher(localPart, nameSpaceMatcher));
    }

    /** Takes a closing tag (Scala: {@code </(matcher)}). */
    public final ElementMatcherTaker end(EvEndMatcher matcher) {
        return new ElementMatcherTaker(matcher);
    }

    /** Takes a closing tag by local part (Scala: {@code </("name")}). */
    public final ElementMatcherTaker end(String localPart) {
        return end(localPart, DEFAULT_NAMESPACE_MATCHER);
    }

    /** Takes a closing tag by local part, checking its namespace. */
    public final ElementMatcherTaker end(String localPart, NameSpaceMatcher nameSpaceMatcher) {
        return end(new LocalPartEvEndMatcher(localPart, nameSpaceMatcher));
    }

    /** Takes a text. Can fake an empty text since it is optional. */
    public final ChainedTransformRoot takeText = new ElementMatcherTaker(new EvTextTypeMatcher()).optional();

    /** Takes white space or a comment. */
    public final ElementMatcherTaker takeSpace = new ElementMatcherTaker(new SpaceOrCommentMatcher());

    /**
     * A meta-processor that skips white space and comments before each unit transform
     * (except {@link #drop}, {@link #takeText} and text takers).
     */
    public class SpaceSkipingMetaProcessor extends MetaProcessor {
        @Override
        public ChainedTransformRoot processTransform(TransformBase th, Supplier<? extends ChainedTransformRoot> instantiate) {
            if (th == drop || th == takeText || th instanceof TakeTextToContext) {
                return th;
            }
            return takeSpace.zeroOrMore().then(instantiate.get());
        }

        @Override
        public ChainedTransformRoot processUnaryOperator(UnaryOperator th,
                                                         Function<Supplier<ChainedTransformRoot>, ? extends ChainedTransformRoot> instantiate,
                                                         Supplier<ChainedTransformRoot> underlying) {
            return instantiate.apply(() -> underlying.get().metaProcess(this));
        }

        @Override
        public ChainedTransformRoot processBinaryOperator(BinaryOperator th,
                                                          java.util.function.BiFunction<Supplier<ChainedTransformRoot>, Supplier<ChainedTransformRoot>, ? extends ChainedTransformRoot> instantiate,
                                                          Supplier<ChainedTransformRoot> left,
                                                          Supplier<ChainedTransformRoot> right) {
            return instantiate.apply(() -> left.get().metaProcess(this), () -> right.get().metaProcess(this));
        }

        @Override
        public ChainedTransformRoot processMultiOperator(MultiOperator th,
                                                         Function<Map<String, Supplier<ChainedTransformRoot>>, ? extends ChainedTransformRoot> instantiate,
                                                         Map<String, Supplier<ChainedTransformRoot>> mapper) {
            Map<String, Supplier<ChainedTransformRoot>> processed = new java.util.LinkedHashMap<>();
            mapper.forEach((name, transform) -> processed.put(name, () -> transform.get().metaProcess(this)));
            return instantiate.apply(processed);
        }
    }
}
