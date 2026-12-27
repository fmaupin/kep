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
import org.junit.jupiter.params.provider.ValueSource;

import com.fmaupin.keyword.configuration.ChunkAnalysisProperties;
import com.fmaupin.keyword.model.DocumentAnalysisResult;

class DocumentAnalysisServiceTest {

    private final ChunkAnalysisProperties properties = new ChunkAnalysisProperties();
    private final DocumentAnalysisService service = new DocumentAnalysisService(properties);

    @ParameterizedTest
    @NullAndEmptySource
    void returnsEmptyResultWithoutContent(String content) {
        assertThat(service.analyzeDocument(content)).isEqualTo(DocumentAnalysisResult.empty());
    }

    @ParameterizedTest
    @ValueSource(strings = { "a\tb\tc", "a|b|c", "a,b,c" })
    void detectsTables(String row) {
        DocumentAnalysisResult result = service.analyzeDocument(row + "\n\n" + row + "\nplain text");

        assertThat(result.isTableContent()).isTrue();
        assertThat(result.getTableRatio()).isEqualTo(0.5);
    }

    @Test
    void ignoresTablesWhenDetectionIsDisabled() {
        properties.getDocument().setFormatDetection(false);

        assertThat(service.analyzeDocument("a|b|c").isTableContent()).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = { "a.png", "a.jpg", "a.jpeg", "a.gif", "a.bmp", "a.svg", "<img", "![a](b)" })
    void detectsImages(String line) {
        assertThat(service.analyzeDocument(line).isImageContent()).isTrue();
    }

    @Test
    void detectsFormatting() {
        assertThat(service.analyzeDocument("**bold**").isHasSpecialFormatting()).isTrue();
    }

    @Test
    void detectsNothingInPlainText() {
        DocumentAnalysisResult result = service.analyzeDocument("The wind blows.\nThe park produces.");

        assertThat(result).isEqualTo(DocumentAnalysisResult.empty());
    }
}
