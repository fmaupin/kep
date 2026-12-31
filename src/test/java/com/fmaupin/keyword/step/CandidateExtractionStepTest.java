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

import static com.fmaupin.keyword.enumeration.PosCategory.ADJ;
import static com.fmaupin.keyword.enumeration.PosCategory.ADP;
import static com.fmaupin.keyword.enumeration.PosCategory.AUX;
import static com.fmaupin.keyword.enumeration.PosCategory.DET;
import static com.fmaupin.keyword.enumeration.PosCategory.NOUN;
import static com.fmaupin.keyword.enumeration.PosCategory.PROPN;
import static com.fmaupin.keyword.enumeration.PosCategory.VERB;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.fmaupin.keyword.LogCaptor;
import com.fmaupin.keyword.enumeration.PosCategory;
import com.fmaupin.keyword.exceptions.KeywordException;
import com.fmaupin.keyword.model.CandidateStats;
import com.fmaupin.keyword.model.ProcessingContext;
import com.fmaupin.keyword.model.Token;
import com.fmaupin.keyword.service.PosTaggerService;

import ch.qos.logback.classic.Level;

class CandidateExtractionStepTest {

    private final PosTaggerService tagger = mock(PosTaggerService.class);
    private final CandidateExtractionStep step = new CandidateExtractionStep(tagger);

    // ---- real POS models ----

    @Test
    void extractsFrenchCandidates() throws KeywordException {
        List<String> candidates = extract(new CandidateExtractionStep(new PosTaggerService()), "fr",
                "Le rayonnement solaire varie selon la saison. Les panneaux solaires captent le rayonnement solaire.");

        assertThat(candidates).contains("rayonnement solaire").doesNotContain("Le", "la", "selon");
    }

    @Test
    void extractsEnglishCandidates() throws KeywordException {
        List<String> candidates = extract(new CandidateExtractionStep(new PosTaggerService()), "en",
                "The electrical grid needs storage. A reliable electrical grid is expensive.");

        assertThat(candidates).contains("electrical grid").doesNotContain("The", "is", "needs");
    }

    @Test
    void extractsFrenchLinkedNouns() throws KeywordException {
        List<String> candidates = extract(new CandidateExtractionStep(new PosTaggerService()), "fr",
                "La pompe à chaleur est silencieuse. Le plancher chauffant utilise l'eau.");

        assertThat(candidates).contains("pompe à chaleur", "plancher chauffant", "eau");
    }

    @Test
    void extractsEnglishNounSequences() throws KeywordException {
        List<String> candidates = extract(new CandidateExtractionStep(new PosTaggerService()), "en",
                "The storage tank is full. The source code is available.");

        assertThat(candidates).contains("storage tank", "source code");
    }

    // ---- chosen categories ----

    @Test
    void keepsOnlyNounsAndProperNamesAsSingleWords() throws KeywordException {
        tag(Map.of("turbine", NOUN, "Ollama", PROPN, "rotates", VERB, "purple", ADJ));

        assertThat(extract("turbine, Ollama, rotates, purple")).containsExactlyInAnyOrder("turbine", "Ollama");
    }

    @Test
    void ignoresShortGenericStopAndNumericWords() throws KeywordException {
        tag(Map.of());

        assertThat(extract("ab, the, " + genericTerm() + ", 2026, turbine")).containsExactly("turbine");
    }

    @Test
    void ignoresExpressionsWithInvalidWords() throws KeywordException {
        tag(Map.of("purple", ADJ));

        for (String invalid : List.of("x", "the", "2026")) {
            assertThat(extract("purple " + invalid)).isEmpty();
            assertThat(extract(invalid + " purple")).isEmpty();
            assertThat(extract("turbine purple " + invalid)).containsExactly("turbine purple");
        }
    }

    @Test
    void acceptsGenericWordsOnlyWithASpecificWord() throws KeywordException {
        String generic = genericTerm();
        tag(Map.of("purple", ADJ));

        assertThat(extract("purple " + generic)).containsExactly("purple " + generic);
        assertThat(extract(generic + " turbine")).containsExactly(generic + " turbine");
        assertThat(extract(generic + " " + generic)).isEmpty();
    }

