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

import static com.fmaupin.keyword.enumeration.PosCategory.ADJ;
import static com.fmaupin.keyword.enumeration.PosCategory.ADV;
import static com.fmaupin.keyword.enumeration.PosCategory.NOUN;
import static com.fmaupin.keyword.enumeration.PosCategory.OTHER;
import static com.fmaupin.keyword.enumeration.PosCategory.PROPN;
import static com.fmaupin.keyword.enumeration.PosCategory.VERB;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.spy;

import java.io.IOException;
import java.io.InputStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import com.fmaupin.keyword.LogCaptor;

import ch.qos.logback.classic.Level;

class PosTaggerServiceTest {

    private static final PosTaggerService SERVICE = new PosTaggerService();

    @Test
    void tagsFrenchAndEnglishWords() {
        assertThat(SERVICE.tagCategories(new String[] { "Les", "panneaux", "solaires" }, "FR"))
                .hasSize(3).contains(NOUN);
        assertThat(SERVICE.tagCategories(new String[] { "The", "solar", "panels" }, "en"))
                .hasSize(3).contains(NOUN);
    }

    @Test
    void normalizesTagsOfAllFamilies() {
        String[] tags = { "NOUN", "NNP", "jj", "VBQ", "NNQ", "JJQ", "RBQ", "UNKNOWN", " ", null };
        PosTaggerService service = spy(SERVICE);
        doReturn(tags).when(service).tag(any(), any());

        assertThat(service.tagCategories(new String[tags.length], "en"))
                .containsExactly(NOUN, PROPN, ADJ, VERB, NOUN, ADJ, ADV, OTHER, OTHER, OTHER);
    }

    @Test
    void logsTagsOnlyInDebug() {
        PosTaggerService service = spy(SERVICE);
        doReturn(new String[] { "ADJ", "NOUN" }).when(service).tag(any(), any());
        String[] words = { "solar", "energy" };

        try (LogCaptor logs = new LogCaptor(PosTaggerService.class, Level.DEBUG)) {
            service.tagCategories(words, "en");
            assertThat(logs.messages(Level.DEBUG)).containsExactly("POS [en]: solar/ADJ->ADJ energy/NOUN->NOUN");
        }

        try (LogCaptor logs = new LogCaptor(PosTaggerService.class, Level.INFO)) {
            service.tagCategories(words, "en");
            assertThat(logs.messages(Level.DEBUG)).isEmpty();
        }
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = { " ", "de" })
    void rejectsMissingOrUnsupportedLanguage(String language) {
        assertThatThrownBy(() -> SERVICE.tag(new String[] { "Wort" }, language))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsMissingOrUnreadableModel() {
        InputStream unreadable = new InputStream() {
            @Override
            public int read() throws IOException {
                throw new IOException("unreadable");
            }
        };

        assertThatThrownBy(() -> PosTaggerService.createTagger("/missing.bin"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("POS model not found: /missing.bin");
        assertThatThrownBy(() -> PosTaggerService.loadTagger(unreadable))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Unable to initialize POS taggers");
    }
}
