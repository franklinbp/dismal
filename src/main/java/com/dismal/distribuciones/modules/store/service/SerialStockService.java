package com.dismal.distribuciones.modules.store.service;

import com.dismal.distribuciones.exception.ResourceNotFoundException;
import com.dismal.distribuciones.modules.store.domain.Software;
import com.dismal.distribuciones.modules.store.repository.LicenseRepository;
import com.dismal.distribuciones.modules.store.repository.SoftwareRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class SerialStockService {
    private final SoftwareRepository softwareRepository;
    private final LicenseRepository licenseRepository;

    @Transactional
    public void refresh(UUID productId) {
        Software product = softwareRepository.findByIdForUpdate(productId)
                .orElseThrow(() -> new ResourceNotFoundException("Producto no encontrado."));
        if (Boolean.TRUE.equals(product.getPhysicalProduct()) && Boolean.TRUE.equals(product.getSerialTracked())) {
            product.setStockQuantity(Math.toIntExact(licenseRepository.countAvailableActivations(productId)));
            softwareRepository.save(product);
        }
    }
}
