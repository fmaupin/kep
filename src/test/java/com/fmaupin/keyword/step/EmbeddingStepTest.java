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

package com.fmaupin.keyword.step;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.net.http.HttpClient;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.IntStream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.fmaupin.keyword.LogCaptor;
import com.fmaupin.keyword.OllamaStub;
import com.fmaupin.keyword.exceptions.KeywordException;
import com.fmaupin.keyword.helper.DiskCache;
import com.fmaupin.keyword.model.ProcessingContext;

import ch.qos.logback.classic.Level;

class EmbeddingStepTest {

    private static final String BASE_URL = "http://ollama.test";

    @TempDir
    private Path directory;

    private final HttpClient client = mock(HttpClient.class);
    private OllamaStub ollama;
    private DiskCache cache;

    @BeforeEach
    void prepare() throws IOException, InterruptedException {
        ollama = new OllamaStub(client);
        cache = new DiskCache(directory);
    }

    @Test
    void requestsEmbeddingsInBatchesAndKeepsTheOrder() throws KeywordException {
        List<String> candidates = IntStream.range(0, 10).mapToObj(i -> "candidate".substring(i % 9) + i).toList();

        List<float[]> embeddings = embed(client, candidates);

        assertThat(embeddings).usingRecursiveComparison()
                .isEqualTo(candidates.stream().map(OllamaStub::embedding).toList());
        assertThat(ollama.urls()).containsOnly(BASE_URL + "/api/embed");
        assertThat(ollama.requests()).extracting(request -> request.get("input").size()).containsExactly(8, 2);
        assertThat(ollama.requests()).allMatch(request -> request.get("model").asString().equals("bge-m3"));
    }

    @Test
    void requestsOnlyCandidatesMissingFromTheCache() throws KeywordException {
        embed(client, List.of("solar energy"));

        List<float[]> embeddings = embed(client, List.of("wind", "solar energy"));

        assertThat(embeddings.getLast()).containsExactly(OllamaStub.embedding("solar energy"));
        assertThat(ollama.requests()).hasSize(2);
        assertThat(ollama.requests().getLast().get("input")).hasSize(1);
    }

    @Test
    void embedsTheChunksOfTheDocument() throws KeywordException {
        ProcessingContext ctx = new ProcessingContext();
        ctx.setCandidates(List.of("wind"));
        ctx.setChunks(List.of("The wind blows.", "The sun shines."));

        new EmbeddingStep(client, cache, BASE_URL).process(ctx);

        assertThat(ctx.getCandidateEmbeddings()).hasSize(1);
        assertThat(ctx.getChunkEmbeddings()).containsExactly(
                OllamaStub.embedding("The wind blows."), OllamaStub.embedding("The sun shines."));
    }

    @Test
    void failsWhenTheCacheCannotBeRead() throws IOException {
        cache = mock(DiskCache.class);
        when(cache.exists(any())).thenReturn(true);
        when(cache.load(any())).thenThrow(new IOException("unreadable"));

        assertThatThrownBy(() -> embed(client, List.of("wind")))
                .isInstanceOf(KeywordException.class)
                .hasMessage("Cache error")
                .hasRootCauseMessage("unreadable");
    }

    @Test
    void continuesWhenTheCacheCannotBeWritten() throws IOException, KeywordException {
        cache = mock(DiskCache.class);
        doThrow(new IOException("disk full")).when(cache).save(any(), any());

        try (LogCaptor logs = new LogCaptor(EmbeddingStep.class, Level.INFO)) {
            assertThat(embed(client, List.of("wind"))).hasSize(1);
            assertThat(logs.messages(Level.WARN)).containsExactly("Cache save failed");
        }
    }

    @Test
    void acceptsValuesWithoutDecimals() throws IOException, InterruptedException, KeywordException {
        HttpClient integers = OllamaStub.clientReturning(200, "{\"embeddings\":[[0, 0.5, -1]]}");

        assertThat(embed(integers, List.of("wind"))).singleElement().isEqualTo(new float[] { 0f, 0.5f, -1f });
    }

    @Test
    void failsWhenTheAnswerHasNoEmbeddings() throws IOException, InterruptedException {
        HttpClient failing = OllamaStub.clientReturning(404, "{\"error\":\"model not found\"}");

        assertThatThrownBy(() -> embed(failing, List.of("wind")))
                .hasMessage("Batch embedding failed")
                .rootCause().hasMessageContaining("model not found");
    }

    @Test
    void restoresTheInterruptedStatus() throws IOException, InterruptedException {
        HttpClient interrupted = mock(HttpClient.class);
        when(interrupted.send(any(), any())).thenThrow(new InterruptedException());

        assertThatThrownBy(() -> embed(interrupted, List.of("wind"))).hasMessage("Batch embedding interrupted");

        // also clears the status for the next tests
        assertThat(Thread.interrupted()).isTrue();
    }

    private List<float[]> embed(HttpClient httpClient, List<String> candidates) throws KeywordException {
        ProcessingContext ctx = new ProcessingContext();
        ctx.setCandidates(candidates);
        ctx.setChunks(List.of());

        return new EmbeddingStep(httpClient, cache, BASE_URL).process(ctx).getCandidateEmbeddings();
    }
}
