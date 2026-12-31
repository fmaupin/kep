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

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class KeywordVariantTest {

    @ParameterizedTest
    @CsvSource(quoteCharacter = '"', value = {
            "Solar  Panels, solar panel",
            "panneaux solaires, panneau solaire",
            "l'eau potable, eau potable",
            "réseau d'eau, réseau eau",
            "gas, gas",
            "aujourd'hui, aujourd'hui" })
    void givesTheSameKeyToTheVariants(String keyword, String key) {
        assertThat(KeywordVariant.key(keyword)).isEqualTo(key);
    }
}
