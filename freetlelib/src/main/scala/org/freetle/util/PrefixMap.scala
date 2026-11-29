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
package org.freetle.util

import scala.collection.{immutable, mutable, StrictOptimizedIterableOps}

/**
 * The PrefixMap is a prefix dictionnary.
 *
 * Implemented on top of the Scala 2.13+/3 collections framework
 * (MapOps / StrictOptimizedIterableOps) so that transformations keep returning a PrefixMap.
 */
class PrefixMap[T]
  extends mutable.Map[String, T]
     with mutable.MapOps[String, T, mutable.Map, PrefixMap[T]]
     with StrictOptimizedIterableOps[(String, T), mutable.Iterable, PrefixMap[T]] {

  var suffixes: immutable.Map[Char, PrefixMap[T]] = immutable.Map.empty
  var value: Option[T] = None

  def get(s: String): Option[T] =
    if (s.length() == 0) value
    else suffixes get (s(0)) flatMap (_.get(s.substring(1)))

  def withPrefix(s: String): PrefixMap[T] =
    if (s.length() == 0) this
    else {
      val leading = s(0)
      suffixes get leading match {
        case None =>
          suffixes = suffixes + (leading -> empty)
        case _ =>
      }
      suffixes(leading).withPrefix(s.substring(1))
    }

  override def update(s: String, elem: T): Unit = {
    withPrefix(s).value = Some(elem)
  }

  override def remove(s: String): Option[T] =
    if (s.length() == 0) { val prev = value; value = None; prev }
    else suffixes get (s(0)) flatMap (_.remove(s.substring(1)))

  def iterator: Iterator[(String, T)] =
    (for (v <- value.iterator) yield ("", v)) ++
    (for ((chr, m) <- suffixes.iterator;
          (s, v) <- m.iterator) yield (chr +: s, v))

  def addOne(kv: (String, T)): this.type = { update(kv._1, kv._2); this }

  def subtractOne(s: String): this.type = { remove(s); this }

  override def clear(): Unit = {
    suffixes = immutable.Map.empty
    value = None
  }

  // Transformations that keep returning a PrefixMap.
  def map[U](f: ((String, T)) => (String, U)): PrefixMap[U] =
    strictOptimizedMap(PrefixMap.newBuilder[U], f)

  def flatMap[U](f: ((String, T)) => IterableOnce[(String, U)]): PrefixMap[U] =
    strictOptimizedFlatMap(PrefixMap.newBuilder[U], f)

  override def concat[U >: T](suffix: IterableOnce[(String, U)]): PrefixMap[U] =
    strictOptimizedConcat(suffix, PrefixMap.newBuilder[U])

  override protected def fromSpecific(coll: IterableOnce[(String, T)]): PrefixMap[T] = PrefixMap.from(coll)

  override protected def newSpecificBuilder: mutable.Builder[(String, T), PrefixMap[T]] = PrefixMap.newBuilder[T]

  override def empty: PrefixMap[T] = new PrefixMap[T]

  override def className: String = "PrefixMap"
}

object PrefixMap {
  def empty[T]: PrefixMap[T] = new PrefixMap[T]

  def from[T](source: IterableOnce[(String, T)]): PrefixMap[T] =
    (newBuilder[T] ++= source).result()

  def apply[T](kvs: (String, T)*): PrefixMap[T] = from(kvs)

  def newBuilder[T]: mutable.Builder[(String, T), PrefixMap[T]] =
    new mutable.GrowableBuilder[(String, T), PrefixMap[T]](empty[T])
}
