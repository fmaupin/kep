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
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.junit.jupiter.SpringExtension;

import com.fmaupin.keyword.PdfFixtures;
import com.fmaupin.keyword.configuration.ChunkAnalysisProperties;
import com.fmaupin.keyword.exceptions.KeywordException;
import com.fmaupin.keyword.model.ProcessingContext;
import com.fmaupin.keyword.service.DocumentAnalysisService;
import com.fmaupin.keyword.service.ParagraphService;
import com.fmaupin.keyword.service.PosTaggerService;
import com.fmaupin.keyword.service.TextAnalysisService;
import com.fmaupin.keyword.strategy.AdaptiveChunkStrategy;
import com.fmaupin.keyword.strategy.FixedSizeChunkStrategy;
import com.fmaupin.keyword.strategy.ParagraphChunkStrategy;
import com.fmaupin.keyword.strategy.SectionChunkStrategy;

/**
 * Checks that the processing of a document does not depend on the documents
 * processed before it. The steps that require Ollama are not covered.
 */
@ExtendWith(SpringExtension.class)
@ContextConfiguration(classes = {
        ChunkAnalysisProperties.class, DocumentAnalysisService.class, TextAnalysisService.class,
        PosTaggerService.class, AdaptiveChunkStrategy.class, FixedSizeChunkStrategy.class,
        ParagraphChunkStrategy.class, SectionChunkStrategy.class,
        ParagraphService.class, PdfParsingStep.class, ChunkingStep.class, CandidateExtractionStep.class })
@DirtiesContext(classMode = DirtiesContext.ClassMode.BEFORE_EACH_TEST_METHOD)
class DocumentIndependenceTest {

    private static final String FRENCH = """
            L'énergie solaire progresse dans toutes les régions. Le rayonnement solaire varie selon la saison.
            Les panneaux photovoltaïques produisent une électricité renouvelable pour les habitants.
            """;

    private static final String ENGLISH = """
            Solar energy is growing in every region. The electrical grid needs a reliable storage system.
            Photovoltaic panels produce renewable electricity for the inhabitants of the city.
            """;

    @Autowired
    private PdfParsingStep pdfParsingStep;

    @Autowired
    private ChunkingStep chunkingStep;

    @Autowired
    private CandidateExtractionStep candidateExtractionStep;

    @Test
    void chunksDoNotDependOnPreviousDocument() throws KeywordException {
        String text = "Le vent souffle sur la plaine.\nLe parc produit.\n".repeat(80);
        // lines of the same length: the adaptive strategy is selected
        String denseText = "photovoltaique renouvelable electricite rendement cristallin temperature ".repeat(40);

        List<String> before = chunk(text);
        assertThat(chunk(denseText).getFirst()).hasSizeLessThanOrEqualTo(750);

        assertThat(chunk(text)).isEqualTo(before);
    }

    @Test
    void candidatesDoNotDependOnOtherDocumentsOrLanguage() throws KeywordException {
        Map<String, Double> french = extract(FRENCH);
        Map<String, Double> english = extract(ENGLISH);

        assertThat(french).containsKey("rayonnement solaire");
        assertThat(english).containsKey("solar energy");
        assertThat(extract(FRENCH)).isEqualTo(french);
        assertThat(extract(ENGLISH)).isEqualTo(english);
    }

    private List<String> chunk(String text) throws KeywordException {
        ProcessingContext ctx = new ProcessingContext();
        ctx.setText(text);

        return chunkingStep.process(ctx).getChunks();
    }

    private Map<String, Double> extract(String text) throws KeywordException {
        ProcessingContext ctx = new ProcessingContext();
        ctx.setInputStream(new ByteArrayInputStream(PdfFixtures.createPdf(text)));

        return candidateExtractionStep.process(chunkingStep.process(pdfParsingStep.process(ctx))).getCandidateScores();
    }
}
