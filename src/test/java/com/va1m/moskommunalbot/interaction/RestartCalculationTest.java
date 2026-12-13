package com.va1m.moskommunalbot.interaction;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.va1m.moskommunalbot.DataSource;
import com.va1m.moskommunalbot.interaction.stateprocessors.CurrentColdWaterMetersStateProcessor;
import com.va1m.moskommunalbot.interaction.stateprocessors.CurrentElectricityMetersStateProcessor;
import com.va1m.moskommunalbot.interaction.stateprocessors.CurrentHotWaterMetersStateProcessor;
import com.va1m.moskommunalbot.interaction.stateprocessors.LastColdWaterMetersStateProcessor;
import com.va1m.moskommunalbot.interaction.stateprocessors.LastElectricityMetersStateProcessor;
import com.va1m.moskommunalbot.interaction.stateprocessors.LastHotWaterMetersStateProcessor;
import com.va1m.moskommunalbot.interaction.stateprocessors.ResultsStateProcessor;
import com.va1m.moskommunalbot.interaction.stateprocessors.StartStateProcessor;
import com.va1m.moskommunalbot.interaction.stateprocessors.UseLastMetersStateProcessor;
import com.va1m.moskommunalbot.model.Calculation;
import com.va1m.moskommunalbot.model.MeterReadings;
import com.va1m.moskommunalbot.model.State;
import com.va1m.moskommunalbot.priceproviders.ColdWaterPricesProvider;
import com.va1m.moskommunalbot.priceproviders.ElectricityPricesProvider;
import com.va1m.moskommunalbot.priceproviders.HotWaterPricesProvider;
import com.va1m.moskommunalbot.priceproviders.WaterDisposingPricesProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.time.LocalDate;
import java.util.Set;

class RestartCalculationTest {

    private static final long CHAT = 100L;
    private static final long OTHER_CHAT = 200L;
    private static final MeterReadings PREVIOUS = new MeterReadings(2000, 4000, 600);

    @TempDir
    Path tempDir;

    private String dbUrl;
    private DataSource dataSource;

    @BeforeEach
    void createDatabase() throws Exception {
        dbUrl = "jdbc:sqlite:" + tempDir.resolve("bot.sqlite");
        dataSource = mock(DataSource.class);
        when(dataSource.getConnection()).thenAnswer(invocation -> DriverManager.getConnection(dbUrl));
        try (var connection = DriverManager.getConnection(dbUrl); var statement = connection.createStatement()) {
            for (var sql : Files.readString(Path.of("src/main/sql/create-tables.sql")).split(";")) {
                if (!sql.isBlank()) {
                    statement.execute(sql);
                }
            }
        }
    }

    @ParameterizedTest
    @EnumSource(State.class)
    void restartsAtEveryStepWithoutReusingTheDraft(State state) {
        final var dao = new CalculationDao(dataSource);
        dao.writeCompleted(CHAT, completed());
        dao.write(CHAT, completed().setState(state).setCurrentColdWaterMeters(9000));
        dao.write(OTHER_CHAT, new Calculation().setState(State.CURRENT_HOT_WATER_METERS).setLastHotWaterMeters(5000));

        final var service = service(dao);
        assertThat(service.processState(CHAT, "/new").getButtonTexts()).containsExactly("Да", "Нет");
        assertThat(service.processState(CHAT, "/new").getButtonTexts()).containsExactly("Да", "Нет");

        final var restarted = dao.read(CHAT).orElseThrow();
        assertThat(restarted).usingRecursiveComparison().isEqualTo(new Calculation()
            .setState(State.USE_LAST_METERS).setPreviousReadings(PREVIOUS));
        assertThat(dao.read(OTHER_CHAT).orElseThrow().getLastHotWaterMeters()).isEqualTo(5000);
    }

    @Test
    void firstRunAndAbortAfterHotWaterAskForTheStartingColdWaterReadingAgain() {
        final var dao = new CalculationDao(dataSource);
        final var service = service(dao);
        assertThat(service.processState(CHAT, "/new").getText()).contains("холодной воды", "на начало периода");
        for (String input : new String[]{"1", "2", "3", "4"}) {
            service.processState(CHAT, input);
        }
        assertThat(dao.read(CHAT).orElseThrow().getState()).isEqualTo(State.LAST_ELECTRICITY_METERS);

        assertThat(service.processState(CHAT, "/new").getText()).contains("холодной воды", "на начало периода");
        assertThat(dao.read(CHAT).orElseThrow()).usingRecursiveComparison()
            .isEqualTo(new Calculation().setState(State.LAST_COLD_WATER_METERS));
    }

