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

import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

class LlmRefinementStepTest {

    private static final List<String> SUBMITTED = List.of(
            "Module solaire", "solaire photovoltaïque", "silicium cristallin");

    @Test
    void keepsSubmittedKeywordsInTheOrderReturnedByTheLlm() {
        assertThat(LlmRefinementStep.keepSubmittedKeywords(
                List.of("silicium cristallin", "Module solaire"), SUBMITTED))
                .containsExactly("silicium cristallin", "Module solaire");
    }

    @Test
    void ignoresCaseAndSpacingAndKeepsSubmittedForm() {
        assertThat(LlmRefinementStep.keepSubmittedKeywords(
                List.of(" module  SOLAIRE "), SUBMITTED))
                .containsExactly("Module solaire");
    }

    @Test
    void removesDuplicates() {
        assertThat(LlmRefinementStep.keepSubmittedKeywords(
                List.of("Module solaire", "module solaire"), SUBMITTED))
                .containsExactly("Module solaire");
    }

    @Test
    void rejectsExpressionsMadeUpFromSubmittedWords() {
        assertThat(LlmRefinementStep.keepSubmittedKeywords(
                List.of("module solaire photovoltaïque", "module", "silicium cristallin"), SUBMITTED))
                .containsExactly("silicium cristallin");
    }

    @Test
    void returnsEmptyListWhenNothingIsValid() {
        assertThat(LlmRefinementStep.keepSubmittedKeywords(
                Arrays.asList("éolienne", null), SUBMITTED))
                .isEmpty();
    }
}
