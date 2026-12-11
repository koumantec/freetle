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

import java.util.function.Predicate;

/**
 * A predicate over XML events. The matchers of this package are its implementations.
 */
@FunctionalInterface
public interface XMLEventMatcher extends Predicate<XMLEvent> {

    /** A matcher that matches when this one or {@code other} does. */
    default XMLEventMatcher orElse(XMLEventMatcher other) {
        return new OrMatcher(this, other);
    }

    /** A matcher that matches when both this one and {@code other} do. */
    default XMLEventMatcher andAlso(XMLEventMatcher other) {
        return new AndMatcher(this, other);
    }
}
