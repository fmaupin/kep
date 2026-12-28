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

import java.util.List;
import java.util.OptionalDouble;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.fmaupin.keyword.model.PageText;

/**
 * This class is responsible for restoring the paragraph breaks of a document,
 * from the spacing between its lines.
 *
 * Paragraphs marked only by an indentation, without additional spacing, are not
 * detected, nor are those of a document where no paragraph has several lines.
 */
@Service
public class ParagraphService {

    /**
     * Below this value, the lines overlap: it is a superscript or a subscript.
     */
    private static final double MIN_LINE_SPACING = 0.9;

    /**
     * Spacings that differ by less than 10 % are considered equal.
     */
    private static final double SPACING_TOLERANCE = 1.1;

    private static final double MIN_SHARE_OF_LINES = 0.1;
    private static final int MIN_NUMBER_OF_LINES = 2;

    private final double spacingRatio;

    /**
     * @param spacingRatio a paragraph starts when the spacing exceeds the usual
     *                     line spacing of the document multiplied by this ratio
     */
    public ParagraphService(@Value("${pdf.paragraph.spacing-ratio:1.3}") double spacingRatio) {
        this.spacingRatio = spacingRatio;
    }

    /**
     * @return the text of each page, with an empty line between paragraphs
     */
    public List<String> restoreParagraphs(List<PageText> pages) {
        OptionalDouble usualSpacing = findUsualSpacing(pages);

        if (usualSpacing.isEmpty()) {
            return pages.stream().map(page -> page.text()).toList();
        }

        double maxSpacing = usualSpacing.getAsDouble() * spacingRatio;

        return pages.stream().map(page -> separateParagraphs(page, maxSpacing)).toList();
    }

    /**
     * The usual spacing is the smallest one that is frequent in the document. The
     * most frequent one would be wrong for a document made of short paragraphs: it
     * would be the spacing between paragraphs.
     */
    private OptionalDouble findUsualSpacing(List<PageText> pages) {
        double[] spacings = pages.stream()
                .flatMap(page -> page.lineSpacings().stream())
                .mapToDouble(spacing -> spacing)
                .filter(spacing -> spacing >= MIN_LINE_SPACING)
                .sorted()
                .toArray();
        double minCount = Math.max(MIN_NUMBER_OF_LINES, spacings.length * MIN_SHARE_OF_LINES);
        int end = 0;

        for (int start = 0; start < spacings.length; start++) {
            while (end < spacings.length && spacings[end] <= spacings[start] * SPACING_TOLERANCE) {
                end++;
            }

            if (end - start >= minCount) {
                return OptionalDouble.of(spacings[(start + end - 1) / 2]);
            }
        }

        return OptionalDouble.empty();
    }

    private String separateParagraphs(PageText page, double maxSpacing) {
        String[] lines = page.text().split("\n", -1);

        // a line break inside a piece of text: the spacings do not match the lines
        if (lines.length != page.lineSpacings().size() + 1) {
            return page.text();
        }

        StringBuilder text = new StringBuilder(lines[0]);

        for (int i = 1; i < lines.length; i++) {
            text.append(page.lineSpacings().get(i - 1) > maxSpacing ? "\n\n" : "\n").append(lines[i]);
        }

        return text.toString();
    }
}
