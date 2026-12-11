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

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * An immutable, lazily evaluated and memoized linked list.
 *
 * <p>This is the stream type the whole CPS engine is built upon. Each cell is evaluated at most once,
 * when it is first inspected ({@link #isEmpty()}, {@link #head()} or {@link #tail()}), and the result is
 * kept. Cells that are no longer referenced can be garbage collected, so a list can be streamed in
 * bounded memory as long as nobody keeps a reference to its first cell.</p>
 *
 * <p>Evaluation of chains of deferred lists ({@link #defer(Supplier)} returning another deferred list)
 * is done in a loop, so it does not consume stack. Every derived list ({@link #map(Function)},
 * {@link #filter(Predicate)}, {@link #lazyAppendedAll(Supplier)}...) adds a constant number of stack
 * frames when one of its cells is evaluated, never a number that grows with the length of the list.</p>
 *
 * @param <T> the type of the elements.
 */
public final class LazyList<T> implements Iterable<T> {

    private static final int UNEVALUATED = 0;
    private static final int EMPTY = 1;
    private static final int CONS = 2;

    private static final LazyList<Object> EMPTY_LIST = new LazyList<>(EMPTY, null, null, null);

    private int state;
    private Supplier<? extends LazyList<T>> pending;
    private T head;
    private LazyList<T> tail;

    private LazyList(int state, T head, LazyList<T> tail, Supplier<? extends LazyList<T>> pending) {
        this.state = state;
        this.head = head;
        this.tail = tail;
        this.pending = pending;
    }

    // ------------------------------------------------------------------ factories

    /** The empty list. */
    @SuppressWarnings("unchecked")
    public static <T> LazyList<T> empty() {
        return (LazyList<T>) EMPTY_LIST;
    }

    /** A list whose first element is {@code head} and whose rest is {@code tail}. */
    public static <T> LazyList<T> cons(T head, LazyList<T> tail) {
        return new LazyList<>(CONS, head, Objects.requireNonNull(tail, "tail"), null);
    }

    /** A list whose first element is {@code head} and whose rest is computed (once) when first needed. */
    public static <T> LazyList<T> cons(T head, Supplier<? extends LazyList<T>> tail) {
        return new LazyList<>(CONS, head, defer(tail), null);
    }

    /** A list computed (once) when first inspected. */
    public static <T> LazyList<T> defer(Supplier<? extends LazyList<T>> supplier) {
        return new LazyList<>(UNEVALUATED, null, null, Objects.requireNonNull(supplier, "supplier"));
    }

    /** A list of the given elements. */
    @SafeVarargs
    public static <T> LazyList<T> of(T... elements) {
        LazyList<T> result = empty();
        for (int i = elements.length - 1; i >= 0; i--) {
            result = cons(elements[i], result);
        }
        return result;
    }

    /** A list of the elements of {@code iterable}, in order. */
    public static <T> LazyList<T> from(Iterable<? extends T> iterable) {
        if (iterable instanceof LazyList<?>) {
            @SuppressWarnings("unchecked")
            LazyList<T> list = (LazyList<T>) iterable;
            return list;
        }
        return fromIterator(iterable.iterator());
    }

    /** A list that pulls its elements lazily from {@code iterator}. The iterator must not be used elsewhere. */
    public static <T> LazyList<T> fromIterator(Iterator<? extends T> iterator) {
        return defer(() -> iterator.hasNext() ? cons(iterator.next(), fromIterator(iterator)) : empty());
    }

    /** The characters of {@code chars}. */
    public static LazyList<Character> fromChars(CharSequence chars) {
        return fromChars(chars, 0);
    }

    private static LazyList<Character> fromChars(CharSequence chars, int index) {
        return defer(() -> index < chars.length() ? cons(chars.charAt(index), fromChars(chars, index + 1)) : empty());
    }

    /** An infinite list of {@code element}. */
    public static <T> LazyList<T> continually(T element) {
        return defer(() -> cons(element, continually(element)));
    }

    /** An infinite list whose elements are produced by {@code generator}. */
    public static <T> LazyList<T> generate(Supplier<? extends T> generator) {
        return defer(() -> cons(generator.get(), generate(generator)));
    }

    /** Lazily concatenates the given lists. */
    @SafeVarargs
    public static <T> LazyList<T> concat(LazyList<T>... lists) {
        return concat(java.util.Arrays.asList(lists), 0);
    }

    private static <T> LazyList<T> concat(List<LazyList<T>> lists, int index) {
        if (index >= lists.size()) {
            return empty();
        }
        return lists.get(index).lazyAppendedAll(() -> concat(lists, index + 1));
    }

    // ------------------------------------------------------------------ evaluation

    private void evaluate() {
        if (state != UNEVALUATED) {
            return;
        }
        final LazyList<T> first = runPending(this);
        LazyList<T> next = first;
        if (next.state == UNEVALUATED) {
            // Slow path: a deferred list that returned another deferred list. Resolve the chain in a loop,
            // and remember every intermediate list so that all of them end up evaluated.
            List<LazyList<T>> chain = new ArrayList<>(4);
            try {
                while (next.state == UNEVALUATED) {
                    LazyList<T> node = next;
                    next = runPending(node);
                    chain.add(node);
                }
            } catch (RuntimeException | Error e) {
                // Keep every list re-evaluable: each one now defers to the list its supplier returned.
                this.pending = () -> first;
                for (int i = 0; i < chain.size(); i++) {
                    LazyList<T> target = (i + 1 < chain.size()) ? chain.get(i + 1) : next;
                    chain.get(i).pending = () -> target;
                }
                throw e;
            }
            for (LazyList<T> node : chain) {
                node.copyStateFrom(next);
            }
        }
        copyStateFrom(next);
    }

    private static <T> LazyList<T> runPending(LazyList<T> list) {
        Supplier<? extends LazyList<T>> supplier = list.pending;
        if (supplier == null) {
            throw new IllegalStateException("self-referential LazyList or a derivation thereof");
        }
        list.pending = null;
        LazyList<T> next;
        try {
            next = supplier.get();
        } catch (RuntimeException | Error e) {
            list.pending = supplier;
            throw e;
        }
        return Objects.requireNonNull(next, "a LazyList supplier returned null");
    }

    private void copyStateFrom(LazyList<T> other) {
        this.head = other.head;
        this.tail = other.tail;
        this.state = other.state;
        this.pending = null;
    }

    /** Whether this list has no element. Evaluates the first cell. */
    public boolean isEmpty() {
        evaluate();
        return state == EMPTY;
    }

    /** Whether this list has at least one element. Evaluates the first cell. */
    public boolean nonEmpty() {
        return !isEmpty();
    }

    /** The first element. */
    public T head() {
        if (isEmpty()) {
            throw new NoSuchElementException("head of empty LazyList");
        }
        return head;
    }

    /** Everything but the first element. */
    public LazyList<T> tail() {
        if (isEmpty()) {
            throw new UnsupportedOperationException("tail of empty LazyList");
        }
        return tail;
    }

    /** Whether the first cell has already been evaluated. */
    public boolean isEvaluated() {
        return state != UNEVALUATED;
    }

    /** Evaluates the whole list (which must be finite) and returns it. */
    public LazyList<T> force() {
        LazyList<T> current = this;
        while (!current.isEmpty()) {
            current = current.tail;
        }
        return this;
    }

    // ------------------------------------------------------------------ lazy transformations

    /** Applies {@code f} to each element, lazily. */
    public <R> LazyList<R> map(Function<? super T, ? extends R> f) {
        LazyList<T> self = this;
        return defer(() -> self.isEmpty() ? empty() : cons(f.apply(self.head), () -> self.tail.map(f)));
    }

    /** Keeps the elements that satisfy {@code p}, lazily. */
    public LazyList<T> filter(Predicate<? super T> p) {
        LazyList<T> self = this;
        return defer(() -> {
            LazyList<T> current = self;
            while (!current.isEmpty() && !p.test(current.head)) {
                current = current.tail;
            }
            if (current.isEmpty()) {
                return empty();
            }
            LazyList<T> found = current;
            return cons(found.head, () -> found.tail.filter(p));
        });
    }

    /** Removes the elements that satisfy {@code p}, lazily. */
    public LazyList<T> filterNot(Predicate<? super T> p) {
        return filter(p.negate());
    }

    /** Maps each element to a list and concatenates the results, lazily. */
    public <R> LazyList<R> flatMap(Function<? super T, ? extends LazyList<R>> f) {
        LazyList<T> self = this;
        return defer(() -> {
            LazyList<T> current = self;
            while (!current.isEmpty()) {
                LazyList<R> inner = f.apply(current.head);
                if (!inner.isEmpty()) {
                    LazyList<T> rest = current.tail;
                    return inner.lazyAppendedAll(() -> rest.flatMap(f));
                }
                current = current.tail;
            }
            return empty();
        });
    }

    /** The longest prefix whose elements satisfy {@code p}, lazily. */
    public LazyList<T> takeWhile(Predicate<? super T> p) {
        LazyList<T> self = this;
        return defer(() -> (self.isEmpty() || !p.test(self.head))
                ? empty()
                : cons(self.head, () -> self.tail.takeWhile(p)));
    }

    /** What remains after the longest prefix whose elements satisfy {@code p}, lazily. */
    public LazyList<T> dropWhile(Predicate<? super T> p) {
        LazyList<T> self = this;
        return defer(() -> {
            LazyList<T> current = self;
            while (!current.isEmpty() && p.test(current.head)) {
                current = current.tail;
            }
            return current;
        });
    }

    /** The result of {@link #takeWhile(Predicate)} and {@link #dropWhile(Predicate)}, both lazy. */
    public Span<T> span(Predicate<? super T> p) {
        return new Span<>(takeWhile(p), dropWhile(p));
    }

    /** The first {@code n} elements, lazily. Does not evaluate the element after them. */
    public LazyList<T> take(long n) {
        if (n <= 0) {
            return empty();
        }
        LazyList<T> self = this;
        return defer(() -> self.isEmpty() ? empty() : cons(self.head, () -> self.tail.take(n - 1)));
    }

    /** Everything after the first {@code n} elements, lazily. */
    public LazyList<T> drop(long n) {
        LazyList<T> self = this;
        return defer(() -> {
            LazyList<T> current = self;
            long remaining = n;
            while (remaining > 0 && !current.isEmpty()) {
                current = current.tail;
                remaining--;
            }
            return current;
        });
    }

    /** This list followed by {@code suffix}, which is computed (once) only when needed. */
    public LazyList<T> lazyAppendedAll(Supplier<? extends LazyList<T>> suffix) {
        LazyList<T> self = this;
        return defer(() -> self.isEmpty() ? suffix.get() : cons(self.head, () -> self.tail.lazyAppendedAll(suffix)));
    }

    /** This list followed by {@code suffix}. */
    public LazyList<T> appendedAll(LazyList<T> suffix) {
        return lazyAppendedAll(() -> suffix);
    }

    /** {@code element} followed by this list. */
    public LazyList<T> prepended(T element) {
        return cons(element, this);
    }

    /** Pairs each element with its index, lazily. */
    public LazyList<Indexed<T>> zipWithIndex() {
        return zipWithIndex(0);
    }

    private LazyList<Indexed<T>> zipWithIndex(long index) {
        LazyList<T> self = this;
        return defer(() -> self.isEmpty()
                ? empty()
                : cons(new Indexed<>(self.head, index), () -> self.tail.zipWithIndex(index + 1)));
    }

    // ------------------------------------------------------------------ strict operations

    /** Calls {@code action} on each element, in order. */
    @Override
    public void forEach(Consumer<? super T> action) {
        for (LazyList<T> current = this; !current.isEmpty(); current = current.tail) {
            action.accept(current.head);
        }
    }

    /** Whether some element satisfies {@code p}. Stops at the first one. */
    public boolean exists(Predicate<? super T> p) {
        for (LazyList<T> current = this; !current.isEmpty(); current = current.tail) {
            if (p.test(current.head)) {
                return true;
            }
        }
        return false;
    }

    /** Whether every element satisfies {@code p}. */
    public boolean forAll(Predicate<? super T> p) {
        return !exists(p.negate());
    }

    /** Folds the elements from the left. */
    public <R> R foldLeft(R initial, BiFunction<? super R, ? super T, ? extends R> f) {
        R accumulator = initial;
        for (LazyList<T> current = this; !current.isEmpty(); current = current.tail) {
            accumulator = f.apply(accumulator, current.head);
        }
        return accumulator;
    }

    /** The number of elements. Evaluates the whole list. */
    public int length() {
        int length = 0;
        for (LazyList<T> current = this; !current.isEmpty(); current = current.tail) {
            length++;
        }
        return length;
    }

    /** Same as {@link #length()}. */
    public int size() {
        return length();
    }

    /** The elements, in a new {@link ArrayList}. */
    public List<T> toList() {
        List<T> result = new ArrayList<>();
        forEach(result::add);
        return result;
    }

    /** The concatenation of the string representations of the elements. */
    public String mkString() {
        return mkString("");
    }

    /** The string representations of the elements, separated by {@code separator}. */
    public String mkString(String separator) {
        StringBuilder sb = new StringBuilder();
        boolean first = true;
        for (LazyList<T> current = this; !current.isEmpty(); current = current.tail) {
            if (!first) {
                sb.append(separator);
            }
            sb.append(current.head);
            first = false;
        }
        return sb.toString();
    }

    @Override
    public Iterator<T> iterator() {
        return new Iterator<>() {
            private LazyList<T> current = LazyList.this;

            @Override
            public boolean hasNext() {
                return !current.isEmpty();
            }

            @Override
            public T next() {
                if (current.isEmpty()) {
                    throw new NoSuchElementException();
                }
                T value = current.head;
                current = current.tail;
                return value;
            }
        };
    }

    // ------------------------------------------------------------------ Object

    /** Element-wise equality. Evaluates both lists (which must be finite). */
    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof LazyList<?> that)) {
            return false;
        }
        LazyList<?> left = this;
        LazyList<?> right = that;
        while (true) {
            if (left == right) {
                return true;
            }
            boolean leftEmpty = left.isEmpty();
            boolean rightEmpty = right.isEmpty();
            if (leftEmpty || rightEmpty) {
                return leftEmpty == rightEmpty;
            }
            if (!Objects.equals(left.head, right.head)) {
                return false;
            }
            left = left.tail;
            right = right.tail;
        }
    }

    @Override
    public int hashCode() {
        int hash = 1;
        for (LazyList<T> current = this; !current.isEmpty(); current = current.tail) {
            hash = 31 * hash + Objects.hashCode(current.head);
        }
        return hash;
    }

    /** Shows the elements evaluated so far, without evaluating anything. */
    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder("LazyList(");
        LazyList<T> current = this;
        boolean first = true;
        while (true) {
            if (current.state == UNEVALUATED) {
                if (!first) {
                    sb.append(", ");
                }
                sb.append("<not computed>");
                break;
            }
            if (current.state == EMPTY) {
                break;
            }
            if (!first) {
                sb.append(", ");
            }
            sb.append(current.head);
            first = false;
            current = current.tail;
        }
        return sb.append(')').toString();
    }

    /** The two halves of a {@link #span(Predicate)}. */
    public record Span<T>(LazyList<T> prefix, LazyList<T> rest) {
    }

    /** An element and its index, as returned by {@link #zipWithIndex()}. */
    public record Indexed<T>(T value, long index) {
    }
}
