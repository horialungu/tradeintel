package com.gti.commodity.model;

import java.time.LocalDate;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface CommodityPriceRepository extends JpaRepository<CommodityPrice, Long> {

    List<CommodityPrice> findByCommodityIdAndObservationDateBetweenOrderByObservationDateAsc(Long commodityId,
            LocalDate from, LocalDate to);
}
