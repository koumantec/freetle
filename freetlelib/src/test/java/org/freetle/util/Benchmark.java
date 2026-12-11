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
import java.util.List;

/**
 * Turns a class into a benchmark (after scala.testing.Benchmark of Scala 2.10.3, by Iulian Dragos and
 * Burak Emir). The {@link #run()} method performs the timed operation.
 */
public abstract class Benchmark {

    /** How many times {@link #run()} is called per measure. */
    protected int multiplier = 1;

    /** The timed operation. */
    public abstract void run();

    /**
     * Runs the benchmark the specified number of times and returns the execution times in milliseconds,
     * in the order of execution.
     */
    public List<Long> runBenchmark(int noTimes) {
        List<Long> timings = new ArrayList<>();
        for (int i = 0; i < noTimes; i++) {
            setUp();
            long startTime = System.currentTimeMillis();
            for (int j = 0; j < multiplier; j++) {
                run();
            }
            long stopTime = System.currentTimeMillis();
            tearDown();
            System.gc();
            timings.add(stopTime - startTime);
        }
        return timings;
    }

    /** Prepares data whose computation should not be measured. Called before each measure. */
    public void setUp() {
    }

    /** Cleans up after each measure. Not measured. */
    public void tearDown() {
    }

    /** A string written at the beginning of the line with the timings. By default, the class name. */
    public String prefix() {
        return getClass().getName();
    }
}
