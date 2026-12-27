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
import java.util.stream.Collectors;

import com.fmaupin.keyword.model.DocumentPages;
import com.fmaupin.keyword.model.LocatedKeyword;

/**
 * Formats located keywords for display.
 */
public final class KeywordFormatter {

    private static final String SEPARATOR = " | ";

    private KeywordFormatter() {
    }

    /**
     * Returns one line per document containing the keyword. The keyword is only
     * displayed on the first line.
     */
    public static List<String> format(LocatedKeyword keyword) {
        if (keyword.documents().isEmpty()) {
            return List.of(keyword.text() + SEPARATOR + "page not found");
        }

        List<String> lines = new ArrayList<>();
        String label = keyword.text();

        for (DocumentPages document : keyword.documents()) {
            lines.add(label + SEPARATOR + document.path() + SEPARATOR + formatPages(document.pages()));
            label = " ".repeat(keyword.text().length());
        }

        return lines;
    }

    private static String formatPages(List<Integer> pages) {
        String numbers = pages.stream()
                .map(String::valueOf)
                .collect(Collectors.joining(", "));

        return (pages.size() == 1 ? "page " : "pages ") + numbers;
    }
}
