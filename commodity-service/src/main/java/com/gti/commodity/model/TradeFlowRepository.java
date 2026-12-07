package com.gti.commodity.model;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface TradeFlowRepository extends JpaRepository<TradeFlow, Long> {

    List<TradeFlow> findByCommodityId(Long commodityId);

    @Query("select distinct t.reporter from TradeFlow t")
    List<String> findReporters();

    @Query("select distinct t.partner from TradeFlow t")
    List<String> findPartners();
}
