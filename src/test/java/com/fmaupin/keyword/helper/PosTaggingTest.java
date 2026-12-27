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

import java.util.Arrays;
import java.util.List;
import java.util.function.Predicate;

import org.junit.jupiter.api.Test;

import com.fmaupin.keyword.enumeration.PosCategory;

class PosTaggingTest {

    @Test
    void recognizesEachCategory() {
        assertThat(matching(PosTagging::isNoun)).containsExactly(PosCategory.NOUN);
        assertThat(matching(PosTagging::isProperName)).containsExactly(PosCategory.PROPN);
        assertThat(matching(PosTagging::isAdjective)).containsExactly(PosCategory.ADJ);
        assertThat(matching(PosTagging::isVerb)).containsExactly(PosCategory.VERB, PosCategory.AUX);
        assertThat(matching(PosTagging::isDeterminer)).containsExactly(PosCategory.DET);
        assertThat(matching(PosTagging::isPronoun)).containsExactly(PosCategory.PRON);
        assertThat(matching(PosTagging::isAdverb)).containsExactly(PosCategory.ADV);
    }

    @Test
    void recognizesFunctionWords() {
        assertThat(matching(PosTagging::isFunctionWord)).containsExactlyInAnyOrder(
                PosCategory.DET, PosCategory.PRON, PosCategory.ADV,
                PosCategory.ADP, PosCategory.CONJ, PosCategory.AUX);
    }

    private List<PosCategory> matching(Predicate<PosCategory> predicate) {
        return Arrays.stream(PosCategory.values()).filter(predicate).toList();
    }
}
