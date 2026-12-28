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

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;

import com.fmaupin.keyword.configuration.ChunkAnalysisProperties;
import com.fmaupin.keyword.model.TextAnalysisResult;

class TextAnalysisServiceTest {

    private final ChunkAnalysisProperties properties = new ChunkAnalysisProperties();
    private final TextAnalysisService service = new TextAnalysisService(
            properties, new DocumentAnalysisService(properties));

    @ParameterizedTest
    @NullAndEmptySource
    void returnsEmptyResultWithoutContent(String content) {
        assertThat(service.analyzeText(content)).isEqualTo(TextAnalysisResult.empty());
    }

    @Test
    void detectsHeadings() {
        TextAnalysisResult result = service.analyzeText("1. Principle\nthe cell produces a current\nof low voltage\nin the sun");

        assertThat(result.getHeadingRatio()).isEqualTo(0.25);
        assertThat(result.isHasStructuredFormat()).isTrue();
    }

    @Test
    void ignoresEmptyLines() {
        String text = "1. Principle\nthe cell produces a current\n- first\n- second";

        assertThat(service.analyzeText(text.replace("\n", "\n \n"))).isEqualTo(service.analyzeText(text));
    }

    @Test
    void detectsLists() {
        TextAnalysisResult result = service.analyzeText("- first\n- second\nlast line");

        assertThat(result.getHeadingRatio()).isZero();
        assertThat(result.getListItemRatio()).isEqualTo(2.0 / 3);
        assertThat(result.isHasStructuredFormat()).isTrue();
    }

    @Test
    void detectsDenseText() {
        // one long line: many words, few spaces, no variance
        assertThat(service.analyzeText("photovoltaic renewable electricity ".repeat(10)).isDenseText()).isTrue();
    }

    @Test
    void doesNotConsiderOtherTextsAsDense() {
        assertThat(service.analyzeText("two words").isDenseText()).isFalse();
        assertThat(service.analyzeText("a b c d e f g h").isDenseText()).isFalse();
        assertThat(service.analyzeText(
                "photovoltaic renewable electricity ".repeat(10) + "\nshort line").isDenseText()).isFalse();
    }
}
