package top.jinhaze.agent.user.mapper;

import static org.junit.jupiter.api.Assertions.*;

import com.baomidou.mybatisplus.spring.MybatisSqlSessionFactoryBean;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import javax.sql.DataSource;
import org.apache.ibatis.session.SqlSessionFactory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.SqlSessionTemplate;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import top.jinhaze.agent.user.model.SessionUser;

@SpringJUnitConfig(UserAvatarPersistenceTest.Config.class)
class UserAvatarPersistenceTest {
    @Configuration
    @MapperScan(basePackageClasses = UserMapper.class)
    static class Config {
        @Bean
        DataSource dataSource() {
            return new DriverManagerDataSource("jdbc:h2:mem:avatar;MODE=MySQL;DB_CLOSE_DELAY=-1", "sa", "");
        }

        @Bean
        SqlSessionFactory sqlSessionFactory(DataSource dataSource) throws Exception {
            var factory = new MybatisSqlSessionFactoryBean();
            factory.setDataSource(dataSource);
            return factory.getObject();
        }

        @Bean
        SqlSessionTemplate sqlSessionTemplate(SqlSessionFactory factory) {
            return new SqlSessionTemplate(factory);
        }
    }

    @Autowired UserMapper users;
    @Autowired DataSource dataSource;
    private JdbcTemplate jdbc;

    @BeforeEach
    void schema() {
        jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("DROP TABLE IF EXISTS `user`");
        jdbc.execute("""
                CREATE TABLE `user` (
                    id BIGINT AUTO_INCREMENT PRIMARY KEY, username VARCHAR(64), email VARCHAR(254),
                    password_hash VARCHAR(255), role INT DEFAULT 0, status INT DEFAULT 0,
                    avatar_url VARCHAR(2048) DEFAULT NULL
                )
                """);
    }

    @Test
    void newUsersHaveDefaultAvatarAndSavedAvatarSurvivesReloadAndRename() {
        var created = users.create("name", "test@example.com", "hash", 0);
        assertNull(created.sessionUser().avatarUrl());
        assertTrue(users.updateAvatar(created.id(), "https://images.example/avatar.png"));
        assertTrue(users.updateUsername(created.id(), "renamed"));
        var reloaded = users.findByEmail("test@example.com").orElseThrow().sessionUser();
        assertEquals("https://images.example/avatar.png", reloaded.avatarUrl());
        assertEquals("renamed", reloaded.username());
    }

    @Test
    void updatingAvatarDoesNotTouchAnotherUserOrDisabledAccount() {
        var first = users.create("first", "first@example.com", "hash", 0);
        var second = users.create("second", "second@example.com", "hash", 0);
        assertTrue(users.updateAvatar(first.id(), "https://images.example/first.png"));
        assertNull(users.findById(second.id()).orElseThrow().avatarUrl());
        jdbc.update("UPDATE `user` SET status = 1 WHERE id = ?", first.id());
        assertFalse(users.updateAvatar(first.id(), "https://images.example/blocked.png"));
        assertEquals("https://images.example/first.png", users.findById(first.id()).orElseThrow().avatarUrl());
    }

    @Test
    void oldCachedLoginIdentityWithoutAvatarStillDeserializes() {
        var user = new ObjectMapper().convertValue(Map.of("id", 7, "username", "user",
                "email", "user@example.com", "role", 0), SessionUser.class);
        assertNull(user.avatarUrl());
        assertEquals(7L, user.id());
    }
}
