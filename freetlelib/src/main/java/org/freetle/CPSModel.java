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
import java.util.Objects;
import java.util.TreeMap;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;

import org.freetle.util.Lazy;
import org.freetle.util.LazyList;

import static org.freetle.CPSStreamHelperMethods.appendPositive;
import static org.freetle.CPSStreamHelperMethods.appendPositiveStream;
import static org.freetle.CPSStreamHelperMethods.isPositive;
import static org.freetle.CPSStreamHelperMethods.removeWhileEmptyPositive;
import static org.freetle.CPSStreamHelperMethods.turnToTail;

/**
 * This is an abstract streaming Continuation Passing Transformation model.
 * It is capable of working over any type of alphabet (not just XML).
 * It internally uses continuations: this was used to solve the stack overflow problems
 * met in previous backtracking models.
 *
 * <h2>Defining transformation expressions</h2>
 *
 * <p>CPSModel lets you define transformations by writing expressions using:</p>
 * <ul>
 *   <li>a small number of unit transforms;</li>
 *   <li>operators that let you combine sub-expressions.</li>
 * </ul>
 *
 * <p>For example, the expression</p>
 * <pre>{@code
 * ChainedTransformRoot t = a.then(b.zeroOrMore()).then(a.or(c));
 * }</pre>
 * <p>(where {@code a}, {@code b} and {@code c} recognize the letters a, b and c)
 * recognizes {@code abbbba}, {@code abbc}, {@code aa} and {@code ac}, but not {@code aabbc}.</p>
 *
 * <table>
 *   <caption>Operators</caption>
 *   <tr><th>Scala (Freetle 1.x)</th><th>Java</th><th>Meaning</th></tr>
 *   <tr><td>{@code a ~ b}</td><td>{@code a.then(b)}</td><td>sequence</td></tr>
 *   <tr><td>{@code a | b}</td><td>{@code a.or(b)}</td><td>choice</td></tr>
 *   <tr><td>{@code a -> b}</td><td>{@code a.andThen(b)}</td><td>composition (b runs on the result of a)</td></tr>
 *   <tr><td>{@code a !-> b}</td><td>{@code a.andThenContextFree(b)}</td><td>composition that does not pass the context</td></tr>
 *   <tr><td>{@code a.*}, {@code a.+}, {@code a.?}</td><td>{@code a.zeroOrMore()}, {@code a.oneOrMore()}, {@code a.optional()}</td><td>cardinality</td></tr>
 * </table>
 *
 * <p>Every binary operator also accepts a {@link Supplier}: {@code a.then(() -> rule())} only builds
 * {@code rule()} when it is first used, which is how recursive rules are written.</p>
 *
 * <h2>Running expressions</h2>
 *
 * <p>CPSModel uses Continuation Passing Style to run the transformation in bounded memory. At runtime, the
 * expression graph is converted lazily into a continuation graph: {@code t.apply(success, failure)} returns the
 * {@link CFilter} to apply to the input stream.</p>
 *
 * <p>Like the Scala version, the transforms and operators are inner classes: extend the model (for instance
 * {@link CPSXMLModel}) and use them from within the subclass.</p>
 *
 * @param <E> the type of the elements of the stream.
 * @param <C> the type of the context.
 */
public class CPSModel<E, C> {

    // ====================================================================== filters

    /** An identity CFilter: it simply returns the incoming stream as it is. */
    public class CFilterIdentity implements CFilter<E, C> {
        @Override
        public LazyList<CPSTupleElement<E>> apply(LazyList<CPSTupleElement<E>> inputStream, C context) {
            return inputStream;
        }
    }

    /** A failure CFilter: it raises a {@link ParsingFailure} whenever it is called. */
    public class FailsCFilter implements CFilter<E, C> {
        @Override
        public LazyList<CPSTupleElement<E>> apply(LazyList<CPSTupleElement<E>> inputStream, C context) {
            throw parsingFailure(inputStream);
        }
    }

    /**
     * An identity CFilter that keeps a reference to the context it was called with.
     */
    public final class CFilterIdentityWithContext implements CFilter<E, C> {
        private boolean applied;
        private C currentContext;

        @Override
        public LazyList<CPSTupleElement<E>> apply(LazyList<CPSTupleElement<E>> inputStream, C context) {
            currentContext = context;
            applied = true;
            return inputStream;
        }

        /** Whether this filter has been called. */
        public boolean isApplied() {
            return applied;
        }