    @Test
    void completedResultCanBeReusedAfterAnAbortAndADatabaseReopen() {
        final var dao = new CalculationDao(dataSource);
        final var service = service(dao);
        service.processState(CHAT, "/new");
        for (String input : new String[]{"1", "2", "3", "4", "50"}) {
            service.processState(CHAT, input);
        }
        assertThat(service.processState(CHAT, "60").getText()).contains("ВСЕГО");
        assertThat(service.processState(CHAT, "/new").getButtonTexts()).containsExactly("Да", "Нет");
        service.processState(CHAT, "Нет");
        service.processState(CHAT, "8");
        service.processState(CHAT, "9");

        final var reopenedDao = new CalculationDao(dataSource);
        final var reopenedService = service(reopenedDao);
        assertThat(reopenedService.processState(CHAT, "/new").getButtonTexts()).containsExactly("Да", "Нет");
        reopenedService.processState(CHAT, "Да");
        final var reused = reopenedDao.read(CHAT).orElseThrow();
        assertThat(reused.getState()).isEqualTo(State.CURRENT_COLD_WATER_METERS);
        assertThat(reused.getLastColdWaterMeters()).isEqualTo(2000);
        assertThat(reused.getLastHotWaterMeters()).isEqualTo(4000);
        assertThat(reused.getLastElectricityMeters()).isEqualTo(600);
        assertThat(reused.getCurrentColdWaterMeters()).isNull();
    }

    @Test
    void migrationBackfillsOnlyRecoverableReadingsAndNeverReplacesASnapshot() throws Exception {
        try (var connection = DriverManager.getConnection(dbUrl); var statement = connection.createStatement()) {
            statement.executeUpdate("""
                insert into calculation
                    (chat_id, state, current_cold_water_meters, current_hot_water_meters, current_electricity_meters)
                values (100, 'SHOWING_RESULTS', 2000, 4000, 600),
                       (200, 'LAST_ELECTRICITY_METERS', 8000, 9000, null),
                       (300, 'USE_LAST_METERS', 0, 4000, 600)
                """);
        }

        final var dao = new CalculationDao(dataSource);
        assertThat(dao.read(CHAT).orElseThrow().getPreviousReadings()).isEqualTo(PREVIOUS);
        assertThat(dao.read(OTHER_CHAT).orElseThrow().getPreviousReadings()).isNull();
        assertThat(dao.read(300L).orElseThrow().getPreviousReadings()).isEqualTo(new MeterReadings(0, 4000, 600));
        dao.write(CHAT, completed().setCurrentColdWaterMeters(9999));
        assertThat(new CalculationDao(dataSource).read(CHAT).orElseThrow().getPreviousReadings()).isEqualTo(PREVIOUS);
    }

    @Test
    void invalidCompletionRollsBackBothDatabaseWrites() {
        final var dao = new CalculationDao(dataSource);
        dao.writeCompleted(CHAT, completed());
        assertThatThrownBy(() -> dao.writeCompleted(CHAT, completed()
            .setCurrentColdWaterMeters(9000).setCurrentElectricityMeters(null))).isInstanceOf(RuntimeException.class);
        final var stored = dao.read(CHAT).orElseThrow();
        assertThat(stored.getCurrentColdWaterMeters()).isEqualTo(2000);
        assertThat(stored.getPreviousReadings()).isEqualTo(PREVIOUS);
    }

    private static Calculation completed() {
        return new Calculation().setState(State.SHOWING_RESULTS)
            .setCurrentColdWaterMeters(2000).setCurrentHotWaterMeters(4000).setCurrentElectricityMeters(600);
    }

    private static InteractionService service(CalculationDao dao) {
        final var time = mock(TimeService.class);
        when(time.getToday()).thenReturn(LocalDate.of(2026, 12, 1));
        return new InteractionService(dao, Set.of(new StartStateProcessor(), new UseLastMetersStateProcessor(),
            new LastColdWaterMetersStateProcessor(), new CurrentColdWaterMetersStateProcessor(),
            new LastHotWaterMetersStateProcessor(), new CurrentHotWaterMetersStateProcessor(),
            new LastElectricityMetersStateProcessor(), new CurrentElectricityMetersStateProcessor(),
            new ResultsStateProcessor(new ColdWaterPricesProvider(), new HotWaterPricesProvider(),
                new WaterDisposingPricesProvider(), new ElectricityPricesProvider(), time)));
    }
}
