package com.va1m.moskommunalbot.model;

import lombok.Getter;
import lombok.Setter;

/** Collects data entered by user during interaction with the bot */
@Getter
@Setter
public class Calculation {

    private State state;

    // Loaded from the completed calculation, not stored with the draft.
    private MeterReadings previousReadings;

    private Integer lastColdWaterMeters;
    private Integer currentColdWaterMeters;

    private Integer lastHotWaterMeters;
    private Integer currentHotWaterMeters;

    private Integer lastElectricityMeters;
    private Integer currentElectricityMeters;
}
