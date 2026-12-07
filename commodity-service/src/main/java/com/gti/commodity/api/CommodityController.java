package com.gti.commodity.api;

import java.time.LocalDate;
import java.util.List;

import com.gti.commodity.service.CommodityService;
import com.gti.commodity.service.Dto.Comparison;
import com.gti.commodity.service.Dto.CommodityView;
import com.gti.commodity.service.Dto.PriceSeries;
import com.gti.commodity.service.Dto.TradeResult;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class CommodityController {

    private final CommodityService service;

    public CommodityController(CommodityService service) {
        this.service = service;
    }

    @GetMapping("/commodities")
    public List<CommodityView> list() {
        return service.list();
    }

    @GetMapping("/commodities/{key}")
    public CommodityView get(@PathVariable String key) {
        return service.get(key);
    }

    @GetMapping("/commodities/{key}/prices")
    public PriceSeries prices(@PathVariable String key,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return service.prices(key, from, to);
    }

    @GetMapping("/commodities/{key}/trade")
    public TradeResult trade(@PathVariable String key, @RequestParam(required = false) Integer year,
            @RequestParam(required = false) String flow) {
        return service.trade(key, year, flow);
    }

    @GetMapping("/commodities/compare")
    public Comparison compare(@RequestParam String a, @RequestParam String b,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return service.compare(a, b, from, to);
    }

    @GetMapping("/countries")
    public List<String> countries() {
        return service.countries();
    }
}
