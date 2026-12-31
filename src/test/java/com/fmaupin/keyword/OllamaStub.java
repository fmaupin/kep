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

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodySubscriber;
import java.net.http.HttpResponse.BodySubscribers;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Flow;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Replaces the answers of Ollama on a mocked HTTP client, and records the
 * requests sent.
 */
public final class OllamaStub {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final Pattern SCORED_KEYWORD = Pattern.compile("Extracted expression: \"(.*)\"");

    private final List<String> urls = new ArrayList<>();
    private final List<JsonNode> requests = new ArrayList<>();

    private Map<String, Double> usefulness = Map.of();
    private boolean withProbabilities = true;

    /**
     * Embeddings are computed from the text, so that the same text always has the
     * same vector.
     */
    public OllamaStub(HttpClient client) throws IOException, InterruptedException {
        doAnswer(invocation -> answer(invocation.getArgument(0))).when(client).send(any(), any());
    }

    /**
     * Probability that the LLM finds each keyword useful, 0 for the others.
     */
    public void setUsefulness(Map<String, Double> usefulness) {
        this.usefulness = usefulness;
    }

    /**
     * Answers like the versions of Ollama that do not return the probabilities.
     */
    public void withoutProbabilities() {
        this.withProbabilities = false;
    }

    /**
     * Keywords scored by the LLM, in the order of the requests.
     */
    public List<String> scoredKeywords() {
        return requests.stream().filter(request -> request.has("prompt")).map(OllamaStub::scoredKeyword).toList();
    }

    public List<String> urls() {
        return urls;
    }

    public List<JsonNode> requests() {
        return requests;
    }

    public static float[] embedding(String text) {
        return new float[] { 10f, text.length() % 5, text.charAt(0) % 3 };
    }

    /**
     * Creates a client that always returns the same answer.
     */
    public static HttpClient clientReturning(int status, String body) throws IOException, InterruptedException {
        HttpClient client = mock(HttpClient.class);
        HttpResponse<Object> response = response(status, body);
        when(client.send(any(), any())).thenReturn(response);

        return client;
    }

    private HttpResponse<Object> answer(HttpRequest request) throws IOException {
        JsonNode body = MAPPER.readTree(readBody(request));
        urls.add(request.uri().toString());
        requests.add(body);

        if (request.uri().getPath().equals("/api/generate")) {
            return response(200, MAPPER.writeValueAsString(score(scoredKeyword(body))));
        }

        List<float[]> embeddings = new ArrayList<>();
        body.get("input").forEach(text -> embeddings.add(embedding(text.asString())));

        return response(200, MAPPER.writeValueAsString(Map.of("embeddings", embeddings)));
    }

    private Map<String, Object> score(String keyword) {
        double yes = usefulness.getOrDefault(keyword, 0.0);
        String answer = yes > 0.5 ? "Yes" : "No";

        if (!withProbabilities) {
            return Map.of("response", answer);
        }

        // the other answers have no effect on the score
        return Map.of("response", answer, "logprobs", List.of(Map.of("top_logprobs", List.of(
                Map.of("token", "Yes", "logprob", Math.log(0.5 * Math.max(yes, 1e-9))),
                Map.of("token", " no", "logprob", Math.log(0.5 * Math.max(1.0 - yes, 1e-9))),
                Map.of("token", "Maybe", "logprob", Math.log(0.5))))));
    }

    private static String scoredKeyword(JsonNode request) {
        Matcher matcher = SCORED_KEYWORD.matcher(request.get("prompt").asString());

        if (!matcher.find()) {
            throw new IllegalArgumentException("No keyword in the prompt");
        }

        return matcher.group(1);
    }

    @SuppressWarnings("unchecked")
    private static HttpResponse<Object> response(int status, String body) {
        HttpResponse<Object> response = mock(HttpResponse.class);
        when(response.statusCode()).thenReturn(status);
        when(response.body()).thenReturn(body);

        return response;
    }

    private static String readBody(HttpRequest request) {
        BodySubscriber<String> subscriber = BodySubscribers.ofString(StandardCharsets.UTF_8);

        request.bodyPublisher().orElseThrow().subscribe(new Flow.Subscriber<>() {
            @Override
            public void onSubscribe(Flow.Subscription subscription) {
                subscriber.onSubscribe(subscription);
            }

            @Override
            public void onNext(ByteBuffer item) {
                subscriber.onNext(List.of(item));
            }

            @Override
            public void onError(Throwable error) {
                subscriber.onError(error);
            }

            @Override
            public void onComplete() {
                subscriber.onComplete();
            }
        });

        return subscriber.getBody().toCompletableFuture().join();
    }
}
