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
package org.freetle

import org.junit._
import Assert._
import java.io.StringWriter

case class TstDepthContext(count : Int = 0)

/**
 * Guards against stream operations that re-wrap the remaining stream on every matched item.
 *
 * With Scala 2.13+/3 `scala.Stream`, `dropWhile`/`span` rebuilt a new Stream on top of an Iterator
 * over the previous one: each `-> drop` added a layer, so reading the next element went through
 * one layer per element already processed (quadratic time, stack depth growing with the input).
 * Running a long input on a thread with a small stack turns such a regression into a
 * StackOverflowError instead of a silent slowdown.
 */
@Test
class StreamDepthTest extends CPSXMLModel[TstDepthContext] {

  @Test
  def testStackDepthDoesNotGrowWithInput(): Unit = {
    val n = 20000
    val sb = new StringBuilder("<items>")
    (1 to n).foreach(_ => sb.append("<item/>"))
    sb.append("</items>")
    val input = sb.toString

    // Each item is dropped then replaced by a text, like the benchmark does with its <cd> elements.
    val t = <("items") ~ (((<("item") ~ </("item")) -> drop) ~ >("x")).* ~ </("items")
    var failure : Throwable = null
    var output : String = null
    val runner = new Thread(null, () => {
      try {
        val result = t(new CFilterIdentity(), new FailsCFilter())(
          XMLResultStreamUtils.loadXMLResultStream(input), new TstDepthContext())
        val writer = new StringWriter()
        XMLResultStreamUtils.serializeXMLResultStream(result, writer)
        output = writer.toString
      } catch {
        case e : Throwable => failure = e
      }
    }, "stream-depth", 512 * 1024)
    runner.start()
    runner.join()

    if (failure != null) throw new AssertionError("Transformation failed on a 512 KB stack", failure)
    assertEquals("<items>" + ("x" * n) + "</items>", output)
  }
}
