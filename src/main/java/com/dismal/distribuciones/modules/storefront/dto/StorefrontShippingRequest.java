package com.dismal.distribuciones.modules.storefront.dto;

import jakarta.validation.constraints.Size;

public record StorefrontShippingRequest(
        @Size(max = 180) String recipient,
        @Size(max = 220) String addressLine1,
        @Size(max = 220) String addressLine2,
        @Size(max = 120) String city,
        @Size(max = 120) String region,
        @Size(max = 32) String postalCode,
        @Size(max = 500) String notes,
        @Size(max = 2) String country
) {
    public StorefrontShippingRequest(String recipient, String addressLine1, String addressLine2,
            String city, String region, String postalCode, String notes) {
        this(recipient, addressLine1, addressLine2, city, region, postalCode, notes, null);
    }
}
