# Teacher Question Import Format Guide

Use this guide when preparing Word (`.docx`), PDF, photo, or pasted-text MCQs for **Sawal**. All extraction runs privately on your phone — nothing is saved until you tap **Add**.

## Quick sample

```text
1. Which data structure uses FIFO order?
A) Stack
B) Queue
C) Tree
D) Graph
Ans: B
Explanation: Queues insert at the rear and remove from the front.

Q2. Which scheduling algorithm may cause starvation?
(a) FCFS  (b) Round Robin  (c) Priority  (d) Both (a) and (b)
Answer: C

3. भारत की राजधानी क्या है?
A) मुंबई
B) नई दिल्ली
C) कोलकाता
D) चेन्नई
उत्तर: B
```

## Supported formats and tips

- **Question starts:** `Q1.`, `Q.1`, `1.`, `1)`, `(1)`, `Question 1` (or Hindi `प्र. 1`, `प्रश्न 1`).
- **Options:** `A)`, `A.`, `(A)`, `a)`, `(a)`, `1)` — one per line or multiple on one line (such as `A) ...  B) ...  C) ...  D) ...`).
- **Word (`.docx`) documents:**
  - Multi-level auto-numbered lists are supported (level 1 = questions, level 2 = options).
  - Simple tables are supported (`Question`, `Option A`–`Option D`, `Answer`, `Explanation` columns in any order).
  - You can also mark the correct option in Word using **bold**, *underline*, text highlight, or colored text on just the correct option.
  - Embedded images inside `.docx` are skipped and counted; add images to individual questions afterwards if needed.
- **Ways to mark the correct answer:**
  - Inline answer lines: `Ans: B`, `Answer: (b)`, `Correct answer: C`, `Ans- 2`, `उत्तर: B`
  - Marker on the option itself: `*`, `✓`, `(correct)`
  - Answer key section at the end (`Answer Key` followed by `1-B 2-C` or `1. B`, `2. A`)
- **Explanations:** `Explanation:`, `Sol:`, `Solution:`, `Ans explanation:`, or `व्याख्या:`.
- **Code snippets in questions:**
  - Wrap multi-line code in triple backticks (` ``` `) on its own line before and after the code. Anything inside ` ``` ... ``` ` is kept verbatim and will never be split into options or questions.
  - Wrap short inline code in single backticks (for example, `` `printf()` ``).
- **Smart option locking:** Options containing `"All of the above"`, `"None of the above"`, `"Both A and B"` (or Hindi equivalents like `"उपरोक्त सभी"`, `"इनमें से कोई नहीं"`) automatically enable **Lock option order**.
- **Limits per import:** Files up to 10 MB, pasted text up to 200,000 characters, PDF text up to 50 pages, scanned PDF / OCR fallback up to 10 pages, photos up to 6 images, and up to 200 questions per batch.
