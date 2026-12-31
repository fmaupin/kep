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
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.net.http.HttpClient;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.fmaupin.keyword.OllamaStub;
import com.fmaupin.keyword.exceptions.KeywordException;
import com.fmaupin.keyword.model.ProcessingContext;

/**
 * Tests the exchanges with Ollama.
 */
class LlmRefinementStepRequestTest {

    private static final String BASE_URL = "http://ollama.test";
    private static final String TEXT = "Solar energy, wind and batteries.";
    private static final List<String> KEYWORDS = List.of("solar energy", "wind", "battery");

    private final HttpClient client = mock(HttpClient.class);

    @Test
    void doesNotCallTheLlmInFastMode() throws KeywordException {
        assertThat(refine(client, "fast", KEYWORDS)).isEqualTo(KEYWORDS);
        verifyNoInteractions(client);
    }

    @Test
    void ranksTheKeywordsByScore() throws Exception {
        OllamaStub ollama = new OllamaStub(client);
        ollama.setUsefulness(Map.of("solar energy", 0.6, "wind", 0.2, "battery", 0.9));

        assertThat(refine(client, "quality", KEYWORDS)).containsExactly("battery", "solar energy", "wind");
        assertThat(ollama.urls()).hasSize(3).containsOnly(BASE_URL + "/api/generate");
        assertThat(ollama.requests()).allSatisfy(request -> {
            assertThat(request.get("model").asString()).isEqualTo("qwen2.5:7b");
            assertThat(request.get("stream").asBoolean()).isFalse();
            assertThat(request.get("logprobs").asBoolean()).isTrue();
            assertThat(request.get("options").get("num_predict").asInt()).isEqualTo(1);
        });
    }

    @Test
    void keepsTheOrderOfTheSelectionForCloseScores() throws Exception {
        new OllamaStub(client).setUsefulness(Map.of("solar energy", 0.90, "wind", 0.91, "battery", 0.89));

        assertThat(refine(client, "quality", KEYWORDS)).isEqualTo(KEYWORDS);
    }

    @Test
    void scoresTheOtherCandidatesAfterTheSelectedKeywordsWithoutVariants() throws Exception {
        OllamaStub ollama = new OllamaStub(client);
        ollama.setUsefulness(Map.of("heat pump", 0.8));

        assertThat(refine(client, "quality", KEYWORDS, List.of("wind", "Batteries", "winds", "heat pump"), TEXT))
                .containsExactly("heat pump", "solar energy", "wind", "battery", "Batteries");
        assertThat(ollama.scoredKeywords())
                .containsExactly("solar energy", "wind", "battery", "Batteries", "heat pump");
    }

    @Test
    void keepsAtMostTenKeywords() throws Exception {
        OllamaStub ollama = new OllamaStub(client);
        List<String> keywords = IntStream.range(0, 12).mapToObj(i -> "keyword-" + i).toList();

        assertThat(refine(client, "quality", keywords)).isEqualTo(keywords.subList(0, 10));
        assertThat(ollama.scoredKeywords()).isEqualTo(keywords);
    }

    @Test
    void submitsOnlyTheStartOfALongDocument() throws Exception {
        OllamaStub ollama = new OllamaStub(client);

        refine(client, "quality", List.of("wind"), List.of(), "x".repeat(2500) + "END");

        assertThat(ollama.requests().getFirst().get("prompt").asString())
                .contains("x".repeat(2500)).doesNotContain("END");
    }

    @Test
    void usesTheAnswerWhenOllamaReturnsNoProbability() throws Exception {
        OllamaStub ollama = new OllamaStub(client);
        ollama.setUsefulness(Map.of("wind", 0.6, "battery", 0.9));
        ollama.withoutProbabilities();

        assertThat(refine(client, "quality", KEYWORDS)).containsExactly("wind", "battery", "solar energy");
    }

    @Test
    void givesTheLowestScoreToAnUnexpectedAnswer() throws Exception {
        HttpClient unexpected = OllamaStub.clientReturning(200, """
                {"response": "Maybe", "logprobs": [{"top_logprobs": [{"token": "Maybe", "logprob": 0}]}]}
                """);

        assertThat(refine(unexpected, "quality", KEYWORDS)).isEqualTo(KEYWORDS);
    }

    @ParameterizedTest
    @CsvSource({
            "500, {}, Ollama has returned the status 500",
            "200, {}, No 'response' field in Ollama response",
            "200, not JSON, LLM refinement failed" })
    void rejectsInvalidAnswer(int status, String body, String message) throws Exception {
        HttpClient failing = OllamaStub.clientReturning(status, body);

        assertThatThrownBy(() -> refine(failing, "quality", KEYWORDS))
                .isInstanceOf(KeywordException.class)
                .hasMessageStartingWith(message.replace("''", "'"));
    }

    @Test
    void keepsKeywordsAndInterruptedStatusWhenInterrupted() throws IOException, InterruptedException, KeywordException {
        when(client.send(any(), any())).thenThrow(new InterruptedException());

        assertThat(refine(client, "quality", KEYWORDS)).isEqualTo(KEYWORDS);

        // also clears the status for the next tests
        assertThat(Thread.interrupted()).isTrue();
    }

    private List<String> refine(HttpClient httpClient, String mode, List<String> keywords) throws KeywordException {
        return refine(httpClient, mode, keywords, keywords, TEXT);
    }

    private List<String> refine(HttpClient httpClient, String mode, List<String> keywords, List<String> candidates,
            String text) throws KeywordException {
        ProcessingContext ctx = new ProcessingContext();
        ctx.setMode(mode);
        ctx.setText(text);
        ctx.setKeywords(keywords);
        ctx.setCandidates(candidates);

        return new LlmRefinementStep(httpClient, BASE_URL).process(ctx).getKeywords();
    }
}