        /** The context of the last call. Fails if the filter has not been called. */
        public C currentContext() {
            if (!applied) {
                throw new IllegalStateException("this CFilter has not been applied");
            }
            return currentContext;
        }
    }

    /**
     * Builds the exception raised by {@link FailsCFilter}.
     * Subclasses can override it to give a more detailed message.
     */
    protected ParsingFailure parsingFailure(LazyList<CPSTupleElement<E>> inputStream) {
        return new ParsingFailure("Parsing failed");
    }

    // ====================================================================== meta processing

    /** A metaProcessor transforms the transformations themselves. */
    public abstract class MetaProcessor {
        /** Processes a unit transform; {@code instantiate} builds a fresh copy of it. */
        public abstract ChainedTransformRoot processTransform(TransformBase inputTransform,
                                                              Supplier<? extends ChainedTransformRoot> instantiate);

        /** Processes a unary operator; {@code instantiate} builds the same operator over another operand. */
        public abstract ChainedTransformRoot processUnaryOperator(
                UnaryOperator inputTransform,
                Function<Supplier<ChainedTransformRoot>, ? extends ChainedTransformRoot> instantiate,
                Supplier<ChainedTransformRoot> underlying);

        /** Processes a binary operator; {@code instantiate} builds the same operator over other operands. */
        public abstract ChainedTransformRoot processBinaryOperator(
                BinaryOperator inputTransform,
                BiFunction<Supplier<ChainedTransformRoot>, Supplier<ChainedTransformRoot>, ? extends ChainedTransformRoot> instantiate,
                Supplier<ChainedTransformRoot> left,
                Supplier<ChainedTransformRoot> right);

        /** Processes a multi operator; {@code instantiate} builds the same operator over other operands. */
        public abstract ChainedTransformRoot processMultiOperator(
                MultiOperator inputTransform,
                Function<Map<String, Supplier<ChainedTransformRoot>>, ? extends ChainedTransformRoot> instantiate,
                Map<String, Supplier<ChainedTransformRoot>> map);
    }

    // ====================================================================== transformations

    /**
     * Abstract class for all transformations. It defines the operators.
     */
    public abstract class ChainedTransformRoot {

        /**
         * Builds the CFilter of this transformation given its success and failure continuations.
         * The continuations are only built when needed (and each time they are needed): this is what lets
         * recursive and repeated transformations run in bounded memory.
         */
        public abstract CFilter<E, C> apply(Supplier<? extends CFilter<E, C>> success,
                                            Supplier<? extends CFilter<E, C>> failure);

        /** Builds the CFilter of this transformation given its success and failure continuations. */
        public final CFilter<E, C> apply(CFilter<E, C> success, CFilter<E, C> failure) {
            Objects.requireNonNull(success, "success");
            Objects.requireNonNull(failure, "failure");
            return apply(() -> success, () -> failure);
        }

        /** Applies a meta-processor to this transformation and returns the transformed transformation. */
        public abstract ChainedTransformRoot metaProcess(MetaProcessor metaProcessor);

        /** Sequence: {@code a.then(b)} recognizes a then b (Scala: {@code a ~ b}). */
        public final ChainedTransformRoot then(ChainedTransformRoot other) {
            return then(supplierOf(other));
        }

        /** Sequence with a right operand built when first used (for recursive rules). */
        public final ChainedTransformRoot then(Supplier<? extends ChainedTransformRoot> other) {
            return new SequenceOperator(supplierOf(this), widen(other));
        }

        /** Composition: b runs on the result of a, with the context a returned (Scala: {@code a -> b}). */
        public final ChainedTransformRoot andThen(ChainedTransformRoot other) {
            return andThen(supplierOf(other));
        }

        /** Composition with a right operand built when first used. */
        public final ChainedTransformRoot andThen(Supplier<? extends ChainedTransformRoot> other) {
            return new ComposeOperator(supplierOf(this), widen(other));
        }

        /** Context-free composition: b runs on the result of a, with the original context (Scala: {@code a !-> b}). */
        public final ChainedTransformRoot andThenContextFree(ChainedTransformRoot other) {
            return andThenContextFree(supplierOf(other));
        }

        /** Context-free composition with a right operand built when first used. */
        public final ChainedTransformRoot andThenContextFree(Supplier<? extends ChainedTransformRoot> other) {
            return new ContextFreeComposeOperator(supplierOf(this), widen(other));
        }

        /** Choice: tries a, then b if a fails (Scala: {@code a | b}). */
        public final ChainedTransformRoot or(ChainedTransformRoot other) {
            return or(supplierOf(other));
        }

