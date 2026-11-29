package top.jinhaze.agent.rag.repository;

import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import top.jinhaze.agent.config.properties.RagProperties;
import top.jinhaze.agent.rag.dto.ChunkDetail;
import top.jinhaze.agent.rag.dto.DocumentInfo;
import top.jinhaze.agent.rag.service.RagService;

/** MySQL is the source of truth for RAG documents, metadata and chunk text. */
@Repository
@Slf4j
public class MysqlRagStore {
    private final JdbcTemplate jdbc;
    private final RagProperties properties;
    public MysqlRagStore(JdbcTemplate jdbc, RagProperties properties) { this.jdbc = jdbc; this.properties = properties; }
    public List<DocumentInfo> list() {
        return jdbc.query("SELECT id, name, chunk_count FROM rag_document ORDER BY created_at DESC, id",
                (rs, row) -> new DocumentInfo(rs.getString("id"), rs.getString("name"), rs.getInt("chunk_count")));
    }
    public boolean exists(String id) {
        return Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM rag_document WHERE id = ?)", Boolean.class, id));
    }
    public List<ChunkDetail> chunks(String id) {
        return jdbc.query("SELECT chunk_number, content FROM rag_chunk WHERE document_id = ? ORDER BY chunk_number",
                (rs, row) -> new ChunkDetail(rs.getInt("chunk_number"), rs.getString("content")), id);
    }
    public boolean hasDocuments() { return Boolean.TRUE.equals(jdbc.queryForObject("""
            SELECT EXISTS (SELECT 1 FROM rag_document WHERE embedding_model = ? AND embedding_base_url = ? AND embedding_dimensions = ?)
            """, Boolean.class, properties.embeddingModel(), properties.baseUrl(), properties.dimensions())); }
    public List<String> activeDocumentIds() {
        return jdbc.query("SELECT id FROM rag_document WHERE embedding_model = ? AND embedding_base_url = ? AND embedding_dimensions = ?",
                (rs, row) -> rs.getString("id"), properties.embeddingModel(), properties.baseUrl(), properties.dimensions());
    }
    @Transactional
    public void save(String id, String name, List<RagService.Chunk> chunks) {
        log.info("写入 MySQL 文档记录：id={}, name={}, chunks={}", id, name, chunks.size());
        jdbc.update("INSERT INTO rag_document (id, name, embedding_model, embedding_base_url, embedding_dimensions, chunk_count) VALUES (?, ?, ?, ?, ?, ?)",
                id, name, properties.embeddingModel(), properties.baseUrl(), properties.dimensions(), chunks.size());
        jdbc.batchUpdate("INSERT INTO rag_chunk (document_id, chunk_number, content) VALUES (?, ?, ?)", chunks, chunks.size(),
                (statement, chunk) -> { statement.setString(1, id); statement.setInt(2, chunk.number()); statement.setString(3, chunk.text()); });
    }
    @Transactional
    public void delete(String id) {
        log.info("删除 MySQL 文档记录：id={}", id);
        jdbc.update("DELETE FROM rag_document WHERE id = ?", id);
    }
    public List<RagService.Hit> loadHits(List<PgVectorStore.VectorHit> vectorHits) {
        List<RagService.Hit> hits = vectorHits.stream().map(hit -> jdbc.query("""
                SELECT d.name, c.content FROM rag_document d JOIN rag_chunk c ON c.document_id = d.id
                WHERE d.id = ? AND c.chunk_number = ?
                """, rs -> rs.next() ? new RagService.Hit(hit.documentId(), rs.getString("name"), hit.chunk(), hit.score(), rs.getString("content")) : null,
                hit.documentId(), hit.chunk())).filter(java.util.Objects::nonNull).toList();
        log.debug("加载命中文本：输入={} 条, 输出={} 条", vectorHits.size(), hits.size());
        return hits;
    }
}
