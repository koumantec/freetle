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

/** A processing instruction. */
public final class EvProcInstr extends XMLEvent {
    private static final long serialVersionUID = 32007L;

    private String target;
    private String text;

    /** For deserialization only. */
    public EvProcInstr() {
        this(null, null);
    }

    public EvProcInstr(String target, String text) {
        this.target = target;
        this.text = text;
    }

    public String target() {
        return target;
    }

    public String text() {
        return text;
    }

    @Override
    public void appendWriter(Writer sb) {
        // Processing instructions are not shown.
    }

    @Override
    public void appendTo(XMLStreamWriter serializer) throws XMLStreamException {
        serializer.writeProcessingInstruction(target, text);
    }

    @Override
    public void readExternal(ObjectInput in) throws IOException {
        target = in.readUTF();
        text = in.readUTF();
    }

    @Override
    public void writeExternal(ObjectOutput out) throws IOException {
        out.writeUTF(target);
        out.writeUTF(text);
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof EvProcInstr that && Objects.equals(target, that.target) && Objects.equals(text, that.text);
    }

    @Override
    public int hashCode() {
        return Objects.hash(target, text);
    }
}
