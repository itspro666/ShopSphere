package com.shopsphere.product.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/** Supplies a validated USD/INR reference-rate snapshot for one import batch. */
public interface UsdInrRateProvider {
    UsdInrRate getLatestUsdInrRate();

    record UsdInrRate(BigDecimal rate, LocalDate rateDate, Instant fetchedAt, String provider) {
        public UsdInrRate {
            if (rate == null || rate.signum() <= 0 || rateDate == null || fetchedAt == null) {
                throw new IllegalArgumentException("A valid USD/INR rate snapshot is required.");
            }
        }
    }
}
