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

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.springframework.test.util.ReflectionTestUtils;

import com.fmaupin.keyword.enumeration.ChunkStrategyTypeEnum;

@SuppressWarnings("null")
class FixedSizeChunkStrategyTest {

    private final FixedSizeChunkStrategy strategy = new FixedSizeChunkStrategy();

    @ParameterizedTest
    @NullAndEmptySource
    void returnsNoChunkWithoutContent(String content) {
        assertThat(strategy.split(content, 10)).isEmpty();
    }

    @Test
    void cutsBetweenWords() {
        assertThat(strategy.split("solar energy storage", 14)).containsExactly("solar energy", "storage");
    }

    @Test
    void cutsWordLongerThanTheChunk() {
        assertThat(strategy.split("photovoltaic", 5)).containsExactly("photo", "volta", "ic");
    }

    @Test
    void usesConfiguredSizeByDefault() {
        ReflectionTestUtils.setField(strategy, "defaultChunkSize", 7);

        assertThat(strategy.split("solar energy")).containsExactly("solar", "energy");
        assertThat(strategy.getStrategyType()).isEqualTo(ChunkStrategyTypeEnum.FIXED_SIZE);
    }
}
