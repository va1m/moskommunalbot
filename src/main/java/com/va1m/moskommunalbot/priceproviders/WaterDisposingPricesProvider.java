package com.va1m.moskommunalbot.priceproviders;

import com.va1m.moskommunalbot.model.Price;
import dagger.Reusable;

import java.time.LocalDate;

import javax.inject.Inject;

/**
 * Provides residential wastewater disposal prices for АО «Мосводоканал» consumers, including СВАО.
 * <p>
 * Moscow Department of Economic Policy and Development order № ДПР-ТР-234/26 of 27.11.2026,
 * effective 01.12.2026 (revised rates for 1–31 December 2026), amends order № ДПР-ТР-290/23 of 15.12.2023.
 * Appendix № 4 (replacing appendix № 5), row 1, «Население (с учётом НДС)».
 * Prices include VAT and are stored in kopecks per m³.
 * From 01.01.2027, order № ДПР-ТР-419/26 of 18.12.2026 revises the 2027–2028 rates.
 * Appendix № 4 (replacing appendix № 5), row 1, residential column (VAT included), PDF page 8.
 *
 * @see <a href="https://www.mos.ru/upload/documents/docs/2391/Prikazot27112026_DPR-TR-234_26-fwer1.pdf">December 2026 tariff order (PDF)</a>
 * @see <a href="https://www.mos.ru/upload/documents/docs/826/Prikazot18122026_DPR-TR-419_26-lkja2.pdf">2027–2028 tariff order (PDF)</a>
 */
@Reusable
public class WaterDisposingPricesProvider {

    private static final Price[] PRICES = {
        Price.of(LocalDate.of(2020, 7, 1), LocalDate.of(2021, 6, 30), 3090),
        Price.of(LocalDate.of(2021, 7, 1), LocalDate.of(2022, 6, 30), 3202),
        Price.of(LocalDate.of(2022, 7, 1), LocalDate.of(2022, 12, 31), 3553),
        Price.of(LocalDate.of(2023, 1, 1), LocalDate.of(2024, 6, 30), 3997),
        Price.of(LocalDate.of(2024, 7, 1), LocalDate.of(2025, 6, 30), 4591),
        Price.of(LocalDate.of(2025, 7, 1), LocalDate.of(2025, 12, 31), 5162),
        Price.of(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 9, 30), 5248),
        Price.of(LocalDate.of(2026, 10, 1), LocalDate.of(2026, 11, 30), 6024),
        Price.of(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31), 6235),
        Price.of(LocalDate.of(2027, 1, 1), LocalDate.of(2027, 6, 30), 6235),
        Price.of(LocalDate.of(2027, 7, 1), LocalDate.of(2027, 12, 31), 6677),
        Price.of(LocalDate.of(2028, 1, 1), LocalDate.of(2028, 6, 30), 6677),
        Price.of(LocalDate.of(2028, 7, 1), LocalDate.of(2028, 12, 31), 6944),
    };

    @Inject
    public WaterDisposingPricesProvider() {
        // necessary to be injectable for Dagger DI
    }

    /** Provides prices with the durations they are being applying */
    public Price[] provide() {
        return PRICES;
    }
}
