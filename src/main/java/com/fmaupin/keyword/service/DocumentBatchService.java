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

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Service;

import com.fmaupin.keyword.exceptions.KeywordException;
import com.fmaupin.keyword.model.BatchResult;
import com.fmaupin.keyword.model.FailedDocument;
import com.fmaupin.keyword.model.LocatedKeyword;
import com.fmaupin.keyword.model.ProcessingContext;
import com.fmaupin.keyword.model.SourceDocument;
import com.fmaupin.keyword.pipeline.Pipeline;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * This class is responsible for processing several documents, one after the
 * other, and for building the list of keywords common to all of them.
 *
 * A document in error does not prevent the others from being processed.
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class DocumentBatchService {

    private final Pipeline pipeline;
    private final PathValidationService pathValidationService;
    private final KeywordMergeService keywordMergeService;
    private final KeywordLocationService keywordLocationService;

    /**
     * @param files paths of the documents; a document given several times is
     *              processed once
     * @param mode  processing mode, common to all documents
     */
    public BatchResult process(List<String> files, String mode) {
        Set<Path> knownPaths = new HashSet<>();
        List<SourceDocument> documents = new ArrayList<>();
        List<List<String>> keywordsByDocument = new ArrayList<>();
        List<FailedDocument> failed = new ArrayList<>();

        for (String file : files) {
            String displayedPath = file;

            try {
                // the comparison of paths ignores case on Windows
                Path path = Path.of(file).toAbsolutePath().normalize();
                displayedPath = path.toString();

                if (!knownPaths.add(path)) {
                    log.info("Document already given, ignored: {}", path);
                    continue;
                }

                log.info("\n==== PDF FILE: {} ====", path);

                ProcessingContext result = processDocument(path, mode);

                documents.add(new SourceDocument(displayedPath, result.getPages()));
                keywordsByDocument.add(result.getKeywords());
            } catch (Exception e) {
                log.error("Document processing failed: {}", displayedPath, e);
                failed.add(new FailedDocument(displayedPath, describe(e)));
            }
        }

        return new BatchResult(documents.size(), List.copyOf(failed), locate(keywordsByDocument, documents));
    }

    private ProcessingContext processDocument(Path path, String mode) throws IOException, KeywordException {
        validateInputFile(path);

        try (InputStream inputStream = Files.newInputStream(path)) {
            ProcessingContext context = new ProcessingContext();
            context.setMode(mode);
            context.setInputStream(inputStream);

            ProcessingContext result = pipeline.execute(context);

            log.info("Document keywords: {}", result.getKeywords());

            log.info("\n==== STEPS BENCHMARK ====");
            result.getBenchmark().print();

            return result;
        }
    }

    private List<LocatedKeyword> locate(List<List<String>> keywordsByDocument, List<SourceDocument> documents) {
        List<LocatedKeyword> keywords = keywordLocationService.locate(
                keywordMergeService.merge(keywordsByDocument),
                documents);

        keywords.stream()
                .filter(keyword -> keyword.documents().isEmpty())
                .forEach(keyword -> log.warn("Page not found for keyword: {}", keyword.text()));

        return keywords;
    }

    private void validateInputFile(Path path) throws IOException {
        if (!pathValidationService.isValidPath(path.toString())) {
            throw new IllegalArgumentException("The path format is not correct");
        }

        if (!Files.exists(path)) {
            throw new IllegalArgumentException("Input file does not exist");
        }

        if (!Files.isRegularFile(path)) {
            throw new IllegalArgumentException("Input path is not a regular file");
        }

        if (!Files.isReadable(path)) {
            throw new IllegalArgumentException("Input file is not readable");
        }

        if (Files.size(path) == 0) {
            throw new IllegalArgumentException("Input PDF is empty");
        }
    }

    /**
     * Describes an error on a single line: its message, followed by the message of
     * its root cause.
     */
    private String describe(Exception e) {
        if (e instanceof InvalidPathException) {
            return "The path format is not correct";
        }

        Throwable root = e;

        while (root.getCause() != null) {
            root = root.getCause();
        }

        String description = root == e ? message(e) : message(e) + ": " + message(root);

        return description.replaceAll("\\s+", " ").trim();
    }

    private String message(Throwable e) {
        return e.getMessage() == null || e.getMessage().isBlank()
                ? e.getClass().getSimpleName()
                : e.getMessage();
    }
}
