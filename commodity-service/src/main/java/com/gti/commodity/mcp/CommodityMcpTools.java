package com.gti.commodity.mcp;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.Map;

import com.gti.commodity.service.CommodityService;
import com.gti.commodity.service.NotFoundException;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.stereotype.Component;

/**
 * Structured market data published as MCP tools (Streamable HTTP, endpoint /mcp).
 * Errors are returned as data so the calling model can react instead of failing the call.
 */
@Component
public class CommodityMcpTools {

    private final CommodityService service;

    public CommodityMcpTools(CommodityService service) {
        this.service = service;
    }

    @McpTool(name = "list_commodities",
            description = "Lists the tracked commodities with slug, category, unit and HS code. "
                    + "Call this first when you need a valid commodity slug.",
            annotations = @McpTool.McpAnnotations(title = "List commodities", readOnlyHint = true))
    public Object listCommodities() {
        return service.list();
    }

    @McpTool(name = "get_price_history",
            description = "Returns the historical reference price series of ONE commodity with currency, unit, "
                    + "frequency, source and the number of missing observations. These are reference prices, "
                    + "not live futures quotes. Use this instead of guessing any price.",
            annotations = @McpTool.McpAnnotations(title = "Price history", readOnlyHint = true))
    public Object getPriceHistory(
            @McpToolParam(description = "Commodity slug, e.g. copper or crude-oil", required = true) String commodity,
            @McpToolParam(description = "Start date, ISO yyyy-MM-dd (optional)", required = false) String from,
            @McpToolParam(description = "End date, ISO yyyy-MM-dd (optional)", required = false) String to) {
        return guarded(() -> service.prices(commodity, date(from), date(to)));
    }

    @McpTool(name = "get_trade_flows",
            description = "Returns import/export flows of ONE commodity (reporter, partner, year, value in USD, "
                    + "net weight, HS code, source), largest first. Reporter-declared statistics, may be revised.",
            annotations = @McpTool.McpAnnotations(title = "Trade flows", readOnlyHint = true))
    public Object getTradeFlows(
            @McpToolParam(description = "Commodity slug, e.g. wheat", required = true) String commodity,
            @McpToolParam(description = "Calendar year, e.g. 2022 (optional)", required = false) Integer year,
            @McpToolParam(description = "Import or Export (optional)", required = false) String flow) {
        return guarded(() -> service.trade(commodity, year, flow));
    }

    @McpTool(name = "compare_commodities",
            description = "Compares two commodities over a period: average, min, max and percent change, with "
                    + "warnings when units differ. Prefer percent change when units differ.",
            annotations = @McpTool.McpAnnotations(title = "Compare commodities", readOnlyHint = true))
    public Object compareCommodities(
            @McpToolParam(description = "First commodity slug", required = true) String commodityA,
            @McpToolParam(description = "Second commodity slug", required = true) String commodityB,
            @McpToolParam(description = "Start date, ISO yyyy-MM-dd (optional)", required = false) String from,
            @McpToolParam(description = "End date, ISO yyyy-MM-dd (optional)", required = false) String to) {
        return guarded(() -> service.compare(commodityA, commodityB, date(from), date(to)));
    }

    private static LocalDate date(String s) {
        return (s == null || s.isBlank()) ? null : LocalDate.parse(s.trim());
    }

    private static Object guarded(java.util.function.Supplier<Object> call) {
        try {
            return call.get();
        }
        catch (NotFoundException ex) {
            return error("commodity_not_found", ex.getMessage());
        }
        catch (IllegalArgumentException | DateTimeParseException ex) {
            return error("invalid_argument", ex.getMessage());
        }
    }

    private static Map<String, Object> error(String code, String message) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("error", code);
        m.put("message", message);
        return m;
    }
}
