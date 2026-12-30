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

package com.fmaupin.keyword.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import com.fmaupin.keyword.model.DocumentPages;
import com.fmaupin.keyword.model.LocatedKeyword;
import com.fmaupin.keyword.model.SourceDocument;

class KeywordLocationServiceTest {

    private final KeywordLocationService service = new KeywordLocationService();

    @ParameterizedTest
    @ValueSource(strings = {
            "Le rayonnement solaire est converti.",
            "RAYONNEMENT SOLAIRE",
            "le rayonnement   solaire",
            "le rayonnement\nsolaire",
            "le rayonnement « solaire »",
            "le rayonnement.solaire" })
    void findsExpressionRegardlessOfCaseSpacingAndIgnoredPunctuation(String page) {
        assertThat(findPages("rayonnement solaire", page)).containsExactly(1);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "rayonnement, solaire",
            "rayonnement ; solaire",
            "rayonnement : solaire",
            "rayonnement (solaire)",
            "Un rayonnement. Solaire ou non.",
            "Un rayonnement ? Solaire ou non.",
            "rayonnement très solaire",
            "solaire rayonnement" })
    void doesNotFindExpressionWhenWordsAreNotConsecutive(String page) {
        assertThat(findPages("rayonnement solaire", page)).isEmpty();
    }

    @ParameterizedTest
    @CsvSource({
            "eau, bateau",
            "eau, eaux",
            "trees, trace-trees" })
    void doesNotFindPartOfWord(String keyword, String page) {
        assertThat(findPages(keyword, page)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = { "L'énergie solaire", "L’énergie solaire" })
    void apostropheSeparatesWords(String page) {
        assertThat(findPages("énergie solaire", page)).containsExactly(1);
        assertThat(findPages("l'énergie solaire", page)).containsExactly(1);
    }

    @ParameterizedTest
    @ValueSource(strings = { "C++", "C#", "open-source" })
    void keepsSpecialCharactersInsideWords(String keyword) {
        assertThat(findPages(keyword, "C seul", "Du " + keyword + " ici")).containsExactly(2);
    }

    @Test
    void returnsSortedPagesWithoutDuplicates() {
        assertThat(findPages("silicium", "silicium, silicium", "verre", "silicium", "du silicium"))
                .containsExactly(1, 3, 4);
    }

    @Test
    void expressionSpanningTwoPagesBelongsToTheFirstOne() {
        assertThat(findPages("rayonnement solaire", "Le rayonnement", "solaire est mesuré."))
                .containsExactly(1);
    }

    @Test
    void findsExpressionsWithAPrepositionOrAnApostrophe() {
        assertThat(findPages("pompe à chaleur", "La pompe à chaleur chauffe.")).containsExactly(1);
        assertThat(findPages("budget d'acquisition", "Le budget d'acquisition", "le budget d\u2019acquisition"))
                .containsExactly(1, 2);
    }

    @Test
    void sentenceEndingWithThePagePreventsExpression() {
        assertThat(findPages("rayonnement solaire", "Le rayonnement.", "Solaire ou non."))
                .isEmpty();
    }

    @Test
    void keepsKeywordOrderAndReturnsNoDocumentWhenNotFound() {
        List<LocatedKeyword> located = service.locate(
                List.of("verre", "absent", "", "silicium"),
                List.of(new SourceDocument("a.pdf", List.of("silicium", "verre"))));

        assertThat(located).containsExactly(
                new LocatedKeyword("verre", List.of(new DocumentPages("a.pdf", List.of(2)))),
                new LocatedKeyword("absent", List.of()),
                new LocatedKeyword("", List.of()),
                new LocatedKeyword("silicium", List.of(new DocumentPages("a.pdf", List.of(1)))));
    }

    @Test
    void listsOnlyDocumentsContainingTheKeyword() {
        List<LocatedKeyword> located = service.locate(
                List.of("silicium"),
                List.of(
                        new SourceDocument("b.pdf", List.of("verre", "silicium")),
                        new SourceDocument("empty.pdf", List.of("")),
                        new SourceDocument("a.pdf", List.of("silicium"))));

        assertThat(located.getFirst().documents()).containsExactly(
                new DocumentPages("b.pdf", List.of(2)),
                new DocumentPages("a.pdf", List.of(1)));
    }

    private List<Integer> findPages(String keyword, String... pages) {
        return service.locate(List.of(keyword), List.of(new SourceDocument("a.pdf", List.of(pages))))
                .getFirst()
                .documents()
                .stream()
                .flatMap(document -> document.pages().stream())
                .toList();
    }
}
