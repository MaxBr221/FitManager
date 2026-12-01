package com.fitmanager;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationInfo;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
class FlywayMigrationTest {

    @Autowired
    private Flyway flyway;

    @Autowired
    private DataSource dataSource;

    @Test
    void flywayAppliesBaselineMigrationWithoutPendingOrFailedEntries() {
        var info = flyway.info();

        assertThat(info.applied())
                .extracting(m -> m.getVersion().getVersion())
                .contains("1");
        assertThat(info.pending()).isEmpty();
        assertThat(info.all())
                .extracting(MigrationInfo::getState)
                .noneMatch(state -> state.isFailed());
    }

    @Test
    void flywaySchemaHistoryRecordsSuccessfulV1InPostgreSql() throws Exception {
        try (Connection connection = dataSource.getConnection();
                Statement statement = connection.createStatement();
                ResultSet resultSet =
                        statement.executeQuery(
                                "SELECT version, success FROM flyway_schema_history WHERE version = '1'")) {
            assertThat(resultSet.next()).isTrue();
            assertThat(resultSet.getString("version")).isEqualTo("1");
            assertThat(resultSet.getBoolean("success")).isTrue();
        }
    }
}
