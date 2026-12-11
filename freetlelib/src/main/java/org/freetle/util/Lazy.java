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

import java.util.Objects;
import java.util.function.Supplier;

/**
 * A memoized {@link Supplier}: the underlying supplier is called at most once, on the first {@link #get()}.
 * It plays the part of Scala's {@code lazy val}.
 *
 * @param <T> the type of the value.
 */
public final class Lazy<T> implements Supplier<T> {
    private Supplier<? extends T> supplier;
    private T value;
    private boolean computed;

    private Lazy(Supplier<? extends T> supplier) {
        this.supplier = Objects.requireNonNull(supplier, "supplier");
    }

    /** A lazy value computed by {@code supplier}. */
    public static <T> Lazy<T> of(Supplier<? extends T> supplier) {
        if (supplier instanceof Lazy<?>) {
            @SuppressWarnings("unchecked")
            Lazy<T> lazy = (Lazy<T>) supplier;
            return lazy;
        }
        return new Lazy<>(supplier);
    }

    /** An already computed value. */
    public static <T> Lazy<T> value(T value) {
        Lazy<T> lazy = new Lazy<>(() -> value);
        lazy.get();
        return lazy;
    }

    @Override
    public T get() {
        if (!computed) {
            Supplier<? extends T> current = supplier;
            if (current == null) {
                throw new IllegalStateException("Lazy value depends on itself");
            }
            supplier = null;
            try {
                value = current.get();
            } catch (RuntimeException | Error e) {
                supplier = current;
                throw e;
            }
            computed = true;
        }
        return value;
    }

    /** Whether the value has been computed already. */
    public boolean isComputed() {
        return computed;
    }
}
