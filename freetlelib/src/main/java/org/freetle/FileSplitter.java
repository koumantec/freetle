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

import java.io.IOException;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.util.function.BiFunction;

import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamWriter;

import org.freetle.util.LazyList;
import org.freetle.util.XMLEvent;
import org.freetle.util.XMLEventStream;

import com.ctc.wstx.stax.WstxOutputFactory;

import static org.freetle.CPSStreamHelperMethods.turnToTail;

/**
 * Cuts a single stream into multiple files.
 * It repeatedly matches {@link #fileMatcher()} and writes each chunk thus matched into a writer created by
 * {@code writerConstructor}.
 *
 * @param <C> the type of the context.
 */
public class FileSplitter<C> extends CPSXMLModel<C> {

    /** Matches a {@code <File>} element and keeps its content only. */
    public ChainedTransformRoot fileMatcher() {
        return takeSpace.zeroOrMore().then(start("File")).andThen(drop)
                .then(new DeepFilterUntil())
                .then(end("File").andThen(drop));
    }

    /**
     * Serializes each chunk of the stream into a writer.
     *
     * @param evStream          the stream to split.
     * @param writerConstructor given the index of the chunk and the previous writer (null at first),
     *                          returns the writer of the chunk.
     * @param context           the context.
     */
    public final void serializeXMLResultStream(LazyList<CPSTupleElement<XMLEvent>> evStream,
                                               BiFunction<Integer, Writer, Writer> writerConstructor,
                                               C context) {
        serializeXMLResultStream(evStream, writerConstructor, 0, null, context);
    }

    /**
     * Serializes each chunk of the stream into a writer.
     *
     * @param evStream          the stream to split.
     * @param writerConstructor given the index of the chunk and the previous writer, returns the writer of the chunk.
     * @param occurrence        the index of the first chunk.
     * @param writerInput       the writer passed with the first chunk.
     * @param context           the context.
     */
    public final void serializeXMLResultStream(LazyList<CPSTupleElement<XMLEvent>> evStream,
                                               BiFunction<Integer, Writer, Writer> writerConstructor,
                                               int occurrence,
                                               Writer writerInput,
                                               C context) {
        // TODO in the event of an exception the current writer is not closed.
        CFilter<XMLEvent, C> transformation = fileMatcher().apply(new CFilterIdentity(), new CFilterIdentity());
        LazyList<CPSTupleElement<XMLEvent>> currentStream = evStream;
        evStream = null; // Do not retain the stream while it is consumed.
        int index = occurrence;
        boolean carryOnWhileLoop = true;
        Writer outWriter = writerInput;

        while (carryOnWhileLoop) {
            currentStream = transformation.apply(turnToTail(currentStream), context);

            boolean read = false;
            try {
                outWriter = writerConstructor.apply(index, outWriter);
                WstxOutputFactory outputFactory = new WstxOutputFactory();
                outputFactory.configureForSpeed();
                XMLStreamWriter xmlStreamWriter = outputFactory.createXMLStreamWriter(outWriter);
                while (!currentStream.isEmpty() && currentStream.head().isResult()) {
                    XMLEvent x = currentStream.head().element();
                    if (x != null) {
                        read = true;
                        x.appendTo(xmlStreamWriter);
                    }
                    currentStream = currentStream.tail();
                }
                if (read) {
                    xmlStreamWriter.close();
                }
                outWriter.flush();
            } catch (XMLStreamException | IOException | RuntimeException e) {
                if (outWriter != null) {
                    try {
                        outWriter.close();
                    } catch (IOException closing) {
                        e.addSuppressed(closing);
                    }
                }
                if (e instanceof XMLStreamException xse) {
                    throw new XMLEventStream.XMLStreamRuntimeException(xse);
                } else if (e instanceof IOException ioe) {
                    throw new UncheckedIOException(ioe);
                }
                throw (RuntimeException) e;
            }
            carryOnWhileLoop = !currentStream.isEmpty() && read;
            if (carryOnWhileLoop) {
                index++;
            }
        }
    }
}
