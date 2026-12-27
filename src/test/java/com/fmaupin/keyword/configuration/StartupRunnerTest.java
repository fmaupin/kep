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

import java.util.List;

import org.junit.jupiter.api.Test;

import com.fmaupin.keyword.service.DocumentBatchService;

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

    private List<String> resolve(String... args) {
        return StartupRunner.resolveFilePaths(args);
    }
}
