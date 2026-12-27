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

import java.util.ArrayList;
import java.util.List;

import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.fmaupin.keyword.helper.SynthesisFormatter;
import com.fmaupin.keyword.model.BatchResult;
import com.fmaupin.keyword.service.DocumentBatchService;

import lombok.extern.slf4j.Slf4j;

@Configuration
@Slf4j
public class StartupRunner {

    @Bean
    CommandLineRunner runPipeline(DocumentBatchService documentBatchService) {
        return args -> {
            long start = System.nanoTime();

            try {
                // arguments parsing
                String mode = resolveMode(args);
                List<String> files = resolveFilePaths(args);

                log.info("==== MODE: {} ====", mode);

                // documents processing
                BatchResult result = documentBatchService.process(files, mode);

                long durationMs = (System.nanoTime() - start) / 1_000_000;

                SynthesisFormatter.format(result, durationMs).forEach(log::info);
            } catch (IllegalArgumentException e) {
                log.error("Invalid parameters: {}", e.getMessage());
            } catch (Exception e) {
                log.error("Execution failed", e);
            }
        };
    }

    private String resolveMode(String[] args) {
        for (String arg : args) {
            if (arg.startsWith("--mode=")) {

                String mode = arg.substring("--mode=".length()).trim();

                if (!mode.isBlank()) {
                    return mode;
                }
            }
        }

        return "fast";
    }

    /**
     * Returns the value of each --file parameter, in the order of the parameters.
     */
    static List<String> resolveFilePaths(String[] args) {
        List<String> files = new ArrayList<>();

        for (String arg : args) {
            if (arg.startsWith("--file=")) {
                String file = arg.substring("--file=".length()).trim();

                if (file.isBlank()) {
                    throw new IllegalArgumentException(
                            "Parameter --file cannot be empty");
                }

                files.add(file);
            }
        }

        if (files.isEmpty()) {
            throw new IllegalArgumentException(
                    "No document to process, use --file=<path> for each PDF document");
        }

        return files;
    }

}
