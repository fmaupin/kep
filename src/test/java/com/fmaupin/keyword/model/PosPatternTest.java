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

package com.fmaupin.keyword.model;

import static com.fmaupin.keyword.enumeration.PosCategory.ADJ;
import static com.fmaupin.keyword.enumeration.PosCategory.NOUN;
import static com.fmaupin.keyword.enumeration.PosCategory.VERB;
import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class PosPatternTest {

    @Test
    void bigramMatchesOnlyTheSameCategoriesInTheSameOrder() {
        BigramPosPattern pattern = new BigramPosPattern(1.5, NOUN, ADJ);

        assertThat(pattern.matches(NOUN, ADJ)).isTrue();
        assertThat(pattern.matches(ADJ, NOUN)).isFalse();
        assertThat(pattern.matches(NOUN, VERB)).isFalse();
    }

    @Test
    void trigramMatchesOnlyTheSameCategoriesInTheSameOrder() {
        TrigramPosPattern pattern = new TrigramPosPattern(1.8, NOUN, ADJ, ADJ);

        assertThat(pattern.matches(NOUN, ADJ, ADJ)).isTrue();
        assertThat(pattern.matches(ADJ, ADJ, ADJ)).isFalse();
        assertThat(pattern.matches(NOUN, NOUN, ADJ)).isFalse();
        assertThat(pattern.matches(NOUN, ADJ, NOUN)).isFalse();
    }
}
