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

/** Matches when one of two matchers does. */
public class OrMatcher implements XMLEventMatcher {
    private final XMLEventMatcher t1;
    private final XMLEventMatcher t2;

    public OrMatcher(XMLEventMatcher t1, XMLEventMatcher t2) {
        this.t1 = t1;
        this.t2 = t2;
    }

    @Override
    public boolean test(XMLEvent event) {
        return t1.test(event) || t2.test(event);
    }
}
