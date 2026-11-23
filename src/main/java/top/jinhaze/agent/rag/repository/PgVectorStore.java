package top.jinhaze.agent.rag.repository;
import top.jinhaze.agent.config.properties.RagDatabaseProperties;
import top.jinhaze.agent.config.properties.RagProperties;
import top.jinhaze.agent.rag.service.RagService;

import com.alibaba.druid.pool.DruidDataSource;
import jakarta.annotation.PreDestroy;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.BatchPreparedStatementSetter;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.support.TransactionTemplate;
import top.jinhaze.agent.common.ApiException;

/** Dedicated pool: deliberately not a DataSource bean, preserving Boot's primary MySQL datasource. */
@Repository
public class PgVectorStore {
    private final DruidDataSource pool;
    private final JdbcTemplate jdbc;
    private final TransactionTemplate transactions;
    private final RagProperties properties;

    @Autowired
    public PgVectorStore(RagDatabaseProperties database, RagProperties properties) {
        this.properties = properties;
        pool = new DruidDataSource();
        pool.setName("rag-postgres");
        pool.setUrl(database.url());
        pool.setUsername(database.username());
        pool.setPassword(database.password());
        pool.setDriverClassName("org.postgresql.Driver");
        pool.setInitialSize(0);
        pool.setMinIdle(0);
        pool.setMaxActive(5);
        pool.setMaxWait(5000);
        pool.setConnectTimeout(5000);
        pool.setSocketTimeout(30000);
        pool.setConnectionErrorRetryAttempts(0);
        pool.setBreakAfterAcquireFailure(true);
        jdbc = new JdbcTemplate(pool);
        jdbc.setQueryTimeout(30);
        transactions = new TransactionTemplate(new DataSourceTransactionManager(pool));
        transactions.setTimeout(30);
    }

    PgVectorStore(JdbcTemplate jdbc, TransactionTemplate transactions, RagProperties properties) {
        this.pool = null;
        this.jdbc = jdbc;
        this.transactions = transactions;
        this.properties = properties;
    }

    public List<RagService.DocumentInfo> list() {
        return jdbc.query("SELECT id, name, chunk_count FROM rag_document ORDER BY created_at DESC, id",
                (rs, row) -> new RagService.DocumentInfo(rs.getString("id"), rs.getString("name"), rs.getInt("chunk_count")));
    }

    public boolean hasDocuments() {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS (SELECT 1 FROM rag_document
                WHERE embedding_model = ? AND embedding_base_url = ? AND embedding_dimensions = ?)
                """, Boolean.class, properties.embeddingModel(), properties.baseUrl(), properties.dimensions()));
    }

    public void save(String id, String name, List<RagService.Chunk> chunks) {
        if (chunks.isEmpty()) throw new IllegalArgumentException("Document chunks must not be empty");
        transactions.executeWithoutResult(status -> {
            jdbc.update("""
                    INSERT INTO rag_document (id, name, embedding_model, embedding_base_url, embedding_dimensions, chunk_count)
                    VALUES (?, ?, ?, ?, ?, ?)
                    """, UUID.fromString(id), name, properties.embeddingModel(), properties.baseUrl(), properties.dimensions(), chunks.size());
            jdbc.batchUpdate("INSERT INTO rag_chunk (document_id, chunk_number, content, embedding) VALUES (?, ?, ?, CAST(? AS vector))",
                    new BatchPreparedStatementSetter() {
                        @Override public void setValues(PreparedStatement statement, int index) throws SQLException {
                            var chunk = chunks.get(index);
                            statement.setObject(1, UUID.fromString(id));
                            statement.setInt(2, chunk.number());
                            statement.setString(3, chunk.text());
                            statement.setString(4, vectorLiteral(chunk.vector()));
                        }
                        @Override public int getBatchSize() { return chunks.size(); }
                    });
        });
    }

    public boolean delete(String id) {
        // One statement; PostgreSQL cascades chunk deletion atomically.
        return jdbc.update("DELETE FROM rag_document WHERE id = ?", UUID.fromString(id)) > 0;
    }

    public List<RagService.Hit> search(List<Double> vector) {
        String literal = vectorLiteral(vector);
        // Keep ORDER BY as a direct distance operator so pgvector can use its cosine HNSW index.
        return jdbc.query("""
                SELECT * FROM (
                    SELECT d.id, d.name, c.chunk_number, c.content,
                           1 - (c.embedding <=> CAST(? AS vector)) AS score
                    FROM rag_chunk c JOIN rag_document d ON d.id = c.document_id
                    WHERE d.embedding_model = ? AND d.embedding_base_url = ? AND d.embedding_dimensions = ?
                    ORDER BY c.embedding <=> CAST(? AS vector)
                    LIMIT ?
                ) nearest WHERE score >= ?
                ORDER BY score DESC, id, chunk_number
                """, (rs, row) -> new RagService.Hit(rs.getString("id"), rs.getString("name"),
                        rs.getInt("chunk_number"), rs.getDouble("score"), rs.getString("content")),
                literal, properties.embeddingModel(), properties.baseUrl(), properties.dimensions(), literal,
                properties.topK(), properties.minScore());
    }

    private String vectorLiteral(List<Double> vector) {
        EmbeddingClient.validate(vector);
        if (vector.size() != properties.dimensions()) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "Embedding 返回维度与 RAG_EMBEDDING_DIMENSIONS 不一致，请检查模型和 pgvector 表结构");
        }
        return vector.stream().map(String::valueOf).collect(Collectors.joining(",", "[", "]"));
    }

    @PreDestroy
    public void close() { if (pool != null) pool.close(); }
}
