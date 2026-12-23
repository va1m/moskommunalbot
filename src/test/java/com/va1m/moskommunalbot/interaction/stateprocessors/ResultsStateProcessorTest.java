package com.va1m.moskommunalbot.interaction.stateprocessors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import com.va1m.moskommunalbot.model.State;
import com.va1m.moskommunalbot.interaction.TimeService;
import com.va1m.moskommunalbot.model.Calculation;
import com.va1m.moskommunalbot.model.InteractionMessage;
import com.va1m.moskommunalbot.priceproviders.ColdWaterPricesProvider;
import com.va1m.moskommunalbot.priceproviders.ElectricityPricesProvider;
import com.va1m.moskommunalbot.priceproviders.HotWaterPricesProvider;
import com.va1m.moskommunalbot.model.Price;
import com.va1m.moskommunalbot.priceproviders.WaterDisposingPricesProvider;
import com.va1m.testools.Json;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Tests {@link ResultsStateProcessor} */
@ExtendWith(MockitoExtension.class)
class ResultsStateProcessorTest {

    @InjectMocks
    private ResultsStateProcessor stateProcessor;

    @Mock
    private ColdWaterPricesProvider coldWater;

    @Mock
    private HotWaterPricesProvider hotWater;

    @Mock
    private WaterDisposingPricesProvider waterDisposing;

    @Mock
    private ElectricityPricesProvider electricity;

    @Mock
    private TimeService timeService;

    @Test
    void forState() {
        assertThat(stateProcessor.forState()).isSameAs(State.SHOWING_RESULTS);
    }

    @Test
    void processOutput() {

        final var interactionContext = Json.deserialize(
            "com/va1m/moskommunalbot/interaction/stateprocessors/interaction-context.json",
            Calculation.class);

        final var price = Price.of(LocalDate.of(2020, 1, 1), LocalDate.of(2020, 12, 31), 123);
        when(coldWater.provide()).thenReturn(new Price[] { price });
        when(hotWater.provide()).thenReturn(new Price[] { price });
        when(waterDisposing.provide()).thenReturn(new Price[] { price });
        when(electricity.provide()).thenReturn(new Price[] { price });
        when(timeService.getToday()).thenReturn(LocalDate.of(2020, 7, 1));

        final var output = stateProcessor.buildMessageForUser(interactionContext);

        final var expected = "Стоимость коммунальных услуг:\n"
            + "\n"
            + "- Холодная вода: *1.23*₽\n"
            + "101.000 - 100.000 = 1.000м³\n"
            + "Тариф: 1.23₽/м³ с 01.01.2020\n"
            + "\n"
            + "- Горячая вода: *2.46*₽\n"
            + "202.000 - 200.000 = 2.000м³\n"
            + "Тариф: 1.23₽/м³ с 01.01.2020\n"
            + "\n"
            + "- Водоотвод (канализация): *3.69*₽\n"
            + "1.000 + 2.000 = 3.000м³\n"
            + "Тариф: 1.23₽/м³ с 01.01.2020\n"
            + "\n"
            + "- Электричество: *1.23*₽\n"
            + "10001.000 - 10000.000 = 1.0кВт·ч\n"
            + "Тариф: 1.23₽/кВт·ч с 01.01.2020\n"
            + "\n"
            + "ВСЕГО: *8.61*₽\n"
            + "\n"
            + "Цены взяты из следующих источников:\n"
            + "- МосВодоКанал: [2026](https://www.mos.ru/upload/documents/docs/2391/Prikazot27112026_DPR-TR-234_26-fwer1.pdf), "
            + "[2027–2028](https://www.mos.ru/upload/documents/docs/826/Prikazot18122026_DPR-TR-419_26-lkja2.pdf)\n"
            + "- МОЭК: [2026](https://www.mos.ru/upload/documents/docs/8845/Prikazot27112026_DPR-TR-241_26-pzlq6.pdf), "
            + "[2027–2028](https://www.mos.ru/upload/documents/docs/4965/Prikazot18122026_DPR-TR-428_26-nbvz1.pdf)\n"
            + "- Электричество: [2026](https://www.mos.ru/upload/documents/docs/5117/Prikazot24122025_DPR-TR-407_25-ghvb1.pdf), "
            + "[2027](https://www.mos.ru/upload/documents/docs/9965/Prikazot30112026_DPR-TR-261_26-uqhz9.pdf)\n"
            + "\n"
            + "Для начала нового расчета наберите /new.";

        assertThat(output)
            .usingRecursiveComparison()
            .isEqualTo(InteractionMessage.of(expected));
    }

