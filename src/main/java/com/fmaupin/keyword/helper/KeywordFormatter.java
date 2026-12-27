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
     * Returns one line per document containing each keyword. A keyword is only
     * displayed on its first line; the keyword column is aligned on the longest
     * one.
     */
    public static List<String> format(List<LocatedKeyword> keywords) {
        int width = keywords.stream()
                .mapToInt(keyword -> keyword.text().length())
                .max()
                .orElse(0);

        return keywords.stream()
                .flatMap(keyword -> format(keyword, width).stream())
                .toList();
    }

    private static List<String> format(LocatedKeyword keyword, int width) {
        String label = pad(keyword.text(), width);

        if (keyword.documents().isEmpty()) {
            return List.of(label + SEPARATOR + "page not found");
        }

        List<String> lines = new ArrayList<>();

        for (DocumentPages document : keyword.documents()) {
            lines.add(label + SEPARATOR + document.path() + SEPARATOR + formatPages(document.pages()));
            label = pad("", width);
        }

        return lines;
    }

    private static String pad(String text, int width) {
        return text + " ".repeat(width - text.length());
    }

    private static String formatPages(List<Integer> pages) {
        String numbers = pages.stream()
                .map(String::valueOf)
                .collect(Collectors.joining(", "));

        return (pages.size() == 1 ? "page " : "pages ") + numbers;
    }
}
