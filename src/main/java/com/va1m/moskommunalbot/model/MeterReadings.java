package com.va1m.moskommunalbot.model;

/** Final meter readings from a completed calculation, in the same units as {@link Calculation}. */
public record MeterReadings(int coldWater, int hotWater, int electricity) {
}
