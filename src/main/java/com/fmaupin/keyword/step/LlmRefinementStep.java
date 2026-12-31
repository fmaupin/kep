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

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import com.fmaupin.keyword.exceptions.KeywordException;
import com.fmaupin.keyword.helper.KeywordVariant;
import com.fmaupin.keyword.model.ProcessingContext;
import com.fmaupin.keyword.pipeline.PipelineStep;

import lombok.extern.slf4j.Slf4j;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * This class is responsible for refining the list of candidate keywords
 * extracted from a document using a large language model (LLM).
 */
@Component
@Order(6)
@Slf4j
public class LlmRefinementStep implements PipelineStep<ProcessingContext, ProcessingContext> {

    private static final int MAX_KEYWORDS = 10;

    /**
     * The start of the document is enough to know its subject.
     */
    private static final int MAX_EXCERPT_LENGTH = 2500;

    /**
     * Two close scores are considered as equal: the order of the previous step is
     * then kept.
     */
    private static final double SCORE_PRECISION = 0.05;

    /**
     * Number of possible first words returned with their probability.
     */
    private static final int TOP_ANSWERS = 8;

    private static final String PROMPT = """
            Document:
            %s

            A useful keyword names a precise subject, object, technique, organisation or concept of this document, \
            that a reader could type in a search engine. A bad keyword is too generic, truncated, badly formed \
            (words that do not belong together), or off topic.

            Extracted expression: "%s"
            Is it a useful keyword? Answer Yes or No.
            """;

    private final ObjectMapper mapper = new ObjectMapper();
    private final HttpClient client;
    private final URI uri;

    public LlmRefinementStep(
            HttpClient client,
            @Value("${ollama.base-url:http://localhost:11434}") String baseUrl) {
        this.client = client;
        this.uri = URI.create(baseUrl + "/api/generate");
    }

    @Override
    public ProcessingContext process(ProcessingContext ctx) throws KeywordException {
        if (!"quality".equalsIgnoreCase(ctx.getMode())) {
            return ctx;
        }

        ctx.getBenchmark().start();

        try {
            ctx.setKeywords(bestKeywords(ctx));
        } catch (IOException | JacksonException e) {
            throw new KeywordException("LLM refinement failed", e);
        } catch (InterruptedException e) {
            log.warn("LLM refinement interrupted", e);
            Thread.currentThread().interrupt();
        }

        ctx.getBenchmark().end("Llm refinement");

        return ctx;
    }

    private List<String> bestKeywords(ProcessingContext ctx)
            throws IOException, InterruptedException, KeywordException {
        String excerpt = ctx.getText().substring(0, Math.min(MAX_EXCERPT_LENGTH, ctx.getText().length()));
        Collection<String> keywords = withoutVariants(ctx.getKeywords(), ctx.getCandidates());
        Map<String, Long> scores = new HashMap<>();

        for (String keyword : keywords) {
            double probability = usefulness(excerpt, keyword);

            log.debug("LLM score: {} [{}]", keyword, probability);
            scores.put(keyword, Math.round(probability / SCORE_PRECISION));
        }

        List<String> best = keywords.stream()
                .sorted(Comparator.comparing(scores::get, Comparator.reverseOrder()))
                .limit(MAX_KEYWORDS)
                .toList();

        log.info("LLM refinement: {} candidates scored, keywords: {}", keywords.size(), best);

        return best;
    }

    /**
     * The selected keywords come first, then the other candidates. Only the first
     * variant of a keyword is kept.
     */
    private static Collection<String> withoutVariants(List<String> keywords, List<String> candidates) {
        Map<String, String> byKey = new LinkedHashMap<>();

        Stream.concat(keywords.stream(), candidates.stream())
                .forEach(keyword -> byKey.putIfAbsent(KeywordVariant.key(keyword), keyword));

        return byKey.values();
    }

    /**
     * Asks the LLM whether a keyword is useful, and returns the probability of a
     * positive answer, from 0 to 1.
     */
    private double usefulness(String excerpt, String keyword)
            throws IOException, InterruptedException, KeywordException {
        String body = mapper.writeValueAsString(Map.of(
                "model", "qwen2.5:7b",
                "prompt", PROMPT.formatted(excerpt, keyword),
                "stream", false,
                "logprobs", true,
                "top_logprobs", TOP_ANSWERS,
                "options", Map.of("temperature", 0, "num_predict", 1)));

        HttpRequest request = HttpRequest.newBuilder()
                .uri(uri)
                .timeout(Duration.ofSeconds(120))
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .header("Content-Type", "application/json")
                .build();

        HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());

        if (response.statusCode() != 200) {
            throw new KeywordException("Ollama has returned the status " + response.statusCode()
                    + " : " + response.body());
        }

        JsonNode json = mapper.readTree(response.body());

        if (!json.path("response").isString()) {
            throw new KeywordException("No 'response' field in Ollama response : " + response.body());
        }

        JsonNode answers = json.path("logprobs").path(0).path("top_logprobs");

        // Ollama returns the probabilities since version 0.12.11
        return answers.isEmpty()
                ? isAnswer(json.path("response"), "yes") ? 1.0 : 0.0
                : positiveShare(answers);
    }

    /**
     * Share of "yes" in the answers "yes" and "no".
     */
    private static double positiveShare(JsonNode answers) {
        double yes = 0.0;
        double no = 0.0;

        for (JsonNode answer : answers) {
            double probability = Math.exp(answer.path("logprob").asDouble());

            if (isAnswer(answer.path("token"), "yes")) {
                yes += probability;
            } else if (isAnswer(answer.path("token"), "no")) {
                no += probability;
            }
        }

        return yes > 0.0 ? yes / (yes + no) : 0.0;
    }

    private static boolean isAnswer(JsonNode text, String expected) {
        return text.asString().trim().toLowerCase(Locale.ROOT).equals(expected);
    }
}
