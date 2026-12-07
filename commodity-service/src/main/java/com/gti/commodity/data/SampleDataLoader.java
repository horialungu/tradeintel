package com.gti.commodity.data;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.gti.commodity.model.Commodity;
import com.gti.commodity.model.CommodityPrice;
import com.gti.commodity.model.CommodityPriceRepository;
import com.gti.commodity.model.CommodityRepository;
import com.gti.commodity.model.TradeFlowRepository;
import com.gti.commodity.model.TradeFlow;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

/**
 * Loads the sample CSV files on first start. Safe to run repeatedly: it does nothing when data exists.
 * The sample prices and flows are SYNTHETIC demo data (source = SAMPLE-SYNTHETIC), not real statistics.
 */
@Component
public class SampleDataLoader implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(SampleDataLoader.class);

    private final CommodityRepository commodities;
    private final CommodityPriceRepository prices;
    private final TradeFlowRepository trade;

    public SampleDataLoader(CommodityRepository commodities, CommodityPriceRepository prices,
            TradeFlowRepository trade) {
        this.commodities = commodities;
        this.prices = prices;
        this.trade = trade;
    }

    @Override
    public void run(String... args) throws IOException {
        if (commodities.count() > 0) {
            log.info("Commodity data already present, skipping sample load");
            return;
        }
        Map<String, Commodity> bySlug = new HashMap<>();
        for (Map<String, String> r : read("data/commodities.csv")) {
            Commodity c = commodities.save(new Commodity(r.get("slug"), r.get("name"), r.get("category"),
                    r.get("symbol"), r.get("unit"), r.get("description"), r.get("hs_code")));
            bySlug.put(c.getSlug(), c);
        }

        List<CommodityPrice> priceRows = new ArrayList<>();
        for (Map<String, String> r : read("data/prices-sample.csv")) {
            Commodity c = bySlug.get(r.get("slug"));
            if (c == null) {
                log.warn("Skipping price row for unknown commodity '{}'", r.get("slug"));
                continue;
            }
            priceRows.add(new CommodityPrice(c.getId(), LocalDate.parse(r.get("observation_date")),
                    decimal(r.get("price")), r.get("currency"), r.get("unit"), r.get("frequency"), r.get("source")));
        }
        prices.saveAll(priceRows);

        List<TradeFlow> flowRows = new ArrayList<>();
        for (Map<String, String> r : read("data/trade-flows-sample.csv")) {
            Commodity c = bySlug.get(r.get("slug"));
            if (c == null) {
                log.warn("Skipping trade row for unknown commodity '{}'", r.get("slug"));
                continue;
            }
            flowRows.add(new TradeFlow(c.getId(), r.get("reporter"), r.get("partner"),
                    Integer.valueOf(r.get("year")), r.get("flow"), decimal(r.get("trade_value_usd")),
                    decimal(r.get("net_weight_kg")), r.get("hs_code"), r.get("source")));
        }
        trade.saveAll(flowRows);
        log.info("Loaded {} commodities, {} price observations, {} trade flows (synthetic sample data)",
                bySlug.size(), priceRows.size(), flowRows.size());
    }

    /** Empty value means missing (null), never zero. */
    private static BigDecimal decimal(String s) {
        return (s == null || s.isBlank()) ? null : new BigDecimal(s.trim());
    }

    private static List<Map<String, String>> read(String path) throws IOException {
        List<Map<String, String>> out = new ArrayList<>();
        try (BufferedReader br = new BufferedReader(
                new InputStreamReader(new ClassPathResource(path).getInputStream(), StandardCharsets.UTF_8))) {
            String headerLine = br.readLine();
            if (headerLine == null) {
                return out;
            }
            List<String> header = split(stripBom(headerLine));
            String line;
            while ((line = br.readLine()) != null) {
                if (line.isBlank()) {
                    continue;
                }
                List<String> cells = split(line);
                Map<String, String> row = new HashMap<>();
                for (int i = 0; i < header.size(); i++) {
                    row.put(header.get(i), i < cells.size() ? cells.get(i) : "");
                }
                out.add(row);
            }
        }
        return out;
    }

    private static String stripBom(String s) {
        return s.startsWith("ď»ż") ? s.substring(1) : s;
    }

    /** Minimal CSV split that honours double quotes. */
    static List<String> split(String line) {
        List<String> cells = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < line.length(); i++) {
            char ch = line.charAt(i);
            if (ch == '"') {
                if (quoted && i + 1 < line.length() && line.charAt(i + 1) == '"') {
                    cur.append('"');
                    i++;
                }
                else {
                    quoted = !quoted;
                }
            }
            else if (ch == ',' && !quoted) {
                cells.add(cur.toString());
                cur.setLength(0);
            }
            else {
                cur.append(ch);
            }
        }
        cells.add(cur.toString());
        return cells;
    }
}
