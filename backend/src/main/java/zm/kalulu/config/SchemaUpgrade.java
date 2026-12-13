package zm.kalulu.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.sql.Connection;

/**
 * Small fixes that Hibernate's automatic "update" cannot do on databases created by an older version.
 * Hibernate stores enum columns as a fixed list of values (H2: ENUM type, PostgreSQL: CHECK constraint),
 * so new values such as PaymentStatus.REFUNDED would be refused. We turn those columns into plain text.
 * Safe to run on every start.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class SchemaUpgrade implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(SchemaUpgrade.class);

    /** table, column: enum columns that got new values. */
    private static final String[][] OPEN_ENUM_COLUMNS = {
            {"orders", "payment_status"},
            {"payment", "status"},
    };

    private final JdbcTemplate jdbc;

    public SchemaUpgrade(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void run(ApplicationArguments args) throws Exception {
        String db = jdbc.execute((Connection c) -> c.getMetaData().getDatabaseProductName());
        for (String[] tc : OPEN_ENUM_COLUMNS) {
            String table = tc[0], column = tc[1];
            try {
                if ("H2".equalsIgnoreCase(db)) {
                    jdbc.execute("ALTER TABLE " + table + " ALTER COLUMN " + column + " SET DATA TYPE VARCHAR(255)");
                } else if ("PostgreSQL".equalsIgnoreCase(db)) {
                    jdbc.execute("ALTER TABLE " + table + " DROP CONSTRAINT IF EXISTS " + table + "_" + column + "_check");
                }
            } catch (Exception e) {
                log.warn("Schema upgrade of {}.{} skipped: {}", table, column, e.getMessage());
            }
        }
    }
}
