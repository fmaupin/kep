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

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.springframework.test.util.ReflectionTestUtils;

import com.fmaupin.keyword.enumeration.ChunkStrategyTypeEnum;

@SuppressWarnings("null")
class ParagraphChunkStrategyTest {

    private final ParagraphChunkStrategy strategy = new ParagraphChunkStrategy();

    @BeforeEach
    void configure() {
        ReflectionTestUtils.setField(strategy, "minParagraphSize", 10);
        ReflectionTestUtils.setField(strategy, "maxParagraphsPerChunk", 2);
    }

    @ParameterizedTest
    @NullAndEmptySource
    void returnsNoChunkWithoutContent(String content) {
        assertThat(strategy.split(content)).isEmpty();
    }

    @Test
    void groupsParagraphsUpToTheMaximum() {
        assertThat(strategy.split("First paragraph.\n\nSecond paragraph.\n \nThird paragraph."))
                .containsExactly("First paragraph.\n\nSecond paragraph.", "Third paragraph.");
    }

    @Test
    void attachesShortParagraphsToTheNextOne() {
        assertThat(strategy.split("Title\n\nOther\n\nFirst paragraph.\n\nSecond paragraph.\n\nThird paragraph."))
                .containsExactly("Title\n\nOther\n\nFirst paragraph.", "Second paragraph.\n\nThird paragraph.");
    }

    @Test
    void attachesTheLastShortParagraphToThePreviousOne() {
        assertThat(strategy.split("First paragraph.\n\nEnd.")).containsExactly("First paragraph.\n\nEnd.");
    }

    @Test
    void keepsTextWithOnlyShortParagraphs() {
        assertThat(strategy.split("Short.")).containsExactly("Short.");
        assertThat(strategy.split(" \n ")).isEmpty();
    }

    @Test
    void hasItsOwnType() {
        assertThat(strategy.getStrategyType()).isEqualTo(ChunkStrategyTypeEnum.PARAGRAPH);
    }
}
