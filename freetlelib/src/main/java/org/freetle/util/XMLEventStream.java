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

import java.io.InputStream;
import java.io.Reader;
import java.net.URI;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.NoSuchElementException;

import javax.xml.XMLConstants;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;

import org.codehaus.stax2.XMLStreamReader2;
import org.codehaus.stax2.validation.XMLValidationSchema;
import org.codehaus.stax2.validation.XMLValidationSchemaFactory;

import com.ctc.wstx.stax.WstxInputFactory;

/**
 * Reads XML events from a parser, to be turned into a stream afterward ({@link LazyList#fromIterator(Iterator)}).
 */
public final class XMLEventStream implements Iterator<XMLEvent> {

    private static final WstxInputFactory FACTORY = createFactory();

    private static WstxInputFactory createFactory() {
        WstxInputFactory factory = new WstxInputFactory();
        factory.configureForSpeed();
        factory.getConfig().doCoalesceText(true);
        return factory;
    }

    private final XMLStreamReader2 input;

    /** Reads the events of {@code in}. */
    public XMLEventStream(InputStream in) {
        this(in, null);
    }

    /** Reads the events of {@code in}, validated against the XML schema at {@code xsdURL} if it is not null. */
    public XMLEventStream(InputStream in, String xsdURL) {
        this(createReader(in), xsdURL);
    }

    /** Reads the events of {@code reader}. */
    public XMLEventStream(Reader reader) {
        this(reader, null);
    }

    /** Reads the events of {@code reader}, validated against the XML schema at {@code xsdURL} if it is not null. */
    public XMLEventStream(Reader reader, String xsdURL) {
        this(createReader(reader), xsdURL);
    }

    /** Reads the events of a lazy list of characters. */
    public XMLEventStream(LazyList<Character> chars) {
        this(new StreamReader(chars), null);
    }

    private XMLEventStream(XMLStreamReader2 input, String xsdURL) {
        this.input = input;
        if (xsdURL != null) {
            try {
                XMLValidationSchemaFactory validationFactory =
                        XMLValidationSchemaFactory.newInstance(XMLValidationSchema.SCHEMA_ID_W3C_SCHEMA);
                XMLValidationSchema xmlSchema = validationFactory.createSchema(URI.create(xsdURL).toURL());
                input.validateAgainst(xmlSchema);
            } catch (XMLStreamException | java.net.MalformedURLException e) {
                throw new IllegalArgumentException("Cannot load the schema " + xsdURL, e);
            }
        }
    }

    private static XMLStreamReader2 createReader(InputStream in) {
        try {
            return (XMLStreamReader2) FACTORY.createXMLStreamReader(in);
        } catch (XMLStreamException e) {
            throw new XMLStreamRuntimeException(e);
        }
    }

    private static XMLStreamReader2 createReader(Reader reader) {
        try {
            return (XMLStreamReader2) FACTORY.createXMLStreamReader("default.xml", reader);
        } catch (XMLStreamException e) {
            throw new XMLStreamRuntimeException(e);
        }
    }

    private static QName fromJavaQName(javax.xml.namespace.QName qn) {
        return new QName(qn.getNamespaceURI(), qn.getLocalPart(), qn.getPrefix());
    }

    private static Map<QName, String> buildAttributes(XMLStreamReader input) {
        Map<QName, String> attributes = new LinkedHashMap<>();
        for (int i = 0; i < input.getAttributeCount(); i++) {
            attributes.put(fromJavaQName(input.getAttributeName(i)), input.getAttributeValue(i));
        }
        return attributes;
    }

    private static Map<String, String> buildNamespaces(XMLStreamReader input) {
        Map<String, String> namespaces = new LinkedHashMap<>();
        for (int i = 0; i < input.getNamespaceCount(); i++) {
            String prefix = input.getNamespacePrefix(i);
            namespaces.put(prefix == null ? XMLConstants.DEFAULT_NS_PREFIX : prefix, input.getNamespaceURI(i));
        }
        return namespaces;
    }

    private static XMLEvent buildEvent(XMLStreamReader input) {
        XMLEvent event = switch (input.getEventType()) {
            case XMLStreamConstants.START_ELEMENT ->
                    new EvElemStart(fromJavaQName(input.getName()), buildAttributes(input), buildNamespaces(input));
            case XMLStreamConstants.END_ELEMENT -> new EvElemEnd(fromJavaQName(input.getName()));
            case XMLStreamConstants.CHARACTERS -> new EvText(input.getText());
            case XMLStreamConstants.COMMENT -> new EvComment(input.getText());
            case XMLStreamConstants.PROCESSING_INSTRUCTION -> new EvProcInstr(input.getPITarget(), input.getPIData());
            default -> null; // TODO Add start and end document.
        };
        if (event != null) {
            event.setLocation(input.getLocation());
            event.setNamespaceContext(input.getNamespaceContext());
        }
        return event;
    }

    @Override
    public XMLEvent next() {
        if (!hasNext()) {
            throw new NoSuchElementException();
        }
        try {
            XMLEvent event = buildEvent(input);
            if (event == null) {
                input.next();
                event = buildEvent(input);
            }
            input.next();
            return event;
        } catch (XMLStreamException e) {
            throw new XMLStreamRuntimeException(e);
        }
    }

    @Override
    public boolean hasNext() {
        try {
            return input.hasNext();
        } catch (XMLStreamException e) {
            throw new XMLStreamRuntimeException(e);
        }
    }

    /** An {@link XMLStreamException} raised while streaming, where checked exceptions cannot go. */
    public static final class XMLStreamRuntimeException extends RuntimeException {
        private static final long serialVersionUID = 1L;

        public XMLStreamRuntimeException(XMLStreamException cause) {
            super(cause.getMessage(), cause);
        }
    }
}
