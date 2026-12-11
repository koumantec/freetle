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

import java.util.AbstractMap;
import java.util.AbstractSet;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * A prefix dictionary: a map from strings, stored as a tree of characters.
 *
 * @param <T> the type of the values.
 */
public class PrefixMap<T> extends AbstractMap<String, T> {
    private final Map<Character, PrefixMap<T>> suffixes = new LinkedHashMap<>();
    private T value;
    private boolean hasValue;

    /** A prefix map holding the given entries. */
    @SafeVarargs
    public static <T> PrefixMap<T> of(Map.Entry<String, ? extends T>... entries) {
        PrefixMap<T> map = new PrefixMap<>();
        for (Map.Entry<String, ? extends T> entry : entries) {
            map.put(entry.getKey(), entry.getValue());
        }
        return map;
    }

    /** The sub-maps, by first character. */
    public Map<Character, PrefixMap<T>> suffixes() {
        return suffixes;
    }

    /** The value stored for the empty string, if any. */
    public Optional<T> value() {
        return hasValue ? Optional.ofNullable(value) : Optional.empty();
    }

    /** The value stored for {@code s}, if any. */
    public Optional<T> find(String s) {
        PrefixMap<T> node = this;
        for (int i = 0; i < s.length() && node != null; i++) {
            node = node.suffixes.get(s.charAt(i));
        }
        return node == null ? Optional.empty() : node.value();
    }

    /** The sub-map of the strings that start with {@code s} (created if needed). */
    public PrefixMap<T> withPrefix(String s) {
        PrefixMap<T> node = this;
        for (int i = 0; i < s.length(); i++) {
            node = node.suffixes.computeIfAbsent(s.charAt(i), c -> new PrefixMap<>());
        }
        return node;
    }

    @Override
    public T get(Object key) {
        return key instanceof String s ? find(s).orElse(null) : null;
    }

    @Override
    public boolean containsKey(Object key) {
        if (!(key instanceof String s)) {
            return false;
        }
        PrefixMap<T> node = this;
        for (int i = 0; i < s.length() && node != null; i++) {
            node = node.suffixes.get(s.charAt(i));
        }
        return node != null && node.hasValue;
    }

    @Override
    public T put(String key, T elem) {
        PrefixMap<T> node = withPrefix(key);
        T previous = node.value;
        node.value = elem;
        node.hasValue = true;
        return previous;
    }

    @Override
    public T remove(Object key) {
        if (!(key instanceof String s)) {
            return null;
        }
        PrefixMap<T> node = this;
        for (int i = 0; i < s.length() && node != null; i++) {
            node = node.suffixes.get(s.charAt(i));
        }
        if (node == null || !node.hasValue) {
            return null;
        }
        T previous = node.value;
        node.value = null;
        node.hasValue = false;
        return previous;
    }

    @Override
    public void clear() {
        suffixes.clear();
        value = null;
        hasValue = false;
    }

    @Override
    public Set<Map.Entry<String, T>> entrySet() {
        List<Map.Entry<String, T>> entries = new ArrayList<>();
        collect("", entries);
        return new AbstractSet<>() {
            @Override
            public Iterator<Map.Entry<String, T>> iterator() {
                return entries.iterator();
            }

            @Override
            public int size() {
                return entries.size();
            }
        };
    }

    private void collect(String prefix, List<Map.Entry<String, T>> entries) {
        if (hasValue) {
            entries.add(new SimpleImmutableEntry<>(prefix, value));
        }
        for (Map.Entry<Character, PrefixMap<T>> suffix : suffixes.entrySet()) {
            suffix.getValue().collect(prefix + suffix.getKey(), entries);
        }
    }
}