    @ParameterizedTest
    @CsvSource({
        "2026-09-30, 01.01.2026, 01.01.2026, 66.87, 317.71, 52.48, 7.28, 867.01",
        "2026-10-01, 01.10.2026, 01.10.2026, 73.79, 377.80, 60.24, 8.46, 1018.57",
        "2026-10-16, 01.10.2026, 01.10.2026, 73.79, 377.80, 60.24, 8.46, 1018.57",
        "2026-11-30, 01.10.2026, 01.10.2026, 73.79, 377.80, 60.24, 8.46, 1018.57",
        "2026-12-01, 01.12.2026, 01.10.2026, 76.37, 384.75, 62.35, 8.46, 1041.38",
        "2026-12-31, 01.12.2026, 01.10.2026, 76.37, 384.75, 62.35, 8.46, 1041.38",
        "2027-01-01, 01.01.2027, 01.01.2027, 76.37, 384.75, 62.35, 8.46, 1041.38",
        "2027-06-30, 01.01.2027, 01.01.2027, 76.37, 384.75, 62.35, 8.46, 1041.38",
        "2027-07-01, 01.07.2027, 01.07.2027, 81.86, 419.23, 66.77, 9.60, 1130.23",
        "2027-12-31, 01.07.2027, 01.07.2027, 81.86, 419.23, 66.77, 9.60, 1130.23"
    })
    void shouldCalculateWithApprovedTariffs(LocalDate date, String waterSince, String electricitySince,
        String coldWaterRate, String hotWaterRate, String wastewaterRate, String electricityAmount, String totalAmount) {

        final var calculation = Json.deserialize(
            "com/va1m/moskommunalbot/interaction/stateprocessors/interaction-context.json",
            Calculation.class);
        when(timeService.getToday()).thenReturn(date);
        final var processor = new ResultsStateProcessor(new ColdWaterPricesProvider(), new HotWaterPricesProvider(),
            new WaterDisposingPricesProvider(), new ElectricityPricesProvider(), timeService);

        // The fixture consumes 1 m³ cold water, 2 m³ hot water, 3 m³ wastewater and 1 kWh.
        final var text = processor.buildMessageForUser(calculation).getText();

        final var hotWaterAmount = new BigDecimal(hotWaterRate).multiply(BigDecimal.valueOf(2));
        final var wastewaterAmount = new BigDecimal(wastewaterRate).multiply(BigDecimal.valueOf(3));

        assertThat(text).contains(
            "- Холодная вода: *" + coldWaterRate + "*₽\n"
                + "101.000 - 100.000 = 1.000м³\n"
                + "Тариф: " + coldWaterRate + "₽/м³ с " + waterSince,
            "- Горячая вода: *" + hotWaterAmount + "*₽\n"
                + "202.000 - 200.000 = 2.000м³\n"
                + "Тариф: " + hotWaterRate + "₽/м³ с " + waterSince,
            "- Водоотвод (канализация): *" + wastewaterAmount + "*₽\n"
                + "1.000 + 2.000 = 3.000м³\n"
                + "Тариф: " + wastewaterRate + "₽/м³ с " + waterSince,
            "- Электричество: *" + electricityAmount + "*₽",
            "Тариф: " + electricityAmount + "₽/кВт·ч с " + electricitySince,
            "ВСЕГО: *" + totalAmount + "*₽");
    }
}