        /** Choice with a right operand built when first used. */
        public final ChainedTransformRoot or(Supplier<? extends ChainedTransformRoot> other) {
            return new ChoiceOperator(supplierOf(this), widen(other));
        }

        /** Zero or more (Kleene star, Scala: {@code a.*}). */
        public final ChainedTransformRoot zeroOrMore() {
            return new ZeroOrMoreOperator(supplierOf(this));
        }

        /** At least one (Scala: {@code a.+}); {@code a.oneOrMore()} is equivalent to {@code a.then(a.zeroOrMore())}. */
        public final ChainedTransformRoot oneOrMore() {
            return new OneOrMoreOperator(supplierOf(this));
        }

        /** Zero or one (Scala: {@code a.?}). */
        public final ChainedTransformRoot optional() {
            return new ZeroOrOneOperator(supplierOf(this));
        }
    }

    private static <T> Supplier<T> supplierOf(T value) {
        Objects.requireNonNull(value, "transformation");
        return () -> value;
    }

    @SuppressWarnings("unchecked")
    private Supplier<ChainedTransformRoot> widen(Supplier<? extends ChainedTransformRoot> supplier) {
        return (Supplier<ChainedTransformRoot>) Objects.requireNonNull(supplier, "transformation");
    }

    /** Sequence of all the given transformations ({@code sequence(a, b, c)} is {@code a.then(b).then(c)}). */
    @SafeVarargs
    public final ChainedTransformRoot sequence(ChainedTransformRoot first, ChainedTransformRoot... others) {
        ChainedTransformRoot result = first;
        for (ChainedTransformRoot other : others) {
            result = result.then(other);
        }
        return result;
    }

    /** Choice between all the given transformations, tried in order. */
    @SafeVarargs
    public final ChainedTransformRoot choice(ChainedTransformRoot first, ChainedTransformRoot... others) {
        ChainedTransformRoot result = first;
        for (ChainedTransformRoot other : others) {
            result = result.or(other);
        }
        return result;
    }

    /**
     * A transformation built (once) when first used. Use it to refer to a rule that is defined later or that is
     * recursive: {@code ChainedTransformRoot list() { return item().then(ref(this::list)).optional(); }}.
     */
    public final ChainedTransformRoot ref(Supplier<? extends ChainedTransformRoot> rule) {
        return new LazyTransform(widen(rule));
    }

    /** A transformation that delegates to another one, built when first used. See {@link #ref(Supplier)}. */
    public final class LazyTransform extends ChainedTransformRoot {
        private final Supplier<ChainedTransformRoot> rule;
        private final Lazy<ChainedTransformRoot> ruleRealized;

        LazyTransform(Supplier<ChainedTransformRoot> rule) {
            this.rule = rule;
            this.ruleRealized = Lazy.of(rule);
        }

        @Override
        public CFilter<E, C> apply(Supplier<? extends CFilter<E, C>> success, Supplier<? extends CFilter<E, C>> failure) {
            return ruleRealized.get().apply(success, failure);
        }

        @Override
        public ChainedTransformRoot metaProcess(MetaProcessor metaProcessor) {
            return new LazyTransform(() -> rule.get().metaProcess(metaProcessor));
        }
    }

    /**
     * Base class for all unit transforms: they compute a stream and a context from the input stream and context,
     * and call the success continuation if the resulting stream is positive, the failure one otherwise.
     */
    public abstract class TransformBase extends ChainedTransformRoot {

        /** Computes the resulting stream and context (Scala: {@code apply(inputStream, context)}). */
        public abstract CPSResult<E, C> transform(LazyList<CPSTupleElement<E>> inputStream, C context);

        @Override
        public CFilter<E, C> apply(Supplier<? extends CFilter<E, C>> success, Supplier<? extends CFilter<E, C>> failure) {
            return (inputStream, context) -> {
                CPSResult<E, C> result = transform(inputStream, context);
                if (isPositive(result.stream())) {
                    return success.get().apply(result.stream(), result.context());
                } else {
                    return failure.get().apply(inputStream, context);
                }
            };
        }

        /**
         * A metaProcess that hands this very instance as its own copy; suitable for stateless transforms.
         */
        protected final ChainedTransformRoot metaProcessSelf(MetaProcessor metaProcessor) {
            return metaProcessor.processTransform(this, () -> this);
        }
    }

