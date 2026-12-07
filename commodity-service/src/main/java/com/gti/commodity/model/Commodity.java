package com.gti.commodity.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "commodities")
public class Commodity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String slug;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private String category;

    private String symbol;

    @Column(nullable = false)
    private String unit;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Column(name = "hs_code")
    private String hsCode;

    protected Commodity() {
    }

    public Commodity(String slug, String name, String category, String symbol, String unit, String description,
            String hsCode) {
        this.slug = slug;
        this.name = name;
        this.category = category;
        this.symbol = symbol;
        this.unit = unit;
        this.description = description;
        this.hsCode = hsCode;
    }

    public Long getId() { return id; }
    public String getSlug() { return slug; }
    public String getName() { return name; }
    public String getCategory() { return category; }
    public String getSymbol() { return symbol; }
    public String getUnit() { return unit; }
    public String getDescription() { return description; }
    public String getHsCode() { return hsCode; }
}
