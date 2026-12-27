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

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.TreeSet;

import org.springframework.stereotype.Service;

import com.fmaupin.keyword.model.DocumentPages;
import com.fmaupin.keyword.model.LocatedKeyword;
import com.fmaupin.keyword.model.SourceDocument;

/**
 * This class is responsible for finding the documents and pages on which each
 * keyword appears.
 *
 * Keywords and pages are compared word by word, with the same word separators as
 * the candidate extraction. A plain text search would miss keywords whose words
 * are separated by ignored punctuation in the document. The apostrophe is the
 * only difference: it separates words here, so that "énergie" is found in
 * "l'énergie".
 */
@Service
public class KeywordLocationService {

    /**
     * Punctuation that prevents two words from forming an expression.
     */
    private static final String HARD_BOUNDARIES = ",;:()[]{}/|!?\"";

    /**
     * @param hardBoundary true if this word cannot follow the previous one in an
     *                     expression
     */
    private record Word(String text, int page, boolean hardBoundary) {
    }

    private record IndexedDocument(String path, List<Word> words) {
    }

    /**
     * Locates keywords in documents.
     *
     * @return one element per keyword, in the same order; only the documents
     *         containing the keyword are listed, in the order they are given
     */
    public List<LocatedKeyword> locate(List<String> keywords, List<SourceDocument> documents) {
        List<IndexedDocument> indexedDocuments = documents.stream()
                .map(document -> new IndexedDocument(document.path(), splitIntoWords(document.pages())))
                .toList();

        return keywords.stream()
                .map(keyword -> new LocatedKeyword(keyword, findDocuments(keyword, indexedDocuments)))
                .toList();
    }

    private List<DocumentPages> findDocuments(String keyword, List<IndexedDocument> documents) {
        List<Word> expression = splitIntoWords(List.of(keyword));
        List<DocumentPages> result = new ArrayList<>();

        for (IndexedDocument document : documents) {
            List<Integer> pages = findPages(expression, document.words());

            if (!pages.isEmpty()) {
                result.add(new DocumentPages(document.path(), pages));
            }
        }

        return List.copyOf(result);
    }

    /**
     * An expression spanning two pages belongs to the page on which it starts.
     */
    private List<Integer> findPages(List<Word> expression, List<Word> words) {
        if (expression.isEmpty()) {
            return List.of();
        }

        TreeSet<Integer> pages = new TreeSet<>();

        for (int start = 0; start <= words.size() - expression.size(); start++) {
            if (matchesAt(expression, words, start)) {
                pages.add(words.get(start).page());
            }
        }

        return List.copyOf(pages);
    }

    private boolean matchesAt(List<Word> expression, List<Word> words, int start) {
        for (int i = 0; i < expression.size(); i++) {
            Word word = words.get(start + i);

            if (!word.text().equals(expression.get(i).text())
                    || (i > 0 && word.hardBoundary())) {
                return false;
            }
        }

        return true;
    }

    private List<Word> splitIntoWords(List<String> pages) {
        List<Word> words = new ArrayList<>();
        boolean hardBoundary = false;

        for (int pageIndex = 0; pageIndex < pages.size(); pageIndex++) {
            String text = pages.get(pageIndex);
            int position = 0;

            while (position < text.length()) {
                if (!isWordCharacter(text.charAt(position))) {
                    hardBoundary |= isHardBoundary(text, position);
                    position++;
                    continue;
                }

                int start = position;

                while (position < text.length() && isWordCharacter(text.charAt(position))) {
                    position++;
                }

                words.add(new Word(
                        text.substring(start, position).toLowerCase(Locale.ROOT),
                        pageIndex + 1,
                        hardBoundary));
                hardBoundary = false;
            }
        }

        return words;
    }

    private boolean isWordCharacter(char c) {
        return Character.isLetterOrDigit(c) || c == '-' || c == '+' || c == '#';
    }

    private boolean isHardBoundary(String text, int position) {
        char c = text.charAt(position);

        if (c == '.') {
            // a period inside a word does not end a sentence: "www.example.com"
            return position + 1 == text.length()
                    || Character.isWhitespace(text.charAt(position + 1));
        }

        return HARD_BOUNDARIES.indexOf(c) >= 0;
    }
}
