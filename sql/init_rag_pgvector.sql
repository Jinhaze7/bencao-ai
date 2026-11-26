-- Run manually in the RAG PostgreSQL database, NOT in the MySQL business database.
-- Installing the extension may require a privileged database administrator.
CREATE EXTENSION IF NOT EXISTS vector;

CREATE TABLE IF NOT EXISTS rag_embedding (
    document_id UUID NOT NULL,
    chunk_number INTEGER NOT NULL CHECK (chunk_number > 0),
    embedding vector(1024) NOT NULL CHECK (vector_norm(embedding) > 0),
    PRIMARY KEY (document_id, chunk_number)
);

CREATE INDEX IF NOT EXISTS rag_embedding_document_idx ON rag_embedding (document_id);

-- Optional approximate index for larger knowledge bases (run separately after evaluating recall):
-- CREATE INDEX rag_embedding_hnsw_idx ON rag_embedding USING hnsw (embedding vector_cosine_ops);
-- Document names, metadata and chunk text stay in MySQL. PostgreSQL stores vectors only.
-- Default queries use pgvector exact cosine distance search. No application-side vector scan.


