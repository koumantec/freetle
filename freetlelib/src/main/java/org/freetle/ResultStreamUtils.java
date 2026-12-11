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
import java.io.InputStreamReader;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.nio.charset.Charset;
import java.util.Iterator;

import javax.xml.stream.XMLOutputFactory;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamWriter;

import org.freetle.util.Either;
import org.freetle.util.LazyList;
import org.freetle.util.XMLEvent;
import org.freetle.util.XMLEventStream;

/**
 * Builds, saves and loads the streams of a {@link CPSTranslateModel}.
 */
public final class ResultStreamUtils {

    private ResultStreamUtils() {
    }

    /** Converts an iterator of chars to a negative (tail only) stream. */
    public static LazyList<CPSTupleElement<Either<Character, XMLEvent>>> convertCharToCPSStream(Iterator<Character> input) {
        return LazyList.<Character>fromIterator(input).map(c -> CPSTupleElement.tail(CPSTranslateModel.convert(c)));
    }

    /** Converts a string to a negative (tail only) stream. */
    public static LazyList<CPSTupleElement<Either<Character, XMLEvent>>> convertCharToCPSStream(CharSequence input) {
        return convertCharToCPSStream(LazyList.fromChars(input).iterator());
    }

    /** Loads a stream from an InputStream (decoded with the default charset). */
    public static LazyList<CPSTupleElement<Either<Character, XMLEvent>>> loadXMLResultStream(InputStream inputStream) {
        return loadXMLResultStream(new InputStreamReader(inputStream, Charset.defaultCharset()));
    }

    /** Loads a stream from a Reader. */
    public static LazyList<CPSTupleElement<Either<Character, XMLEvent>>> loadXMLResultStream(Reader reader) {
        return convertCharToCPSStream(new Iterator<>() {
            private int next = -2;

            private int peek() {
                if (next == -2) {
                    try {
                        next = reader.read();
                    } catch (IOException e) {
                        throw new UncheckedIOException(e);
                    }
                }
                return next;
            }

            @Override
            public boolean hasNext() {
                return peek() >= 0;
            }

            @Override
            public Character next() {
                if (!hasNext()) {
                    throw new java.util.NoSuchElementException();
                }
                char c = (char) next;
                next = -2;
                return c;
            }
        });
    }

    /** Loads a stream from a String. */
    public static LazyList<CPSTupleElement<Either<Character, XMLEvent>>> loadXMLResultStream(String charStream) {
        return loadXMLResultStream(new ByteArrayInputStream(charStream.getBytes(Charset.defaultCharset())));
    }

    /** Loads a stream from a lazy list of chars. */
    public static LazyList<CPSTupleElement<Either<Character, XMLEvent>>> loadXMLResultStream(LazyList<Character> charStream) {
        return convertCharToCPSStream(charStream.iterator());
    }

    /** Serializes the XML events of a stream into XML. */
    public static void serializeXMLResultStream(LazyList<CPSTupleElement<Either<Character, XMLEvent>>> evStream, Writer writer) {
        try {
            XMLStreamWriter xmlStreamWriter = XMLOutputFactory.newInstance().createXMLStreamWriter(writer);
            serializeXMLResultStreamToXMLStreamWriter(evStream, xmlStreamWriter);
            xmlStreamWriter.close();
        } catch (XMLStreamException e) {
            throw new XMLEventStream.XMLStreamRuntimeException(e);
        }
    }

    /** Serializes the XML events of a stream to an XMLStreamWriter. Characters are ignored. */
    public static void serializeXMLResultStreamToXMLStreamWriter(
            LazyList<CPSTupleElement<Either<Character, XMLEvent>>> evStream, XMLStreamWriter writer) throws XMLStreamException {
        LazyList<CPSTupleElement<Either<Character, XMLEvent>>> current = evStream;
        evStream = null; // Do not retain the stream while it is consumed.
        for (; !current.isEmpty(); current = current.tail()) {
            CPSTupleElement<Either<Character, XMLEvent>> item = current.head();
            if (!item.isResult()) {
                throw new ParsingFailure(XMLResultStreamUtils.CANNOTPARSE);
            }
            if (item.element() instanceof Either.Right<Character, XMLEvent>(XMLEvent x)) {
                x.appendTo(writer);
            }
        }
    }

    /** Deserializes a stream of serialized/binary XMLEvents, up to a null. */
    public static LazyList<CPSTupleElement<Either<Character, XMLEvent>>> rehydrate(ObjectInputStream inputStream) {
        return LazyList.defer(() -> {
            Object read;
            try {
                read = inputStream.readObject();
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            } catch (ClassNotFoundException e) {
                throw new IllegalStateException(e);
            }
            if (read == null) {
                return LazyList.empty();
            }
            return LazyList.cons(CPSTupleElement.tail(CPSTranslateModel.convert((XMLEvent) read)), rehydrate(inputStream));
        });
    }

    /** Serializes the XML events of a stream as binary XMLEvents. */
    public static void dehydrate(LazyList<CPSTupleElement<Either<Character, XMLEvent>>> evStream, ObjectOutputStream dataOut)
            throws IOException {
        for (CPSTupleElement<Either<Character, XMLEvent>> item : evStream) {
            if (item.element() instanceof Either.Right<Character, XMLEvent>(XMLEvent x)) {
                dataOut.writeObject(x);
            }
        }
    }
}
