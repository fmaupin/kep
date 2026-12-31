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

package com.fmaupin.keyword.step;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import com.fmaupin.keyword.enumeration.PosCategory;
import com.fmaupin.keyword.exceptions.KeywordException;
import com.fmaupin.keyword.helper.PosTagging;
import com.fmaupin.keyword.model.BigramPosPattern;
import com.fmaupin.keyword.model.CandidateStats;
import com.fmaupin.keyword.model.TrigramPosPattern;
import com.fmaupin.keyword.model.ProcessingContext;
import com.fmaupin.keyword.model.Token;
import com.fmaupin.keyword.pipeline.PipelineStep;
import com.fmaupin.keyword.service.PosTaggerService;

import lombok.extern.slf4j.Slf4j;

/**
 * This class is responsible for extracting candidate keywords from the text
 * content of a document.
 */
@Component
@Order(3)
@Slf4j
public class CandidateExtractionStep
        implements PipelineStep<ProcessingContext, ProcessingContext> {
    private static final int MAX_CANDIDATES = 50;

    private static final int MIN_UNIGRAM_LENGTH = 3;
    private static final int MIN_NGRAM_TOKEN_LENGTH = 2;

    /*
     * N-gram bonuses. A single word has none, but no penalty either: it is often the
     * main subject of the document.
     */
    private static final double BIGRAM_BONUS = 1.20;
    private static final double TRIGRAM_BONUS = 1.10;

    /*
     * Importance of the candidate's presence in multiple chunks.
     */
    private static final double CHUNK_COVERAGE_WEIGHT = 0.5;

    /*
     * Minimum POS quality for a single-occurrence multi-word candidate.
     *
     * This prevents weak expressions.
     */
    private static final double MIN_SINGLE_OCCURRENCE_NGRAM_POS = 1.40;

    /*
     * An expression contained in a better one is kept if it is also used on its own
     * at least this number of times.
     */
    private static final int MIN_INDEPENDENT_OCCURRENCES = 2;

    /*
     * An expression that contains a better one is kept if it is repeated.
     */
    private static final int MIN_LONGER_EXPRESSION_FREQUENCY = 2;

    /*
     * Bonus for n-grams that appear in multiple chunks.
     */
    private static final double NGRAM_CHUNK_COVERAGE_BONUS = 1.20;

    /**
     * List of terms or words that are too generic
     * to be considered as keywords.
     */
    private static Set<String> stopWordsFr;
    private static Set<String> stopWordsEn;

    private static Set<String> genericTermsFr;
    private static Set<String> genericTermsEn;

    private final PosTaggerService posTaggerService;

    private static final List<BigramPosPattern> BIGRAM_PATTERNS = List.of(
            new BigramPosPattern(
                    1.50,
                    PosCategory.NOUN,
                    PosCategory.ADJ),

            new BigramPosPattern(
                    1.40,
                    PosCategory.ADJ,
                    PosCategory.NOUN),

            new BigramPosPattern(
                    1.35,
                    PosCategory.PROPN,
                    PosCategory.NOUN),

            new BigramPosPattern(
                    1.35,
                    PosCategory.NOUN,
                    PosCategory.PROPN));

    private static final List<TrigramPosPattern> TRIGRAM_PATTERNS = List.of(
            new TrigramPosPattern(
                    1.80,
                    PosCategory.NOUN,
                    PosCategory.ADJ,
                    PosCategory.ADJ),

            new TrigramPosPattern(
                    1.50,
                    PosCategory.NOUN,
                    PosCategory.NOUN,
                    PosCategory.ADJ),

            new TrigramPosPattern(
                    1.40,
                    PosCategory.NOUN,
                    PosCategory.ADJ,
                    PosCategory.NOUN),

            new TrigramPosPattern(
                    1.35,
                    PosCategory.ADJ,
                    PosCategory.NOUN,
                    PosCategory.ADJ),

            new TrigramPosPattern(
                    1.30,
                    PosCategory.ADJ,
                    PosCategory.NOUN,
                    PosCategory.NOUN),

            new TrigramPosPattern(
                    1.40,
                    PosCategory.PROPN,
                    PosCategory.NOUN,
                    PosCategory.NOUN));

    /*
     * In English, a noun can qualify another one without any link: source code.
     */
    private static final List<BigramPosPattern> ENGLISH_BIGRAM_PATTERNS = List.of(
            new BigramPosPattern(
                    1.45,
                    PosCategory.NOUN,
                    PosCategory.NOUN),
            new BigramPosPattern(
                    1.45,
                    PosCategory.PROPN,
                    PosCategory.PROPN));

    private static final List<TrigramPosPattern> ENGLISH_TRIGRAM_PATTERNS = List.of(
            new TrigramPosPattern(
                    1.40,
                    PosCategory.ADJ,
                    PosCategory.ADJ,
                    PosCategory.NOUN),
            new TrigramPosPattern(
                    1.40,
                    PosCategory.ADJ,
                    PosCategory.ADJ,
                    PosCategory.PROPN),
            new TrigramPosPattern(
                    1.35,
                    PosCategory.NOUN,
                    PosCategory.NOUN,
                    PosCategory.NOUN),
            new TrigramPosPattern(
                    1.35,
                    PosCategory.PROPN,
                    PosCategory.PROPN,
                    PosCategory.PROPN));

    /*
     * Quality of two French nouns joined by a link word: pompe à chaleur.
     */
    private static final double LINKED_NOUNS_QUALITY = 1.45;

    /*
     * With an adjective, the complete expression is preferred to its first words:
     * plan local d'urbanisme rather than plan local.
     */
    private static final double QUALIFIED_LINKED_NOUNS_QUALITY = 1.60;

    private static final Set<String> FRENCH_LINK_WORDS = Set.of("de", "d'", "du", "des", "à");

    private static final Pattern FRENCH_ELISION = Pattern.compile(
            "((?:[cdjlmnst]|qu)')(.+)",
            Pattern.CASE_INSENSITIVE);

    private static final Pattern FRENCH_PARTICIPLE = Pattern.compile(
            ".+(?:ant|é)e?s?",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    public CandidateExtractionStep(
            PosTaggerService posTaggerService) {
        this.posTaggerService = posTaggerService;
    }

    static {
        stopWordsFr = loadFile("/fr/stopwords.txt");
        stopWordsEn = loadFile("/en/stopwords.txt");

        genericTermsFr = loadFile("/fr/generic-terms.txt");
        genericTermsEn = loadFile("/en/generic-terms.txt");
    }

    @Override
    @SuppressWarnings("null")
    public ProcessingContext process(
            ProcessingContext ctx)
            throws KeywordException {
        ctx.getBenchmark().start();

        Set<String> stopWords = resolveStopWords(ctx.getLanguage());

        Set<String> genericTerms = resolveGenericTerms(ctx.getLanguage());

        Map<String, CandidateStats> candidates = new HashMap<>();

        for (String chunk : ctx.getChunks()) {
            extractFromChunk(
                    chunk,
                    stopWords,
                    genericTerms,
                    ctx.getLanguage(),
                    candidates);
        }

        List<CandidateStats> selected = topCandidateStats(
                candidates,
                MAX_CANDIDATES);

        ctx.setCandidates(selected.stream()
                .map(CandidateStats::getTerm)
                .toList());

        ctx.setCandidateScores(
                selected.stream()
                        .collect(
                                Collectors.toMap(
                                        candidate -> candidateKey(candidate.getTerm()),
                                        this::score)));

        log.info(
                "Selected {} candidate keywords",
                selected.size());

        ctx.getBenchmark().end(
                "Candidate extraction");

        return ctx;
    }

    private String candidateKey(String term) {
        return normalize(term);
    }

    // =========================================================
    // Resources
    // =========================================================

    static Set<String> loadFile(
            String resource) {
        InputStream input = CandidateExtractionStep.class
                .getResourceAsStream(resource);

        if (input == null) {
            log.error(
                    "Resource not found: {}. Using empty set.",
                    resource);

            return Collections.emptySet();
        }

        return readTerms(input);
    }

    @SuppressWarnings("null")
    static Set<String> readTerms(
            InputStream input) {
        try (input) {
            return new String(
                    input.readAllBytes(),
                    StandardCharsets.UTF_8)
                    .lines()
                    .map(String::trim)
                    .filter(line -> !line.isEmpty())
                    .map(line -> line.toLowerCase(Locale.ROOT))
                    .collect(
                            Collectors.toUnmodifiableSet());
        } catch (IOException e) {
            throw new IllegalStateException(
                    "Error loading candidate extraction step resources",
                    e);
        }
    }

    private Set<String> resolveStopWords(
            String language) {
        return switch (language.toLowerCase(Locale.ROOT)) {
            case "fr" -> stopWordsFr;
            case "en" -> stopWordsEn;
            default -> throw new IllegalArgumentException(
                    "Unsupported language: " + language);
        };
    }

    Set<String> resolveGenericTerms(
            String language) {
        return switch (language.toLowerCase(Locale.ROOT)) {
            case "fr" -> genericTermsFr;
            case "en" -> genericTermsEn;
            default -> throw new IllegalArgumentException(
                    "Unsupported language: " + language);
        };
    }

    // =========================================================
    // Extraction
    // =========================================================

    private void extractFromChunk(
            String chunk,
            Set<String> stopWords,
            Set<String> genericTerms,
            String language,
            Map<String, CandidateStats> candidates) {
        Set<String> candidatesInChunk = new HashSet<>();

        String[] sentences = chunk.split("(?<=[.!?])\\s+");

        for (String sentence : sentences) {
            extractFromSentence(
                    sentence,
                    stopWords,
                    genericTerms,
                    language,
                    candidates,
                    candidatesInChunk);
        }
    }

    private void extractFromSentence(
            String sentence,
            Set<String> stopWords,
            Set<String> genericTerms,
            String language,
            Map<String, CandidateStats> candidates,
            Set<String> candidatesInChunk) {
        List<Token> tokens = tokenize(sentence, language);

        if (tokens.isEmpty()) {
            return;
        }

        String[] words = extractWords(tokens);
        Optional<PosCategory[]> posTagsResult = tagWords(words, language);

        if (posTagsResult.isEmpty()) {
            return;
        }

        PosCategory[] posTags = posTagsResult.get();

        if (isFrench(language)) {
            tagParticiplesAsAdjectives(words, posTags);
            extractLinkedNouns(
                    words,
                    tokens,
                    posTags,
                    stopWords,
                    genericTerms,
                    candidates,
                    candidatesInChunk);
        }

        extractUnigrams(
                words,
                posTags,
                stopWords,
                genericTerms,
                candidates,
                candidatesInChunk);

        extractBigrams(
                words,
                tokens,
                posTags,
                stopWords,
                genericTerms,
                language,
                candidates,
                candidatesInChunk);

        extractTrigrams(
                words,
                tokens,
                posTags,
                stopWords,
                genericTerms,
                language,
                candidates,
                candidatesInChunk);
    }

    @SuppressWarnings("null")
    private String[] extractWords(
            List<Token> tokens) {
        return tokens.stream()
                .map(Token::getText)
                .toArray(String[]::new);
    }

    private Optional<PosCategory[]> tagWords(
            String[] words,
            String language) {
        PosCategory[] posTags = posTaggerService.tagCategories(
                words,
                language);

        if (posTags.length != words.length) {
            log.warn(
                    "POS tagger returned {} tags for {} tokens. "
                            + "Skipping sentence.",
                    posTags.length,
                    words.length);

            return Optional.empty();
        }

        return Optional.of(posTags);
    }

    private void extractUnigrams(
            String[] words,
            PosCategory[] posTags,
            Set<String> stopWords,
            Set<String> genericTerms,
            Map<String, CandidateStats> candidates,
            Set<String> candidatesInChunk) {
        for (int i = 0; i < words.length; i++) {
            String word = words[i];

            double posQuality = unigramPosQuality(
                    posTags[i]);

            if (!isValidUnigram(
                    word,
                    stopWords,
                    genericTerms) || posQuality <= 0.0) {
                continue;
            }

            addCandidate(
                    word,
                    1,
                    posQuality,
                    candidates,
                    candidatesInChunk);
        }
    }

    private void extractBigrams(
            String[] words,
            List<Token> tokens,
            PosCategory[] posTags,
            Set<String> stopWords,
            Set<String> genericTerms,
            String language,
            Map<String, CandidateStats> candidates,
            Set<String> candidatesInChunk) {
        for (int i = 0; i < words.length - 1; i++) {
            double posQuality = bigramPosQuality(
                    posTags[i],
                    posTags[i + 1],
                    language);

            String w1 = words[i];
            String w2 = words[i + 1];

            if (!isValidNgram(
                    stopWords,
                    genericTerms,
                    w1,
                    w2) || hasHardBoundary(tokens, i, i + 1) || posQuality <= 0.0) {
                continue;
            }

            if (log.isDebugEnabled()) {
                log.debug(
                        "BIGRAM: '{}' '{}' -> POS [{} / {}], quality={}",
                        w1,
                        w2,
                        posTags[i],
                        posTags[i + 1],
                        posQuality);
            }

            addCandidate(
                    w1 + " " + w2,
                    2,
                    posQuality,
                    candidates,
                    candidatesInChunk);
        }
    }

    private void extractTrigrams(
            String[] words,
            List<Token> tokens,
            PosCategory[] posTags,
            Set<String> stopWords,
            Set<String> genericTerms,
            String language,
            Map<String, CandidateStats> candidates,
            Set<String> candidatesInChunk) {
        for (int i = 0; i < words.length - 2; i++) {
            String w1 = words[i];
            String w2 = words[i + 1];
            String w3 = words[i + 2];

            double posQuality = trigramPosQuality(
                    posTags[i],
                    posTags[i + 1],
                    posTags[i + 2],
                    language);

            if (hasHardBoundary(tokens, i, i + 1)
                    || hasHardBoundary(tokens, i + 1, i + 2) || !isValidNgram(
                            stopWords,
                            genericTerms,
                            w1,
                            w2,
                            w3)
                    || posQuality <= 0.0) {
                continue;
            }

            addCandidate(
                    w1 + " " + w2 + " " + w3,
                    3,
                    posQuality,
                    candidates,
                    candidatesInChunk);
        }
    }

    /**
     * A French participle that follows a noun qualifies it, but the POS model often
     * sees a verb: plancher chauffant, toitures végétalisées.
     */
    private void tagParticiplesAsAdjectives(
            String[] words,
            PosCategory[] posTags) {

        for (int i = 1; i < words.length; i++) {
            if (posTags[i] == PosCategory.VERB
                    && PosTagging.isNoun(posTags[i - 1])
                    && FRENCH_PARTICIPLE.matcher(words[i]).matches()) {
                posTags[i] = PosCategory.ADJ;
            }
        }
    }

    /**
     * Extracts two French nouns joined by a link word. An adjective may follow
     * either of them: plan local d'urbanisme, îlot de chaleur urbain.
     */
    private void extractLinkedNouns(
            String[] words,
            List<Token> tokens,
            PosCategory[] posTags,
            Set<String> stopWords,
            Set<String> genericTerms,
            Map<String, CandidateStats> candidates,
            Set<String> candidatesInChunk) {

        for (int link = 1; link < words.length - 1; link++) {
            if (!FRENCH_LINK_WORDS.contains(normalize(words[link]))
                    || !isNominal(posTags[link + 1])) {
                continue;
            }

            boolean adjectiveBefore = link > 1 && PosTagging.isAdjective(posTags[link - 1]);
            int start = adjectiveBefore ? link - 2 : link - 1;

            if (!isNominal(posTags[start])) {
                continue;
            }

            List<Integer> ends = new ArrayList<>(List.of(link + 1));

            if (!adjectiveBefore
                    && link + 2 < words.length
                    && PosTagging.isAdjective(posTags[link + 2])) {
                ends.add(link + 2);
            }

            for (int end : ends) {
                List<String> parts = new ArrayList<>(Arrays.asList(words).subList(start, end + 1));
                parts.remove(link - start);

                if (hasHardBoundaryBetween(tokens, start, end)
                        || !isValidNgram(stopWords, genericTerms, parts.toArray(String[]::new))) {
                    continue;
                }

                addCandidate(
                        String.join(" ", Arrays.asList(words).subList(start, end + 1))
                                .replace("' ", "'"),
                        parts.size(),
                        parts.size() > 2 ? QUALIFIED_LINKED_NOUNS_QUALITY : LINKED_NOUNS_QUALITY,
                        candidates,
                        candidatesInChunk);
            }
        }
    }

    private boolean isNominal(PosCategory pos) {
        return PosTagging.isNoun(pos)
                || PosTagging.isProperName(pos);
    }

    private boolean hasHardBoundaryBetween(
            List<Token> tokens,
            int start,
            int end) {

        return IntStream.range(start, end)
                .anyMatch(i -> hasHardBoundary(tokens, i, i + 1));
    }

    // =========================================================
    // Candidate registration
    // =========================================================

    private void addCandidate(
            String term,
            int ngramSize,
            double posQuality,
            Map<String, CandidateStats> candidates,
            Set<String> candidatesInChunk) {
        String normalized = candidateKey(term);

        CandidateStats stats = candidates.computeIfAbsent(
                normalized,
                key -> new CandidateStats(
                        term,
                        ngramSize,
                        posQuality));

        stats.setFrequency(
                stats.getFrequency() + 1);

        /*
         * Keep the best POS interpretation.
         */
        stats.setPosQuality(
                Math.max(
                        stats.getPosQuality(),
                        posQuality));

        /*
         * Count the candidate only once per chunk.
         */
        if (candidatesInChunk.add(normalized)) {
            stats.setChunkFrequency(
                    stats.getChunkFrequency() + 1);
        }
    }

    // =========================================================
    // POS scoring
    // =========================================================

    /**
     * Quality of a unigram based on its POS.
     *
     * Nouns and proper names are interesting candidates.
     * Verbs, adverbs, determiners, etc. are rejected.
     */
    private double unigramPosQuality(
            PosCategory pos) {
        if (PosTagging.isProperName(pos)) {
            return 1.20;
        }

        if (PosTagging.isNoun(pos)) {
            return 0.85;
        }

        return 0.0;
    }

    /**
     * Quality of a bigram based on its POS pattern.
     */
    @SuppressWarnings("null")
    private double bigramPosQuality(
            PosCategory pos1,
            PosCategory pos2,
            String language) {
        if (containsInvalidPos(pos1, pos2)) {
            return 0.0;
        }

        if (!PosTagging.isNoun(pos1)
                && !PosTagging.isProperName(pos1)
                && !PosTagging.isNoun(pos2)
                && !PosTagging.isProperName(pos2)) {
            return 0.0;
        }

        return patterns(BIGRAM_PATTERNS, ENGLISH_BIGRAM_PATTERNS, language)
                .filter(pattern -> pattern.matches(pos1, pos2))
                .mapToDouble(BigramPosPattern::quality)
                .findFirst()
                .orElse(0.0);
    }

    /**
     * Quality of a trigram based on its POS pattern.
     */
    @SuppressWarnings("null")
    private double trigramPosQuality(
            PosCategory pos1,
            PosCategory pos2,
            PosCategory pos3,
            String language) {
        if (containsInvalidPos(pos1, pos2, pos3)) {
            return 0.0;
        }

        return patterns(TRIGRAM_PATTERNS, ENGLISH_TRIGRAM_PATTERNS, language)
                .filter(pattern -> pattern.matches(pos1, pos2, pos3))
                .mapToDouble(TrigramPosPattern::quality)
                .findFirst()
                .orElse(0.0);
    }

    private <T> Stream<T> patterns(
            List<T> common,
            List<T> english,
            String language) {

        return isFrench(language)
                ? common.stream()
                : Stream.concat(common.stream(), english.stream());
    }

    private boolean containsInvalidPos(
            PosCategory... positions) {
        return Arrays.stream(positions)
                .anyMatch(this::isInvalidCandidatePos);
    }

    private boolean isInvalidCandidatePos(
            PosCategory pos) {
        return PosTagging.isVerb(pos)
                || PosTagging.isFunctionWord(pos);
    }

    // =========================================================
    // Tokenization / boundaries
    // =========================================================

    private boolean isFrench(String language) {
        return "fr".equalsIgnoreCase(language);
    }

    /**
     * In French, an elided word is separated from the next one: l'eau becomes l'
     * and eau.
     */
    private List<Token> tokenize(
            String sentence,
            String language) {

        if (!isFrench(language)) {
            return tokenizeWithBoundaries(sentence);
        }

        List<Token> result = new ArrayList<>();

        // typographic apostrophe
        for (Token token : tokenizeWithBoundaries(sentence.replace('\u2019', '\''))) {
            Matcher elision = FRENCH_ELISION.matcher(token.getText());

            if (elision.matches()) {
                result.add(new Token(elision.group(1), token.isHardBoundary()));
                result.add(new Token(elision.group(2), false));
            } else {
                result.add(token);
            }
        }

        return result;
    }

    /**
     * Punctuation is not simply discarded.
     *
     * We remember whether a hard punctuation boundary exists
     * between two lexical tokens.
     */
    private List<Token> tokenizeWithBoundaries(
            String sentence) {
        List<Token> result = new ArrayList<>();

        StringBuilder current = new StringBuilder();

        boolean hardBoundary = false;

        for (int i = 0; i < sentence.length(); i++) {
            char c = sentence.charAt(i);

            if (Character.isLetterOrDigit(c)
                    || c == '-'
                    || c == '+'
                    || c == '#'
                    || c == '\'') {

                current.append(c);
                continue;
            }

            /*
             * We encountered a separator.
             */
            if (!current.isEmpty()) {
                result.add(
                        new Token(
                                current.toString(),
                                hardBoundary));

                current.setLength(0);

                hardBoundary = false;
            }

            /*
             * Strong punctuation boundaries.
             */
            if (isHardBoundary(c)) {
                hardBoundary = true;
            }
        }

        if (!current.isEmpty()) {
            result.add(
                    new Token(
                            current.toString(),
                            hardBoundary));
        }

        return result;
    }

    /**
     * Punctuation that prevents two tokens from forming
     * an n-gram.
     *
     * Example:
     *
     * agriculture, transport
     *
     * must NOT produce:
     *
     * agriculture transport
     */
    private boolean isHardBoundary(
            char c) {

        return switch (c) {
            case ',', ';', ':',
                    '(', ')',
                    '[', ']',
                    '{', '}',
                    '/', '|',
                    '!', '?',
                    '"' ->
                true;

            default ->
                false;
        };
    }

    /**
     * Returns true when a hard punctuation boundary exists
     * between token index left and token index right.
     */
    boolean hasHardBoundary(
            List<Token> tokens,
            int left,
            int right) {

        if (left < 0
                || right >= tokens.size()
                || right != left + 1) {

            return true;
        }

        return tokens.get(right).isHardBoundary();
    }

    private String normalize(String value) {
        return value
                .trim()
                .toLowerCase(Locale.ROOT)
                .replaceAll("\\s+", " ");
    }

    // =========================================================
    // Validation
    // =========================================================

    private boolean isValidUnigram(
            String word,
            Set<String> stopWords,
            Set<String> genericTerms) {
        String normalized = normalize(word);

        if (normalized.length() < MIN_UNIGRAM_LENGTH) {
            return false;
        }

        if (stopWords.contains(normalized)) {
            return false;
        }

        if (genericTerms.contains(normalized)) {
            return false;
        }

        /*
         * Reject tokens composed only of digits.
         */
        return (!normalized.matches("\\d+"));
    }

    /**
     * A generic term is accepted in an expression, which makes it specific, unless
     * all the words are generic.
     */
    private boolean isValidNgram(
            Set<String> stopWords,
            Set<String> genericTerms,
            String... words) {

        return Arrays.stream(words).allMatch(word -> isValidNgramToken(word, stopWords))
                && !Arrays.stream(words).map(this::normalize).allMatch(genericTerms::contains);
    }

    private boolean isValidNgramToken(
            String token,
            Set<String> stopWords) {
        String normalized = normalize(token);

        if (normalized.length() < MIN_NGRAM_TOKEN_LENGTH) {
            return false;
        }

        if (stopWords.contains(normalized)) {
            return false;
        }

        return !normalized.matches("\\d+");
    }

    // =========================================================
    // Ranking
    // =========================================================

    @SuppressWarnings("null")
    List<CandidateStats> topCandidateStats(
            Map<String, CandidateStats> candidates,
            int limit) {
        List<CandidateStats> ranked = candidates.values()
                .stream()
                .filter(candidate -> isUsefulCandidate(candidate))
                .sorted(
                        Comparator
                                .comparingDouble(
                                        this::score)
                                .reversed()
                                .thenComparing(
                                        CandidateStats::getTerm,
                                        String.CASE_INSENSITIVE_ORDER))
                .toList();

        List<CandidateStats> selected = removeRedundantCandidates(
                ranked,
                limit);

        logCandidates(selected);

        return selected;
    }

    private boolean isUsefulCandidate(
            CandidateStats candidate) {
        /*
         * Basic unigram length.
         */
        if (candidate.getNgramSize() == 1
                && candidate.getTerm().length() < MIN_UNIGRAM_LENGTH) {
            return false;
        }

        /*
         * Verify the expected number of tokens.
         */
        if (candidate.getNgramSize() >= 2) {
            String[] tokens = candidate.getTerm().split(" ");

            if (tokens.length < candidate.getNgramSize()) {
                return false;
            }
        }

        /*
         * No useful POS = no candidate.
         */
        if (candidate.getPosQuality() <= 0.0) {
            return false;
        }

        /*
         * Frequency must be positive.
         */
        if (candidate.getFrequency() < 1) {
            return false;
        }

        /*
         * A multi-word expression seen only once and
         * having a weak POS structure is rejected.
         *
         * This removes candidates such as:
         *
         * science quotidien
         * météorologie température
         * numériques satellites
         */
        if (candidate.getNgramSize() >= 2
                && candidate.getFrequency() == 1
                && candidate.getChunkFrequency() == 1
                && candidate.getPosQuality() < MIN_SINGLE_OCCURRENCE_NGRAM_POS) {

            return false;
        }

        return true;
    }

    /**
     * Final candidate score.
     *
     * score =
     *
     * frequency
     * × chunk coverage
     * × ngram bonus
     * × POS quality
     * × specificity bonus
     */
    double score(
            CandidateStats candidate) {
        /*
         * Logarithmic frequency.
         *
         * freq 1 -> 0.69
         * freq 5 -> 1.79
         * freq 20 -> 3.04
         * freq 100 -> 4.61
         */
        double frequencyScore = Math.log1p(
                candidate.getFrequency());

        /*
         * Chunk coverage.
         */
        double chunkScore = 1.0
                + CHUNK_COVERAGE_WEIGHT
                        * Math.log1p(
                                candidate
                                        .getChunkFrequency());

        if (candidate.getNgramSize() >= 2) {
            chunkScore *= NGRAM_CHUNK_COVERAGE_BONUS;
        }

        /*
         * Multi-word expression bonus.
         */
        double ngramBonus = switch (candidate.getNgramSize()) {
            case 2 ->
                BIGRAM_BONUS;

            case 3 ->
                TRIGRAM_BONUS;

            default ->
                1.0;
        };

        /**
         * Specificity bonus for n-grams.
         */
        double specificityBonus = specificityBonus(candidate);

        /*
         * POS quality.
         */
        double posQuality = candidate.getPosQuality();

        return frequencyScore
                * chunkScore
                * ngramBonus
                * posQuality
                * specificityBonus;
    }

    private double specificityBonus(
            CandidateStats candidate) {
        return switch (candidate.getNgramSize()) {
            case 2 -> 1.15;
            case 3 -> 1.20;
            default -> 1.0;
        };
    }

    // =========================================================
    // Redundancy
    // =========================================================

    private List<CandidateStats> removeRedundantCandidates(
            List<CandidateStats> ranked,
            int limit) {
        List<CandidateStats> selected = new ArrayList<>();

        for (CandidateStats candidate : ranked) {
            boolean redundant = false;

            for (CandidateStats existing : selected) {
                if (isLexicallyRedundant(
                        candidate,
                        existing)) {
                    redundant = true;
                    break;
                }
            }

            if (!redundant) {
                selected.add(candidate);
            }

            if (selected.size() >= limit) {
                break;
            }
        }

        return selected;
    }

    private boolean isLexicallyRedundant(
            CandidateStats candidate,
            CandidateStats existing) {
        /*
         * Two different unigrams are not redundant.
         */
        if (candidate.getNgramSize() == 1
                && existing.getNgramSize() == 1) {
            return false;
        }

        List<String> candidateTokens = tokenizeTerm(
                candidate.getTerm());

        List<String> existingTokens = tokenizeTerm(
                existing.getTerm());

        /*
         * Exact match.
         */
        if (candidateTokens.equals(
                existingTokens)) {
            return true;
        }

        /*
         * Sub-expression.
         *
         * Example :
         * 
         * machine learning
         * machine learning algorithm
         *
         * The occurrences of the longer one are also counted in the shorter one.
         */
        if (containsTokenSequence(
                existingTokens,
                candidateTokens)) {
            return candidate.getFrequency() < existing.getFrequency() + MIN_INDEPENDENT_OCCURRENCES;
        }

        return containsTokenSequence(
                candidateTokens,
                existingTokens)
                && (candidate.getFrequency() < MIN_LONGER_EXPRESSION_FREQUENCY
                        || candidate.getNgramSize() <= existing.getNgramSize());
    }

    private List<String> tokenizeTerm(
            String term) {
        return Arrays.stream(
                normalize(term)
                        .replace("'", "' ")
                        .split(" "))
                .toList();
    }

    private boolean containsTokenSequence(
            List<String> source,
            List<String> target) {
        if (target.size() >= source.size()) {
            return false;
        }

        for (int i = 0; i <= source.size() - target.size(); i++) {
            boolean match = true;

            for (int j = 0; j < target.size(); j++) {
                if (!source.get(i + j)
                        .equals(target.get(j))) {
                    match = false;
                    break;
                }
            }

            if (match) {
                return true;
            }
        }

        return false;
    }

    // =========================================================
    // Logging
    // =========================================================

    private void logCandidates(
            List<CandidateStats> candidates) {
        log.info(
                candidates.stream()
                        .map(candidate -> String.format(
                                Locale.ROOT,
                                "%s [score=%.2f, freq=%d, chunks=%d, ngram=%d, pos=%.2f]",
                                candidate.getTerm(),
                                score(candidate),
                                candidate.getFrequency(),
                                candidate.getChunkFrequency(),
                                candidate.getNgramSize(),
                                candidate.getPosQuality()))
                        .collect(
                                Collectors.joining(
                                        ", ",
                                        "Top candidates: ",
                                        "")));
    }
}
