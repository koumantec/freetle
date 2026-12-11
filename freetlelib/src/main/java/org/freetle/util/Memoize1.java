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

import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;

/**
 * Memoizes a one parameter function.
 *
 * @param <T> the type of the parameter.
 * @param <R> the type of the result.
 */
public class Memoize1<T, R> implements Function<T, R> {
    private final Function<? super T, ? extends R> f;
    private final Map<T, R> values = new HashMap<>();

    public Memoize1(Function<? super T, ? extends R> f) {
        this.f = f;
    }

    public static <T, R> Memoize1<T, R> of(Function<? super T, ? extends R> f) {
        return new Memoize1<>(f);
    }

    @Override
    public R apply(T x) {
        if (values.containsKey(x)) {
            return values.get(x);
        }
        R y = f.apply(x);
        values.put(x, y);
        return y;
    }
}