    @Test
    void acceptsNounSequencesOnlyInEnglish() throws KeywordException {
        tag(Map.of("purple", ADJ, "green", ADJ));

        assertThat(extract("turbine tower")).containsExactly("turbine tower");
        assertThat(extract("purple green turbine")).contains("green turbine");
        assertThat(extract(step, "fr", "turbine tower")).containsExactlyInAnyOrder("turbine", "tower");
    }

    @Test
    void joinsFrenchNounsWithLinkWords() throws KeywordException {
        tag(Map.of("à", ADP, "de", ADP, "d'", ADP, "local", ADJ, "urbain", ADJ, "tourne", VERB, "Ollama", PROPN));

        assertThat(extractFrench("pompe à énergie")).containsExactly("pompe à énergie");
        assertThat(extractFrench("budget d\u2019acquisition")).containsExactly("budget d'acquisition");
        assertThat(extractFrench("serveur de Ollama")).containsExactly("serveur de Ollama");
        assertThat(extractFrench("plan local d'urbanisme")).containsExactly("plan local d'urbanisme");
        assertThat(extractFrench("jardin de pluie urbain")).containsExactly("jardin de pluie urbain");
        assertThat(extractFrench("jardin de pluie tourne")).containsExactly("jardin de pluie");
    }

    @Test
    void ignoresInvalidFrenchLinks() throws KeywordException {
        tag(Map.of("de", ADP, "local", ADJ, "tourne", VERB));

        assertThat(extractFrench("de jardin")).containsExactly("jardin");
        assertThat(extractFrench("local de jardin")).containsExactly("jardin");
        assertThat(extractFrench("tourne de jardin")).containsExactly("jardin");
        assertThat(extractFrench("jardin de tourne")).containsExactly("jardin");
        assertThat(extractFrench("jardin, de pluie")).containsExactlyInAnyOrder("jardin", "pluie");
        assertThat(extractFrench("jardin de 2026")).containsExactly("jardin");
    }

    @Test
    void acceptsFrenchParticiplesAfterANoun() throws KeywordException {
        tag(Map.of("chauffant", VERB, "végétalisées", VERB, "tourne", VERB));

        assertThat(extractFrench("plancher chauffant")).containsExactly("plancher chauffant");
        assertThat(extractFrench("toitures végétalisées")).containsExactly("toitures végétalisées");
        assertThat(extractFrench("turbine tourne")).containsExactly("turbine");
        assertThat(extractFrench("tourne chauffant")).isEmpty();
        assertThat(extract("turbine chauffant")).containsExactly("turbine");
    }

    @Test
    void separatesFrenchElidedWords() throws KeywordException {
        tag(Map.of("l'", DET));

        assertThat(extractFrench("l'électricité, aujourd'hui")).contains("électricité").doesNotContain("l'électricité");
    }

    @Test
    void acceptsOnlyKnownPatterns() throws KeywordException {
        tag(Map.of("purple", ADJ, "green", ADJ, "spins", VERB, "any", DET, "shall", AUX, "Ollama", PROPN));

        assertThat(extract("purple green")).isEmpty();
        assertThat(extract("purple turbine")).containsExactly("purple turbine");
        assertThat(extract("turbine purple green")).containsExactly("turbine purple green");
        assertThat(extract("turbine shall")).containsExactly("turbine");
        assertThat(extract("Ollama Ollama")).containsExactly("Ollama Ollama");
        assertThat(extract("purple Ollama")).containsExactly("Ollama");
        assertThat(extract("spins turbine any")).containsExactly("turbine");
    }

    @Test
    void doesNotCrossPunctuation() throws KeywordException {
        tag(Map.of("purple", ADJ, "green", ADJ));

        for (char c : ",;:()[]{}/|!?\"".toCharArray()) {
            assertThat(extract("purple" + c + "turbine")).containsExactly("turbine");
            assertThat(extract("turbine purple" + c + "green")).containsExactly("turbine purple");
        }

        assertThat(extract("purple.turbine")).containsExactly("purple turbine");
    }

    @Test
    void keepsSpecialCharactersOfTechnicalTerms() throws KeywordException {
        tag(Map.of());

        assertThat(extract("open-source, C++, abc#, l'eau")).containsExactlyInAnyOrder(
                "open-source", "C++", "abc#", "l'eau");
    }

