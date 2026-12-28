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

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.util.ReflectionTestUtils;

import com.fmaupin.keyword.enumeration.ChunkStrategyTypeEnum;

@SuppressWarnings("null")
class SectionChunkStrategyTest {

    private final SectionChunkStrategy strategy = new SectionChunkStrategy();

    @BeforeEach
    void configure() {
        ReflectionTestUtils.setField(strategy, "minSectionSize", 20);
        ReflectionTestUtils.setField(strategy, "maxSectionSize", 100);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = { "", " \n " })
    void returnsNoChunkWithoutContent(String content) {
        assertThat(strategy.split(content)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = { "# ", "2. ", "2.1 ", "B) ", "- ", "IV. " })
    void startsNewChunkAtEachSection(String marker) {
        List<String> chunks = strategy.split(
                "Introduction of the document.\n" + marker + "Storage of the solar energy");

        assertThat(chunks).hasSize(2);
        assertThat(chunks.getFirst()).isEqualTo("Introduction of the document.");
        assertThat(chunks.getLast()).startsWith(marker.trim()).endsWith("Storage of the solar energy");
    }

    @Test
    void ignoresBlankContentBeforeTheFirstSection() {
        // a control character is removed by trim() but is not a space for the pattern
        assertThat(strategy.split("\u0001\n1. Storage of the solar energy"))
                .singleElement().asString().endsWith("1. Storage of the solar energy");
    }

    @Test
    void groupsSectionsBelowTheMinimumSize() {
        assertThat(strategy.split("1. Solar\n2. Storage of the energy"))
                .singleElement().asString().contains("1. Solar", "2. Storage of the energy");
    }

    @Test
    void addsTheEndOfTheDocumentToTheLastChunkWhenItIsTooSmall() {
        List<String> chunks = strategy.split(
                "Introduction of the document.\n1. Storage of the solar energy\n2. Wind");

        assertThat(chunks).hasSize(2);
        assertThat(chunks.getFirst()).isEqualTo("Introduction of the document.");
        assertThat(chunks.getLast()).contains("1. Storage of the solar energy").endsWith("2. Wind");
    }

    @Test
    void keepsDocumentBelowTheMinimumSize() {
        assertThat(strategy.split("Solar energy")).containsExactly("Solar energy");
    }

    @Test
    void splitsLargeSectionByParagraphs() {
        String first = "The solar panels produce electricity.";
        String second = "The battery stores the electricity.";
        String third = "The grid distributes the electricity.";

        assertThat(strategy.split(String.join("\n\n", first, second, third)))
                .containsExactly(first, second, third);
    }

    @Test
    void groupsShortParagraphsOfLargeSection() {
        String last = "x".repeat(50);
        String large = "Solar energy.\n\n" + last + "\n\n" + "y".repeat(50);

        assertThat(strategy.split(large))
                .containsExactly("Solar energy.\n\n" + last, "y".repeat(50));
        assertThat(strategy.split("a".repeat(22) + "\n\n" + "b".repeat(20) + "\n\n" + "c".repeat(70)))
                .containsExactly("a".repeat(22) + "\n\n" + "b".repeat(20), "c".repeat(70));
    }

    @Test
    void keepsTheHeaderOfLargeSectionInItsOwnChunk() {
        String content = "# " + "Solar energy storage. ".repeat(6).trim();

        assertThat(strategy.split(content)).containsExactly("#", content);
    }

    @Test
    void hasItsOwnType() {
        assertThat(strategy.getStrategyType()).isEqualTo(ChunkStrategyTypeEnum.SECTION);
    }
}
