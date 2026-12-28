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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.fmaupin.keyword.model.PageText;
import com.itextpdf.io.font.constants.StandardFonts;
import com.itextpdf.kernel.font.PdfFontFactory;
import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.PdfReader;
import com.itextpdf.kernel.pdf.PdfWriter;
import com.itextpdf.kernel.pdf.canvas.PdfCanvas;
import com.itextpdf.kernel.pdf.canvas.parser.PdfTextExtractor;

class PageTextExtractorTest {

    @ParameterizedTest
    @ValueSource(strings = { "sample-fr.pdf", "sample-en.pdf", "no-text.pdf" })
    void returnsTheSameTextAsTheDefaultExtraction(String file) throws IOException {
        try (InputStream input = getClass().getResourceAsStream("/pdf/" + file)) {
            checkSameText(input.readAllBytes());
        }
    }

    @Test
    void returnsTheSameTextForSuperscriptsRotatedAndSpacedText() throws IOException {
        PageText page = checkSameText(draw(canvas -> canvas
                .setTextMatrix(50, 700).showText("Grid")
                .setTextMatrix(90, 700).showText("current")
                .setTextMatrix(125, 700).showText("s")
                .setTextMatrix(110, 700).showText("overlap")
                .setTextMatrix(160, 705).showText("1")
                .setTextMatrix(50, 680).showText("Second line")
                .setTextMatrix(0, 1, -1, 0, 30, 400).showText("Rotated text")));

        assertThat(page.text()).contains("Grid current", "Second line", "Rotated text");
    }

    @Test
    void measuresTheSpacingRelativeToTheFontHeight() throws IOException {
        PageText small = extract(draw(canvas -> canvas
                .setTextMatrix(50, 700).showText("one")
                .setTextMatrix(50, 685).showText("two")
                .setTextMatrix(50, 655).showText("three")));
        PageText large = extract(draw(canvas -> canvas
                .setTextMatrix(2, 0, 0, 2, 50, 700).showText("one")
                .setTextMatrix(2, 0, 0, 2, 50, 670).showText("two")));

        assertThat(small.text()).isEqualTo("one\ntwo\nthree");
        assertThat(small.lineSpacings()).hasSize(2);
        assertThat(small.lineSpacings().get(1)).isCloseTo(2 * small.lineSpacings().get(0), within(0.01));
        assertThat(large.lineSpacings().getFirst()).isCloseTo(small.lineSpacings().getFirst(), within(0.01));
    }

    private interface Drawing {
        void draw(PdfCanvas canvas);
    }

    private byte[] draw(Drawing drawing) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();

        try (PdfDocument document = new PdfDocument(new PdfWriter(output))) {
            PdfCanvas canvas = new PdfCanvas(document.addNewPage());
            canvas.beginText().setFontAndSize(PdfFontFactory.createFont(StandardFonts.HELVETICA), 11);
            drawing.draw(canvas);
            canvas.endText();
        }

        return output.toByteArray();
    }

    private PageText checkSameText(byte[] pdf) throws IOException {
        PageText page = extract(pdf);

        try (PdfDocument document = open(pdf)) {
            assertThat(page.text()).isEqualTo(PdfTextExtractor.getTextFromPage(document.getPage(1)));
        }

        assertThat(page.lineSpacings()).hasSize(page.text().split("\n", -1).length - 1);

        return page;
    }

    private PageText extract(byte[] pdf) throws IOException {
        try (PdfDocument document = open(pdf)) {
            return PageTextExtractor.extract(document.getPage(1));
        }
    }

    private PdfDocument open(byte[] pdf) throws IOException {
        return new PdfDocument(new PdfReader(new ByteArrayInputStream(pdf)));
    }
}
