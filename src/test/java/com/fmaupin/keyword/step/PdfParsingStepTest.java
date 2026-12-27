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

import java.io.ByteArrayInputStream;

import org.junit.jupiter.api.Test;

import com.fmaupin.keyword.PdfFixtures;
import com.fmaupin.keyword.exceptions.KeywordException;
import com.fmaupin.keyword.model.ProcessingContext;

class PdfParsingStepTest {

    @Test
    void keepsTheTextOfEachPageAndTheFullText() throws KeywordException {
        ProcessingContext ctx = parse("Première page.", "Deuxième page.");

        assertThat(ctx.getPages()).containsExactly("Première page.", "Deuxième page.");
        assertThat(ctx.getText()).isEqualTo("Première page.\nDeuxième page.");
    }

    @Test
    void rejectsPdfWithoutText() {
        assertThatThrownBy(() -> parse(""))
                .isInstanceOf(KeywordException.class)
                .hasMessage("No text found in PDF");
    }

    private ProcessingContext parse(String... pages) throws KeywordException {
        ProcessingContext ctx = new ProcessingContext();
        ctx.setInputStream(new ByteArrayInputStream(PdfFixtures.createPdf(pages)));

        return new PdfParsingStep().process(ctx);
    }
}
