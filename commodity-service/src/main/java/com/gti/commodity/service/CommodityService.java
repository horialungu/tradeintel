package com.gti.commodity.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.TreeSet;

import com.gti.commodity.model.Commodity;
import com.gti.commodity.model.CommodityPrice;
import com.gti.commodity.model.CommodityPriceRepository;
import com.gti.commodity.model.CommodityRepository;
import com.gti.commodity.model.TradeFlowRepository;
import com.gti.commodity.model.TradeFlow;
import com.gti.commodity.service.Dto.Comparison;
import com.gti.commodity.service.Dto.CommodityView;
import com.gti.commodity.service.Dto.PricePoint;
import com.gti.commodity.service.Dto.PriceSeries;
import com.gti.commodity.service.Dto.SeriesSummary;
import com.gti.commodity.service.Dto.TradeResult;
import com.gti.commodity.service.Dto.TradeRow;
import org.springframework.stereotype.Service;

@Service
public class CommodityService {

    private static final LocalDate MIN_DATE = LocalDate.of(1900, 1, 1);
    private static final LocalDate MAX_DATE = LocalDate.of(2999, 12, 31);

    private final CommodityRepository commodities;
    private final CommodityPriceRepository prices;
    private final TradeFlowRepository trade;

    public CommodityService(CommodityRepository commodities, CommodityPriceRepository prices,
            TradeFlowRepository trade) {
        this.commodities = commodities;
        this.prices = prices;
        this.trade = trade;
    }

    public List<CommodityView> list() {
        return commodities.findAll().stream().map(CommodityService::view).toList();
    }

    public CommodityView get(String key) {
        return view(find(key));
    }

    /** Accepts a numeric id or a slug such as "crude-oil". */
    Commodity find(String key) {
        if (key == null || key.isBlank()) {
            throw new IllegalArgumentException("commodity is required");
        }
        String k = key.trim().toLowerCase(Locale.ROOT);
        if (k.chars().allMatch(Character::isDigit)) {
            return commodities.findById(Long.parseLong(k)).orElseThrow(() -> new NotFoundException(key));
        }
        return commodities.findBySlug(k).orElseThrow(() -> new NotFoundException(key));
    }

    public PriceSeries prices(String key, LocalDate from, LocalDate to) {
        Commodity c = find(key);
        LocalDate f = from != null ? from : MIN_DATE;
        LocalDate t = to != null ? to : MAX_DATE;
        if (f.isAfter(t)) {
            throw new IllegalArgumentException("'from' must not be after 'to'");
        }
        List<CommodityPrice> rows = prices
            .findByCommodityIdAndObservationDateBetweenOrderByObservationDateAsc(c.getId(), f, t);
        List<PricePoint> points = rows.stream().map(r -> new PricePoint(r.getObservationDate(), r.getPrice())).toList();
        int missing = (int) points.stream().filter(p -> p.price() == null).count();
        CommodityPrice first = rows.isEmpty() ? null : rows.get(0);
        return new PriceSeries(c.getSlug(), first != null ? first.getCurrency() : null,
                first != null ? first.getUnit() : c.getUnit(), first != null ? first.getFrequency() : null,
                first != null ? first.getSource() : null, rows.isEmpty() ? null : rows.get(0).getObservationDate(),
                rows.isEmpty() ? null : rows.get(rows.size() - 1).getObservationDate(), points.size(), missing,
                points);
    }

    public TradeResult trade(String key, Integer year, String flow) {
        Commodity c = find(key);
        String wanted = null;
        if (flow != null && !flow.isBlank()) {
            wanted = flow.trim().toLowerCase(Locale.ROOT);
            if (!wanted.equals("import") && !wanted.equals("export")) {
                throw new IllegalArgumentException("flow must be 'Import' or 'Export'");
            }
        }
        final String flowFilter = wanted;
        List<TradeRow> rows = trade.findByCommodityId(c.getId()).stream()
            .filter(t -> year == null || t.getYear().equals(year))
            .filter(t -> flowFilter == null || t.getFlow().equalsIgnoreCase(flowFilter))
            .sorted((a, b) -> compareNullsLast(b.getTradeValueUsd(), a.getTradeValueUsd()))
            .map(CommodityService::row)
            .toList();
        BigDecimal total = rows.stream().map(TradeRow::tradeValueUsd).filter(v -> v != null).reduce(BigDecimal.ZERO,
                BigDecimal::add);
        return new TradeResult(c.getSlug(), c.getHsCode(), year, flow, rows.size(), total, rows);
    }

    public List<String> countries() {
        TreeSet<String> all = new TreeSet<>(trade.findReporters());
        all.addAll(trade.findPartners());
        return new ArrayList<>(all);
    }

    public Comparison compare(String keyA, String keyB, LocalDate from, LocalDate to) {
        SeriesSummary a = summarize(prices(keyA, from, to));
        SeriesSummary b = summarize(prices(keyB, from, to));
        List<String> warnings = new ArrayList<>();
        if (a.unit() != null && b.unit() != null && !a.unit().equals(b.unit())) {
            warnings.add("Units differ (" + a.unit() + " vs " + b.unit()
                    + "): compare changePercent, not absolute prices.");
        }
        if (a.observations() == 0 || b.observations() == 0) {
            warnings.add("At least one series has no observations in the requested period.");
        }
        return new Comparison(a, b, warnings);
    }

    static SeriesSummary summarize(PriceSeries s) {
        List<BigDecimal> values = s.points().stream().map(PricePoint::price).filter(p -> p != null).toList();
        if (values.isEmpty()) {
            return new SeriesSummary(s.commodity(), s.unit(), s.currency(), null, null, null, null, 0);
        }
        BigDecimal sum = values.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal avg = sum.divide(BigDecimal.valueOf(values.size()), 2, RoundingMode.HALF_UP);
        BigDecimal min = values.stream().min(BigDecimal::compareTo).get();
        BigDecimal max = values.stream().max(BigDecimal::compareTo).get();
        BigDecimal first = values.get(0);
        BigDecimal last = values.get(values.size() - 1);
        BigDecimal change = first.signum() == 0 ? null
                : last.subtract(first).multiply(BigDecimal.valueOf(100)).divide(first, 2, RoundingMode.HALF_UP);
        return new SeriesSummary(s.commodity(), s.unit(), s.currency(), avg, min, max, change, values.size());
    }

    private static int compareNullsLast(BigDecimal a, BigDecimal b) {
        if (a == null && b == null) {
            return 0;
        }
        if (a == null) {
            return 1;
        }
        if (b == null) {
            return -1;
        }
        return a.compareTo(b);
    }

    private static CommodityView view(Commodity c) {
        return new CommodityView(c.getId(), c.getSlug(), c.getName(), c.getCategory(), c.getSymbol(), c.getUnit(),
                c.getDescription(), c.getHsCode());
    }

    private static TradeRow row(TradeFlow t) {
        return new TradeRow(t.getReporter(), t.getPartner(), t.getYear(), t.getFlow(), t.getTradeValueUsd(),
                t.getNetWeightKg(), t.getHsCode(), t.getSource());
    }
}
