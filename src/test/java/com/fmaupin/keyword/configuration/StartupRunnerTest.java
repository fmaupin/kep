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

package com.fmaupin.keyword.configuration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.fmaupin.keyword.LogCaptor;
import com.fmaupin.keyword.model.BatchResult;
import com.fmaupin.keyword.service.DocumentBatchService;

import ch.qos.logback.classic.Level;

class StartupRunnerTest {

    @Test
    void readsAllFilesInOrder() {
        assertThat(resolve("--file=b.pdf", "--mode=quality", "--file= a.pdf "))
                .containsExactly("b.pdf", "a.pdf");
    }

    @Test
    void rejectsEmptyFile() {
        assertThatThrownBy(() -> resolve("--file=a.pdf", "--file= "))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Parameter --file cannot be empty");
    }

    @Test
    void rejectsMissingFile() {
        assertThatThrownBy(() -> resolve("--mode=fast"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("--file=<path>");
    }

    @Test
    void processesNothingWhenOneFileIsEmpty() throws Exception {
        DocumentBatchService service = mock(DocumentBatchService.class);

        new StartupRunner().runPipeline(service).run("--file=a.pdf", "--file=");

        verify(service, never()).process(any(), any());
    }

    @ParameterizedTest
    @CsvSource({ "--mode=quality, quality", "--mode=, fast", "--other, fast" })
    void displaysTheSynthesisOfTheRequestedMode(String argument, String mode) throws Exception {
        DocumentBatchService service = mock(DocumentBatchService.class);
        when(service.process(List.of("a.pdf"), mode)).thenReturn(new BatchResult(1, List.of(), List.of()));

        try (LogCaptor logs = new LogCaptor(StartupRunner.class, Level.INFO)) {
            new StartupRunner().runPipeline(service).run("--file=a.pdf", argument);

            assertThat(logs.messages(Level.INFO)).contains(
                    "==== MODE: " + mode + " ====", "Documents: 1 processed, 0 failed");
        }
    }

    @Test
    void logsUnexpectedError() throws Exception {
        DocumentBatchService service = mock(DocumentBatchService.class);
        when(service.process(any(), any())).thenThrow(new IllegalStateException("failure"));

        try (LogCaptor logs = new LogCaptor(StartupRunner.class, Level.INFO)) {
            new StartupRunner().runPipeline(service).run("--file=a.pdf");

            assertThat(logs.messages(Level.ERROR)).containsExactly("Execution failed");
        }
    }

    private List<String> resolve(String... args) {
        return StartupRunner.resolveFilePaths(args);
    }
}