    /** Base class for operators (transforms that combine other transforms). */
    public abstract class Operator extends ChainedTransformRoot {
    }

    /** Base class for unary operators (which modify just one transform). */
    public abstract class UnaryOperator extends Operator {
        protected final Supplier<ChainedTransformRoot> underlying;
        protected final Lazy<ChainedTransformRoot> underlyingRealized;

        protected UnaryOperator(Supplier<ChainedTransformRoot> underlying) {
            this.underlying = Objects.requireNonNull(underlying, "underlying");
            this.underlyingRealized = Lazy.of(underlying);
        }
    }

    /** Base class for binary operators (which combine two transforms, named left and right). */
    public abstract class BinaryOperator extends Operator {
        protected final Supplier<ChainedTransformRoot> left;
        protected final Supplier<ChainedTransformRoot> right;
        protected final Lazy<ChainedTransformRoot> leftRealized;
        protected final Lazy<ChainedTransformRoot> rightRealized;

        protected BinaryOperator(Supplier<ChainedTransformRoot> left, Supplier<ChainedTransformRoot> right) {
            this.left = Objects.requireNonNull(left, "left");
            this.right = Objects.requireNonNull(right, "right");
            this.leftRealized = Lazy.of(left);
            this.rightRealized = Lazy.of(right);
        }
    }

    /** Base class for operators over a map of named transforms. */
    public abstract class MultiOperator extends Operator {
        protected final Map<String, Supplier<ChainedTransformRoot>> map;

        protected MultiOperator(Map<String, Supplier<ChainedTransformRoot>> map) {
            this.map = Map.copyOf(map);
        }
    }

    /**
     * Executes in sequence the left operand and then the right operand if the left operand has returned a result.
     */
    public final class SequenceOperator extends BinaryOperator {
        public SequenceOperator(Supplier<ChainedTransformRoot> left, Supplier<ChainedTransformRoot> right) {
            super(left, right);
        }

        public SequenceOperator(ChainedTransformRoot left, ChainedTransformRoot right) {
            this(supplierOf(left), supplierOf(right));
        }

        @Override
        public ChainedTransformRoot metaProcess(MetaProcessor metaProcessor) {
            return metaProcessor.processBinaryOperator(this, SequenceOperator::new, left, right);
        }

        @Override
        public CFilter<E, C> apply(Supplier<? extends CFilter<E, C>> success, Supplier<? extends CFilter<E, C>> failure) {
            return leftRealized.get().apply(
                    () -> new InnerSequenceOperator(() -> rightRealized.get().apply(success, failure)),
                    failure);
        }
    }

    /**
     * The continuation of the left operand of a sequence: it lets the results through, trims the empty
     * positives, and hands the rest of the stream to the right operand.
     */
    public final class InnerSequenceOperator implements CFilter<E, C> {
        private final Supplier<? extends CFilter<E, C>> continuationFilter;

        public InnerSequenceOperator(Supplier<? extends CFilter<E, C>> continuationFilter) {
            this.continuationFilter = continuationFilter;
        }

        @Override
        public LazyList<CPSTupleElement<E>> apply(LazyList<CPSTupleElement<E>> inputStream, C context) {
            LazyList<CPSTupleElement<E>> stream = inputStream;
            while (!stream.isEmpty()) {
                CPSTupleElement<E> head = stream.head();
                if (!head.isResult()) {
                    break;
                }
                if (head.element() == null) {
                    stream = stream.tail(); // Empty positive to trim.
                } else {
                    LazyList<CPSTupleElement<E>> rest = stream.tail(); // Non empty positive to skip.
                    return LazyList.cons(head, () -> apply(rest, context));
                }
            }
            return continuationFilter.get().apply(stream, context);
        }
    }

    /**
     * The basic composition operator.
     * Executes first the left operand. If the result given by the left operand is positive,
     * then the right operand is executed on the result and on the context returned by the left operand.
     */
    public final class ComposeOperator extends BinaryOperator {
        public ComposeOperator(Supplier<ChainedTransformRoot> left, Supplier<ChainedTransformRoot> right) {
            super(left, right);
        }

        public ComposeOperator(ChainedTransformRoot left, ChainedTransformRoot right) {
            this(supplierOf(left), supplierOf(right));
        }

        @Override
        public ChainedTransformRoot metaProcess(MetaProcessor metaProcessor) {
            return metaProcessor.processBinaryOperator(this, ComposeOperator::new, left, right);
        }

