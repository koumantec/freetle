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

import java.util.function.Function;

/**
 * A value that is either a {@link Left} or a {@link Right}.
 *
 * @param <L> the type of the left value.
 * @param <R> the type of the right value.
 */
public sealed interface Either<L, R> extends java.io.Serializable permits Either.Left, Either.Right {

    /** Builds a left value. */
    static <L, R> Either<L, R> left(L value) {
        return new Left<>(value);
    }

    /** Builds a right value. */
    static <L, R> Either<L, R> right(R value) {
        return new Right<>(value);
    }

    /** Whether this is a {@link Left}. */
    default boolean isLeft() {
        return this instanceof Left<L, R>;
    }

    /** Whether this is a {@link Right}. */
    default boolean isRight() {
        return this instanceof Right<L, R>;
    }

    /** Applies {@code ifLeft} or {@code ifRight} depending on the side. */
    default <T> T fold(Function<? super L, ? extends T> ifLeft, Function<? super R, ? extends T> ifRight) {
        return switch (this) {
            case Left<L, R>(L value) -> ifLeft.apply(value);
            case Right<L, R>(R value) -> ifRight.apply(value);
        };
    }

    /** The left side of an {@link Either}. */
    record Left<L, R>(L value) implements Either<L, R> {
        @Override
        public String toString() {
            return "Left(" + value + ")";
        }
    }

    /** The right side of an {@link Either}. */
    record Right<L, R>(R value) implements Either<L, R> {
        @Override
        public String toString() {
            return "Right(" + value + ")";
        }
    }
}
