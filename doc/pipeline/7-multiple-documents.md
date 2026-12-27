`DocumentBatchService` processes the documents given with `--file`, one after the other, and builds the list of keywords common to all of them.

It is not a pipeline step: it runs the pipeline (steps 1 to 6) once per document, then works on all the results.

```
For each document
   pipeline (steps 1 to 6) → keywords + text of each page
     │
     ▼
KeywordMergeService → common list of keywords
     │
     ▼
KeywordLocationService → documents and pages of each keyword
     │
     ▼
BatchResult
   ├── processed (number of documents)
   ├── failed (path and cause)
   └── keywords
```

**Processing of the documents**

* Documents are processed in the order of the parameters, in the same mode, each with a new `ProcessingContext`.
* A document given several times is processed once. Normalized absolute paths are compared, ignoring case on Windows.
* A document in error (missing file, unreadable PDF, PDF without text, unsupported language, Ollama failure...) is reported with its path and the cause, then the next one is processed. No keyword is associated with it.
* The keywords and the time of each step are logged for each document processed.

**Merging of the keywords**

* Two identical keywords, ignoring case and spacing, are merged. The first form encountered is kept.
* The list follows the order of the documents, then the order of the keywords in each document.
* The length of the list is not limited: up to 20 keywords per document in `fast` mode and 10 in `quality` mode, minus the duplicates.

**Location of the keywords**

Each keyword is searched for in all the documents, including those in which it was not selected. The search is delegated to `KeywordLocationService`, which takes a list of keywords and a list of documents.

Keywords and pages are split into words, then compared word by word. A plain text search would miss some keywords, because `CandidateExtractionStep` ignores part of the punctuation: `www.mozilla` in the document produces the candidate `www mozilla`.

| Case | Rule | Example |
| --- | --- | --- |
| Case, spacing, line breaks | Ignored | `Solar  Energy` matches `solar energy` |
| Whole words | Required | `eau` is not found in `bateau` |
| Straight or typographic apostrophe | Separates words | `énergie solaire` is found in `L'énergie solaire` |
| Hyphen | Part of the word | `trees` is not found in `trace-trees` |
| `, ; : ( ) [ ] { } / \| ! ? "` and end of sentence | Prevent a match | `énergie, solaire` does not match `énergie solaire` |

**Page numbers**

* Page numbers are positions in the PDF file: the first page is 1, whatever number is printed on it.
* They are sorted, without duplicates.
* An expression spanning two pages belongs to the page on which it starts.

**Output**

```
LocatedKeyword
   ├── text
   └── documents
          ├── path
          └── pages
```

`SynthesisFormatter` formats the synthesis displayed once, at the end of the execution:

```
==== SYNTHESIS ====
Documents: 2 processed, 1 failed
Failed: C:\documents\notes.pdf (Input file does not exist)

==== KEYWORDS ====
énergie solaire | C:\documents\meteo.pdf | pages 1, 3, 4
                | C:\documents\climat.pdf | page 2
effet de serre  | C:\documents\climat.pdf | pages 1, 5

==== GLOBAL BENCHMARK ====
Total time: 8450 ms
```

A keyword that was not found in any document does not stop the execution. A warning is logged and it is displayed as follows:

```
énergie solaire | page not found
```

**Known limitations**

* A word hyphenated at the end of a line is not recognized as a single word.
* An expression spanning two pages is not found if a header, a footer or a page number stands between its words.
* A keyword may be found in a document written in another language, with another meaning.
