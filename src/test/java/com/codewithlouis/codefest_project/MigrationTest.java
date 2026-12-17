package com.codewithlouis.codefest_project;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.springframework.test.context.ActiveProfiles;

import java.sql.Connection;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Boots the app with the schema built only by the Flyway migrations and Hibernate
 * in validate mode, the way production runs. If an entity gains a field without a
 * migration, Hibernate refuses to start and this test fails.
 */
@SpringBootTest(properties = {
        "spring.flyway.enabled=true",
        "spring.jpa.hibernate.ddl-auto=validate"
})
@ActiveProfiles("test")
class MigrationTest {

    @Autowired private Flyway flyway;
    @Autowired private JdbcTemplate jdbc;

    @Test
    void migrationsBuildASchemaHibernateAccepts() {
        assertTrue(flyway.info().applied().length >= 2, "V1 baseline and V2 should both apply");
        assertEquals(0, flyway.info().pending().length, "pending migrations");
    }

    @Test
    void phaseTwoColumnsExist() {
        for (String[] column : new String[][]{
                {"DEALS", "TRANSFER_STATUS"}, {"DEALS", "TRANSFER_REFERENCE"}, {"DEALS", "TRANSFER_ATTEMPTED_AT"},
                {"REPAYMENTS", "TRANSFER_STATUS"}, {"REPAYMENTS", "TRANSFER_REFERENCE"},
                {"REPAYMENTS", "TRANSFER_ATTEMPTED_AT"},
                {"BIDS", "LAST_OFFER_BY_ID"}, {"USERS", "GHANA_CARD_STATUS"}}) {
            Integer found = jdbc.queryForObject(
                    "select count(*) from information_schema.columns where upper(table_name) = ? and upper(column_name) = ?",
                    Integer.class, column[0], column[1]);
            assertEquals(1, found, column[0] + "." + column[1]);
        }
    }

    @Test
    void notificationsAcceptTheNewTypes() {
        // V1's old type check must be gone on every database, not only where the engine
        // happens to name it notifications_type_check.
        jdbc.update("insert into users (id, ghana_card_verified, momo_verified, suspended, email, name, password, role) "
                + "values (990001, false, false, false, 'migration@example.test', 'M', 'x', 'OWNER')");
        try {
            for (String type : new String[]{"DISBURSEMENT_FAILED", "PITCH_REJECTED", "ACCOUNT_SUSPENDED"}) {
                assertDoesNotThrow(() -> jdbc.update("insert into notifications (id, read, user_id, message, title, type) "
                        + "values (?, false, 990001, 'm', 't', ?)", 990000 + type.length(), type), type);
            }
        } finally {
            jdbc.update("delete from notifications where user_id = 990001");
            jdbc.update("delete from users where id = 990001");
        }
    }

    @Test
    void theUpgradeMigrationIsSafeToRunOnAnAlreadyUpgradedDatabase() throws Exception {
        // Production may already have these columns from Hibernate `update`, so V2 must not fail
        // when they exist. Running it a second time here proves that.
        Resource v2 = new PathMatchingResourcePatternResolver().getResources("classpath:db/migration/V2__*.sql")[0];
        try (Connection c = jdbc.getDataSource().getConnection()) {
            assertDoesNotThrow(() -> ScriptUtils.executeSqlScript(c, v2));
        }
    }
}
