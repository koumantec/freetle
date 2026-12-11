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

import java.io.StringReader;
import java.io.StringWriter;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntFunction;

import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerConfigurationException;
import javax.xml.transform.TransformerException;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.stream.StreamResult;
import javax.xml.transform.stream.StreamSource;

import org.freetle.util.Benchmark;
import org.freetle.util.RandomUtils;
import org.freetle.util.XMLEvent;
import org.freetle.util.Xml;
import org.junit.Test;

import net.sf.joost.trax.TransformerFactoryImpl;

/**
 * A test to benchmark the performance of the system.
 */
public class BenchmarkTest {

    record FreetleCaseBenchmarkContext(String title, String artist) {
        FreetleCaseBenchmarkContext() {
            this(null, null);
        }
    }

    abstract static class BaseCaseBenchmarkTransform extends CPSXMLModel<FreetleCaseBenchmarkContext> {

        abstract CFilter<XMLEvent, FreetleCaseBenchmarkContext> transform();

        String run(String catalogSource) {
            FreetleCaseBenchmarkContext context = new FreetleCaseBenchmarkContext();
            CFilter<XMLEvent, FreetleCaseBenchmarkContext> transform = transform();
            StringWriter sb = new StringWriter();
            XMLResultStreamUtils.serializeXMLResultStream(
                    () -> transform.apply(XMLResultStreamUtils.loadXMLResultStream(catalogSource), context), sb);
            return sb.toString();
        }
    }

    static class IdentityCaseBenchmarkTransform extends BaseCaseBenchmarkTransform {
        @Override
        CFilter<XMLEvent, FreetleCaseBenchmarkContext> transform() {
            return (s, c) -> s.map(CPSTupleElement::asResult);
        }
    }

    static class FreetleCaseBenchmarkTransform extends BaseCaseBenchmarkTransform {
        private final CFilter<XMLEvent, FreetleCaseBenchmarkContext> transform = build();

        @Override
        CFilter<XMLEvent, FreetleCaseBenchmarkContext> transform() {
            return transform;
        }

        /** Real transform construction. */
        private CFilter<XMLEvent, FreetleCaseBenchmarkContext> build() {
            TakeTextToContext titleTaker = new TakeTextToContext() {
                @Override
                public FreetleCaseBenchmarkContext pushToContext(String text, FreetleCaseBenchmarkContext context) {
                    return new FreetleCaseBenchmarkContext(text, context.artist());
                }
            };
            TakeTextToContext artistTaker = new TakeTextToContext() {
                @Override
                public FreetleCaseBenchmarkContext pushToContext(String text, FreetleCaseBenchmarkContext context) {
                    return new FreetleCaseBenchmarkContext(context.title(), text);
                }
            };

            ChainedTransformRoot cd = sequence(
                    start("cd"),
                    start("title"), titleTaker, end("title"),
                    start("artist"), artistTaker, end("artist"),
                    start("country"), takeText, end("country"),
                    start("company"), takeText, end("company"),
                    start("price"), takeText, end("price"),
                    start("year"), takeText, end("year"),
                    end("cd"));
            ChainedTransformRoot t = start("catalog")
                    .then(cd.andThen(drop)
                            .then(new PushNode(context -> Xml.elem("cd",
                                    Xml.text("\n "),
                                    Xml.elem("title", Xml.text(context.title())),
                                    Xml.text("\n "),
                                    Xml.elem("artist", Xml.text(context.artist())),
                                    Xml.text("\n"))))
                            .zeroOrMore())
                    .then(end("catalog"));
            CFilterIdentity filterIdentity = new CFilterIdentity();
            return t.metaProcess(new SpaceSkipingMetaProcessor()).apply(filterIdentity, filterIdentity);
        }
    }

    static final String CATALOG_HEADER = """
            <?xml version="1.0" encoding="UTF-8"?>
            <catalog>""";

    static final String CATALOG_FOOTER = "</catalog>\n";

    final RandomUtils random = new RandomUtils();

    void buildRandomCD(StringBuilder sb) {
        sb.append("<cd>\n");
        sb.append("<title>the ");
        random.nextStringLetterOrDigit(sb, 22);
        sb.append(" album</title>\n");
        sb.append("<artist>");
        random.nextStringLetterOrDigit(sb, 15);
        sb.append(" and the band</artist>\n");
        sb.append("<country>");
        random.nextStringLetterOrDigit(sb, 2);
        sb.append("</country>\n");
        sb.append("<company>");
        random.nextStringLetterOrDigit(sb, 15);
        sb.append(" inc.</company>\n");
        sb.append("<price>").append(random.nextInt(1000) + 1000).append("</price>\n");
        sb.append("<year>").append(1950 + random.nextInt(60)).append("</year>\n");
        sb.append("</cd>\n");
    }

    String buildRandomCatalog(int n) {
        StringBuilder sb = new StringBuilder(CATALOG_HEADER.length() + CATALOG_FOOTER.length() + n * 205);
        sb.append(CATALOG_HEADER);
        for (int i = 0; i < n; i++) {
            buildRandomCD(sb);
        }
        sb.append(CATALOG_FOOTER);
        return sb.toString();
    }

    abstract static class FreetleBenchmark extends Benchmark {
        final int nCatalog;
        String catalogSource;

        FreetleBenchmark(int nCatalog) {
            this.nCatalog = nCatalog;
        }

        abstract String name();
    }

    abstract static class TraxBenchmark extends FreetleBenchmark {
        private final Transformer transformer;