        @Override
        public CFilter<E, C> apply(Supplier<? extends CFilter<E, C>> success, Supplier<? extends CFilter<E, C>> failure) {
            return (inputStream, context) -> {
                CFilterIdentityWithContext identitySuccess = new CFilterIdentityWithContext();
                CFilterIdentityWithContext identityFailure = new CFilterIdentityWithContext();
                LazyList<CPSTupleElement<E>> result = leftRealized.get().apply(identitySuccess, identityFailure)
                        .apply(inputStream, context);
                // identitySuccess is only called at the end of the result stream, as a side effect: the stream
                // has to be walked so that the context can be passed further on. (Suboptimal in terms of memory.)
                LazyList<CPSTupleElement<E>> these = result;
                while (!identitySuccess.isApplied() && !identityFailure.isApplied()
                        && !these.isEmpty() && !these.tail().isEmpty()) {
                    these = these.tail();
                }
                if (identitySuccess.isApplied()) {
                    return rightRealized.get().apply(success, failure).apply(result, identitySuccess.currentContext());
                } else {
                    return failure.get().apply(inputStream, context);
                }
            };
        }
    }

    /**
     * A composition operator that does not keep the context.
     * Executes first the left operand, then the right operand on the result of the left operand,
     * with the original context.
     */
    public final class ContextFreeComposeOperator extends BinaryOperator {
        public ContextFreeComposeOperator(Supplier<ChainedTransformRoot> left, Supplier<ChainedTransformRoot> right) {
            super(left, right);
        }

        public ContextFreeComposeOperator(ChainedTransformRoot left, ChainedTransformRoot right) {
            this(supplierOf(left), supplierOf(right));
        }

        @Override
        public ChainedTransformRoot metaProcess(MetaProcessor metaProcessor) {
            return metaProcessor.processBinaryOperator(this, ContextFreeComposeOperator::new, left, right);
        }

        @Override
        public CFilter<E, C> apply(Supplier<? extends CFilter<E, C>> success, Supplier<? extends CFilter<E, C>> failure) {
            return (inputStream, context) -> {
                LazyList<CPSTupleElement<E>> result = leftRealized.get().apply(() -> new CFilterIdentity(), failure)
                        .apply(inputStream, context);
                return rightRealized.get().apply(success, failure).apply(result, context);
            };
        }
    }

    /** Choice operator: tries the left operand and, if it fails, the right operand. */
    public final class ChoiceOperator extends BinaryOperator {
        public ChoiceOperator(Supplier<ChainedTransformRoot> left, Supplier<ChainedTransformRoot> right) {
            super(left, right);
        }

        public ChoiceOperator(ChainedTransformRoot left, ChainedTransformRoot right) {
            this(supplierOf(left), supplierOf(right));
        }

        @Override
        public ChainedTransformRoot metaProcess(MetaProcessor metaProcessor) {
            return metaProcessor.processBinaryOperator(this, ChoiceOperator::new, left, right);
        }

        @Override
        public CFilter<E, C> apply(Supplier<? extends CFilter<E, C>> success, Supplier<? extends CFilter<E, C>> failure) {
            return leftRealized.get().apply(success, () -> rightRealized.get().apply(success, failure));
        }
    }

    /** A choice between named transforms, according to a key extracted from the context. */
    public abstract class MultiChoiceOperator extends MultiOperator {
        protected MultiChoiceOperator(Map<String, Supplier<ChainedTransformRoot>> map) {
            super(map);
        }

        /** Extracts from the context the name of the transform to run. */
        public abstract String extract(C context);

        @Override
        public CFilter<E, C> apply(Supplier<? extends CFilter<E, C>> success, Supplier<? extends CFilter<E, C>> failure) {
            return (inputStream, context) -> {
                Supplier<ChainedTransformRoot> chosen = map.get(extract(context));
                if (chosen == null) {
                    return failure.get().apply(inputStream, context);
                }
                return chosen.get().apply(success, failure).apply(inputStream, context);
            };
        }
    }

    /** Base class for all cardinality operators. */
    public abstract class CardinalityOperator extends UnaryOperator {
        protected CardinalityOperator(Supplier<ChainedTransformRoot> underlying) {
            super(underlying);
        }
    }

    /** Cardinality 1..*: applies the underlying transform as many times as possible, but at least once. */
    public class OneOrMoreOperator extends CardinalityOperator {
        private final Lazy<ChainedTransformRoot> seqOneOrMoreOperator;

