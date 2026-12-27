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

class KeywordMergeServiceTest {

    private final KeywordMergeService service = new KeywordMergeService();

    @Test
    void keepsDocumentOrderThenKeywordOrder() {
        assertThat(service.merge(List.of(List.of("verre", "acier"), List.of("bois", "acier", "argile"))))
                .containsExactly("verre", "acier", "bois", "argile");
    }

    @Test
    void ignoresCaseAndSpacingAndKeepsFirstForm() {
        assertThat(service.merge(List.of(List.of("Énergie solaire"), List.of("énergie  SOLAIRE"))))
                .containsExactly("Énergie solaire");
    }

    @Test
    void returnsEmptyListWithoutDocument() {
        assertThat(service.merge(List.of())).isEmpty();
    }
}
