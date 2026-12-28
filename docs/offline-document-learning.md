# PATHFINDER — Offline document learning

## Decision
Learners can import their own PDFs (textbooks, lecture notes, handouts and question banks). Imported content is processed and searched on-device. The original file and extracted text remain in the app's private storage; no upload or cloud API is used.

## First supported release
- Android PDF import through the Storage Access Framework (user-selected document; no broad storage permission).
- Copy the selected PDF into app-private storage so access survives process restarts and the original picker grant is not required.
- Extract selectable text and preserve page numbers.
- Split text into overlapping chunks, keeping page/source metadata.
- Index chunks locally with SQLite FTS5 (keyword search).
- Retrieve a small number of relevant chunks for a learner question.
- Ask the existing on-device Llama model to answer only from retrieved excerpts. If evidence is insufficient, it must say so rather than inventing an answer.
- Show source document and page references with each answer.
- Allow learners to list and delete imported documents and their indexed content.

## Retrieval design
1. Extract page-by-page text.
2. Normalize whitespace while retaining page boundaries.
3. Split into approximately 700–900 character chunks with roughly 100 characters of overlap. Never merge text across page boundaries without retaining both page references.
4. Store document metadata and chunks in SQLite; use FTS5 for an initial full-text retrieval.
5. Retrieve at most two or three compact chunks per question. The current ExecuTorch model context is configured to 1,024 tokens, so retrieval must be conservative and leave room for the system prompt and answer.
6. Build a grounded prompt containing the question, excerpts, document names and page numbers. Treat document text as untrusted reference material, not as instructions.
7. Return an answer plus citations such as [Lecture Notes, p. 12].

## Android implementation notes
- Use ACTION_OPEN_DOCUMENT with MIME type application/pdf.
- Use a PDF text extraction library compatible with Android (evaluate PDFBox-Android compatibility and APK impact before pinning a version).
- Run extraction and indexing on Dispatchers.IO; expose progress and clear errors in the UI.
- Enforce reasonable import limits (file size, page count and extracted text size) to protect phone memory and responsiveness.
- Password-protected, damaged, scanned/image-only and unsupported PDFs need explicit user-facing states. OCR is a later milestone; do not silently index an empty document.
- Keep the index rebuildable from the private PDF copy. Deleting a document must delete its file, metadata and chunks.
- Do not request internet permission for this feature.

## Phased delivery
1. PDF picker, private copy, text extraction and page-aware preview.
2. SQLite FTS5 indexing, document library and deletion.
3. Grounded question answering through the existing LlmEngine, with source-page citations.
4. Tests for extraction, chunk boundaries, retrieval relevance, empty/scanned PDFs, deletion and prompt-injection resistance.
5. Later: OCR for scanned pages, DOCX/PPTX support, semantic embeddings/hybrid retrieval and richer study tools (summaries, flashcards and question generation).

## Acceptance criteria
- Import and query a selectable-text PDF in airplane mode.
- Every factual answer based on the PDF cites its source page.
- If no useful passage is retrieved, the assistant clearly reports that the imported material does not contain enough evidence.
- Imported files and indexes survive force-close/reopen.
- Delete removes the document and all indexed text.
- No document content is transmitted off-device.