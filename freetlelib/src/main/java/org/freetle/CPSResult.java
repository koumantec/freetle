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

/**
 * What a {@link CPSModel.TransformBase} returns: the resulting stream and the resulting context.
 *
 * @param stream  the resulting stream.
 * @param context the resulting context.
 * @param <E> the type of the elements.
 * @param <C> the type of the context.
 */
public record CPSResult<E, C>(LazyList<CPSTupleElement<E>> stream, C context) {
}
