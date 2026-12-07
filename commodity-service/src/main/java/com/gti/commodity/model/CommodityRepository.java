package com.gti.commodity.model;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface CommodityRepository extends JpaRepository<Commodity, Long> {

    Optional<Commodity> findBySlug(String slug);
}
