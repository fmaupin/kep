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

package com.fmaupin.keyword;

import java.io.ByteArrayOutputStream;

import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.PdfWriter;
import com.itextpdf.layout.Document;
import com.itextpdf.layout.element.AreaBreak;
import com.itextpdf.layout.element.Paragraph;

/**
 * Creates PDF documents for the tests.
 */
public final class PdfFixtures {

    private PdfFixtures() {
    }

    /**
     * Creates a PDF with one page. Paragraphs are separated by vertical spacing
     * only.
     */
    public static byte[] createPdfWithParagraphs(float spacing, String... paragraphs) {
        ByteArrayOutputStream output = new ByteArrayOutputStream();

        try (Document document = new Document(new PdfDocument(new PdfWriter(output)))) {
            for (String paragraph : paragraphs) {
                document.add(new Paragraph(paragraph).setMargin(0).setMarginBottom(spacing));
            }
        }

        return output.toByteArray();
    }

    /**
     * Creates a PDF with one page per text.
     */
    public static byte[] createPdf(String... pages) {
        ByteArrayOutputStream output = new ByteArrayOutputStream();

        try (Document document = new Document(new PdfDocument(new PdfWriter(output)))) {
            for (int i = 0; i < pages.length; i++) {
                if (i > 0) {
                    document.add(new AreaBreak());
                }

                document.add(new Paragraph(pages[i]));
            }
        }

        return output.toByteArray();
    }
}
