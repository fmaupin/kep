/*
 * Keyword Extractor
 *
 * Copyright (C) 2026 Fabrice Maupin
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 *
 * See the GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program.
 * If not, see <https://www.gnu.org/licenses/>.
 */

package com.fmaupin.keyword;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.URISyntaxException;
import java.net.http.HttpClient;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import com.fmaupin.keyword.exceptions.KeywordException;
import com.fmaupin.keyword.model.BatchResult;
import com.fmaupin.keyword.model.DocumentPages;
import com.fmaupin.keyword.model.ProcessingContext;
import com.fmaupin.keyword.service.DocumentBatchService;
import com.fmaupin.keyword.step.ChunkingStep;
import com.fmaupin.keyword.step.PdfParsingStep;

/**
 * Runs the complete pipeline on the test PDF documents. Only Ollama is
 * replaced.
 */
@SpringBootTest(webEnvironment = WebEnvironment.NONE)
@DirtiesContext
class PipelineIntegrationTest {

    @TempDir
    private static Path cacheDirectory;

    @MockitoBean
    private HttpClient client;

    @Autowired
    private DocumentBatchService service;

    @Autowired
    private PdfParsingStep pdfParsingStep;

    @Autowired
    private ChunkingStep chunkingStep;

    private OllamaStub ollama;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("cache.embeddings.directory", cacheDirectory::toString);
        registry.add("ollama.base-url", () -> "http://ollama.test");
    }

    @BeforeEach
    void replaceOllama() throws IOException, InterruptedException {
        ollama = new OllamaStub(client);
    }

    @Test
    void extractsFrenchKeywords() throws URISyntaxException, IOException {
        String file = resource("sample-fr.pdf");

        BatchResult result = service.process(List.of(file), "fast");

        checkKeywords(result, file);
        assertThat(texts(result)).doesNotContainAnyElementsOf(stopWords("fr"));
        assertThat(ollama.urls()).doesNotContain("http://ollama.test/api/generate");
    }

    @Test
    void extractsEnglishKeywords() throws URISyntaxException, IOException {
        String file = resource("sample-en.pdf");

        BatchResult result = service.process(List.of(file), "fast");

        checkKeywords(result, file);
        assertThat(texts(result)).doesNotContainAnyElementsOf(stopWords("en"));
    }

    @Test
    void refinesKeywordsInQualityMode() throws URISyntaxException {
        String file = resource("sample-fr.pdf");
        String expected = texts(service.process(List.of(file), "fast")).getLast();
        ollama.setUsefulness(Map.of(expected, 0.9));

        BatchResult result = service.process(List.of(file), "quality");

        checkKeywords(result, file);
        assertThat(texts(result)).hasSize(10).startsWith(expected);
        assertThat(ollama.urls()).contains("http://ollama.test/api/generate");
    }

    @Test
    void continuesAfterDocumentWithoutText() throws URISyntaxException {
        String valid = resource("sample-en.pdf");

        BatchResult result = service.process(List.of(resource("no-text.pdf"), valid), "fast");

        assertThat(result.failed()).singleElement()
                .satisfies(failed -> assertThat(failed.cause()).isEqualTo("No text found in PDF"));
        checkKeywords(result, valid);
    }

    @Test
    void splitsLongSectionsByParagraphs() throws KeywordException {
        String paragraph = "The storage tank keeps the rainwater away from light and heat. ".repeat(10).trim();

        ProcessingContext ctx = parseAndSplit("1. Storage", paragraph, paragraph, paragraph, paragraph, paragraph,
                paragraph, "2. Uses", paragraph);

        assertThat(ctx.getText().split("\n\n")).hasSize(9);
        assertThat(ctx.getChunks()).hasSize(5).allSatisfy(chunk -> assertThat(chunk).hasSizeLessThan(1500));
    }

    @Test
    void splitsListsByParagraphsWithoutLosingText() throws KeywordException {
        String shortItem = "- The storage tank keeps the rainwater away from light";
        String longItem = shortItem + " and heat, and an underground tank protects the water quality during the summer";
        String[] items = IntStream.range(0, 20).mapToObj(i -> i % 2 == 0 ? longItem : shortItem).toArray(String[]::new);

        ProcessingContext ctx = parseAndSplit(items);

        assertThat(ctx.getText().split("\n\n")).hasSize(20);
        // each short item is attached to the next long one, then they are grouped by five
        assertThat(ctx.getChunks()).hasSize(2);
        assertThat(String.join("\n\n", ctx.getChunks())).isEqualTo(ctx.getText());
    }

    private ProcessingContext parseAndSplit(String... paragraphs) throws KeywordException {
        ProcessingContext ctx = new ProcessingContext();
        ctx.setInputStream(new ByteArrayInputStream(PdfFixtures.createPdfWithParagraphs(10, paragraphs)));

        return chunkingStep.process(pdfParsingStep.process(ctx));
    }

    private void checkKeywords(BatchResult result, String file) {
        assertThat(result.processed()).isEqualTo(1);
        assertThat(result.keywords()).hasSizeBetween(5, 20)
                .allSatisfy(keyword -> assertThat(keyword.documents())
                        .containsExactly(new DocumentPages(file, List.of(1))));
        assertThat(texts(result)).doesNotHaveDuplicates();
    }

    private List<String> texts(BatchResult result) {
        return result.keywords().stream().map(keyword -> keyword.text()).toList();
    }

    private List<String> stopWords(String language) throws URISyntaxException, IOException {
        return Files.readAllLines(Path.of(getClass().getResource("/" + language + "/stopwords.txt").toURI()));
    }

    private String resource(String name) throws URISyntaxException {
        return Path.of(getClass().getResource("/pdf/" + name).toURI()).toString();
    }
}
