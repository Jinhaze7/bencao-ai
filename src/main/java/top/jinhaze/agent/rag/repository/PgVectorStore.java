package top.jinhaze.agent.rag.repository;

import com.alibaba.druid.pool.DruidDataSource;
import jakarta.annotation.PreDestroy;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.BatchPreparedStatementSetter;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.support.TransactionTemplate;
import top.jinhaze.agent.common.ApiException;
import top.jinhaze.agent.config.properties.RagDatabaseProperties;
import top.jinhaze.agent.config.properties.RagProperties;
import top.jinhaze.agent.rag.service.RagService;

/** Dedicated PostgreSQL store containing vectors only; document data remains in MySQL. */
@Repository
@Slf4j
public class PgVectorStore {
    public record VectorHit(String documentId, int chunk, double score) {}
    private final DruidDataSource pool;
    private final JdbcTemplate jdbc;
    private final TransactionTemplate transactions;
    private final RagProperties properties;

    @Autowired
    public PgVectorStore(RagDatabaseProperties database, RagProperties properties) {
        this.properties = properties;
        pool = new DruidDataSource();
        pool.setName("rag-postgres"); pool.setUrl(database.url()); pool.setUsername(database.username());
        pool.setPassword(database.password()); pool.setDriverClassName("org.postgresql.Driver");
        pool.setInitialSize(0); pool.setMinIdle(0); pool.setMaxActive(5); pool.setMaxWait(5000);
        pool.setConnectTimeout(5000); pool.setSocketTimeout(30000); pool.setConnectionErrorRetryAttempts(0);
        pool.setBreakAfterAcquireFailure(true);
        jdbc = new JdbcTemplate(pool); jdbc.setQueryTimeout(30);
        transactions = new TransactionTemplate(new DataSourceTransactionManager(pool)); transactions.setTimeout(30);
    }

    // Constructor retained for repository tests using a mocked JdbcTemplate.
    PgVectorStore(JdbcTemplate jdbc, TransactionTemplate transactions, RagProperties properties) {
        this.pool = null;
        this.jdbc = jdbc;
        this.transactions = transactions;
        this.properties = properties;
    }

    public void save(String id, List<RagService.Chunk> chunks) {
        log.info("写入 pgvector：documentId={}, chunks={}", id, chunks.size());
        transactions.executeWithoutResult(status -> jdbc.batchUpdate(
                "INSERT INTO rag_embedding (document_id, chunk_number, embedding) VALUES (?, ?, CAST(? AS vector))",
                new BatchPreparedStatementSetter() {
                    public void setValues(PreparedStatement statement, int index) throws SQLException {
                        var chunk = chunks.get(index); statement.setObject(1, UUID.fromString(id));
                        statement.setInt(2, chunk.number()); statement.setString(3, vectorLiteral(chunk.vector()));
                    }
                    public int getBatchSize() { return chunks.size(); }
                }));
        log.info("pgvector 写入成功：documentId={}, chunks={}", id, chunks.size());
    }

    public void delete(String id) {
        log.info("删除 pgvector 向量：documentId={}", id);
        jdbc.update("DELETE FROM rag_embedding WHERE document_id = ?", UUID.fromString(id));
    }

    public List<VectorHit> search(List<Double> vector, List<String> documentIds) {
        if (documentIds.isEmpty()) return List.of();
        log.debug("pgvector 检索：documentIds={}, topK={}", documentIds.size(), properties.topK());
        long startedAt = System.nanoTime();
        String literal = vectorLiteral(vector);
        String placeholders = String.join(",", java.util.Collections.nCopies(documentIds.size(), "?"));
        String sql = """
                SELECT document_id, chunk_number, 1 - (embedding <=> CAST(? AS vector)) AS score
                FROM rag_embedding WHERE document_id IN (""" + placeholders + ") ORDER BY embedding <=> CAST(? AS vector) LIMIT ?";
        Object[] args = new Object[documentIds.size() + 3];
        args[0] = literal;
        for (int i = 0; i < documentIds.size(); i++) args[i + 1] = UUID.fromString(documentIds.get(i));
        args[documentIds.size() + 1] = literal; args[documentIds.size() + 2] = properties.topK();
        List<VectorHit> hits = jdbc.query(sql, (rs, row) -> new VectorHit(rs.getString("document_id"), rs.getInt("chunk_number"), rs.getDouble("score")), args);
        log.info("pgvector 检索完成：命中={} 条, 耗时={}ms", hits.size(), (System.nanoTime() - startedAt) / 1_000_000);
        return hits;
    }

    private String vectorLiteral(List<Double> vector) {
        EmbeddingClient.validate(vector);
        if (vector.size() != properties.dimensions())
            throw new ApiException(HttpStatus.BAD_GATEWAY, "Embedding 返回维度与 RAG_EMBEDDING_DIMENSIONS 不一致，请检查模型和 pgvector 表结构");
        return vector.stream().map(String::valueOf).collect(Collectors.joining(",", "[", "]"));
    }

    @PreDestroy public void close() { if (pool != null) pool.close(); }
}

