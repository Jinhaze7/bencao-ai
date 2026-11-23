package top.jinhaze.agent.rag;

import static org.junit.jupiter.api.Assertions.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Properties;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.support.TransactionTemplate;

/** Opt-in test against a dedicated PostgreSQL database with pgvector installed. */
@EnabledIfEnvironmentVariable(named = "RAG_TEST_DB_URL", matches = ".+")
class PgVectorDatabaseTest {
    @Test void realPgvectorRanksFiltersPersistsAndDeletes() throws Exception {
        var source = new DriverManagerDataSource(System.getenv("RAG_TEST_DB_URL"),
                System.getenv().getOrDefault("RAG_TEST_DB_USERNAME", "scope_rag"),
                System.getenv().getOrDefault("RAG_TEST_DB_PASSWORD", ""));
        var admin = new JdbcTemplate(source);
        admin.execute("CREATE EXTENSION IF NOT EXISTS vector WITH SCHEMA public");
        String schema = "rag_test_" + UUID.randomUUID().toString().replace("-", "");
        admin.execute("CREATE SCHEMA " + schema);
        try {
            var connection = new Properties();
            connection.setProperty("currentSchema", schema + ",public");
            source.setConnectionProperties(connection);
            var jdbc = new JdbcTemplate(source);
            String sql = Files.readString(Path.of("sql/init_rag_pgvector.sql")).replace("1024", "2");
            try (var setup = source.getConnection()) {
                org.springframework.jdbc.datasource.init.ScriptUtils.executeSqlScript(
                        setup, new org.springframework.core.io.ByteArrayResource(sql.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
            }
            var transaction = new TransactionTemplate(new DataSourceTransactionManager(source));
            var store = new PgVectorStore(jdbc, transaction, PgVectorStoreTest.properties("model"));
            String relevant = UUID.randomUUID().toString();
            store.save(relevant, "refund.md", List.of(new RagService.Chunk(1, "three days", List.of(1.0, 0.0))));
            store.save(UUID.randomUUID().toString(), "shipping.md", List.of(new RagService.Chunk(1, "seven days", List.of(0.0, 1.0))));
            var reopened = new PgVectorStore(jdbc, transaction, PgVectorStoreTest.properties("model"));
            var hits = reopened.search(List.of(1.0, 0.0));
            assertEquals(1, hits.size());
            assertEquals(relevant, hits.getFirst().documentId());
            assertEquals(1.0, hits.getFirst().score(), 1e-6);
            var other = new PgVectorStore(jdbc, transaction, PgVectorStoreTest.properties("other-model"));
            assertTrue(other.search(List.of(1.0, 0.0)).isEmpty());
            assertTrue(reopened.delete(relevant));
            assertTrue(reopened.search(List.of(1.0, 0.0)).isEmpty());
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM rag_chunk", Integer.class));
        } finally {
            admin.execute("DROP SCHEMA " + schema + " CASCADE");
        }
    }
}
