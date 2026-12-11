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

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.nio.charset.Charset;
import java.util.Iterator;
import java.util.function.Supplier;

import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamWriter;

import org.freetle.util.EvComment;
import org.freetle.util.LazyList;
import org.freetle.util.XMLEvent;
import org.freetle.util.XMLEventStream;

import com.ctc.wstx.stax.WstxOutputFactory;

/**
 * Builds, saves and loads streams of XML events.
 */
public final class XMLResultStreamUtils {

    /** The message of the failure raised when the input was not wholly parsed. */
    public static final String CANNOTPARSE = "Could not parse the whole input.";

    private XMLResultStreamUtils() {
    }

    /** Converts an iterator of XMLEvent to a negative (tail only) stream. */
    public static LazyList<CPSTupleElement<XMLEvent>> convertToCPSStream(Iterator<? extends XMLEvent> input) {
        return LazyList.<XMLEvent>fromIterator(input).map(CPSTupleElement::tail);
    }

    /** Loads a stream from an InputStream. */
    public static LazyList<CPSTupleElement<XMLEvent>> loadXMLResultStream(InputStream inputStream) {
        return loadXMLResultStream(inputStream, null);
    }

    /** Loads a stream from an InputStream, validated against the XML schema at {@code xsdURL} if it is not null. */
    public static LazyList<CPSTupleElement<XMLEvent>> loadXMLResultStream(InputStream inputStream, String xsdURL) {
        return convertToCPSStream(new XMLEventStream(inputStream, xsdURL));
    }

    /** Loads a stream from a String. */
    public static LazyList<CPSTupleElement<XMLEvent>> loadXMLResultStream(String xmlString) {
        return loadXMLResultStream(new ByteArrayInputStream(xmlString.getBytes(Charset.defaultCharset())));
    }

    /** Loads a stream from a lazy list of characters. */
    public static LazyList<CPSTupleElement<XMLEvent>> loadXMLResultStream(LazyList<Character> charStream) {
        return convertToCPSStream(new XMLEventStream(charStream));
    }

    /**
     * Serializes a stream into XML. The stream must only hold results.
     * The stream is not retained: it can be garbage collected while it is written, as long as the caller does
     * not keep a reference to it (use {@link #serializeXMLResultStream(Supplier, Writer)} for that).
     */
    public static void serializeXMLResultStream(LazyList<CPSTupleElement<XMLEvent>> evStream, Writer writer) {
        serializeXMLResultStream(new Holder(evStream), writer);
    }

    /** Serializes the stream computed by {@code evStream} into XML. The stream must only hold results. */
    public static void serializeXMLResultStream(Supplier<LazyList<CPSTupleElement<XMLEvent>>> evStream, Writer writer) {
        WstxOutputFactory outputFactory = new WstxOutputFactory();
        outputFactory.configureForSpeed();
        try {
            XMLStreamWriter xmlStreamWriter = outputFactory.createXMLStreamWriter(writer);
            serializeXMLResultStreamToXMLStreamWriter(evStream, xmlStreamWriter);
            xmlStreamWriter.close();
        } catch (XMLStreamException e) {
            throw new XMLEventStream.XMLStreamRuntimeException(e);
        }
    }

    /** Serializes a stream to an XMLStreamWriter. The stream must only hold results. */
    public static void serializeXMLResultStreamToXMLStreamWriter(LazyList<CPSTupleElement<XMLEvent>> evStream,
                                                                 XMLStreamWriter writer) throws XMLStreamException {
        serializeXMLResultStreamToXMLStreamWriter(new Holder(evStream), writer);
    }

    /** Serializes the stream computed by {@code evStream} to an XMLStreamWriter. */
    public static void serializeXMLResultStreamToXMLStreamWriter(Supplier<LazyList<CPSTupleElement<XMLEvent>>> evStream,
                                                                 XMLStreamWriter writer) throws XMLStreamException {
        for (LazyList<CPSTupleElement<XMLEvent>> current = evStream.get(); !current.isEmpty(); current = current.tail()) {
            CPSTupleElement<XMLEvent> item = current.head();
            XMLEvent xmlEvent = item.element();
            if (item.isResult()) {
                if (xmlEvent != null) {
                    xmlEvent.appendTo(writer);
                } else {
                    new EvComment("EmptyPositive").appendTo(writer);
                }
            } else if (xmlEvent != null && xmlEvent.getLocation() != null) {
                throw new ParsingFailure(CANNOTPARSE + " [" + xmlEvent.getLocation().getColumnNumber()
                        + ":" + xmlEvent.getLocation().getLineNumber()
                        + "/" + xmlEvent.getLocation().getCharacterOffset() + "]");
            } else {
                throw new ParsingFailure(CANNOTPARSE);
            }
        }
    }

    /** Deserializes a stream of serialized/binary XMLEvents, up to a null. */
    public static LazyList<CPSTupleElement<XMLEvent>> rehydrate(ObjectInputStream objectInputStream) {
        return LazyList.defer(() -> {
            Object read;
            try {
                read = objectInputStream.readObject();
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            } catch (ClassNotFoundException e) {
                throw new IllegalStateException(e);
            }
            if (read == null) {
                return LazyList.empty();
            }
            return LazyList.cons(CPSTupleElement.tail((XMLEvent) read), rehydrate(objectInputStream));
        });
    }

    /** Serializes a stream as binary XMLEvents. */
    public static void dehydrate(LazyList<CPSTupleElement<XMLEvent>> evStream, ObjectOutputStream dataOut) throws IOException {
        for (LazyList<CPSTupleElement<XMLEvent>> current = evStream; !current.isEmpty(); current = current.tail()) {
            dataOut.writeObject(current.head().element());
        }
    }

    /** Hands over a stream once, then forgets it, so that it is not retained while it is consumed. */
    static final class Holder implements Supplier<LazyList<CPSTupleElement<XMLEvent>>> {
        private LazyList<CPSTupleElement<XMLEvent>> stream;

        Holder(LazyList<CPSTupleElement<XMLEvent>> stream) {
            this.stream = stream;
        }

        @Override
        public LazyList<CPSTupleElement<XMLEvent>> get() {
            LazyList<CPSTupleElement<XMLEvent>> result = stream;
            stream = null;
            return result;
        }
    }
}
