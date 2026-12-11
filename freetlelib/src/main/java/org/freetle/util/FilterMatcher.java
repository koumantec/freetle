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

/**
 * Matches the events of a given type that satisfy a condition.
 *
 * @param <T> the type of event.
 */
public abstract class FilterMatcher<T extends XMLEvent> implements XMLEventMatcher {
    private final Class<T> eventType;

    protected FilterMatcher(Class<T> eventType) {
        this.eventType = Objects.requireNonNull(eventType, "eventType");
    }

    /** Whether {@code event}, which has the right type, matches. */
    public abstract boolean matches(T event);

    @Override
    public final boolean test(XMLEvent event) {
        return eventType.isInstance(event) && matches(eventType.cast(event));
    }
}
