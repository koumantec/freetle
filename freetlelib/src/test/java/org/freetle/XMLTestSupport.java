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

import java.io.InputStream;
import java.io.StringWriter;

import org.freetle.util.EvComment;
import org.freetle.util.EvElemEnd;
import org.freetle.util.EvElemStart;
import org.freetle.util.LazyList;
import org.freetle.util.Memoize1;
import org.freetle.util.QName;
import org.freetle.util.XMLEvent;

/**
 * Base class of the XML tests: various methods to load data from files.
 *
 * @param <C> the type of the context.
 */
public abstract class XMLTestSupport<C> extends CPSXMLModel<C> {
    public static final String PREFIX = "p";
    public static final String NAMESPACE = "http://freetle.sf.net/";

    protected final CFilterIdentity filterIdentity = new CFilterIdentity();

    public LazyList<CPSTupleElement<XMLEvent>> mloadStreamFromResource(String resourceName) {
        InputStream src = getClass().getResourceAsStream(resourceName);
        return XMLResultStreamUtils.loadXMLResultStream(src);
    }

    protected final Memoize1<String, LazyList<CPSTupleElement<XMLEvent>>> loadStreamFromResource =
            new Memoize1<>(this::mloadStreamFromResource);

    /** Serializes (not very efficient). */
    public String serialize(LazyList<CPSTupleElement<XMLEvent>> x) {
        StringWriter sb = new StringWriter();
        XMLResultStreamUtils.serializeXMLResultStream(x, sb);
        return sb.toString();
    }

    /** Shows each item prefixed by R (result) or T (tail). */
    public String serializeWithResult(LazyList<CPSTupleElement<XMLEvent>> x) {
        StringBuilder sb = new StringBuilder();
        for (CPSTupleElement<XMLEvent> y : x) {
            sb.append(y.isResult() ? 'R' : 'T');
            sb.append(y.element() == null ? new EvComment("EvEmptyPositive") : y.element());
        }
        return sb.toString();
    }

    public final EvElemStart createStartElem(String s) {
        return new EvElemStart(new QName(NAMESPACE, s, PREFIX), null);
    }

    public final EvElemEnd createEndElem(String s) {
        return new EvElemEnd(new QName(NAMESPACE, s, PREFIX));
    }
}
