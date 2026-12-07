package com.gti.commodity.service;

public class NotFoundException extends RuntimeException {

    public NotFoundException(String key) {
        super("Commodity not found: " + key);
    }
}
