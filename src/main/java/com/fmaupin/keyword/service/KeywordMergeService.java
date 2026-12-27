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

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.springframework.stereotype.Service;

/**
 * This class is responsible for merging the keywords of several documents into a
 * single list.
 */
@Service
public class KeywordMergeService {

    /**
     * Merges keywords without duplicates. Case and spacing are ignored; the first
     * form encountered is kept.
     *
     * @param keywordsByDocument keywords of each document
     * @return the keywords, in document order, then in the order of each document
     */
    public List<String> merge(List<List<String>> keywordsByDocument) {
        Map<String, String> merged = new LinkedHashMap<>();

        for (List<String> keywords : keywordsByDocument) {
            keywords.forEach(keyword -> merged.putIfAbsent(normalize(keyword), keyword));
        }

        return List.copyOf(merged.values());
    }

    private String normalize(String keyword) {
        return keyword.trim()
                .toLowerCase(Locale.ROOT)
                .replaceAll("\\s+", " ");
    }
}
