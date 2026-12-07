package com.gti.commodity.model;

import java.math.BigDecimal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

@Entity
@Table(name = "trade_flows",
        indexes = { @Index(columnList = "commodity_id, flow_year"), @Index(columnList = "hs_code") })
public class TradeFlow {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "commodity_id", nullable = false)
    private Long commodityId;

    @Column(nullable = false)
    private String reporter;

    @Column(nullable = false)
    private String partner;

    @Column(name = "flow_year", nullable = false)
    private Integer year;

    /** "Import" or "Export". */
    @Column(nullable = false, length = 16)
    private String flow;

    @Column(name = "trade_value_usd", precision = 20, scale = 2)
    private BigDecimal tradeValueUsd;

    @Column(name = "net_weight_kg", precision = 20, scale = 2)
    private BigDecimal netWeightKg;

    @Column(name = "hs_code", nullable = false, length = 16)
    private String hsCode;

    @Column(nullable = false)
    private String source;

    protected TradeFlow() {
    }

    public TradeFlow(Long commodityId, String reporter, String partner, Integer year, String flow,
            BigDecimal tradeValueUsd, BigDecimal netWeightKg, String hsCode, String source) {
        this.commodityId = commodityId;
        this.reporter = reporter;
        this.partner = partner;
        this.year = year;
        this.flow = flow;
        this.tradeValueUsd = tradeValueUsd;
        this.netWeightKg = netWeightKg;
        this.hsCode = hsCode;
        this.source = source;
    }

    public Long getId() { return id; }
    public Long getCommodityId() { return commodityId; }
    public String getReporter() { return reporter; }
    public String getPartner() { return partner; }
    public Integer getYear() { return year; }
    public String getFlow() { return flow; }
    public BigDecimal getTradeValueUsd() { return tradeValueUsd; }
    public BigDecimal getNetWeightKg() { return netWeightKg; }
    public String getHsCode() { return hsCode; }
    public String getSource() { return source; }
}
