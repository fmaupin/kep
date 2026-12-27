`KeywordLocationStep` is the last step of the keyword extraction pipeline (`@Order(7)`).

Its responsibility is to associate each final keyword with the document and the pages on which it appears. It runs in both `fast` and `quality` modes, after the LLM refinement.

**Main responsibilities**
* Search for each final keyword in the text of each page.
* Store the result in the `ProcessingContext` as `locatedKeywords`.
* Log a warning for each keyword that was not found.

The list of keywords and its order are not modified.

**Search method**

The search is delegated to `KeywordLocationService`, which takes a list of keywords and a list of documents. It does not depend on the pipeline.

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

`KeywordFormatter` formats each keyword for display:

```
énergie solaire | C:\documents\meteo.pdf | pages 1, 3, 4
```

A keyword that was not found does not stop the execution. It is displayed as follows:

```
énergie solaire | page not found
```

**Known limitations**

* A word hyphenated at the end of a line is not recognized as a single word.
* An expression spanning two pages is not found if a header, a footer or a page number stands between its words.
