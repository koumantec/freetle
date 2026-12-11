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

import java.io.Externalizable;
import java.io.IOException;
import java.io.StringWriter;
import java.io.UncheckedIOException;
import java.io.Writer;

import javax.xml.namespace.NamespaceContext;
import javax.xml.stream.Location;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamWriter;

/**
 * An XML event for pull parsing.
 * Pull parsing means that during the traversal of the XML tree we are parsing, each "event" is returned to
 * the caller and the traversal is suspended.
 *
 * <p>The events are value objects: two events are equal when their content is (their location and namespace
 * context are not compared).</p>
 */
public abstract sealed class XMLEvent implements Externalizable
        permits EvElemStart, EvElemEnd, EvText, EvEntityRef, EvProcInstr, EvComment {
    private static final long serialVersionUID = 32001L;

    private transient Location location;
    private transient NamespaceContext namespaceContext;

    /** Where the event was read, if it was read from a parser. */
    public Location getLocation() {
        return location;
    }

    public void setLocation(Location location) {
        this.location = location;
    }

    /** The namespace context at the event, if it was read from a parser. */
    public NamespaceContext getNamespaceContext() {
        return namespaceContext;
    }

    public void setNamespaceContext(NamespaceContext namespaceContext) {
        this.namespaceContext = namespaceContext;
    }

    /** An XML-like representation of the event (for testing and debugging). */
    @Override
    public String toString() {
        StringWriter sw = new StringWriter();
        try {
            appendWriter(sw);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return sw.toString();
    }

    /** Testing purposes only. Use {@link #appendTo(XMLStreamWriter)} instead. */
    public abstract void appendWriter(Writer writer) throws IOException;

    /** Writes this event to {@code serializer}. */
    public abstract void appendTo(XMLStreamWriter serializer) throws XMLStreamException;
}