        public OneOrMoreOperator(Supplier<ChainedTransformRoot> underlying) {
            super(underlying);
            this.seqOneOrMoreOperator = Lazy.of(
                    () -> new SequenceOperator(underlyingRealized, () -> new ZeroOrMoreOperator(this.underlying)));
        }

        @Override
        public final ChainedTransformRoot metaProcess(MetaProcessor metaProcessor) {
            return metaProcessor.processUnaryOperator(this, OneOrMoreOperator::new, underlying);
        }

        @Override
        public CFilter<E, C> apply(Supplier<? extends CFilter<E, C>> success, Supplier<? extends CFilter<E, C>> failure) {
            return seqOneOrMoreOperator.get().apply(success, failure);
        }
    }

    /** Cardinality 0..1: applies the underlying transform at most once. */
    public final class ZeroOrOneOperator extends CardinalityOperator {
        public ZeroOrOneOperator(Supplier<ChainedTransformRoot> underlying) {
            super(underlying);
        }

        @Override
        public ChainedTransformRoot metaProcess(MetaProcessor metaProcessor) {
            return metaProcessor.processUnaryOperator(this, ZeroOrOneOperator::new, underlying);
        }

        @Override
        public CFilter<E, C> apply(Supplier<? extends CFilter<E, C>> success, Supplier<? extends CFilter<E, C>> failure) {
            return underlyingRealized.get().apply(success, () -> appendPositive(success));
        }
    }

    /** Cardinality 0..*: applies the underlying transform as many times as possible. */
    public final class ZeroOrMoreOperator extends CardinalityOperator {
        private final Lazy<ChainedTransformRoot> sequenceOperator;

        public ZeroOrMoreOperator(Supplier<ChainedTransformRoot> underlying) {
            super(underlying);
            this.sequenceOperator = Lazy.of(() -> new SequenceOperator(underlyingRealized, supplierOf(this)));
        }

        @Override
        public ChainedTransformRoot metaProcess(MetaProcessor metaProcessor) {
            return metaProcessor.processUnaryOperator(this, ZeroOrMoreOperator::new, underlying);
        }

        @Override
        public CFilter<E, C> apply(Supplier<? extends CFilter<E, C>> success, Supplier<? extends CFilter<E, C>> failure) {
            return sequenceOperator.get().apply(success, () -> appendPositive(success));
        }
    }

    /**
     * Repeats a transform so that it matches the input stream at least {@code minOccurs} times and at most
     * {@code maxOccurs} times. If {@code maxOccurs} is less than {@code minOccurs}, it matches exactly
     * {@code minOccurs} times.
     */
    public ChainedTransformRoot repeat(ChainedTransformRoot transform, int minOccurs, int maxOccurs) {
        List<ChainedTransformRoot> all = new ArrayList<>();
        for (int i = 0; i < minOccurs; i++) {
            all.add(transform);
        }
        int optionalLength = maxOccurs - minOccurs;
        if (optionalLength > 0) {
            ChainedTransformRoot optional = transform.optional();
            for (int i = 0; i < optionalLength; i++) {
                all.add(optional);
            }
        }
        if (all.isEmpty()) {
            throw new IllegalArgumentException("repeat needs at least one occurrence");
        }
        ChainedTransformRoot result = all.get(0);
        for (ChainedTransformRoot next : all.subList(1, all.size())) {
            result = new SequenceOperator(result, next);
        }
        return result;
    }

    /** Repeats a transform exactly {@code occurs} times. */
    public ChainedTransformRoot repeat(ChainedTransformRoot transform, int occurs) {
        return repeat(transform, occurs, -1);
    }

    /** A transform that is context-free (it does not use the context, either as input or output). */
    public abstract class ContextFreeTransform extends TransformBase {
        /** Computes the resulting stream. */
        public abstract LazyList<CPSTupleElement<E>> partialApply(LazyList<CPSTupleElement<E>> inputStream);

        @Override
        public final CPSResult<E, C> transform(LazyList<CPSTupleElement<E>> inputStream, C context) {
            return new CPSResult<>(partialApply(inputStream), context);
        }
    }

    /** A transform that modifies the context but not the stream. */
    public abstract class ContextWritingTransform extends TransformBase {
    }

    /** A transform that uses the context to modify the stream. */
    public abstract class ContextReadingTransform extends TransformBase {
        /** Computes the resulting stream. */
        public abstract LazyList<CPSTupleElement<E>> partialApply(LazyList<CPSTupleElement<E>> inputStream, C context);

