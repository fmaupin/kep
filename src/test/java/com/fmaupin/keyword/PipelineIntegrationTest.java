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

import java.io.IOException;
import java.net.URISyntaxException;
import java.net.http.HttpClient;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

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

import com.fmaupin.keyword.model.BatchResult;
import com.fmaupin.keyword.model.DocumentPages;
import com.fmaupin.keyword.model.LocatedKeyword;
import com.fmaupin.keyword.service.DocumentBatchService;

/**
 * Runs the complete pipeline on the test PDF documents. Only Ollama is
 * replaced. The number of paragraphs and chunks is not checked: paragraph
 * breaks are not restored by the PDF extraction.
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
        String expected = texts(service.process(List.of(file), "fast")).getFirst();
        ollama.setLlmAnswer("[\"" + expected + "\", \"mot inventé\"]");

        BatchResult result = service.process(List.of(file), "quality");

        assertThat(texts(result)).containsExactly(expected);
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

    private void checkKeywords(BatchResult result, String file) {
        assertThat(result.processed()).isEqualTo(1);
        assertThat(result.keywords()).hasSizeBetween(5, 20)
                .allSatisfy(keyword -> assertThat(keyword.documents())
                        .containsExactly(new DocumentPages(file, List.of(1))));
        assertThat(texts(result)).doesNotHaveDuplicates();
    }

    private List<String> texts(BatchResult result) {
        return result.keywords().stream().map(LocatedKeyword::text).toList();
    }

    private List<String> stopWords(String language) throws URISyntaxException, IOException {
        return Files.readAllLines(Path.of(getClass().getResource("/" + language + "/stopwords.txt").toURI()));
    }

    private String resource(String name) throws URISyntaxException {
        return Path.of(getClass().getResource("/pdf/" + name).toURI()).toString();
    }
}
