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
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import com.fmaupin.keyword.enumeration.ChunkStrategyTypeEnum;
import com.fmaupin.keyword.exceptions.KeywordException;
import com.fmaupin.keyword.model.ProcessingContext;
import com.fmaupin.keyword.model.TextAnalysisResult;
import com.fmaupin.keyword.service.TextAnalysisService;
import com.fmaupin.keyword.strategy.ChunkStrategy;

/**
 * Each strategy is replaced by a fake one returning its own name.
 */
@SuppressWarnings("null")
class ChunkingStepTest {

    private static final String CONTENT = "Long enough content";

    private final TextAnalysisService analysisService = mock(TextAnalysisService.class);
    private final TextAnalysisResult analysis = TextAnalysisResult.empty();
    private final ChunkingStep step = new ChunkingStep(
            Arrays.stream(ChunkStrategyTypeEnum.values()).map(ChunkingStepTest::strategy).toList(),
            analysisService);

    @BeforeEach
    void configure() {
        ReflectionTestUtils.setField(step, "minContentSize", 10);
        when(analysisService.analyzeText(anyString())).thenReturn(analysis);
    }

    @Test
    void usesFixedSizeForMissingOrShortContent() throws KeywordException {
        assertThat(chunk(null)).containsExactly("FIXED_SIZE");
        assertThat(chunk("Short")).containsExactly("FIXED_SIZE");
    }

    @Test
    void usesSectionsWithHeadings() throws KeywordException {
        analysis.setHeadingRatio(0.2);

        assertThat(chunk(CONTENT)).containsExactly("SECTION");
    }

    @Test
    void usesParagraphsWithLists() throws KeywordException {
        analysis.setHasStructuredFormat(true);

        assertThat(chunk(CONTENT)).containsExactly("PARAGRAPH");
    }

    @Test
    void usesAdaptiveStrategyForDenseText() throws KeywordException {
        analysis.setDenseText(true);

        assertThat(chunk(CONTENT)).containsExactly("ADAPTIVE");
    }

    @Test
    void usesFixedSizeWithoutSpecificStructure() throws KeywordException {
        assertThat(chunk(CONTENT)).containsExactly("FIXED_SIZE");
    }

    @Test
    void rejectsUnavailableStrategy() {
        ChunkingStep incomplete = new ChunkingStep(
                List.of(strategy(ChunkStrategyTypeEnum.SECTION)), analysisService);

        assertThatThrownBy(() -> incomplete.createChunks(CONTENT, ChunkStrategyTypeEnum.ADAPTIVE))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Unknown strategy: ADAPTIVE. Available strategies: SECTION");
    }

    private List<String> chunk(String text) throws KeywordException {
        ProcessingContext ctx = new ProcessingContext();
        ctx.setText(text);

        return step.process(ctx).getChunks();
    }

    private static ChunkStrategy strategy(ChunkStrategyTypeEnum type) {
        return new ChunkStrategy() {
            @Override
            public List<String> split(String content) {
                return List.of(type.name());
            }

            @Override
            public ChunkStrategyTypeEnum getStrategyType() {
                return type;
            }
        };
    }
}
