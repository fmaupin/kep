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

import com.fmaupin.keyword.model.PageText;

class ParagraphServiceTest {

    private final ParagraphService service = new ParagraphService(1.3);

    @Test
    void addsAnEmptyLineWhereTheSpacingIsLarger() {
        assertThat(restore(new PageText("a\nb\nc\nd", List.of(1.2, 1.7, 1.2)))).containsExactly("a\nb\n\nc\nd");
    }

    @Test
    void usesTheConfiguredRatio() {
        List<PageText> pages = List.of(new PageText("a\nb\nc\nd", List.of(1.2, 1.7, 1.2)));

        assertThat(new ParagraphService(1.5).restoreParagraphs(pages)).containsExactly("a\nb\nc\nd");
    }

    @Test
    void usesTheSpacingOfTheWholeDocument() {
        PageText cover = new PageText("a\nb\nc", List.of(2.0, 2.0));
        PageText body = new PageText("d\ne\nf", List.of(1.2, 1.2));

        assertThat(restore(cover, body)).containsExactly("a\n\nb\n\nc", "d\ne\nf");
    }

    @Test
    void separatesParagraphsThatAreMostlyOneLine() {
        assertThat(restore(new PageText("a\nb\nc\nd\ne\nf", List.of(1.2, 1.9, 1.9, 1.9, 1.25))))
                .containsExactly("a\nb\n\nc\n\nd\n\ne\nf");
    }

    @Test
    void ignoresOverlappingLinesAndUnknownSpacings() {
        assertThat(restore(new PageText("a\n1\nb\nc\n2\nd\ne", List.of(0.3, 1.2, 1.8, 0.3, 0.0, 1.2))))
                .containsExactly("a\n1\nb\n\nc\n2\nd\ne");
    }

    @Test
    void keepsTheTextWithoutUsualSpacing() {
        assertThat(restore(new PageText("a\nb\nc", List.of(1.2, 5.0)))).containsExactly("a\nb\nc");
        assertThat(restore(new PageText("a", List.of()))).containsExactly("a");
        assertThat(restore()).isEmpty();
    }

    @Test
    void keepsThePageWhenTheSpacingsDoNotMatchTheLines() {
        assertThat(restore(new PageText("a\nb\nc\nd\ne", List.of(1.2, 1.7, 1.2)))).containsExactly("a\nb\nc\nd\ne");
    }

    private List<String> restore(PageText... pages) {
        return service.restoreParagraphs(List.of(pages));
    }
}
