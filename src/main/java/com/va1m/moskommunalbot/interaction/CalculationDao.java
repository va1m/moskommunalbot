package com.va1m.moskommunalbot.interaction;

import static java.util.Optional.ofNullable;

import com.va1m.moskommunalbot.DataSource;
import com.va1m.moskommunalbot.model.Calculation;
import com.va1m.moskommunalbot.model.MeterReadings;
import com.va1m.moskommunalbot.model.State;
import dagger.Reusable;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.Optional;

import javax.inject.Inject;

/** Provides methods to store and read {@link Calculation} from database */
@Reusable
public class CalculationDao {

    private final DataSource dataSource;

    @Inject
    public CalculationDao(DataSource dataSource) {
        this.dataSource = dataSource;
        migrateCompletedReadings();
    }

    private void migrateCompletedReadings() {
        try (var connection = dataSource.getConnection(); var statement = connection.createStatement()) {
            connection.setAutoCommit(false);
            try {
                statement.executeUpdate("""
                    create table if not exists completed_readings (
                        chat_id integer primary key,
                        cold_water integer not null,
                        hot_water integer not null,
                        electricity integer not null
                    )
                    """);
                // Legacy start/reuse screens can still contain the prior completed readings.
                // Never promote partial drafts, and do not overwrite existing snapshots on restart.
                statement.executeUpdate("""
                    insert or ignore into completed_readings (chat_id, cold_water, hot_water, electricity)
                    select chat_id, current_cold_water_meters, current_hot_water_meters, current_electricity_meters
                    from calculation
                    where state in ('START', 'USE_LAST_METERS', 'SHOWING_RESULTS')
                        and current_cold_water_meters is not null
                        and current_hot_water_meters is not null
                        and current_electricity_meters is not null
                    """);
                connection.commit();
            } catch (SQLException | RuntimeException e) {
                connection.rollback();
                throw e;
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Could not migrate completed readings", e);
        }
    }

    /** Reads an {@link Calculation} from database */
    public Optional<Calculation> read(long chatId) {

        try (final var connection = dataSource.getConnection()) {

            final var sql = """
                select c.*, p.cold_water as completed_cold_water, p.hot_water as completed_hot_water,
                    p.electricity as completed_electricity
                from calculation c
                left join completed_readings p on p.chat_id = c.chat_id
                where c.chat_id = ?
                """;

            try (PreparedStatement statement = connection.prepareStatement(sql)) {
                statement.setLong(1, chatId);

                try (ResultSet rs = statement.executeQuery()) {

                    if (!rs.next()) {
                        return Optional.empty();
                    }
                    final int completedColdWater = rs.getInt("completed_cold_water");
                    final var previous = rs.wasNull() ? null : new MeterReadings(
                        completedColdWater, rs.getInt("completed_hot_water"), rs.getInt("completed_electricity"));
                    return Optional.of(new Calculation()
                        .setPreviousReadings(previous)
                        .setState(State.of(rs.getString("state")))
                        .setLastColdWaterMeters((Integer) rs.getObject("last_cold_water_meters"))
                        .setCurrentColdWaterMeters((Integer) rs.getObject("current_cold_water_meters"))
                        .setLastHotWaterMeters((Integer) rs.getObject("last_hot_water_meters"))
                        .setCurrentHotWaterMeters((Integer) rs.getObject("current_hot_water_meters"))
                        .setLastElectricityMeters((Integer) rs.getObject("last_electricity_meters"))
                        .setCurrentElectricityMeters((Integer) rs.getObject("current_electricity_meters"))
                    );
                }
            }
        } catch (SQLException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Writes an {@link Calculation} to database */
    public void write(long chatId, Calculation calculation) {

        try (final var connection = dataSource.getConnection()) {
            writeCalculation(connection, chatId, calculation);
        } catch (SQLException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Saves the results state and updates the reusable readings in the same transaction. */
    public void writeCompleted(long chatId, Calculation calculation) {
        try (var connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            try {
                writeCalculation(connection, chatId, calculation);
                final var sql = """
                    insert into completed_readings (chat_id, cold_water, hot_water, electricity)
                    values (?, ?, ?, ?)
                    on conflict(chat_id) do update set cold_water = excluded.cold_water,
                        hot_water = excluded.hot_water, electricity = excluded.electricity
                    """;
                try (var statement = connection.prepareStatement(sql)) {
                    statement.setLong(1, chatId);
                    statement.setInt(2, calculation.getCurrentColdWaterMeters());
                    statement.setInt(3, calculation.getCurrentHotWaterMeters());
                    statement.setInt(4, calculation.getCurrentElectricityMeters());
                    statement.executeUpdate();
                }
                connection.commit();
            } catch (SQLException | RuntimeException e) {
                connection.rollback();
                throw e;
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Could not save completed calculation", e);
        }
    }

    private void writeCalculation(Connection connection, long chatId, Calculation calculation) throws SQLException {
        if (updateCalculation(connection, chatId, calculation) == 0
            && insertCalculation(connection, chatId, calculation) == 0) {
            throw new IllegalStateException("Row is neither inserted nor updated");
        }
    }

    private int updateCalculation(Connection cnn, long chatId, Calculation calculation) throws SQLException {
        var sql = """
            update calculation
            set state=?, last_cold_water_meters=?, current_cold_water_meters=?,
                last_hot_water_meters=?, current_hot_water_meters=?, last_electricity_meters=?,
                current_electricity_meters=?
            where chat_id=?
            """;
        try (final var statement = cnn.prepareStatement(sql)) {

            statement.setString(1, ofNullable(calculation.getState()).map(Enum::name).orElse(null));
            setInt(statement, 2, calculation.getLastColdWaterMeters());
            setInt(statement, 3, calculation.getCurrentColdWaterMeters());
            setInt(statement, 4, calculation.getLastHotWaterMeters());
            setInt(statement, 5, calculation.getCurrentHotWaterMeters());
            setInt(statement, 6, calculation.getLastElectricityMeters());
            setInt(statement, 7, calculation.getCurrentElectricityMeters());
            statement.setLong(8, chatId);

            return statement.executeUpdate();
        }
    }

    private int insertCalculation(Connection cnn, long chatId, Calculation calculation) throws SQLException {
        String sql = """
            insert into calculation (
                chat_id, state, last_cold_water_meters, current_cold_water_meters,
                last_hot_water_meters, current_hot_water_meters, last_electricity_meters,
                current_electricity_meters)
            values (?, ?, ?, ?, ?, ?, ?, ?);
            """;
        try (final var statement = cnn.prepareStatement(sql)) {

            statement.setLong(1, chatId);
            statement.setString(2, ofNullable(calculation.getState()).map(Enum::name).orElse(null));
            setInt(statement, 3, calculation.getLastColdWaterMeters());
            setInt(statement, 4, calculation.getCurrentColdWaterMeters());
            setInt(statement, 5, calculation.getLastHotWaterMeters());
            setInt(statement, 6, calculation.getCurrentHotWaterMeters());
            setInt(statement, 7, calculation.getLastElectricityMeters());
            setInt(statement, 8, calculation.getCurrentElectricityMeters());

            return statement.executeUpdate();
        }
    }

    public void setInt(PreparedStatement statement, int idx, Integer value) throws SQLException {
        if (value != null) {
            statement.setInt(idx, value);
        } else {
            statement.setNull(idx, Types.INTEGER);
        }
    }
}
