package com.usbs.db;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** Connection factory, schema creation and a few small JDBC helpers. */
public final class Database {

    @FunctionalInterface public interface Work<T> { T run(Connection c) throws SQLException; }
    @FunctionalInterface public interface RowMapper<T> { T map(ResultSet r) throws SQLException; }

    private final String url;

    public Database(String url) {
        this.url = url;
        createSchema();
    }

    private Connection open() throws SQLException {
        return DriverManager.getConnection(url, "sa", "");
    }

    /** Runs work on its own connection in auto-commit mode (for reads). */
    public <T> T read(Work<T> work) {
        try (Connection c = open()) {
            return work.run(c);
        } catch (SQLException e) {
            throw new DataException(e);
        }
    }

    /** Runs work in one transaction: commit on success, roll back on any failure. */
    public <T> T transaction(Work<T> work) {
        try (Connection c = open()) {
            c.setAutoCommit(false);
            try {
                T result = work.run(c);
                c.commit();
                return result;
            } catch (SQLException | RuntimeException e) {
                c.rollback();
                throw e;
            }
        } catch (SQLException e) {
            throw new DataException(e);
        }
    }

    public static <T> List<T> query(Connection c, String sql, RowMapper<T> mapper, Object... args)
            throws SQLException {
        try (PreparedStatement ps = prepare(c, sql, args); ResultSet rs = ps.executeQuery()) {
            List<T> rows = new ArrayList<>();
            while (rs.next()) rows.add(mapper.map(rs));
            return rows;
        }
    }

    public static int update(Connection c, String sql, Object... args) throws SQLException {
        try (PreparedStatement ps = prepare(c, sql, args)) {
            return ps.executeUpdate();
        }
    }

    public static long insert(Connection c, String sql, Object... args) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            bind(ps, args);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                keys.next();
                return keys.getLong(1);
            }
        }
    }

    private static PreparedStatement prepare(Connection c, String sql, Object... args) throws SQLException {
        PreparedStatement ps = c.prepareStatement(sql);
        bind(ps, args);
        return ps;
    }

    private static void bind(PreparedStatement ps, Object... args) throws SQLException {
        for (int i = 0; i < args.length; i++) {
            Object a = args[i];
            if (a instanceof LocalDateTime t) a = Timestamp.valueOf(t);
            else if (a instanceof Enum<?> e) a = e.name();
            ps.setObject(i + 1, a);
        }
    }

    private void createSchema() {
        String[] ddl = {
            """
            CREATE TABLE IF NOT EXISTS users (
              id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
              username VARCHAR(30) NOT NULL UNIQUE,
              password_hash VARCHAR(128) NOT NULL,
              salt VARCHAR(64) NOT NULL,
              full_name VARCHAR(80) NOT NULL,
              role VARCHAR(10) NOT NULL CHECK (role IN ('CUSTOMER','ADMIN')))""",
            """
            CREATE TABLE IF NOT EXISTS trips (
              id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
              mode VARCHAR(10) NOT NULL CHECK (mode IN ('BUS','TRAIN','FLIGHT')),
              code VARCHAR(12) NOT NULL,
              operator VARCHAR(60) NOT NULL,
              source VARCHAR(40) NOT NULL,
              destination VARCHAR(40) NOT NULL,
              departure TIMESTAMP NOT NULL,
              arrival TIMESTAMP NOT NULL,
              base_fare DECIMAL(10,2) NOT NULL CHECK (base_fare > 0),
              cancelled BOOLEAN NOT NULL DEFAULT FALSE,
              UNIQUE (code, departure),
              CHECK (arrival > departure))""",
            """
            CREATE TABLE IF NOT EXISTS bookings (
              id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
              pnr VARCHAR(10) NOT NULL UNIQUE,
              user_id BIGINT NOT NULL REFERENCES users(id),
              trip_id BIGINT NOT NULL REFERENCES trips(id),
              status VARCHAR(10) NOT NULL CHECK (status IN ('CONFIRMED','CANCELLED')),
              total_fare DECIMAL(10,2) NOT NULL,
              refund_amount DECIMAL(10,2) NOT NULL DEFAULT 0,
              payment_ref VARCHAR(40) NOT NULL,
              created_at TIMESTAMP NOT NULL,
              cancelled_at TIMESTAMP)""",
            """
            CREATE TABLE IF NOT EXISTS seats (
              trip_id BIGINT NOT NULL REFERENCES trips(id),
              seat_no VARCHAR(8) NOT NULL,
              seat_class VARCHAR(10) NOT NULL,
              grid_row INT NOT NULL,
              grid_col INT NOT NULL,
              booking_id BIGINT REFERENCES bookings(id),
              PRIMARY KEY (trip_id, seat_no))""",
            """
            CREATE TABLE IF NOT EXISTS tickets (
              booking_id BIGINT NOT NULL REFERENCES bookings(id),
              seat_no VARCHAR(8) NOT NULL,
              seat_class VARCHAR(10) NOT NULL,
              passenger_name VARCHAR(80) NOT NULL,
              age INT NOT NULL CHECK (age BETWEEN 1 AND 120),
              gender VARCHAR(10) NOT NULL,
              fare DECIMAL(10,2) NOT NULL,
              PRIMARY KEY (booking_id, seat_no))"""
        };
        transaction(c -> {
            try (Statement s = c.createStatement()) {
                for (String sql : ddl) s.execute(sql);
            }
            return null;
        });
    }
}