        @Override
        public final CPSResult<E, C> transform(LazyList<CPSTupleElement<E>> inputStream, C context) {
            return new CPSResult<>(partialApply(inputStream, context), context);
        }
    }

    /** A context-free transform that takes one element if it matches. */
    public final class ElementMatcherTaker extends ContextFreeTransform {
        private final Predicate<? super E> matcher;

        public ElementMatcherTaker(Predicate<? super E> matcher) {
            this.matcher = Objects.requireNonNull(matcher, "matcher");
        }

        @Override
        public ChainedTransformRoot metaProcess(MetaProcessor metaProcessor) {
            return metaProcessor.processTransform(this, () -> new ElementMatcherTaker(matcher));
        }

        @Override
        public LazyList<CPSTupleElement<E>> partialApply(LazyList<CPSTupleElement<E>> inputStream) {
            if (inputStream.isEmpty()) {
                return inputStream;
            }
            LazyList<CPSTupleElement<E>> streamNoEmptyPositive = removeWhileEmptyPositive(inputStream);
            E element = streamNoEmptyPositive.head().element();
            if (element == null) {
                throw new java.util.NoSuchElementException("no element to match");
            }
            if (matcher.test(element)) {
                return LazyList.cons(CPSTupleElement.result(element), streamNoEmptyPositive.tail());
            } else {
                return inputStream;
            }
        }
    }

    /** Takes one element if it matches {@code matcher}. */
    public final ElementMatcherTaker take(Predicate<? super E> matcher) {
        return new ElementMatcherTaker(matcher);
    }

    /**
     * A context-free transform that drops all previous results.
     * It adds an empty positive result if there was something to drop.
     */
    public final class Drop extends ContextFreeTransform {
        private Drop() {
        }

        @Override
        public ChainedTransformRoot metaProcess(MetaProcessor metaProcessor) {
            return metaProcessSelf(metaProcessor);
        }

        @Override
        public LazyList<CPSTupleElement<E>> partialApply(LazyList<CPSTupleElement<E>> inputStream) {
            if (isPositive(inputStream)) {
                return appendPositiveStream(inputStream.dropWhile(CPSTupleElement::isResult));
            } else {
                return inputStream;
            }
        }
    }

    /** Drops all previous results (to be used on the right of {@code andThen}). */
    public final Drop drop = new Drop();

    /**
     * Performs a selection based on a state.
     *
     * @param <S> the type of the state.
     */
    public abstract class AbstractStatefulSelector<S> extends ContextFreeTransform {
        /** Whether the selection stops in {@code state}. */
        public abstract boolean conditionToStop(S state);

        /** The state after {@code element} (null for an empty positive). */
        public abstract S accumulate(S state, E element);

        /** The initial state. */
        public abstract S initialState();

        protected abstract LazyList<CPSTupleElement<E>> recurse(LazyList<CPSTupleElement<E>> inputStream, S currentState);

        @Override
        public LazyList<CPSTupleElement<E>> partialApply(LazyList<CPSTupleElement<E>> inputStream) {
            return recurse(inputStream, initialState());
        }
    }

    /**
     * A template transform to select in the stream using an accumulator.
     * The element that makes the condition true is taken.
     *
     * @param <S> the type of the state.
     */
    public abstract class StatefulSelector<S> extends AbstractStatefulSelector<S> {
        @Override
        protected final LazyList<CPSTupleElement<E>> recurse(LazyList<CPSTupleElement<E>> inputStream, S currentState) {
            if (inputStream.isEmpty()) {
                return LazyList.empty();
            }
            if (conditionToStop(currentState)) {
                return inputStream;
            }
            E element = inputStream.head().element();
            LazyList<CPSTupleElement<E>> rest = inputStream.tail();
            return LazyList.cons(CPSTupleElement.result(element), () -> recurse(rest, accumulate(currentState, element)));
        }
    }

    /**
     * A template transform to select in the stream using an accumulator.
     * The element that makes the condition true is not taken.
     *
     * @param <S> the type of the state.
     */
    public abstract class StatefulSelectorUntil<S> extends AbstractStatefulSelector<S> {
        @Override
        protected final LazyList<CPSTupleElement<E>> recurse(LazyList<CPSTupleElement<E>> inputStream, S currentState) {
            if (inputStream.isEmpty()) {
                return LazyList.empty();
            }
            if (conditionToStop(currentState)) {
                return inputStream;
            }
            E element = inputStream.head().element();
            S computedState = accumulate(currentState, element);
            if (conditionToStop(computedState)) {
                return inputStream;
            }
            LazyList<CPSTupleElement<E>> rest = inputStream.tail();
            return LazyList.cons(CPSTupleElement.result(element), () -> recurse(rest, computedState));
        }
    }