    @Test
    void countsCandidateOncePerChunk() throws KeywordException {
        tag(Map.of());
        ProcessingContext once = context("en", "turbine, turbine");
        ProcessingContext twice = context("en", "turbine", "turbine");

        assertThat(step.process(twice).getCandidateScores().get("turbine"))
                .isGreaterThan(step.process(once).getCandidateScores().get("turbine"));
    }

    @Test
    void selectsAtMostFiftyCandidates() throws KeywordException {
        tag(Map.of());
        String text = IntStream.range(0, 60).mapToObj(i -> "word" + i).collect(Collectors.joining(", "));

        assertThat(extract(text)).hasSize(50);
    }

    @Test
    void ignoresTextWithoutWords() throws KeywordException {
        tag(Map.of());

        assertThat(extract("...")).isEmpty();
    }

    @Test
    void ignoresSentenceWithMissingTags() throws KeywordException {
        when(tagger.tagCategories(any(), any())).thenReturn(new PosCategory[0]);

        try (LogCaptor logs = new LogCaptor(CandidateExtractionStep.class, Level.INFO)) {
            assertThat(extract("turbine")).isEmpty();
            assertThat(logs.messages(Level.WARN)).singleElement().asString().contains("0 tags for 1 tokens");
        }
    }

    @ParameterizedTest
    @ValueSource(strings = { "DEBUG", "INFO" })
    void logsExpressionsOnlyInDebug(String level) throws KeywordException {
        tag(Map.of("purple", ADJ));

        try (LogCaptor logs = new LogCaptor(CandidateExtractionStep.class, Level.valueOf(level))) {
            extract("purple turbine");
            assertThat(logs.messages(Level.DEBUG)).hasSize(level.equals("DEBUG") ? 1 : 0);
        }
    }

