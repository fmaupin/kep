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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.MockedStatic;

import com.fmaupin.keyword.LogCaptor;
import com.fmaupin.keyword.PdfFixtures;
import com.fmaupin.keyword.exceptions.KeywordException;
import com.fmaupin.keyword.model.BatchResult;
import com.fmaupin.keyword.model.DocumentPages;
import com.fmaupin.keyword.model.FailedDocument;
import com.fmaupin.keyword.model.LocatedKeyword;
import com.fmaupin.keyword.model.ProcessingContext;
import com.fmaupin.keyword.pipeline.Pipeline;
import com.fmaupin.keyword.pipeline.PipelineStep;
import com.fmaupin.keyword.step.PdfParsingStep;

import ch.qos.logback.classic.Level;

/**
 * Tests the processing of several documents with real PDF files. The selection
 * of keywords, which requires Ollama, is replaced by the words in capital
 * letters.
 */
class DocumentBatchServiceTest {

    @TempDir
    private Path directory;

    private final List<ProcessingContext> contexts = new ArrayList<>();

    @Test
    void mergesKeywordsAndLocatesThemInAllDocuments() throws IOException {
        String first = createDocument("first.pdf", "Le VERRE est solide.", "On recycle le verre et le bois.");
        String second = createDocument("second.pdf", "Le BOIS est une ressource.", "Le Verre et l'ACIER aussi.");

        BatchResult result = process(first, second);

        assertThat(result.processed()).isEqualTo(2);
        assertThat(result.failed()).isEmpty();
        assertThat(result.keywords()).containsExactly(
                new LocatedKeyword("VERRE", List.of(
                        new DocumentPages(first, List.of(1, 2)),
                        new DocumentPages(second, List.of(2)))),
                new LocatedKeyword("BOIS", List.of(
                        new DocumentPages(first, List.of(2)),
                        new DocumentPages(second, List.of(1)))),
                new LocatedKeyword("ACIER", List.of(
                        new DocumentPages(second, List.of(2)))));
    }

    @Test
    void usesNewContextAndSameModeForEachDocument() throws IOException {
        process(createDocument("first.pdf", "Le VERRE."), createDocument("second.pdf", "Le BOIS."));

        assertThat(contexts).hasSize(2).doesNotHaveDuplicates();
        assertThat(contexts).extracting(context -> context.getMode()).containsOnly("quality");
    }

    @Test
    void continuesAfterDocumentsInError() throws IOException {
        String missing = directory.resolve("missing.pdf").toString();
        String first = createDocument("first.pdf", "Le VERRE est solide.");
        String corrupted = directory.resolve("corrupted.pdf").toString();
        Files.writeString(Path.of(corrupted), "not a PDF");
        String empty = Files.createFile(directory.resolve("empty.pdf")).toString();
        String withoutText = createDocument("scan.pdf", "");
        String second = createDocument("second.pdf", "Le BOIS est une ressource.");

        BatchResult result = process(missing, first, corrupted, empty, withoutText, directory.toString(), second);

        assertThat(result.processed()).isEqualTo(2);
        assertThat(result.failed()).containsExactly(
                new FailedDocument(missing, "Input file does not exist"),
                new FailedDocument(corrupted, "Failed to parse PDF: PDF header not found."),
                new FailedDocument(empty, "Input PDF is empty"),
                new FailedDocument(withoutText, "No text found in PDF"),
                new FailedDocument(directory.toString(), "Input path is not a regular file"));
        assertThat(result.keywords()).extracting(keyword -> keyword.text()).containsExactly("VERRE", "BOIS");
    }

    @Test
    void doesNotAssociateKeywordsWithDocumentInErrorAfterItsParsing() throws IOException {
        String first = createDocument("first.pdf", "Le VERRE est solide.");
        String second = createDocument("second.pdf", "Le verre provoque un ECHEC.");

        BatchResult result = process(first, second);

        assertThat(result.failed()).containsExactly(
                new FailedDocument(second, "LLM refinement failed: ConnectException"));
        assertThat(result.keywords()).containsExactly(
                new LocatedKeyword("VERRE", List.of(new DocumentPages(first, List.of(1)))));
    }