    /** Pushes elements computed from the context ahead of the stream. */
    public class PushFromContext extends ContextReadingTransform {
        protected final Function<? super C, ? extends LazyList<E>> generator;

        public PushFromContext(Function<? super C, ? extends LazyList<E>> generator) {
            this.generator = Objects.requireNonNull(generator, "generator");
        }

        @Override
        public ChainedTransformRoot metaProcess(MetaProcessor metaProcessor) {
            return metaProcessSelf(metaProcessor);
        }

        @Override
        public LazyList<CPSTupleElement<E>> partialApply(LazyList<CPSTupleElement<E>> inputStream, C context) {
            LazyList<E> generated = generator.apply(context);
            return appendPositiveStream(generated.map(CPSTupleElement::result)).lazyAppendedAll(() -> inputStream);
        }
    }

    /**
     * The sort operator:
     * <ol>
     *   <li>tokenizes the stream into items using the tokenizer;</li>
     *   <li>sorts the items according to a key extracted by the keyExtractor.</li>
     * </ol>
     * Everything is done in memory.
     */
    public class SortOperator extends BinaryOperator {
        public SortOperator(Supplier<ChainedTransformRoot> tokenizer, Supplier<ChainedTransformRoot> keyExtractor) {
            super(tokenizer, keyExtractor);
        }

        public SortOperator(ChainedTransformRoot tokenizer, ChainedTransformRoot keyExtractor) {
            this(supplierOf(tokenizer), supplierOf(keyExtractor));
        }

        @Override
        public ChainedTransformRoot metaProcess(MetaProcessor metaProcessor) {
            return metaProcessor.processBinaryOperator(this, SortOperator::new, left, right);
        }

        @Override
        public CFilter<E, C> apply(Supplier<? extends CFilter<E, C>> success, Supplier<? extends CFilter<E, C>> failure) {
            return (inputStream, context) -> sortInternal(success, inputStream, context);
        }

        private LazyList<CPSTupleElement<E>> sortInternal(Supplier<? extends CFilter<E, C>> success,
                                                         LazyList<CPSTupleElement<E>> inputStream, C context) {
            ChainedTransformRoot tokenizer = leftRealized.get();
            ChainedTransformRoot keyExtractor = rightRealized.get();
            List<LazyList<CPSTupleElement<E>>> items = new ArrayList<>();
            LazyList<CPSTupleElement<E>> currentStream = inputStream;
            C currentContext = context;

            // Split the stream into items.
            LazyList<CPSTupleElement<E>> headPart;
            do {
                CFilterIdentityWithContext failureCF = new CFilterIdentityWithContext();
                CFilterIdentityWithContext successCF = new CFilterIdentityWithContext();
                LazyList<CPSTupleElement<E>> result = tokenizer.apply(successCF, failureCF).apply(currentStream, currentContext);
                LazyList.Span<CPSTupleElement<E>> span = result.span(CPSTupleElement::isResult);
                // The span is lazy: walk the results now so that the tokenizer's continuation
                // (successCF or failureCF) has been called before we inspect it.
                span.rest().isEmpty();
                if (failureCF.isApplied()) {
                    headPart = LazyList.empty();
                } else {
                    headPart = span.prefix();
                    currentStream = span.rest();
                    currentContext = successCF.currentContext();
                }
                if (!headPart.isEmpty()) {
                    items.add(headPart);
                }
            } while (!headPart.isEmpty());

            // Sort the items by key (an item with the same key as a previous one replaces it).
            TreeMap<String, LazyList<CPSTupleElement<E>>> sorted = new TreeMap<>();
            for (LazyList<CPSTupleElement<E>> item : items) {
                String key = keyExtractor.apply(new CFilterIdentity(), new CFilterIdentity())
                        .apply(turnToTail(item), context).mkString();
                sorted.put(key, item);
            }

            // Get all values then flatten them into a unique stream.
            LazyList<CPSTupleElement<E>> tailPart = currentStream;
            LazyList<LazyList<CPSTupleElement<E>>> values = LazyList.from(new ArrayList<>(sorted.values()));
            LazyList<CPSTupleElement<E>> resultStream = values.flatMap(Function.identity()).lazyAppendedAll(() -> tailPart);
            return success.get().apply(resultStream, context);
        }
    }
}