    @Test
    void rejectsUnsupportedLanguage() {
        assertThatThrownBy(() -> extract(step, "de", "Wort"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Unsupported language: de");
        assertThatThrownBy(() -> step.resolveGenericTerms("de"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Unsupported language: de");
    }

    // ---- ranking ----

    @Test
    void removesUselessCandidates() {
        assertThat(rank(
                stats("ab", 1, 1, 1, 1.0),
                stats("solar", 2, 1, 1, 1.5),
                stats("no category", 2, 1, 1, 0.0),
                stats("never seen", 2, 0, 0, 1.5),
                stats("weak once", 2, 1, 1, 1.35))).isEmpty();
    }

    @Test
    void keepsWeakExpressionsSeenSeveralTimes() {
        assertThat(rank(stats("weak twice", 2, 2, 1, 1.35))).containsExactly("weak twice");
        assertThat(rank(stats("weak chunks", 2, 1, 2, 1.35))).containsExactly("weak chunks");
    }

    @Test
    void keepsOnlyTheBestOfOverlappingExpressions() {
        assertThat(rank(
                stats("machine learning", 2, 5, 1, 1.5),
                stats("machine learning model", 3, 1, 1, 1.5),
                stats("learning", 1, 6, 1, 0.85),
                stats("Machine  Learning", 2, 1, 1, 1.5),
                stats("learning machine", 2, 1, 1, 1.5),
                stats("battery", 1, 1, 1, 0.85)))
                .containsExactly("machine learning", "learning machine", "battery");
        assertThat(rank(
                stats("deep learning model", 3, 5, 1, 1.5),
                stats("deep learning", 2, 1, 1, 1.5),
                stats("deep model", 2, 1, 1, 1.5)))
                .containsExactly("deep learning model", "deep model");
    }

    @Test
    void keepsAnExpressionAlsoUsedOutsideTheBestOne() {
        assertThat(rank(
                stats("cancer treatment", 2, 5, 1, 1.5),
                stats("cancer", 1, 7, 1, 0.85)))
                .containsExactly("cancer treatment", "cancer");
    }

    @Test
    void keepsALongerExpressionOnlyWhenRepeated() {
        assertThat(rank(
                stats("source code", 2, 9, 1, 1.5),
                stats("source code licence", 3, 2, 1, 1.5),
                stats("source code owner", 3, 1, 1, 1.5)))
                .containsExactly("source code", "source code licence");
        assertThat(rank(
                stats("eau potable", 2, 9, 1, 1.5),
                stats("l'eau potable", 2, 2, 1, 1.5)))
                .containsExactly("eau potable");
    }

    @Test
    void doesNotPenalizeFrequentSingleWords() {
        assertThat(step.score(stats("energy", 1, 5, 1, 1.0)))
                .isGreaterThan(step.score(stats("energy", 1, 4, 1, 1.0)));
        assertThat(rank(
                stats("cancer", 1, 20, 5, 0.85),
                stats("local study", 2, 1, 1, 1.4)))
                .containsExactly("cancer", "local study");
    }

    @Test
    void appliesNoBonusToLongerExpressions() {
        assertThat(step.score(stats("a b c d", 4, 1, 1, 1.0)))
                .isLessThan(step.score(stats("a b c", 3, 1, 1, 1.0)));
    }

    @Test
    void nonAdjacentWordsCannotFormAnExpression() {
        List<Token> tokens = List.of(new Token("solar", false), new Token("energy", false), new Token("grid", true));

        assertThat(step.hasHardBoundary(tokens, 0, 1)).isFalse();
        assertThat(step.hasHardBoundary(tokens, 1, 2)).isTrue();
        assertThat(step.hasHardBoundary(tokens, -1, 0)).isTrue();
        assertThat(step.hasHardBoundary(tokens, 2, 3)).isTrue();
        assertThat(step.hasHardBoundary(tokens, 0, 2)).isTrue();
    }

    // ---- resources ----

    @Test
    void readsNormalizedTerms() {
        assertThat(CandidateExtractionStep.readTerms(
                new ByteArrayInputStream("Été\n\n  the \n".getBytes(StandardCharsets.UTF_8))))
                .containsExactlyInAnyOrder("été", "the");
    }

    @Test
    void usesNoTermWhenTheResourceIsMissing() {
        assertThat(CandidateExtractionStep.loadFile("/missing.txt")).isEmpty();
    }

    @Test
    void failsWhenTheResourceCannotBeRead() throws IOException {
        InputStream input = mock(InputStream.class);
        when(input.readAllBytes()).thenThrow(new IOException("unreadable"));

        assertThatThrownBy(() -> CandidateExtractionStep.readTerms(input))
                .isInstanceOf(IllegalStateException.class)
                .hasRootCauseMessage("unreadable");
    }

    /**
     * Words are nouns unless another category is given.
     */
    private void tag(Map<String, PosCategory> categories) {
        when(tagger.tagCategories(any(), any())).thenAnswer(invocation -> Arrays
                .stream(invocation.<String[]>getArgument(0))
                .map(word -> categories.getOrDefault(word, NOUN))
                .toArray(PosCategory[]::new));
    }

    private String genericTerm() {
        return CandidateExtractionStep.loadFile("/en/generic-terms.txt").stream()
                .filter(term -> term.matches("[a-z]{4,}"))
                .sorted()
                .findFirst()
                .orElseThrow();
    }

    private List<String> extract(String text) throws KeywordException {
        return extract(step, "en", text);
    }

    private List<String> extractFrench(String text) throws KeywordException {
        return extract(step, "fr", text);
    }

    private List<String> extract(CandidateExtractionStep extraction, String language, String text)
            throws KeywordException {
        return extraction.process(context(language, text)).getCandidates();
    }

    private ProcessingContext context(String language, String... chunks) {
        ProcessingContext ctx = new ProcessingContext();
        ctx.setLanguage(language);
        ctx.setChunks(List.of(chunks));

        return ctx;
    }

    private CandidateStats stats(String term, int size, int frequency, int chunkFrequency, double quality) {
        CandidateStats stats = new CandidateStats(term, size, quality);
        stats.setFrequency(frequency);
        stats.setChunkFrequency(chunkFrequency);

        return stats;
    }

    private List<String> rank(CandidateStats... candidates) {
        Map<String, CandidateStats> byTerm = new HashMap<>();
        Arrays.stream(candidates).forEach(candidate -> byTerm.put(candidate.getTerm(), candidate));

        return step.topCandidateStats(byTerm, 50).stream()
                .map(stats -> stats.getTerm())
                .toList();
    }
}
