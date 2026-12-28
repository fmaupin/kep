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

package com.fmaupin.keyword.strategy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.util.ReflectionTestUtils;

import com.fmaupin.keyword.LogCaptor;
import com.fmaupin.keyword.enumeration.ChunkStrategyTypeEnum;
import com.fmaupin.keyword.model.TextAnalysisResult;
import com.fmaupin.keyword.service.TextAnalysisService;

import ch.qos.logback.classic.Level;

@SuppressWarnings("null")
class AdaptiveChunkStrategyTest {

    private static final String CONTENT = "Some content";

    private final TextAnalysisService analysisService = mock(TextAnalysisService.class);
    private final ParagraphChunkStrategy paragraphStrategy = mock(ParagraphChunkStrategy.class);
    private final FixedSizeChunkStrategy fixedSizeStrategy = mock(FixedSizeChunkStrategy.class);
    private final AdaptiveChunkStrategy strategy = new AdaptiveChunkStrategy(
            analysisService, paragraphStrategy, fixedSizeStrategy);

    private final TextAnalysisResult analysis = TextAnalysisResult.empty();

    @BeforeEach
    void configure() {
        ReflectionTestUtils.setField(strategy, "minSize", 500);
        ReflectionTestUtils.setField(strategy, "maxSize", 2000);
        when(analysisService.analyzeText(anyString())).thenReturn(analysis);
        when(paragraphStrategy.split(CONTENT)).thenReturn(List.of("paragraph"));
        when(fixedSizeStrategy.split(CONTENT, 750)).thenReturn(List.of("dense"));
        when(fixedSizeStrategy.split(CONTENT, 1400)).thenReturn(List.of("light"));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = { "", "  " })
    void returnsNoChunkWithoutContent(String content) {
        assertThat(strategy.split(content)).isEmpty();
    }

    @Test
    void usesParagraphsForStructuredText() {
        analysis.setHasStructuredFormat(true);

        assertThat(strategy.split(CONTENT)).containsExactly("paragraph");
    }

    @ParameterizedTest
    @ValueSource(strings = { "DEBUG", "INFO" })
    void adaptsTheSizeToTheDensity(String level) {
        try (LogCaptor logs = new LogCaptor(AdaptiveChunkStrategy.class, Level.valueOf(level))) {
            analysis.setDenseText(true);
            assertThat(strategy.split(CONTENT)).containsExactly("dense");

            analysis.setDenseText(false);
            assertThat(strategy.split(CONTENT)).containsExactly("light");

            assertThat(logs.messages(Level.DEBUG)).hasSize(level.equals("DEBUG") ? 2 : 0);
        }
    }

    @Test
    void hasItsOwnType() {
        assertThat(strategy.getStrategyType()).isEqualTo(ChunkStrategyTypeEnum.ADAPTIVE);
    }
}
