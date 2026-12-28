package rx.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.Date;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Types;
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.oracle.OracleContainer;

@Testcontainers
class OraclePlSqlTest {
    @Container
    static OracleContainer oracle = new OracleContainer("gvenzl/oracle-free:slim-faststart");

    static Connection db;

    @BeforeAll
    static void load() throws Exception {
        db = DriverManager.getConnection(oracle.getJdbcUrl(), oracle.getUsername(), oracle.getPassword());
        for (String file : new String[] {"01_schema.sql", "02_claims_pkg.sql"}) {
            // Scripts use SQL*Plus style: a lone slash ends each statement.
            for (String sql : Files.readString(Path.of("../db/oracle", file)).split("(?m)^/\\s*$")) {
                if (!sql.isBlank()) try (var s = db.createStatement()) { s.execute(sql.strip()); }
            }
        }
        try (var s = db.createStatement();
             var rs = s.executeQuery("select count(*) from user_errors")) {
            rs.next();
            assertThat(rs.getInt(1)).isZero();
        }
    }

    private void record(String id, String status, String reason) throws SQLException {
        try (var call = db.prepareCall("{call claims_pkg.record_decision(?, ?, ?, ?, ?)}")) {
            call.setString(1, id);
            call.setString(2, "****0001");
            call.setString(3, status);
            call.setString(4, reason);
            call.setDate(5, Date.valueOf(LocalDate.of(2026, 1, 15)));
            call.execute();
        }
    }

    @Test
    void redeliveryIsIgnoredAndTheSummaryAddsUp() throws Exception {
        record("a", "APPROVED", "ELIGIBLE");
        record("a", "REJECTED", "LATE");
        record("b", "REJECTED", "QUANTITY_LIMIT");
        for (int run = 0; run < 2; run++) {
            try (var call = db.prepareCall("{? = call claims_pkg.rebuild_summary(?)}")) {
                call.registerOutParameter(1, Types.NUMERIC);
                call.setDate(2, Date.valueOf(LocalDate.of(2026, 1, 15)));
                call.execute();
                assertThat(call.getInt(1)).isEqualTo(2);
            }
        }
    }

    @Test
    void badStatusRaisesTheNamedError() {
        assertThatThrownBy(() -> record("c", "MAYBE", "X"))
                .isInstanceOf(SQLException.class).hasMessageContaining("ORA-20001");
    }
}
