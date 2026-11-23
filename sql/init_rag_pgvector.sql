-- Run manually in the RAG PostgreSQL database, NOT in the MySQL business database.
-- Installing the extension may require a privileged database administrator.
CREATE EXTENSION IF NOT EXISTS vector;

CREATE TABLE IF NOT EXISTS rag_document (
    id UUID PRIMARY KEY,
    name VARCHAR(200) NOT NULL,
    embedding_model VARCHAR(200) NOT NULL,
    embedding_base_url VARCHAR(1024) NOT NULL,
    embedding_dimensions INTEGER NOT NULL CHECK (embedding_dimensions = 1024),
    chunk_count INTEGER NOT NULL CHECK (chunk_count > 0 AND chunk_count <= 256),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS rag_chunk (
    document_id UUID NOT NULL REFERENCES rag_document(id) ON DELETE CASCADE,
    chunk_number INTEGER NOT NULL CHECK (chunk_number > 0),
    content TEXT NOT NULL,
    embedding vector(1024) NOT NULL CHECK (vector_norm(embedding) > 0),
    PRIMARY KEY (document_id, chunk_number)
);

CREATE INDEX IF NOT EXISTS rag_document_embedding_model_idx ON rag_document (embedding_model);

-- Optional approximate index for larger knowledge bases (run separately after evaluating recall):
-- CREATE INDEX rag_chunk_embedding_hnsw_idx ON rag_chunk USING hnsw (embedding vector_cosine_ops);
-- Default queries use pgvector exact cosine distance search. No application-side vector scan.
