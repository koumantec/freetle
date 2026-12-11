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

import java.io.IOException;
import java.io.ObjectInput;
import java.io.ObjectOutput;
import java.io.Writer;
import java.util.Objects;

import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamWriter;

/** A closing tag. */
public final class EvElemEnd extends XMLEvent {
    private static final long serialVersionUID = 32004L;

    private QName name;

    /** For deserialization only. */
    public EvElemEnd() {
        this(null);
    }

    public EvElemEnd(QName name) {
        this.name = name;
    }

    public QName name() {
        return name;
    }

    @Override
    public void appendWriter(Writer sb) throws IOException {
        sb.append('<').append('/');
        if (!name.prefix().isEmpty()) {
            sb.append(name.prefix()).append(':');
        }
        sb.append(name.localPart()).append('>');
    }

    @Override
    public void appendTo(XMLStreamWriter serializer) throws XMLStreamException {
        serializer.writeEndElement();
    }

    @Override
    public void readExternal(ObjectInput in) throws IOException {
        name = new QName();
        name.readExternal(in);
    }

    @Override
    public void writeExternal(ObjectOutput out) throws IOException {
        name.writeExternal(out);
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof EvElemEnd that && Objects.equals(name, that.name);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(name) + 1;
    }
}
