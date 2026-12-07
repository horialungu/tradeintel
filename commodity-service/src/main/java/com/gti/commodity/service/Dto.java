package com.gti.commodity.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Response shapes shared by the REST controller and the MCP tools. */
public final class Dto {

    private Dto() {
    }

    public record CommodityView(Long id, String slug, String name, String category, String symbol, String unit,
            String description, String hsCode) {
    }

    /** price is null for a missing observation (never zero). */
    public record PricePoint(LocalDate date, BigDecimal price) {
    }

    public record PriceSeries(String commodity, String currency, String unit, String frequency, String source,
            LocalDate from, LocalDate to, int observations, int missing, List<PricePoint> points) {
    }

    public record TradeRow(String reporter, String partner, int year, String flow, BigDecimal tradeValueUsd,
            BigDecimal netWeightKg, String hsCode, String source) {
    }

    public record TradeResult(String commodity, String hsCode, Integer year, String flow, int rows,
            BigDecimal totalValueUsd, List<TradeRow> flows) {
    }

    public record SeriesSummary(String commodity, String unit, String currency, BigDecimal average, BigDecimal min,
            BigDecimal max, BigDecimal changePercent, int observations) {
    }

    public record Comparison(SeriesSummary a, SeriesSummary b, List<String> warnings) {
    }
}
