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
package org.freetle;

import java.io.StringWriter;
import java.util.concurrent.atomic.AtomicReference;

import org.freetle.util.LazyList;
import org.freetle.util.XMLEvent;
import org.junit.Test;

import static org.junit.Assert.assertEquals;

/**
 * Guards against stream operations that re-wrap the remaining stream on every matched item.
 *
 * Each such wrapping adds a layer, so that reading the next element goes through one layer per element
 * already processed (quadratic time, stack depth growing with the input). Running a long input on a thread
 * with a small stack turns such a regression into a StackOverflowError instead of a silent slowdown.
 */
public class StreamDepthTest extends CPSXMLModel<StreamDepthTest.TstDepthContext> {

    record TstDepthContext(int count) {
    }

    @Test
    public void testStackDepthDoesNotGrowWithInput() throws InterruptedException {
        int n = 20000;
        String input = "<items>" + "<item/>".repeat(n) + "</items>";

        // Each item is dropped then replaced by a text, like the benchmark does with its <cd> elements.
        ChainedTransformRoot t = start("items")
                .then(start("item").then(end("item")).andThen(drop).then(push("x")).zeroOrMore())
                .then(end("items"));
        AtomicReference<Throwable> failure = new AtomicReference<>();
        AtomicReference<String> output = new AtomicReference<>();
        Thread runner = new Thread(null, () -> {
            try {
                LazyList<CPSTupleElement<XMLEvent>> result = t.apply(new CFilterIdentity(), new FailsCFilter())
                        .apply(XMLResultStreamUtils.loadXMLResultStream(input), new TstDepthContext(0));
                StringWriter writer = new StringWriter();
                XMLResultStreamUtils.serializeXMLResultStream(result, writer);
                output.set(writer.toString());
            } catch (Throwable e) {
                failure.set(e);
            }
        }, "stream-depth", 512 * 1024);
        runner.start();
        runner.join();

        if (failure.get() != null) {
            throw new AssertionError("Transformation failed on a 512 KB stack", failure.get());
        }
        assertEquals("<items>" + "x".repeat(n) + "</items>", output.get());
    }
}
