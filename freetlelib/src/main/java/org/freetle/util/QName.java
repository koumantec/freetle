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
import java.io.ObjectInput;
import java.io.ObjectOutput;
import java.util.Objects;

import javax.xml.XMLConstants;

/**
 * A qualified name: namespace URI, local part and prefix.
 */
public final class QName implements Externalizable {
    private static final long serialVersionUID = 32002L;

    private String namespaceURI;
    private String localPart;
    private String prefix;

    /** For deserialization only. */
    public QName() {
        this(XMLConstants.NULL_NS_URI, null, XMLConstants.DEFAULT_NS_PREFIX);
    }

    /** A name without prefix. */
    public QName(String namespaceURI, String localPart) {
        this(namespaceURI, localPart, XMLConstants.DEFAULT_NS_PREFIX);
    }

    /** A fully qualified name. */
    public QName(String namespaceURI, String localPart, String prefix) {
        this.namespaceURI = namespaceURI;
        this.localPart = localPart;
        this.prefix = prefix;
    }

    /** A name without namespace nor prefix. */
    public static QName local(String localPart) {
        return new QName(XMLConstants.NULL_NS_URI, localPart);
    }

    public String namespaceURI() {
        return namespaceURI;
    }

    public String localPart() {
        return localPart;
    }

    public String prefix() {
        return prefix;
    }

    @Override
    public void readExternal(ObjectInput in) throws IOException {
        namespaceURI = in.readUTF();
        localPart = in.readUTF();
        prefix = in.readUTF();
    }

    @Override
    public void writeExternal(ObjectOutput out) throws IOException {
        out.writeUTF(namespaceURI);
        out.writeUTF(localPart);
        out.writeUTF(prefix);
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof QName that
                && Objects.equals(namespaceURI, that.namespaceURI)
                && Objects.equals(localPart, that.localPart)
                && Objects.equals(prefix, that.prefix);
    }

    @Override
    public int hashCode() {
        return Objects.hash(namespaceURI, localPart, prefix);
    }

    @Override
    public String toString() {
        return "QName(" + namespaceURI + "," + localPart + "," + prefix + ")";
    }
}
