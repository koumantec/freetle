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

/** An entity reference. */
public final class EvEntityRef extends XMLEvent {
    private static final long serialVersionUID = 32006L;

    private String entity;

    /** For deserialization only. */
    public EvEntityRef() {
        this(null);
    }

    public EvEntityRef(String entity) {
        this.entity = entity;
    }

    public String entity() {
        return entity;
    }

    @Override
    public void appendWriter(Writer sb) throws IOException {
        sb.append('&').append(entity).append(';');
    }

    @Override
    public void appendTo(XMLStreamWriter serializer) throws XMLStreamException {
        serializer.writeEntityRef(entity);
    }

    @Override
    public void readExternal(ObjectInput in) throws IOException {
        entity = in.readUTF();
    }

    @Override
    public void writeExternal(ObjectOutput out) throws IOException {
        out.writeUTF(entity);
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof EvEntityRef that && Objects.equals(entity, that.entity);
    }

    @Override
    public int hashCode() {
        return Objects.hash(getClass().getSimpleName(), entity);
    }
}
