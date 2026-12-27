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

package com.fmaupin.keyword.helper;

import java.util.ArrayList;
import java.util.List;

import com.fmaupin.keyword.model.BatchResult;
import com.fmaupin.keyword.model.FailedDocument;

/**
 * Formats the global synthesis displayed at the end of the execution.
 */
public final class SynthesisFormatter {

    private SynthesisFormatter() {
    }

    public static List<String> format(BatchResult result, long durationMs) {
        List<String> lines = new ArrayList<>();

        lines.add("\n==== SYNTHESIS ====");
        lines.add("Documents: " + result.processed() + " processed, " + result.failed().size() + " failed");

        for (FailedDocument document : result.failed()) {
            lines.add("Failed: " + document.path() + " (" + document.cause() + ")");
        }

        lines.add("\n==== KEYWORDS ====");

        if (result.keywords().isEmpty()) {
            lines.add("No keyword found");
        } else {
            lines.addAll(KeywordFormatter.format(result.keywords()));
        }

        lines.add("\n==== GLOBAL BENCHMARK ====");
        lines.add("Total time: " + durationMs + " ms");

        return lines;
    }
}
