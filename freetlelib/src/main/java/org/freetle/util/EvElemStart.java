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
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

import javax.xml.XMLConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamWriter;

/** An opening tag. */
public final class EvElemStart extends XMLEvent {
    private static final long serialVersionUID = 32003L;

    private QName name;
    private Map<QName, String> attributes;
    private Map<String, String> namespaces;

    /** For deserialization only. */
    public EvElemStart() {
        this(null, null, null);
    }

    /** An opening tag without namespace declarations. */
    public EvElemStart(QName name, Map<QName, String> attributes) {
        this(name, attributes, null);
    }

    /**
     * An opening tag.
     *
     * @param attributes the attributes (may be null), kept in their iteration order.
     * @param namespaces the namespace declarations, prefix to URI (may be null).
     */
    public EvElemStart(QName name, Map<QName, String> attributes, Map<String, String> namespaces) {
        this.name = name;
        this.attributes = attributes == null ? null : Collections.unmodifiableMap(new LinkedHashMap<>(attributes));
        this.namespaces = namespaces == null ? null : Collections.unmodifiableMap(new LinkedHashMap<>(namespaces));
    }

    public QName name() {
        return name;
    }

    /** The attributes, or null. */
    public Map<QName, String> attributes() {
        return attributes;
    }

    /** The namespace declarations (prefix to URI), or null. */
    public Map<String, String> namespaces() {
        return namespaces;
    }

    @Override
    public void appendWriter(Writer sb) throws IOException {
        sb.append('<');
        if (!name.prefix().isEmpty()) {
            sb.append(name.prefix()).append(':');
        }
        sb.append(name.localPart());
        if (attributes != null) {
            for (Map.Entry<QName, String> attribute : attributes.entrySet()) {
                sb.append(' ');
                if (!attribute.getKey().prefix().isEmpty()) {
                    sb.append(attribute.getKey().prefix()).append(':');
                }
                sb.append(attribute.getKey().localPart()).append('=').append('"').append(attribute.getValue()).append('"');
            }
        }
        if (namespaces != null) {
            for (Map.Entry<String, String> namespace : namespaces.entrySet()) {
                sb.append(' ').append("xmlns");
                if (!XMLConstants.DEFAULT_NS_PREFIX.equals(namespace.getKey())) {
                    sb.append(':').append(namespace.getKey());
                }
                sb.append('=').append('"').append(namespace.getValue()).append('"');
            }
        }
        sb.append('>');
    }

    @Override
    public void appendTo(XMLStreamWriter serializer) throws XMLStreamException {
        serializer.writeStartElement(name.prefix(), name.localPart(), name.namespaceURI());
        if (attributes != null) {
            for (Map.Entry<QName, String> attribute : attributes.entrySet()) {
                QName attributeName = attribute.getKey();
                serializer.writeAttribute(attributeName.prefix(), attributeName.namespaceURI(),
                        attributeName.localPart(), attribute.getValue());
            }
        }
        if (namespaces != null) {
            for (Map.Entry<String, String> namespace : namespaces.entrySet()) {
                if (XMLConstants.DEFAULT_NS_PREFIX.equals(namespace.getKey())) {
                    serializer.writeDefaultNamespace(namespace.getValue());
                } else {
                    serializer.writeNamespace(namespace.getKey(), namespace.getValue());
                }
            }
        }
    }

    @Override
    public void readExternal(ObjectInput in) throws IOException {
        name = new QName();
        name.readExternal(in);
        int sizeAttr = in.readInt();
        Map<QName, String> readAttributes = new LinkedHashMap<>();
        for (int i = 0; i < sizeAttr; i++) {
            QName attributeName = new QName();
            attributeName.readExternal(in);
            readAttributes.put(attributeName, in.readUTF());
        }
        attributes = Collections.unmodifiableMap(readAttributes);
        int sizeNamespaces = in.readInt();
        Map<String, String> readNamespaces = new LinkedHashMap<>();
        for (int i = 0; i < sizeNamespaces; i++) {
            String prefix = in.readUTF();
            readNamespaces.put(prefix, in.readUTF());
        }
        namespaces = Collections.unmodifiableMap(readNamespaces);
    }

    @Override
    public void writeExternal(ObjectOutput out) throws IOException {
        name.writeExternal(out);
        Map<QName, String> attributesToWrite = attributes == null ? Map.of() : attributes;
        out.writeInt(attributesToWrite.size());
        for (Map.Entry<QName, String> attribute : attributesToWrite.entrySet()) {
            attribute.getKey().writeExternal(out);
            out.writeUTF(attribute.getValue());
        }
        Map<String, String> namespacesToWrite = namespaces == null ? Map.of() : namespaces;
        out.writeInt(namespacesToWrite.size());
        for (Map.Entry<String, String> namespace : namespacesToWrite.entrySet()) {
            out.writeUTF(namespace.getKey());
            out.writeUTF(namespace.getValue());
        }
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof EvElemStart that
                && Objects.equals(name, that.name)
                && Objects.equals(attributes, that.attributes)
                && Objects.equals(namespaces, that.namespaces);
    }

    @Override
    public int hashCode() {
        return Objects.hash(name, attributes, namespaces);
    }
}
