package top.jinhaze.agent.rag;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.support.TransactionTemplate;
import top.jinhaze.agent.common.ApiException;

class PgVectorStoreTest {
    private JdbcTemplate jdbc;
    private PgVectorStore store;
    static RagProperties properties(String model) {
        return new RagProperties(true, 2, "test", "https://example.test/v1", model,
                Duration.ofSeconds(2), 100, 20, 2, 0.5, 1000);
    }
    @BeforeEach void setup() {
        var source = new DriverManagerDataSource("jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=PostgreSQL;DB_CLOSE_DELAY=-1", "sa", "");
        jdbc = new JdbcTemplate(source);
        // H2 tests relational persistence/rollback only; it does not emulate vector distances.
        jdbc.execute("CREATE DOMAIN vector AS VARCHAR");
        jdbc.execute("""
                CREATE TABLE rag_document (id UUID PRIMARY KEY, name VARCHAR(200), embedding_model VARCHAR(200),
                embedding_base_url VARCHAR(1024), embedding_dimensions INT, chunk_count INT, created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP)
                """);
        jdbc.execute("""
                CREATE TABLE rag_chunk (document_id UUID REFERENCES rag_document(id) ON DELETE CASCADE,
                chunk_number INT, content VARCHAR, embedding vector, PRIMARY KEY(document_id, chunk_number))
                """);
        store = new PgVectorStore(jdbc, new TransactionTemplate(new DataSourceTransactionManager(source)), properties("model"));
    }
    @Test void savesMetadataAndVectorsAndCascadesDeletion() {
        String id = UUID.randomUUID().toString();
        store.save(id, "guide.md", List.of(new RagService.Chunk(1, "policy", List.of(1.0, 0.0))));
        assertEquals(List.of(new RagService.DocumentInfo(id, "guide.md", 1)), store.list());
        assertTrue(store.hasDocuments());
        assertEquals("[1.0,0.0]", jdbc.queryForObject("SELECT embedding FROM rag_chunk", String.class));
        assertTrue(store.delete(id));
        assertFalse(store.delete(id));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM rag_chunk", Integer.class));
        assertFalse(store.hasDocuments());
    }
    @Test void rollsBackDocumentAndAllChunksWhenBatchFails() {
        var duplicate = new RagService.Chunk(1, "policy", List.of(1.0, 0.0));
        assertThrows(org.springframework.dao.DataAccessException.class,
                () -> store.save(UUID.randomUUID().toString(), "guide.md", List.of(duplicate, duplicate)));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM rag_document", Integer.class));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM rag_chunk", Integer.class));
    }
    @Test void rejectsWrongDimensionsBeforeWriting() {
        assertThrows(ApiException.class, () -> store.save(UUID.randomUUID().toString(), "guide.md",
                List.of(new RagService.Chunk(1, "policy", List.of(1.0)))));
        assertTrue(store.list().isEmpty());
    }
    @Test void isolatesEmbeddingModelNamespaces() {
        store.save(UUID.randomUUID().toString(), "guide.md", List.of(new RagService.Chunk(1, "policy", List.of(1.0, 0.0))));
        var other = new PgVectorStore(jdbc, mock(TransactionTemplate.class), properties("other-model"));
        assertFalse(other.hasDocuments());
    }
    @Test void delegatesCosineRankingLimitThresholdAndNamespaceToPostgres() {
        var query = mock(JdbcTemplate.class);
        var repository = new PgVectorStore(query, mock(TransactionTemplate.class), properties("model"));
        repository.search(List.of(1.0, 0.0));
        verify(query).query(contains("ORDER BY c.embedding <=> CAST(? AS vector)"),
                org.mockito.ArgumentMatchers.<RowMapper<RagService.Hit>>any(), eq("[1.0,0.0]"), eq("model"),
                eq("https://example.test/v1"), eq(2), eq("[1.0,0.0]"), eq(2), eq(0.5));
    }
}
