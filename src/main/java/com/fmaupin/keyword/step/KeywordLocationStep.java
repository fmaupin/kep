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

import java.util.List;

import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import com.fmaupin.keyword.model.LocatedKeyword;
import com.fmaupin.keyword.model.ProcessingContext;
import com.fmaupin.keyword.model.SourceDocument;
import com.fmaupin.keyword.pipeline.PipelineStep;
import com.fmaupin.keyword.service.KeywordLocationService;

import lombok.extern.slf4j.Slf4j;

/**
 * This class is responsible for associating each final keyword with the document
 * and pages on which it appears.
 */
@Component
@Order(7)
@Slf4j
public class KeywordLocationStep implements PipelineStep<ProcessingContext, ProcessingContext> {

    private final KeywordLocationService keywordLocationService;

    public KeywordLocationStep(KeywordLocationService keywordLocationService) {
        this.keywordLocationService = keywordLocationService;
    }

    @Override
    public ProcessingContext process(ProcessingContext ctx) {
        ctx.getBenchmark().start();

        SourceDocument document = new SourceDocument(ctx.getDocumentPath(), ctx.getPages());

        List<LocatedKeyword> locatedKeywords = keywordLocationService.locate(
                ctx.getKeywords(),
                List.of(document));

        locatedKeywords.stream()
                .filter(keyword -> keyword.documents().isEmpty())
                .forEach(keyword -> log.warn("Page not found for keyword: {}", keyword.text()));

        ctx.setLocatedKeywords(locatedKeywords);

        ctx.getBenchmark().end("Keyword location");

        return ctx;
    }
}