        TraxBenchmark(int nCatalog, TransformerFactory factory, String stylesheet) {
            super(nCatalog);
            try {
                transformer = factory.newTransformer(new StreamSource(new StringReader(stylesheet)));
            } catch (TransformerConfigurationException e) {
                throw new IllegalStateException(e);
            }
        }

        @Override
        public void run() {
            try {
                transformer.transform(new StreamSource(new StringReader(catalogSource)),
                        new StreamResult(new StringWriter()));
            } catch (TransformerException e) {
                throw new IllegalStateException(e);
            }
        }
    }

    static final String STX_SOURCE = """
            <?xml version="1.0" encoding="UTF-8"?>
            <stx:transform xmlns:stx="http://stx.sourceforge.net/2002/ns"
                       xmlns:joost="http://joost.sf.net/extension"
                       xmlns:js="urn:javascript"
                       version="1.0">

              <stx:template match="/">
                <stx:element name="html">
                  <stx:element name="body">
                    <stx:process-children />
                  </stx:element>
                </stx:element>
              </stx:template>

              <stx:variable name="title" />
              <stx:variable name="artist"/>

              <stx:template match="title">
                <stx:assign name="title" select="." />
              </stx:template>

              <stx:template match="artist">
                <stx:assign name="artist" select="." />
              </stx:template>

              <stx:template match="cd">
                      <stx:process-children />
                      <stx:element name="tr"><stx:value-of select="$title"/></stx:element><stx:text>
            </stx:text>
                      <stx:element name="tr"><stx:value-of select="$artist"/></stx:element><stx:text>
            </stx:text>
              </stx:template>

            </stx:transform>
            """;

    static final String XSLT_SOURCE = """
            <?xml version="1.0" encoding="UTF-8"?>
            <xsl:stylesheet version="1.0" xmlns:xsl="http://www.w3.org/1999/XSL/Transform">
            <xsl:template match="/">
              <html>
                <body>
                  <xsl:for-each select="catalog/cd">
                    <tr><xsl:value-of select="title"/></tr>
                    <tr><xsl:value-of select="artist"/></tr>
                  </xsl:for-each>
                </body>
              </html>
            </xsl:template>
            </xsl:stylesheet>
            """;

    static class STXCaseBenchmark extends TraxBenchmark {
        STXCaseBenchmark(int nCatalog) {
            super(nCatalog, new TransformerFactoryImpl(), STX_SOURCE);
        }

        @Override
        String name() {
            return "stx";
        }
    }

    static class XSLTCaseBenchmark extends TraxBenchmark {
        XSLTCaseBenchmark(int nCatalog) {
            super(nCatalog, TransformerFactory.newInstance(), XSLT_SOURCE);
        }

        @Override
        String name() {
            return "xslt";
        }
    }

    static final FreetleCaseBenchmarkTransform FREETLE_TRANSFORMER = new FreetleCaseBenchmarkTransform();
    static final IdentityCaseBenchmarkTransform IDENTITY_TRANSFORMER = new IdentityCaseBenchmarkTransform();

    static class FreetleCaseBenchmark extends FreetleBenchmark {
        FreetleCaseBenchmark(int nCatalog) {
            super(nCatalog);
        }

        @Override
        String name() {
            return "freetle";
        }

        @Override
        public void run() {
            FREETLE_TRANSFORMER.run(catalogSource);
        }
    }

    static class IdentityCaseBenchmark extends FreetleBenchmark {
        IdentityCaseBenchmark(int nCatalog) {
            super(nCatalog);
        }

        @Override
        String name() {
            return "identity";
        }

        @Override
        public void run() {
            IDENTITY_TRANSFORMER.run(catalogSource);
        }
    }

    @Test
    public void testXSLT() {
        int warmup = 4;
        int testRetries = 5;
        List<IntFunction<FreetleBenchmark>> benchmarks = List.of(
                XSLTCaseBenchmark::new,
                IdentityCaseBenchmark::new,
                STXCaseBenchmark::new,
                FreetleCaseBenchmark::new);
        List<FreetleBenchmark> benchmarksRun = new ArrayList<>();
        for (IntFunction<FreetleBenchmark> benchmark : benchmarks) {
            for (int size = 3; size <= 8; size++) {
                benchmarksRun.add(benchmark.apply(size * 250));
            }
        }
        for (FreetleBenchmark x : benchmarksRun) {
            x.catalogSource = buildRandomCatalog(x.nCatalog);
            System.gc();
            List<Long> timings = x.runBenchmark(warmup + testRetries);
            long average = timings.subList(warmup, timings.size()).stream().mapToLong(Long::longValue).sum() / testRetries;
            System.out.println(x.name() + ";" + x.nCatalog + ";" + x.catalogSource.length() + ";" + average);
            x.catalogSource = null;
        }
    }

    /** Checks that the Freetle transformation of the benchmark gives the same output as Freetle 1.x (Scala). */
    @Test
    public void testFreetleTransformOutput() {
        String catalog = CATALOG_HEADER + """
                <cd>
                <title>T1</title>
                <artist>A1</artist>
                <country>FR</country>
                <company>C</company>
                <price>1</price>
                <year>2000</year>
                </cd>
                """ + CATALOG_FOOTER;
        String output = FREETLE_TRANSFORMER.run(catalog);
        org.junit.Assert.assertEquals(
                "<catalog>\n<cd>\n <title>T1</title>\n <artist>A1</artist>\n</cd></catalog>", output);
    }
}
