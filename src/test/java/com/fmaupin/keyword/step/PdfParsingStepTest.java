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
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import com.fmaupin.keyword.LogCaptor;
import com.fmaupin.keyword.PdfFixtures;
import com.fmaupin.keyword.exceptions.KeywordException;
import com.fmaupin.keyword.model.ProcessingContext;
import com.fmaupin.keyword.service.ParagraphService;

import ch.qos.logback.classic.Level;

class PdfParsingStepTest {

    private final PdfParsingStep step = new PdfParsingStep(new ParagraphService(1.3));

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

    @ParameterizedTest
    @CsvSource({
            "sample-fr.pdf, fr, 2.1 Les panneaux solaires, énergie",
            "sample-en.pdf, en, 2.1 The storage tank, rainwater" })
    void readsTextAndLanguageOfSamples(String file, String language, String title, String word)
            throws KeywordException, IOException {
        try (InputStream input = getClass().getResourceAsStream("/pdf/" + file)) {
            ProcessingContext ctx = parse(input);

            assertThat(ctx.getLanguage()).isEqualTo(language);
            assertThat(ctx.getPages()).hasSize(1);
            assertThat(ctx.getText().lines()).contains(title);
            assertThat(ctx.getText()).contains(word);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = { "sample-fr.pdf", "sample-en.pdf" })
    void separatesTheParagraphsOfSamples(String file) throws KeywordException, IOException {
        try (InputStream input = getClass().getResourceAsStream("/pdf/" + file)) {
            ProcessingContext ctx = parse(input);

            // 7 titles and 7 paragraphs, 6 of them on two lines
            assertThat(ctx.getText().split("\n\n")).hasSize(14)
                    .allSatisfy(paragraph -> assertThat(paragraph.lines()).hasSizeLessThanOrEqualTo(2));
            assertThat(ctx.getText().lines().filter(line -> !line.isEmpty())).hasSize(20);
            assertThat(ctx.getPages()).containsExactly(ctx.getText());
        }
    }

    @Test
    void separatesParagraphsByTheirSpacing() throws KeywordException {
        String paragraph = "The storage tank keeps the rainwater away from light and heat. ".repeat(5).trim();

        assertThat(parse(new ByteArrayInputStream(
                PdfFixtures.createPdfWithParagraphs(10, paragraph, paragraph, paragraph))).getText().split("\n\n"))
                .hasSize(3);
        assertThat(parse(new ByteArrayInputStream(
                PdfFixtures.createPdfWithParagraphs(0, paragraph, paragraph, paragraph))).getText())
                .doesNotContain("\n\n");
    }

    @Test
    void usesEnglishWhenTheLanguageIsUncertain() throws KeywordException {
        assertThat(parse("123 456").getLanguage()).isEqualTo("en");
    }

    @Test
    void rejectsSampleWithoutText() throws IOException {
        try (InputStream input = getClass().getResourceAsStream("/pdf/no-text.pdf")) {
            assertThatThrownBy(() -> parse(input))
                    .isInstanceOf(KeywordException.class)
                    .hasMessage("No text found in PDF");
        }
    }

    @Test
    void rejectsEmptyInput() {
        assertThatThrownBy(() -> parse(InputStream.nullInputStream()))
                .isInstanceOf(KeywordException.class)
                .hasMessage("Empty PDF input stream");
    }

    @Test
    void rejectsFileThatIsNotPdf() {
        assertThatThrownBy(() -> parse(new ByteArrayInputStream("not a PDF".getBytes(StandardCharsets.UTF_8))))
                .isInstanceOf(KeywordException.class)
                .hasMessage("Failed to parse PDF");
    }

    @Test
    void rejectsUnreadableInput() throws IOException {
        InputStream input = mock(InputStream.class);
        when(input.readAllBytes()).thenThrow(new IOException("unreadable"));

        assertThatThrownBy(() -> parse(input))
                .isInstanceOf(KeywordException.class)
                .hasMessage("Failed to read PDF input stream");
    }

    @ParameterizedTest
    @CsvSource({
            "plain text, 0",
            "´┐¢, 1",
            "├, 1",
            "┐, 1",
            "Ã, 1",
            "Â, 1",
            "\uFFFD, 2" })
    void warnsAboutCorruptedText(String text, int warnings) {
        try (LogCaptor logs = new LogCaptor(PdfParsingStep.class, Level.INFO)) {
            step.warnAboutCorruptedText(text);

            assertThat(logs.messages(Level.WARN)).hasSize(warnings);
        }
    }

    private ProcessingContext parse(String... pages) throws KeywordException {
        return parse(new ByteArrayInputStream(PdfFixtures.createPdf(pages)));
    }

    private ProcessingContext parse(InputStream input) throws KeywordException {
        ProcessingContext ctx = new ProcessingContext();
        ctx.setInputStream(input);

        return step.process(ctx);
    }
}
