The `LlmRefinementStep` selects the final keywords of the `quality` mode with a local Large Language Model (LLM), run by Ollama.

The LLM does not write any keyword. It gives a score to each candidate found by the previous steps, and the 10 best ones are kept. This step is only executed in quality mode. In other modes, the processing context is returned unchanged.

**Responsibilities**

The step performs the following operations:

* Check whether LLM refinement is enabled.
* Gather the selected keywords and the other candidates, without their variants.
* Ask the LLM, for each of them, whether it is a useful keyword of the document.
* Read the probability of a positive answer.
* Keep the 10 keywords with the highest probabilities.

**Overall processing flow**

```
Selected keywords (max 20)
       +
Other candidates (max 50 in all)
       │
       ▼
Removal of the variants
       │
       ▼
One question per keyword  ──►  LLM (qwen2.5:7b)
       │
       ▼
Probability of "Yes"
       │
       ▼
Ranking by score, then by selection order
       │
       ▼
Final keywords (max 10)
```

**Execution mode**

The refinement step is explicitly restricted to quality mode:

```
if (!"quality".equalsIgnoreCase(ctx.getMode())) {
    return ctx;
}
```

This is important because LLM inference is significantly more expensive than the deterministic processing performed by the preceding stages.

**Keywords submitted**

The keywords selected by `KeywordSelectionStep` come first, in their order, followed by the other candidates of `CandidateExtractionStep`. The LLM can therefore recover a candidate that the selection had left out.

Only the first variant of a keyword is submitted. `KeywordVariant` ignores the case, the plural and the elided articles: `solar panel` and `Solar panels` are the same keyword.

**One question per keyword**

The LLM reads the first 2,500 characters of the document, which are enough to know its subject, then answers a closed question:

```
Extracted expression: "..."
Is it a useful keyword? Answer Yes or No.
```

The prompt defines a useful keyword (a precise subject, object, technique, organisation or concept that a reader could type in a search engine) and a bad one (too generic, truncated, badly formed or off topic).

Judging each keyword alone is more reliable than asking for a choice in a list: the answer does not depend on the order of the list, and the LLM can neither forget a keyword nor make one up.

The start of the prompt is the same for all the keywords of a document. Ollama keeps it in memory, so that only the end is read again for each keyword.

**Score**

The LLM generates a single word (`num_predict = 1`), the most likely one (`temperature = 0`). The option `logprobs` returns the probabilities of the most likely first words. The score is the share of "Yes":

$$
\operatorname{score} = \frac{P(\text{Yes})}{P(\text{Yes}) + P(\text{No})}
$$

The score is 0 if "Yes" is not one of these words.

Scores are rounded to the nearest 0.05. Two keywords with the same rounded score keep the order of the previous step, because such a small difference is not meaningful.

The same question may get a slightly different probability from one run to another, even at temperature 0. The order of the keywords, and one or two keywords of the list, can therefore change between two runs on the same document.

**Versions of Ollama without probabilities**

Ollama returns the probabilities since version 0.12.11. With an older version, the word generated is used: 1 for "Yes", 0 for any other answer. The keywords accepted by the LLM are then ranked in the order of the previous step. The results measured are equivalent.

**LLM model and communication**

The step uses the /api/generate endpoint of the local Ollama server:

```
http://localhost:11434/api/generate
```

The address of the server is configurable (`ollama.base-url`). The model is `qwen2.5:7b`.

The requests are sent one after the other with Java's built-in HttpClient, with a timeout of 120 seconds each. Streaming is disabled, so that each answer is a single JSON object.

**Error handling**

Several failure conditions are explicitly handled:

* non-HTTP-200 Ollama responses;
* missing response field;
* JSON parsing errors;
* HTTP communication errors;
* interrupted requests.

HTTP and parsing failures are wrapped in KeywordException:

```
throw new KeywordException("LLM refinement failed", e);
```

If the thread is interrupted, the keywords of the previous step are kept and the interruption flag is restored:

```
Thread.currentThread().interrupt();
```

**Logging and benchmarking**

The number of keywords scored and the final list are logged. The score of each keyword is logged in debug.

The duration is measured independently from the other processing stages:

```
ctx.getBenchmark().start();
...
ctx.getBenchmark().end("Llm refinement");
```

It depends on the number of candidates, not on the length of the document: about 15 to 20 seconds per document for 50 candidates, with a 4 GB GPU.

**Technical characteristics**

| Property                 | Implementation                           |
| ------------------------ | ---------------------------------------- |
| Pipeline order           | `6`                                      |
| Execution mode           | `quality` only                           |
| LLM runtime              | Ollama                                   |
| LLM model                | `qwen2.5:7b`                             |
| API                      | `/api/generate`                          |
| Requests                 | One per keyword, about 50 per document   |
| Text submitted           | First 2,500 characters                   |
| Expected answer          | `Yes` or `No`, with its probability      |
| Output size              | Maximum 10 keywords                      |
| Hallucination protection | The LLM does not write keywords          |
| HTTP timeout             | 120 seconds per request                  |
| Benchmarking             | Yes                                      |
| External/cloud LLM       | No                                       |

**Role in the overall pipeline**

`LlmRefinementStep` is the final quality-control stage of the keyword extraction pipeline.

The preceding stages are responsible for progressively narrowing the search space:

```
PDF
 │
 ▼
Text extraction & language detection
 │
 ▼
Content-aware chunking
 │
 ▼
Candidate extraction
 │
 ▼
Embedding generation
 │
 ▼
Semantic + lexical selection + MMR
 │
 ▼
Selected keywords + other candidates
 │
 ▼
Score of each keyword by the LLM
 │
 ▼
Final keywords
```

The architectural separation is intentional: deterministic NLP and embedding-based processing find the candidates and rank them, while the LLM only judges whether each one is a good keyword for the subject of the document. Every final keyword therefore comes from the text.
