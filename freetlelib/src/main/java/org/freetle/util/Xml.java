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

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Builds XML content to push down a pipeline (this replaces the Scala XML literals of Freetle 1.x).
 *
 * <pre>{@code
 * Xml.elem("cd",
 *     Xml.elem("title", Xml.text(context.title())),
 *     Xml.elem("artist", Xml.text(context.artist())))
 * }</pre>
 *
 * <p>Text and attribute values are escaped when the events are serialized, so they can hold any character.</p>
 */
public final class Xml {

    private Xml() {
    }

    /** A piece of XML content. */
    public sealed interface Node permits Elem, Text, Comment, ProcInstr, EntityRef, Fragment {
        /** The XML events of this content. */
        LazyList<XMLEvent> toEvents();
    }

    /** An element. */
    public record Elem(QName name, Map<QName, String> attributes, List<Node> children) implements Node {
        public Elem {
            Objects.requireNonNull(name, "name");
            attributes = attributes == null ? Map.of() : java.util.Collections.unmodifiableMap(new LinkedHashMap<>(attributes));
            children = List.copyOf(children);
        }

        @Override
        public LazyList<XMLEvent> toEvents() {
            return LazyList.cons(new EvElemStart(name, attributes),
                    () -> LazyList.from(children).flatMap(Node::toEvents)
                            .appendedAll(LazyList.of(new EvElemEnd(name))));
        }
    }

    /** A text. */
    public record Text(String text) implements Node {
        @Override
        public LazyList<XMLEvent> toEvents() {
            return LazyList.of(new EvText(text));
        }
    }

    /** A comment. */
    public record Comment(String text) implements Node {
        @Override
        public LazyList<XMLEvent> toEvents() {
            return LazyList.of(new EvComment(text));
        }
    }

    /** A processing instruction. */
    public record ProcInstr(String target, String text) implements Node {
        @Override
        public LazyList<XMLEvent> toEvents() {
            return LazyList.of(new EvProcInstr(target, text));
        }
    }

    /** An entity reference. */
    public record EntityRef(String entity) implements Node {
        @Override
        public LazyList<XMLEvent> toEvents() {
            return LazyList.of(new EvEntityRef(entity));
        }
    }

    /** A sequence of nodes. */
    public record Fragment(List<Node> nodes) implements Node {
        public Fragment {
            nodes = List.copyOf(nodes);
        }

        @Override
        public LazyList<XMLEvent> toEvents() {
            return LazyList.from(nodes).flatMap(Node::toEvents);
        }
    }

    /** An element without namespace nor attributes. */
    public static Elem elem(String localPart, Node... children) {
        return new Elem(QName.local(localPart), Map.of(), Arrays.asList(children));
    }

    /** An element without namespace. */
    public static Elem elem(String localPart, Map<String, String> attributes, Node... children) {
        Map<QName, String> qualified = new LinkedHashMap<>();
        attributes.forEach((key, value) -> qualified.put(QName.local(key), value));
        return new Elem(QName.local(localPart), qualified, Arrays.asList(children));
    }

    /** An element. */
    public static Elem elem(QName name, Map<QName, String> attributes, Node... children) {
        return new Elem(name, attributes, Arrays.asList(children));
    }

    /** Attributes without namespace, in the given order: {@code attrs("id", "1", "lang", "fr")}. */
    public static Map<String, String> attrs(String... namesAndValues) {
        if (namesAndValues.length % 2 != 0) {
            throw new IllegalArgumentException("expected name, value pairs");
        }
        Map<String, String> attributes = new LinkedHashMap<>();
        for (int i = 0; i < namesAndValues.length; i += 2) {
            attributes.put(namesAndValues[i], namesAndValues[i + 1]);
        }
        return attributes;
    }

    /** A text (an empty text if {@code text} is null). */
    public static Text text(String text) {
        return new Text(text == null ? "" : text);
    }

    /** A comment. */
    public static Comment comment(String text) {
        return new Comment(text);
    }

    /** A processing instruction. */
    public static ProcInstr procInstr(String target, String text) {
        return new ProcInstr(target, text);
    }

    /** An entity reference. */
    public static EntityRef entityRef(String entity) {
        return new EntityRef(entity);
    }

    /** A sequence of nodes. */
    public static Fragment fragment(Node... nodes) {
        return new Fragment(Arrays.asList(nodes));
    }

    /** A sequence of nodes. */
    public static Fragment fragment(List<? extends Node> nodes) {
        return new Fragment(new ArrayList<>(nodes));
    }
}