    @Test
    void reportsMalformedPathWithoutStopping() throws IOException {
        String valid = createDocument("first.pdf", "Le VERRE est solide.");

        BatchResult result = process("bad\0path.pdf", valid);

        assertThat(result.processed()).isEqualTo(1);
        assertThat(result.failed()).containsExactly(
                new FailedDocument("bad\0path.pdf", "The path format is not correct"));
    }

    @Test
    void processesDocumentGivenSeveralTimesOnce() throws IOException {
        String file = createDocument("first.pdf", "Le VERRE est solide.");
        String sameFile = directory.resolve("other").resolve("..").resolve("first.pdf").toString();

        BatchResult result = process(file, sameFile, file);

        assertThat(contexts).hasSize(1);
        assertThat(result.processed()).isEqualTo(1);
        assertThat(result.keywords()).containsExactly(
                new LocatedKeyword("VERRE", List.of(new DocumentPages(file, List.of(1)))));
    }

    @Test
    void returnsNoKeywordWhenAllDocumentsAreInError() {
        BatchResult result = process(directory.resolve("missing.pdf").toString());

        assertThat(result.processed()).isZero();
        assertThat(result.failed()).hasSize(1);
        assertThat(result.keywords()).isEmpty();
    }

    @Test
    void reportsPathRefusedByTheValidation() throws IOException {
        String file = createDocument("first.pdf", "Le VERRE est solide.");
        PathValidationService validation = mock(PathValidationService.class);

        assertThat(process(validation, file).failed()).containsExactly(
                new FailedDocument(file, "The path format is not correct"));
    }

    @Test
    void reportsUnreadableDocument() throws IOException {
        String file = createDocument("first.pdf", "Le VERRE est solide.");

        // file permissions depend on the system and on the user running the tests
        try (MockedStatic<Files> files = mockStatic(Files.class, CALLS_REAL_METHODS)) {
            files.when(() -> Files.isReadable(any())).thenReturn(false);

            assertThat(process(file).failed()).containsExactly(
                    new FailedDocument(file, "Input file is not readable"));
        }
    }

    @Test
    void keepsKeywordWithoutPageAndLogsIt() throws IOException {
        String file = createDocument("first.pdf", "Mot ABSENT.");

        try (LogCaptor logs = new LogCaptor(DocumentBatchService.class, Level.INFO)) {
            assertThat(process(file).keywords()).containsExactly(new LocatedKeyword("introuvable", List.of()));
            assertThat(logs.messages(Level.WARN)).containsExactly("Page not found for keyword: introuvable");
        }
    }

    @Test
    void describesErrorWithoutMessageByItsType() throws IOException {
        String file = createDocument("first.pdf", "Une ERREUR.");

        assertThat(process(file).failed()).containsExactly(
                new FailedDocument(file, "IllegalStateException"));
    }

    private BatchResult process(String... files) {
        return process(new PathValidationService(), files);
    }

    private BatchResult process(PathValidationService validation, String... files) {
        Pipeline pipeline = new Pipeline(new ArrayList<>(List.of(
                new PdfParsingStep(new ParagraphService(1.3)),
                new CapitalizedWordsStep())));

        return new DocumentBatchService(
                pipeline,
                validation,
                new KeywordMergeService(),
                new KeywordLocationService())
                .process(List.of(files), "quality");
    }

    private String createDocument(String name, String... pages) throws IOException {
        return Files.write(directory.resolve(name), PdfFixtures.createPdf(pages)).toString();
    }

    private class CapitalizedWordsStep implements PipelineStep<ProcessingContext, ProcessingContext> {

        @Override
        public ProcessingContext process(ProcessingContext ctx) throws KeywordException {
            contexts.add(ctx);

            if (ctx.getText().contains("ECHEC")) {
                throw new KeywordException("LLM refinement failed", new java.net.ConnectException());
            }

            if (ctx.getText().contains("ERREUR")) {
                throw new IllegalStateException(" ");
            }

            if (ctx.getText().contains("ABSENT")) {
                ctx.setKeywords(List.of("introuvable"));
                return ctx;
            }

            ctx.setKeywords(List.of(ctx.getText().split("[^\\p{L}]+")).stream()
                    .filter(word -> word.length() > 1 && word.equals(word.toUpperCase()))
                    .toList());

            return ctx;
        }
    }
}
