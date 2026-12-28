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

import org.apache.tika.langdetect.optimaize.OptimaizeLangDetector;
import org.apache.tika.language.detect.LanguageDetector;
import org.apache.tika.language.detect.LanguageResult;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import com.fmaupin.keyword.exceptions.KeywordException;
import com.fmaupin.keyword.helper.PageTextExtractor;
import com.fmaupin.keyword.model.PageText;
import com.fmaupin.keyword.model.ProcessingContext;
import com.fmaupin.keyword.pipeline.PipelineStep;
import com.fmaupin.keyword.service.ParagraphService;
import com.itextpdf.commons.exceptions.ITextException;
import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.PdfReader;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.io.IOException;
import java.io.ByteArrayInputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * This class is responsible for parsing PDF documents and extracting their text
 * content.
 * 
 * It implements the `PipelineStep` interface, allowing it to be used as a step
 * in a processing pipeline.
 */
@Component
@Order(1)
@Slf4j
@RequiredArgsConstructor
public class PdfParsingStep implements PipelineStep<ProcessingContext, ProcessingContext> {

    private final ParagraphService paragraphService;

    @Override
    public ProcessingContext process(ProcessingContext ctx) throws KeywordException {
        ctx.getBenchmark().start();

        byte[] data;
        try {
            data = ctx.getInputStream().readAllBytes();
        } catch (IOException e) {
            throw new KeywordException("Failed to read PDF input stream", e);
        }

        if (data.length == 0) {
            throw new KeywordException("Empty PDF input stream");
        }

        List<String> rawPages;
        try (PdfReader reader = new PdfReader(new ByteArrayInputStream(data));
                PdfDocument doc = new PdfDocument(reader)) {

            rawPages = extractPages(doc);
        } catch (IOException | ITextException e) {
            throw new KeywordException("Failed to parse PDF", e);
        }

        String content = normalizeText(joinPages(rawPages));

        if (content.isEmpty()) {
            // e.g. scanned document
            throw new KeywordException("No text found in PDF");
        }

        warnAboutCorruptedText(content);

        ctx.setText(content);
        ctx.setPages(rawPages.stream().map(this::normalizeText).toList());

        ctx.setLanguage(detectLanguage(content));
        log.info("Detected language: " + ctx.getLanguage());

        ctx.getBenchmark().end("PDF Parsing");

        return ctx;
    }

    private List<String> extractPages(PdfDocument doc) {
        List<PageText> pages = new ArrayList<>();
        int numberOfPages = doc.getNumberOfPages();

        for (int pageNum = 1; pageNum <= numberOfPages; pageNum++) {
            pages.add(PageTextExtractor.extract(doc.getPage(pageNum)));
        }

        return paragraphService.restoreParagraphs(pages);
    }

    private String joinPages(List<String> pages) {
        StringBuilder text = new StringBuilder();

        for (String page : pages) {
            text.append(page).append("\n");
        }

        return text.toString();
    }

    private String normalizeText(String text) {
        String normalized = java.text.Normalizer.normalize(
                text,
                java.text.Normalizer.Form.NFC);

        // BOM ?
        normalized = normalized.replace("\uFEFF", "");

        // Cleaning up unnecessary Unicode spaces
        normalized = normalized
                .replace('\u00A0', ' ')
                .replaceAll("[ \\t]+", " ")
                .replaceAll("\\n{3,}", "\n\n");

        return normalized.trim();
    }

    void warnAboutCorruptedText(String text) {
        // Unicode wildcard
        // → usually indicates an already corrupted extraction
        if (text.indexOf('\uFFFD') >= 0) {
            log.warn(
                    "PDF extraction contains replacement characters (U+FFFD)");
        }

        // Detection of frequent encoding artifacts
        if (containsEncodingArtifacts(text)) {
            log.warn(
                    "Possible PDF text encoding corruption detected");
        }
    }

    private boolean containsEncodingArtifacts(String text) {
        return text.contains("´┐¢")
                || text.contains("├")
                || text.contains("┐")
                || text.contains("Ã")
                || text.contains("Â")
                || text.contains("�");
    }

    private String detectLanguage(String text) {
        LanguageDetector detector = new OptimaizeLangDetector().loadModels();
        LanguageResult result = detector.detect(text);

        if (result.isReasonablyCertain()) {
            return result.getLanguage();
        }

        return "en";
    }
}
