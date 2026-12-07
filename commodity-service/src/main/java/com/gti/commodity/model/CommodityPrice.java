package com.gti.commodity.model;

import java.math.BigDecimal;
import java.time.LocalDate;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

/** One observation of a price series. A missing observation has a null price, never zero. */
@Entity
@Table(name = "commodity_prices",
        uniqueConstraints = @UniqueConstraint(columnNames = { "commodity_id", "observation_date", "frequency" }),
        indexes = @Index(columnList = "commodity_id, observation_date"))
public class CommodityPrice {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "commodity_id", nullable = false)
    private Long commodityId;

    @Column(name = "observation_date", nullable = false)
    private LocalDate observationDate;

    @Column(precision = 18, scale = 4)
    private BigDecimal price;

    @Column(nullable = false, length = 8)
    private String currency;

    @Column(nullable = false)
    private String unit;

    @Column(nullable = false, length = 16)
    private String frequency;

    @Column(nullable = false)
    private String source;

    protected CommodityPrice() {
    }

    public CommodityPrice(Long commodityId, LocalDate observationDate, BigDecimal price, String currency,
            String unit, String frequency, String source) {
        this.commodityId = commodityId;
        this.observationDate = observationDate;
        this.price = price;
        this.currency = currency;
        this.unit = unit;
        this.frequency = frequency;
        this.source = source;
    }

    public Long getId() { return id; }
    public Long getCommodityId() { return commodityId; }
    public LocalDate getObservationDate() { return observationDate; }
    public BigDecimal getPrice() { return price; }
    public String getCurrency() { return currency; }
    public String getUnit() { return unit; }
    public String getFrequency() { return frequency; }
    public String getSource() { return source; }
}
