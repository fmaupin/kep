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

package com.fmaupin.keyword.helper;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.fmaupin.keyword.model.BatchResult;
import com.fmaupin.keyword.model.DocumentPages;
import com.fmaupin.keyword.model.FailedDocument;
import com.fmaupin.keyword.model.LocatedKeyword;

class SynthesisFormatterTest {

    @Test
    void formatsDocumentsKeywordsAndTotalTime() {
        BatchResult result = new BatchResult(
                2,
                List.of(new FailedDocument("notes.pdf", "Input file does not exist")),
                List.of(
                        new LocatedKeyword("énergie solaire", List.of(
                                new DocumentPages("meteo.pdf", List.of(1, 3, 4)),
                                new DocumentPages("climat.pdf", List.of(2)))),
                        new LocatedKeyword("effet de serre", List.of(
                                new DocumentPages("climat.pdf", List.of(1, 5))))));

        assertThat(SynthesisFormatter.format(result, 8450)).containsExactly(
                "\n==== SYNTHESIS ====",
                "Documents: 2 processed, 1 failed",
                "Failed: notes.pdf (Input file does not exist)",
                "\n==== KEYWORDS ====",
                "énergie solaire | meteo.pdf | pages 1, 3, 4",
                "                | climat.pdf | page 2",
                "effet de serre  | climat.pdf | pages 1, 5",
                "\n==== GLOBAL BENCHMARK ====",
                "Total time: 8450 ms");
    }

    @Test
    void indicatesThatNoKeywordWasFound() {
        assertThat(SynthesisFormatter.format(new BatchResult(0, List.of(), List.of()), 5))
                .contains("Documents: 0 processed, 0 failed", "No keyword found");
    }
}
