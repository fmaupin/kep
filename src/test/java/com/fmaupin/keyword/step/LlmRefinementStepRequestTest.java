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
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import com.fmaupin.keyword.OllamaStub;
import com.fmaupin.keyword.exceptions.KeywordException;
import com.fmaupin.keyword.model.ProcessingContext;

/**
 * Tests the exchanges with Ollama.
 */
class LlmRefinementStepRequestTest {

    private static final String BASE_URL = "http://ollama.test";
    private static final List<String> KEYWORDS = List.of("solar energy", "wind", "battery");

    private final HttpClient client = mock(HttpClient.class);

    @Test
    void doesNotCallTheLlmInFastMode() throws KeywordException {
        assertThat(refine(client, "fast", KEYWORDS)).isEqualTo(KEYWORDS);
        verifyNoInteractions(client);
    }

    @Test
    void keepsTheSelectionOfTheLlm() throws Exception {
        OllamaStub ollama = new OllamaStub(client);
        ollama.setLlmAnswer("Here is the list: [\"battery\", \"solar energy\"].");

        assertThat(refine(client, "quality", KEYWORDS)).containsExactly("battery", "solar energy");
        assertThat(ollama.urls()).containsExactly(BASE_URL + "/api/generate");
        assertThat(ollama.requests().getFirst().get("model").asString()).isEqualTo("qwen2.5:7b");
        assertThat(ollama.requests().getFirst().get("stream").asBoolean()).isFalse();
    }

    @Test
    void submitsTwentyKeywordsAndKeepsTheFirstTenWithoutValidAnswer() throws Exception {
        OllamaStub ollama = new OllamaStub(client);
        List<String> keywords = IntStream.range(0, 22).mapToObj(i -> "keyword-" + i).toList();

        assertThat(refine(client, "quality", keywords)).isEqualTo(keywords.subList(0, 10));
        assertThat(ollama.requests().getFirst().get("prompt").asString())
                .contains("keyword-19", "Select the 10 most").doesNotContain("keyword-20");
    }

    @Test
    void keepsAtMostTenKeywordsOfTheLlm() throws Exception {
        OllamaStub ollama = new OllamaStub(client);
        List<String> keywords = IntStream.range(0, 12).mapToObj(i -> "keyword-" + i).toList();
        ollama.setLlmAnswer(keywords.stream().collect(Collectors.joining("\", \"", "[\"", "\"]")));

        assertThat(refine(client, "quality", keywords)).isEqualTo(keywords.subList(0, 10));
    }

    @ParameterizedTest
    @ValueSource(strings = { "no list", "only [ here", "only ] here", "] reversed [" })
    void rejectsAnswerWithoutList(String answer) throws Exception {
        new OllamaStub(client).setLlmAnswer(answer);

        assertThatThrownBy(() -> refine(client, "quality", KEYWORDS))
                .isInstanceOf(KeywordException.class)
                .hasMessageStartingWith("No JSON array found in LLM response");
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
        ProcessingContext ctx = new ProcessingContext();
        ctx.setMode(mode);
        ctx.setKeywords(keywords);

        return new LlmRefinementStep(httpClient, BASE_URL).process(ctx).getKeywords();
    }
}
