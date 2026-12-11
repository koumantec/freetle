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

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;

import org.freetle.CPSTupleElement;
import org.freetle.XMLResultStreamUtils;
import org.freetle.XMLTestSupport;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * Testing what is specific to XMLEvents and related functions.
 */
public class XMLEventTest extends XMLTestSupport<XMLEventTest.XMLEventTestContext> {

    record XMLEventTestContext(int a) {
    }

    @Test
    public void testXMLStreamEvent() {
        try {
            new XMLEventStream(new ByteArrayInputStream("hello".getBytes()), "file://./hello.xsd");
        } catch (RuntimeException e) {
            // It is ok.
        }
    }

    @Test
    public void testLocationAndOffset() {
        LazyList<CPSTupleElement<XMLEvent>> evStream = mloadStreamFromResource("/org/freetle/input2.xml");

        evStream.forEach(x -> assertNotNull(x.element().getLocation()));

        int last = evStream.foldLeft(0, (i, x) -> {
            assertTrue(i <= x.element().getLocation().getCharacterOffset());
            return x.element().getLocation().getCharacterOffset();
        });
        assertTrue(last > 0);
    }

    @Test
    public void testSerialize() {
        LazyList<CPSTupleElement<XMLEvent>> evStream = loadStreamFromResource.apply("/org/freetle/input.xml");
        assertEquals("""
                <input xmlns="http://freetle.sf.net">
                    <message pid="hello">
                        <value>10010</value>
                    </message>
                    <message>
                        <value>10010</value>
                    </message>
                </input>""", serialize(evStream.map(CPSTupleElement::asResult)));
    }

    @Test
    public void testExternalizable() throws IOException {
        LazyList<CPSTupleElement<XMLEvent>> evStream = loadStreamFromResource.apply("/org/freetle/input.xml");
        ByteArrayOutputStream baout = new ByteArrayOutputStream();
        ObjectOutputStream dataOut = new ObjectOutputStream(baout);
        XMLResultStreamUtils.dehydrate(evStream, dataOut);
        dataOut.writeObject(null);
        dataOut.flush();
        assertTrue(baout.size() > 0);
        ObjectInputStream dataIn = new ObjectInputStream(new ByteArrayInputStream(baout.toByteArray()));
        LazyList<CPSTupleElement<XMLEvent>> result = XMLResultStreamUtils.rehydrate(dataIn);
        assertEquals(evStream.size(), result.size());
        assertEquals(evStream, result);
    }
}
