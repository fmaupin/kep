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

import com.fmaupin.keyword.model.DocumentPages;
import com.fmaupin.keyword.model.LocatedKeyword;

class KeywordFormatterTest {

    @Test
    void formatsSinglePage() {
        assertThat(KeywordFormatter.format(List.of(new LocatedKeyword("silicium",
                List.of(new DocumentPages("C:\\documents\\meteo.pdf", List.of(2)))))))
                .containsExactly("silicium | C:\\documents\\meteo.pdf | page 2");
    }

    @Test
    void formatsSeveralPages() {
        assertThat(KeywordFormatter.format(List.of(new LocatedKeyword("énergie solaire",
                List.of(new DocumentPages("C:\\documents\\meteo.pdf", List.of(1, 3, 4)))))))
                .containsExactly("énergie solaire | C:\\documents\\meteo.pdf | pages 1, 3, 4");
    }

    @Test
    void displaysKeywordOnlyOnFirstLineForSeveralDocuments() {
        assertThat(KeywordFormatter.format(List.of(new LocatedKeyword("verre",
                List.of(new DocumentPages("a.pdf", List.of(1)), new DocumentPages("b.pdf", List.of(2, 3)))))))
                .containsExactly(
                        "verre | a.pdf | page 1",
                        "      | b.pdf | pages 2, 3");
    }

    @Test
    void formatsKeywordNotFound() {
        assertThat(KeywordFormatter.format(List.of(new LocatedKeyword("verre", List.of()))))
                .containsExactly("verre | page not found");
    }

    @Test
    void alignsKeywordsOnTheLongestOne() {
        assertThat(KeywordFormatter.format(List.of(
                new LocatedKeyword("verre", List.of(new DocumentPages("a.pdf", List.of(1)))),
                new LocatedKeyword("énergie solaire", List.of()))))
                .containsExactly(
                        "verre           | a.pdf | page 1",
                        "énergie solaire | page not found");
    }
}
