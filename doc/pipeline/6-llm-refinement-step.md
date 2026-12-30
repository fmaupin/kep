The `LlmRefinementStep` performs a final semantic and qualitative refinement of the keywords selected by the previous pipeline stage.

It uses a local Large Language Model (LLM) through Ollama to remove redundant, generic, or insufficiently informative keywords while preserving the exact wording of the original candidates.

This step is only executed in quality mode. In other modes, the processing context is returned unchanged.

**Responsibilities**

The step performs the following operations:

* Check whether LLM refinement is enabled.
* Limit the input to the top 20 keywords produced by the previous selection step.
* Build a constrained prompt for the LLM.
* Send the request to a local Ollama instance.
* Parse the LLM response as a JSON array.
* Validate the returned keywords against the submitted keywords.
* Replace the selected keywords with the validated LLM output.
* Fall back to the original keywords if the LLM produces no valid result.

**Execution mode**

The refinement step is explicitly restricted to quality mode:

```
if (!"quality".equalsIgnoreCase(ctx.getMode())) {
    return ctx;
}
```

This is important because LLM inference is significantly more expensive than the deterministic processing performed by the preceding stages.

Consequently:

* quality mode → LLM refinement is performed.
* other modes → no LLM call is made and the existing keyword list is preserved.

**Input limitation**

Only the first 20 keywords produced by KeywordSelectionStep are passed to the LLM, which must return 10 of them. Submitting more keywords than requested gives the LLM a real choice:

```
List<String> top = ctx.getKeywords()
        .stream()
        .limit(MAX_SUBMITTED_KEYWORDS)
        .toList();
```

The LLM is therefore not responsible for selecting keywords from the complete candidate pool. Semantic ranking and diversity selection have already been performed by the previous step.

The LLM acts as a final qualitative filter rather than as the primary keyword extraction mechanism.

**LLM model and communication**

The step communicates with a locally running Ollama server using the /api/generate endpoint:

```
http://localhost:11434/api/generate
```

The address of the server is configurable (`ollama.base-url`).

The configured model is:

```
qwen2.5:7b
```

The request is performed using Java's built-in HttpClient.

The HTTP request has a timeout of 120 seconds, reflecting the potentially high latency of local LLM inference.

Streaming is explicitly disabled:

```
"stream": false
```

This allows the complete generated response to be processed as a single JSON response.

**Prompt constraints**

The prompt strongly constrains the LLM's behavior.

The model is instructed to:

* remove redundant or synonymous keywords;
* remove generic or insufficiently informative terms;
* prefer specific and meaningful keywords;
* never invent new keywords;
* never rephrase keywords;
* never translate keywords;
* never correct spelling;
* preserve the original capitalization and wording;
* return exactly 10 keywords when at least 10 valid candidates are available;
* return fewer only when fewer than 10 meaningful candidates exist;
* return only a JSON array.

The most important constraint is that the LLM must select keywords from the supplied list rather than generate new terminology.

This makes the LLM a controlled reranking/filtering component, rather than an open-ended text generation component.

**Structured output**

The expected response format is:

```
["keyword1", "keyword2", "keyword3"]
```

The response is first extracted using extractJsonArray().

This method searches for the first [ and the last ]:

```
int start = input.indexOf('[');
int end = input.lastIndexOf(']');
```

This provides some tolerance to an LLM response that accidentally contains additional text around the JSON array.

If no valid array boundaries can be found, the step raises a KeywordException.

The extracted content is then deserialized using Jackson into:

```
List<String>
```

**Output validation**

Because an LLM cannot be assumed to follow the prompt perfectly, the generated keywords are validated before being accepted.

A returned keyword is accepted only if it is one of the keywords submitted to the LLM:

```
List<String> validated = keepSubmittedKeywords(refined, top);
```

* The whole expression is compared, not its individual words.
* Case and spacing are ignored, and the submitted form is kept.
* Duplicates are removed.
* The order returned by the LLM is preserved.
* Ignored keywords are logged as warnings.

For example, if the submitted keywords contain:

```
solar module
photovoltaic solar
```

the LLM can introduce neither `wind turbine` nor `photovoltaic solar module`. The second one only uses submitted words, but the expression may not appear in the document, so no page could be associated with it.

**Fallback behavior**

If the LLM returns keywords but none pass validation, the step falls back to the first 10 submitted keywords. The final list is also limited to 10 keywords if the LLM returns more:

```
ctx.setKeywords((validated.isEmpty() ? top : validated).stream()
        .limit(MAX_KEYWORDS)
        .toList());
```

Therefore, an unsuccessful refinement does not normally result in an empty keyword list.

The overall behavior is:

```
Selected keywords
       │
       ▼
    Top 20
       │
       ▼
   LLM/Qwen 2.5
       │
       ▼
 JSON array
       │
       ▼
Submitted keyword check
       │
       ├── valid results ──► refined keywords
       │
       └── no valid result ─► original top 10
```

**Error handling**

Several failure conditions are explicitly handled:

* non-HTTP-200 Ollama responses;
* missing response field;
* missing JSON array in the generated response;
* JSON parsing errors;
* HTTP communication errors;
* interrupted requests.

HTTP and parsing failures are wrapped in KeywordException:

```
throw new KeywordException("LLM refinement failed", e);
```

If the thread is interrupted, the interruption flag is restored:

```
Thread.currentThread().interrupt();
```

This is important for correct Java concurrency behavior.

**Benchmarking**

Like the other pipeline stages, the step integrates with the application's benchmarking mechanism:

```
ctx.getBenchmark().start();
...
ctx.getBenchmark().end("Llm refinement");
```

This makes the potentially expensive LLM inference time measurable independently from the other processing stages.

**Technical characteristics**

| Property                 | Implementation                 |
| ------------------------ | ------------------------------ |
| Pipeline order           | `6`                            |
| Execution mode           | `quality` only                 |
| LLM runtime              | Ollama                         |
| LLM model                | `qwen2.5:7b`                   |
| API                      | `/api/generate`                |
| Streaming                | Disabled                       |
| Input size               | Maximum 20 keywords            |
| Output size              | Maximum 10 keywords            |
| Expected output          | JSON array of strings          |
| Output validation        | Submitted keyword check        |
| Hallucination protection | Yes                            |
| Fallback                 | Original top-10 keywords       |
| HTTP timeout             | 120 seconds                    |
| Benchmarking             | Yes                            |
| External/cloud LLM       | No                             |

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
Top keywords
 │
 ▼
LLM qualitative refinement
 │
 ▼
Final keywords
```

The architectural separation is intentional: deterministic NLP and embedding-based processing perform the main extraction and ranking, while the LLM is used only at the end to apply higher-level semantic judgment such as redundancy, specificity, and informativeness.

This limits the LLM's influence and reduces the risk of hallucination, while still allowing it to perform a qualitative distinction that is difficult to express entirely through deterministic scoring rules.

