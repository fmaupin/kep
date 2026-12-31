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
import static org.assertj.core.api.Assertions.within;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;

import com.fmaupin.keyword.model.ProcessingContext;
import com.fmaupin.keyword.step.KeywordSelectionStep.Scored;

class KeywordSelectionStepTest {

    private static final float[] VECTOR = { 1f, 0f };

    private final KeywordSelectionStep step = new KeywordSelectionStep();

    @Test
    void selectsNothingWithoutCandidatesOrEmbeddings() {
        assertThat(select(null, List.of(VECTOR), Map.of())).isEmpty();
        assertThat(select(List.of("wind"), null, Map.of())).isEmpty();
        assertThat(select(List.of(), List.of(VECTOR), Map.of())).isEmpty();
        assertThat(select(List.of("wind"), List.of(), Map.of())).isEmpty();
    }

    @Test
    void rejectsDifferentNumbersOfCandidatesAndEmbeddings() {
        assertThatThrownBy(() -> select(List.of("wind", "sun"), List.of(VECTOR), Map.of()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Candidate/embedding size mismatch: candidates=2, embeddings=1");
    }

    @Test
    void ranksFirstTheBestLexicalScoreAtEqualMeaning() {
        assertThat(select(List.of("wind", "Solar  Energy"), List.of(VECTOR, VECTOR),
                Map.of("wind", 1.0, "solar energy", 2.0)))
                .containsExactly("Solar  Energy", "wind");
    }

    @Test
    void removesCandidatesFarFromTheDocument() {
        assertThat(select(List.of("sun", "light", "invoice"),
                List.of(VECTOR, VECTOR, new float[] { -1f, 0f }), Map.of("sun", 1.0)))
                .containsExactlyInAnyOrder("sun", "light");
    }

    @Test
    void ignoresMissingLexicalScores() {
        assertThat(select(List.of("wind"), List.of(VECTOR), null)).containsExactly("wind");
        assertThat(select(List.of("wind"), List.of(VECTOR), Map.of())).containsExactly("wind");
        assertThat(select(List.of("wind"), List.of(VECTOR), Map.of("wind", 0.0))).containsExactly("wind");
    }

    @Test
    void selectsAtMostTwentyKeywords() {
        List<String> candidates = IntStream.range(0, 25).mapToObj(i -> "keyword-" + i).toList();

        assertThat(select(candidates, candidates.stream().map(c -> VECTOR).toList(), Map.of()))
                .hasSize(20).doesNotHaveDuplicates();
    }

    @Test
    void prefersDiversityToCloseMeanings() {
        List<Scored> pool = List.of(
                scored("solar energy", 0.90, 1f, 0f),
                scored("solar power", 0.89, 1f, 0.01f),
                scored("battery", 0.80, 0f, 1f));

        assertThat(step.mmr(pool, 2)).containsExactly("solar energy", "battery");
        assertThat(step.mmr(pool, 5)).hasSize(3);
    }

    @Test
    void stopsWhenNoScoreCanBeCompared() {
        assertThat(step.mmr(List.of(scored("wind", Double.NaN, 1f, 0f)), 1)).isEmpty();
    }

    @Test
    void comparesEachCandidateWithTheClosestChunk() {
        List<float[]> chunks = List.of(VECTOR, new float[] { 0f, 1f });

        assertThat(step.semanticRelevances(List.of(VECTOR, new float[] { 0f, 2f }, new float[] { 1f, 1f }), chunks))
                .containsExactly(new double[] { 1.0, 1.0, Math.sqrt(0.5) }, within(1e-6));
    }

    @Test
    void expressesTheRelevanceRelativeToTheBestCandidate() {
        assertThat(step.semanticRelevances(List.of(new float[] { 1f, 1f }, new float[] { 1f, 3f }), List.of(VECTOR)))
                .containsExactly(new double[] { 1.0, Math.sqrt(0.2) }, within(1e-6));
    }

    @Test
    void givesNoRelevanceWithoutSimilarChunk() {
        assertThat(step.semanticRelevances(List.of(VECTOR), List.of())).containsExactly(0.0);
        assertThat(step.semanticRelevances(List.of(VECTOR), List.of(new float[] { -1f, 0f }))).containsExactly(0.0);
    }

    @Test
    void computesCosineSimilarity() {
        assertThat(step.cosine(VECTOR, new float[] { 2f, 0f })).isCloseTo(1.0, within(1e-6));
        assertThat(step.cosine(VECTOR, new float[] { 0f, 1f })).isZero();
        assertThat(step.cosine(VECTOR, new float[2])).isZero();
        assertThat(step.cosine(new float[2], VECTOR)).isZero();
        assertThatThrownBy(() -> step.cosine(VECTOR, new float[1])).hasMessage("Embedding dimension mismatch");
    }

    private Scored scored(String term, double relevance, float... embedding) {
        return new Scored(term, relevance, relevance, relevance, embedding);
    }

    private List<String> select(List<String> candidates, List<float[]> embeddings, Map<String, Double> scores) {
        ProcessingContext ctx = new ProcessingContext();
        ctx.setCandidates(candidates);
        ctx.setCandidateEmbeddings(embeddings);
        ctx.setChunkEmbeddings(List.of(VECTOR));
        ctx.setCandidateScores(scores == null ? null : new HashMap<>(scores));

        return step.process(ctx).getKeywords();
    }
}
