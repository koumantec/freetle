 /*
  * Copyright 2010 Lucas Bruand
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
package ${groupId};

import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.Writer;

import org.freetle.CPSXMLModel;
import org.freetle.XMLResultStreamUtils;

/**
 * A sample transformation for freetle.
 */
public class TransformSample {

    /** The context of the transformation. */
    public record TransformSampleContext() {
    }

    /** The parser: it only recognizes the catalog. */
    public static class TransformSampleParser extends CPSXMLModel<TransformSampleContext> {
        public ChainedTransformRoot header() {
            return start("catalog");
        }

        public ChainedTransformRoot footer() {
            return end("catalog");
        }

        public ChainedTransformRoot element() {
            return start("cd").then(end("cd"));
        }

        public ChainedTransformRoot document() {
            return header().then(element().oneOrMore()).then(footer());
        }

        public ChainedTransformRoot transform() {
            return document().metaProcess(new SpaceSkipingMetaProcessor());
        }
    }

    /** The transformer: it drops every cd of the catalog. */
    public static class TransformSampleTransformer extends TransformSampleParser {
        @Override
        public ChainedTransformRoot element() {
            return super.element().andThen(drop);
        }
    }

    static void usage() {
        System.out.println("transform - Freetle sample transformation");
        System.out.println("usage : transform <input file> [output file]");
    }

    public static void main(String[] args) throws IOException {
        if (args.length > 2 || args.length == 0) {
            System.out.println("Wrong number of arguments");
            usage();
            return;
        }
        try (InputStream input = new FileInputStream(args[0])) {
            OutputStream output = args.length == 2 ? new FileOutputStream(args[1]) : System.out;
            TransformSampleContext context = new TransformSampleContext();
            TransformSampleParser transform = new TransformSampleParser();
            Writer sw = new OutputStreamWriter(output);
            XMLResultStreamUtils.serializeXMLResultStream(
                    () -> transform.transform()
                            .apply(transform.new CFilterIdentity(), transform.new CFilterIdentity())
                            .apply(XMLResultStreamUtils.loadXMLResultStream(input), context),
                    sw);
            sw.flush();
            if (output != System.out) {
                output.close();
            }
        }
    }
}
