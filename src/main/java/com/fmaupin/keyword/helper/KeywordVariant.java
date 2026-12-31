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

import java.util.Arrays;
import java.util.Locale;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Recognizes the variants of a keyword: case, plural, elided article.
 */
public final class KeywordVariant {

    private static final int MIN_PLURAL_LENGTH = 4;

    private static final Pattern ELISION = Pattern.compile("(?<![\\p{L}\\d])(?:[ldnsj]|qu)'");

    private KeywordVariant() {
    }

    /**
     * Returns the same key for all the variants: solar panel, Solar panels.
     */
    public static String key(String keyword) {
        String text = ELISION.matcher(keyword.toLowerCase(Locale.ROOT)).replaceAll("").trim();

        return Arrays.stream(text.split("\\s+"))
                .map(KeywordVariant::singular)
                .collect(Collectors.joining(" "));
    }

    private static String singular(String word) {
        boolean plural = word.length() >= MIN_PLURAL_LENGTH && (word.endsWith("s") || word.endsWith("x"));

        return plural ? word.substring(0, word.length() - 1) : word;
    }
}
