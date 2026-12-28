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

import java.util.ArrayList;
import java.util.List;

import com.fmaupin.keyword.model.PageText;
import com.itextpdf.kernel.geom.LineSegment;
import com.itextpdf.kernel.pdf.PdfPage;
import com.itextpdf.kernel.pdf.canvas.parser.PdfTextExtractor;
import com.itextpdf.kernel.pdf.canvas.parser.data.TextRenderInfo;
import com.itextpdf.kernel.pdf.canvas.parser.listener.ITextChunkLocation;
import com.itextpdf.kernel.pdf.canvas.parser.listener.LocationTextExtractionStrategy;

/**
 * Extracts the text of a PDF page and measures the spacing between its lines. The
 * text is the one returned by the default extraction of iText.
 */
public final class PageTextExtractor {

    private PageTextExtractor() {
    }

    public static PageText extract(PdfPage page) {
        List<Double> lineSpacings = new ArrayList<>();
        String text = PdfTextExtractor.getTextFromPage(page, new LocationTextExtractionStrategy(
                (info, baseline) -> new MeasuredLocation(info, baseline, lineSpacings)));

        return new PageText(text, List.copyOf(lineSpacings));
    }

    /**
     * To build the text, iText compares each piece of text with the previous one,
     * in reading order, and starts a new line each time they are not on the same
     * line. The spacing is recorded at that moment.
     */
    private static final class MeasuredLocation extends TextLocation {

        private final List<Double> lineSpacings;

        private MeasuredLocation(TextRenderInfo text, LineSegment baseline, List<Double> lineSpacings) {
            super(text, baseline);
            this.lineSpacings = lineSpacings;
        }

        @Override
        public boolean sameLine(ITextChunkLocation previous) {
            boolean sameLine = super.sameLine(previous);

            if (!sameLine) {
                lineSpacings.add(lineSpacingFrom((TextLocation) previous));
            }

            return sameLine;
        }
    }
}
