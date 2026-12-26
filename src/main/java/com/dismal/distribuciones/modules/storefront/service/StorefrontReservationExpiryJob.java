package com.dismal.distribuciones.modules.storefront.service;

import com.dismal.distribuciones.modules.storefront.domain.StorefrontOrderStatus;
import com.dismal.distribuciones.modules.storefront.repository.StorefrontOrderRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

@Slf4j
@Component
@RequiredArgsConstructor
public class StorefrontReservationExpiryJob {
    private final StorefrontOrderRepository repository;
    private final StorefrontOrderService orders;

    @Value("${app.storefront.reservation-hours:24}")
    private long reservationHours;

    @Scheduled(fixedDelayString = "${app.storefront.expiry-delay-ms:60000}")
    public void expireUnpaidOrders() {
        LocalDateTime cutoff = LocalDateTime.now().minusHours(reservationHours);
        for (String number : repository.findUnpaidOrderNumbers(
                StorefrontOrderStatus.PENDING_PAYMENT, cutoff, PageRequest.of(0, 100))) {
            try {
                orders.expireUnpaidOrder(number, cutoff);
            } catch (RuntimeException failure) {
                log.warn("No se pudo vencer la reserva del pedido {}", number, failure);
            }
        }
    }
}
