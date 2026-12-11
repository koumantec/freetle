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

import java.io.StringWriter;
import java.util.Map;

import org.freetle.util.LazyList;
import org.freetle.util.QName;
import org.freetle.util.XMLEvent;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

public class SortTest extends CPSXMLModel<SortTest.TstSortContext> {

    record TstSortContext(String name) {
        TstSortContext() {
            this("name");
        }
    }

    @Test
    public void testSort() {
        String a = "<orders><order id=\"2\"/><order id=\"1\"/><order id=\"3\"/></orders>";
        LazyList<CPSTupleElement<XMLEvent>> inStream = XMLResultStreamUtils.loadXMLResultStream(a);
        TakeAttributesToContext idTaker = new TakeAttributesToContext(new LocalPartEvStartMatcher("order")) {
            @Override
            public TstSortContext pushToContext(QName name, Map<QName, String> attributes,
                                                Map<String, String> namespaces, TstSortContext context) {
                return new TstSortContext(attributes.getOrDefault(QName.local("id"), ""));
            }
        };
        ChainedTransformRoot t = start("orders")
                .then(new SortOperator(start("order").then(end("order")),
                        idTaker.then(new DeepFilter()).andThen(drop).then(push(TstSortContext::name))))
                .then(end("orders"));
        LazyList<CPSTupleElement<XMLEvent>> result = t.apply(new CFilterIdentity(),
                /* Changing this to a FailsCFilter makes the thing go bust... Do something */ new CFilterIdentity())
                .apply(inStream, new TstSortContext());
        StringWriter writer = new StringWriter();
        assertFalse(result.isEmpty());
        XMLResultStreamUtils.serializeXMLResultStream(result, writer);
        assertEquals("<orders><order id=\"1\"/><order id=\"2\"/><order id=\"3\"/></orders>", writer.toString());
    }
}
