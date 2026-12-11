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

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import org.freetle.util.Either;
import org.freetle.util.EvText;
import org.freetle.util.LazyList;
import org.freetle.util.PrefixMap;
import org.freetle.util.XMLEvent;
import org.freetle.util.Xml;

import static org.freetle.CPSStreamHelperMethods.appendPositiveStream;
import static org.freetle.CPSStreamHelperMethods.removeAllEmptyPositive;

/**
 * A model to transform a stream of characters into a stream of XML events: its elements are either a
 * character ({@link Either.Left}) or an XML event ({@link Either.Right}).
 *
 * @param <C> the type of the context.
 */
public class CPSTranslateModel<C> extends CPSModel<Either<Character, XMLEvent>, C> {

    /** Converts a char to an element. */
    public static Either<Character, XMLEvent> convert(char c) {
        return Either.left(c);
    }

    /** Converts an XML event to an element. */
    public static Either<Character, XMLEvent> convert(XMLEvent xmlEvent) {
        return Either.right(xmlEvent);
    }

    /** Recognizes any char. */
    public final ElementMatcherTaker takeAnyChar = new ElementMatcherTaker(Either::isLeft);

    /** Recognizes a digit. */
    public final ElementMatcherTaker takeADigit = new ElementMatcherTaker(
            x -> x instanceof Either.Left<Character, XMLEvent>(Character c) && c >= '0' && c <= '9');

    /** Recognizes a given char. */
    public static class CharElementMatcher implements java.util.function.Predicate<Either<Character, XMLEvent>> {
        private final char charInput;

        public CharElementMatcher(char charInput) {
            this.charInput = charInput;
        }

        public char charInput() {
            return charInput;
        }

        @Override
        public boolean test(Either<Character, XMLEvent> x) {
            return x instanceof Either.Left<Character, XMLEvent>(Character c) && c == charInput;
        }
    }

    private ChainedTransformRoot constChar(char constantChar) {
        return new ElementMatcherTaker(new CharElementMatcher(constantChar));
    }

    /** Recognizes a constant string. */
    public ChainedTransformRoot literal(String constantString) {
        if (constantString.isEmpty()) {
            throw new IllegalArgumentException("literal needs at least one character");
        }
        ChainedTransformRoot result = constChar(constantString.charAt(0));
        for (int i = 1; i < constantString.length(); i++) {
            result = new SequenceOperator(result, constChar(constantString.charAt(i)));
        }
        return result;
    }

    private ChainedTransformRoot makeBranch(char c, PrefixMap<ChainedTransformRoot> t) {
        return new SequenceOperator(constChar(c), constTree(t));
    }

    /**
     * Recognizes the keys of a prefix map, and then runs the transform associated to the key.
     * Common prefixes are factored out on the left so that the number of choices is minimal.
     */
    public ChainedTransformRoot constTree(PrefixMap<ChainedTransformRoot> prefixMap) {
        if (prefixMap.value().isPresent()) {
            return prefixMap.value().get();
        }
        List<ChainedTransformRoot> branches = new ArrayList<>();
        for (Map.Entry<Character, PrefixMap<ChainedTransformRoot>> suffix : prefixMap.suffixes().entrySet()) {
            branches.add(makeBranch(suffix.getKey(), suffix.getValue()));
        }
        if (branches.isEmpty()) {
            throw new IllegalArgumentException("empty prefix map");
        }
        ChainedTransformRoot result = branches.get(0);
        for (ChainedTransformRoot branch : branches.subList(1, branches.size())) {
            result = new ChoiceOperator(result, branch);
        }
        return result;
    }

    /** A base class to load the characters recognized so far into the context. */
    public abstract class TakeResultToContext extends ContextWritingTransform {
        @Override
        public ChainedTransformRoot metaProcess(MetaProcessor metaProcessor) {
            return metaProcessSelf(metaProcessor);
        }

        @Override
        public CPSResult<Either<Character, XMLEvent>, C> transform(
                LazyList<CPSTupleElement<Either<Character, XMLEvent>>> inputStream, C context) {
            if (inputStream.isEmpty()) {
                return new CPSResult<>(inputStream, context);
            }
            LazyList.Span<CPSTupleElement<Either<Character, XMLEvent>>> span = inputStream.span(CPSTupleElement::isResult);
            StringBuilder result = new StringBuilder();
            for (CPSTupleElement<Either<Character, XMLEvent>> x : removeAllEmptyPositive(span.prefix())) {
                if (x.isResult() && x.element() instanceof Either.Left<Character, XMLEvent>(Character c)) {
                    result.append(c.charValue());
                } else {
                    result.append(' ');
                }
            }
            return new CPSResult<>(appendPositiveStream(span.rest()), pushToContext(result.toString(), context));
        }

        /** The context after reading {@code text}. */
        public abstract C pushToContext(String text, C context);
    }

    /** Pushes a text formatted from the context down the pipeline. */
    public class PushFormattedText extends PushFromContext {
        public PushFormattedText(Function<? super C, String> formatter) {
            super(context -> LazyList.of(convert(new EvText(formatter.apply(context)))));
        }
    }

    /** Pushes a text down the pipeline. */
    public class PushText extends PushFromContext {
        public PushText(String text) {
            super(context -> LazyList.of(convert(new EvText(text))));
        }
    }

    /** Pushes XML content, built from the context, down the pipeline. */
    public class PushNode extends PushFromContext {
        public PushNode(Function<? super C, ? extends Xml.Node> nodes) {
            super(context -> nodes.apply(context).toEvents().map(CPSTranslateModel::convert));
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
        return new PushFromContext(context -> LazyList.of(convert(event)));
    }

    /** Pushes events. */
    public final PushFromContext push(LazyList<XMLEvent> events) {
        return new PushFromContext(context -> events.map(CPSTranslateModel::convert));
    }

    /** Pushes events computed from the context. */
    public final PushFromContext pushEvents(Function<? super C, ? extends LazyList<XMLEvent>> events) {
        return new PushFromContext(context -> events.apply(context).map(CPSTranslateModel::convert));
    }

    /** Pushes XML content built from the context. */
    public final PushNode pushNode(Function<? super C, ? extends Xml.Node> nodes) {
        return new PushNode(nodes);
    }
}
