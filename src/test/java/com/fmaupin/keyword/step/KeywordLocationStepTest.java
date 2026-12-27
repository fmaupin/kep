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

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.fmaupin.keyword.exceptions.KeywordException;
import com.fmaupin.keyword.model.DocumentPages;
import com.fmaupin.keyword.model.LocatedKeyword;
import com.fmaupin.keyword.model.ProcessingContext;
import com.fmaupin.keyword.service.KeywordLocationService;
import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.PdfWriter;
import com.itextpdf.layout.Document;
import com.itextpdf.layout.element.AreaBreak;
import com.itextpdf.layout.element.Paragraph;

/**
 * Tests the location of keywords in a PDF of several pages, from its parsing to
 * the pages found.
 */
class KeywordLocationStepTest {

    private static final String PATH = "/documents/energie.pdf";

    @Test
    void keepsTheTextOfEachPageAndTheFullText() throws KeywordException {
        ProcessingContext ctx = parse("Première page.", "Deuxième page.");

        assertThat(ctx.getPages()).containsExactly("Première page.", "Deuxième page.");
        assertThat(ctx.getText()).isEqualTo("Première page.\nDeuxième page.");
    }

    @Test
    void locatesKeywordsInPdf() throws KeywordException {
        ProcessingContext ctx = parse(
                "L'énergie solaire progresse. On mesure le rayonnement",
                "solaire chaque jour.",
                "Le stockage de l'énergie solaire reste coûteux.");
        ctx.setDocumentPath(PATH);
        ctx.setKeywords(List.of("énergie solaire", "rayonnement solaire", "éolienne"));

        new KeywordLocationStep(new KeywordLocationService()).process(ctx);

        assertThat(ctx.getLocatedKeywords()).containsExactly(
                new LocatedKeyword("énergie solaire", List.of(new DocumentPages(PATH, List.of(1, 3)))),
                new LocatedKeyword("rayonnement solaire", List.of(new DocumentPages(PATH, List.of(1)))),
                new LocatedKeyword("éolienne", List.of()));
    }

    private ProcessingContext parse(String... pages) throws KeywordException {
        ProcessingContext ctx = new ProcessingContext();
        ctx.setInputStream(new ByteArrayInputStream(createPdf(pages)));

        return new PdfParsingStep().process(ctx);
    }

    private byte[] createPdf(String... pages) {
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
