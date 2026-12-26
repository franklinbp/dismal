package com.dismal.distribuciones.modules.store.service;

import com.dismal.distribuciones.exception.BadRequestException;
import com.dismal.distribuciones.exception.ConflictException;
import com.dismal.distribuciones.exception.ResourceNotFoundException;
import com.dismal.distribuciones.modules.store.domain.License;
import com.dismal.distribuciones.modules.store.domain.LicenseStatus;
import com.dismal.distribuciones.modules.store.domain.Software;
import com.dismal.distribuciones.modules.store.dto.BulkLicenseRequest;
import com.dismal.distribuciones.modules.store.dto.CreateLicenseRequest;
import com.dismal.distribuciones.modules.store.dto.LicenseAssignmentResponse;
import com.dismal.distribuciones.modules.store.dto.LicenseResponse;
import com.dismal.distribuciones.modules.store.dto.LicenseUpdateRequest;
import com.dismal.distribuciones.modules.store.dto.StockSummaryResponse;
import com.dismal.distribuciones.modules.sales.domain.SaleFulfillment;
import com.dismal.distribuciones.modules.sales.repository.SaleFulfillmentRepository;
import com.dismal.distribuciones.modules.store.repository.LicenseRepository;
import com.dismal.distribuciones.modules.store.repository.SoftwareRepository;
import com.dismal.distribuciones.modules.store.repository.StockSummaryView;
import com.dismal.distribuciones.modules.security.domain.User;
import com.dismal.distribuciones.modules.security.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class InventoryService {

    private final SerialStockService serialStockService;
    private final LicenseRepository licenseRepository;
    private final SoftwareRepository softwareRepository;
    private final UserRepository userRepository;
    private final SaleFulfillmentRepository saleFulfillmentRepository;

    @Transactional(readOnly = true)
    public Page<LicenseResponse> listLicenses(UUID softwareId, LicenseStatus status, int page, int size) {
        Specification<License> spec = Specification.where(null);
        if (softwareId != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("software").get("id"), softwareId));
        }
        if (status != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("status"), status));
        }
        PageRequest pageRequest = PageRequest.of(Math.max(page, 0), Math.max(size, 1));
        return licenseRepository.findAll(spec, pageRequest)
                .map(this::toLicenseResponse);
    }

    @Transactional
    public LicenseResponse createLicense(CreateLicenseRequest request) {
        validateCreateRequest(request);
        Software software = softwareRepository.findByIdForUpdate(request.softwareId())
                .orElseThrow(() -> new ResourceNotFoundException("Software not found with ID: " + request.softwareId()));

        String serial = request.licenseKey().trim();
        String secondaryImei = request.secondaryImei() == null ? null : request.secondaryImei().trim();
        if (secondaryImei != null && (!Boolean.TRUE.equals(software.getPhysicalProduct())
                || !secondaryImei.matches("[0-9]{15}") || !serial.matches("[0-9]{15}")
                || secondaryImei.equals(serial))) {
            throw new BadRequestException("Ingresa dos IMEI distintos de 15 digitos para la unidad.");
        }
        if (licenseRepository.findBySoftwareId(software.getId()).stream().anyMatch(existing ->
                serial.equalsIgnoreCase(existing.getLicenseKey().trim())
                        || serial.equals(existing.getSecondaryImei())
                        || (secondaryImei != null && (secondaryImei.equals(existing.getLicenseKey().trim())
                        || secondaryImei.equals(existing.getSecondaryImei()))))) {
            throw new ConflictException("Uno de los identificadores ya existe para este producto.");
        }
        if (Boolean.TRUE.equals(software.getPhysicalProduct())) {
            if (!Boolean.TRUE.equals(software.getSerialTracked()) && software.getStockQuantity() != null
                    && software.getStockQuantity() > 1) {
                throw new BadRequestException("Registra en una sola carga todas las series de las existencias actuales.");
            }
            if (request.maxActivations() != null && request.maxActivations() != 1) {
                throw new BadRequestException("Cada numero de serie fisico representa una sola unidad.");
            }
            software.setSerialTracked(true);
            softwareRepository.save(software);
        }
        License license = License.builder()
                .licenseKey(serial)
                .secondaryImei(secondaryImei)
                .purchasePrice(request.purchasePrice())
                .maxActivations(request.maxActivations() != null ? request.maxActivations() : 1)
                .status(LicenseStatus.ACTIVE)
                .software(software)
                .build();

        License saved = licenseRepository.saveAndFlush(license);
        serialStockService.refresh(saved.getSoftware().getId());
        return toLicenseResponse(saved);
    }

    @Transactional
    public List<LicenseResponse> createLicensesBulk(BulkLicenseRequest request) {
        if (request == null || request.licenses() == null || request.licenses().isEmpty()) {
            throw new BadRequestException("Bulk licenses payload is required.");
        }
        var counts = request.licenses().stream().peek(this::validateCreateRequest)
                .collect(java.util.stream.Collectors.groupingBy(CreateLicenseRequest::softwareId, java.util.stream.Collectors.counting()));
        counts.entrySet().stream().sorted(java.util.Map.Entry.comparingByKey()).forEach(entry -> {
            Software product = softwareRepository.findByIdForUpdate(entry.getKey())
                    .orElseThrow(() -> new ResourceNotFoundException("Producto no encontrado."));
            if (Boolean.TRUE.equals(product.getPhysicalProduct()) && !Boolean.TRUE.equals(product.getSerialTracked())) {
                int currentStock = product.getStockQuantity() != null ? product.getStockQuantity() : 0;
                if (entry.getValue() < currentStock) {
                    throw new BadRequestException("Ingresa todas las series de las " + currentStock + " unidades actuales de " + product.getName() + ".");
                }
                product.setSerialTracked(true);
                softwareRepository.save(product);
            }
        });
        return request.licenses().stream()
                .map(this::createLicense)
                .toList();
    }

    @Transactional
    public LicenseResponse updateLicense(UUID licenseId, LicenseUpdateRequest request) {
        License license = licenseRepository.findById(licenseId)
                .orElseThrow(() -> new ResourceNotFoundException("License not found with ID: " + licenseId));

        if (Boolean.TRUE.equals(license.getSoftware().getPhysicalProduct())
                && license.getUsedActivations() > 0) {
            throw new ConflictException("Una serie entregada no se puede reactivar ni modificar.");
        }
        if (request.status() != null) {
            license.setStatus(request.status());
        }
        if (request.available() != null) {
            if (Boolean.TRUE.equals(request.available())) {
                license.setStatus(LicenseStatus.ACTIVE);
            } else {
                license.setStatus(LicenseStatus.INACTIVE);
            }
        }
        License saved = licenseRepository.saveAndFlush(license);
        serialStockService.refresh(saved.getSoftware().getId());
        validateReservedStock(saved.getSoftware());
        return toLicenseResponse(saved);
    }

    @Transactional
    public void deleteLicense(UUID licenseId) {
        License license = licenseRepository.findById(licenseId)
                .orElseThrow(() -> new ResourceNotFoundException("License not found with ID: " + licenseId));
        if (license.getUsedActivations() != null && license.getUsedActivations() > 0) {
            throw new ConflictException("No se puede eliminar una licencia con activaciones usadas.");
        }
        licenseRepository.delete(license);
        licenseRepository.flush();
        serialStockService.refresh(license.getSoftware().getId());
        validateReservedStock(license.getSoftware());
    }

    @Transactional(readOnly = true)
    public List<StockSummaryResponse> getStockSummary() {
        var rows = licenseRepository.getStockSummary().stream()
                .collect(java.util.stream.Collectors.toMap(StockSummaryView::getSoftwareId, row -> row));
        return softwareRepository.findAll().stream().map(product -> {
            StockSummaryView row = rows.get(product.getId());
            long available = Boolean.TRUE.equals(product.getPhysicalProduct())
                    ? Math.max(0, product.getStockQuantity() - product.getReservedQuantity())
                    : row != null && row.getAvailableCount() != null ? row.getAvailableCount() : 0L;
            long assigned = row != null && row.getAssignedCount() != null ? row.getAssignedCount() : 0L;
            return new StockSummaryResponse(product.getId(), product.getName(), available, assigned);
        }).toList();
    }

    @Transactional(readOnly = true)
    public List<LicenseAssignmentResponse> listLicenseAssignments(UUID licenseId) {
        if (licenseId == null || !licenseRepository.existsById(licenseId)) {
            throw new ResourceNotFoundException("License not found with ID: " + licenseId);
        }
        List<SaleFulfillment> fulfillments = saleFulfillmentRepository.findByLicenseIdWithClient(licenseId);
        return fulfillments.stream()
                .map(fulfillment -> {
                    User client = fulfillment.getSale().getClient();
                    String clientName = (client.getFirstname() + " " + client.getLastname()).trim();
                    return new LicenseAssignmentResponse(
                            fulfillment.getSale().getId(),
                            client.getId(),
                            clientName.isBlank() ? "-" : clientName,
                            client.getEmail(),
                            fulfillment.getAssignedAt()
                    );
                })
                .toList();
    }

    private void validateReservedStock(Software product) {
        if (Boolean.TRUE.equals(product.getSerialTracked()) && product.getStockQuantity() < product.getReservedQuantity()) {
            throw new ConflictException("No se puede retirar una unidad reservada para un pedido.");
        }
    }

    private void validateCreateRequest(CreateLicenseRequest request) {
        if (request == null) {
            throw new BadRequestException("License payload is required.");
        }
        if (request.softwareId() == null) {
            throw new BadRequestException("softwareId is required.");
        }
        if (request.licenseKey() == null || request.licenseKey().isBlank()) {
            throw new BadRequestException("licenseKey is required.");
        }
        if (request.purchasePrice() == null) {
            throw new BadRequestException("purchasePrice is required.");
        }
        if (request.purchasePrice().signum() < 0) {
            throw new BadRequestException("purchasePrice cannot be negative.");
        }
        if (request.maxActivations() != null && request.maxActivations() <= 0) {
            throw new BadRequestException("maxActivations must be greater than zero.");
        }
    }

    private LicenseResponse toLicenseResponse(License license) {
        User owner = null;
        if (license.getOwner() != null) {
            owner = userRepository.findById(license.getOwner().getId()).orElse(null);
        }
        boolean available = license.getStatus() == LicenseStatus.ACTIVE
                && license.getUsedActivations() < license.getMaxActivations();
        return new LicenseResponse(
                license.getId(),
                license.getLicenseKey(),
                license.getStatus(),
                available,
                license.getUsedActivations(),
                license.getMaxActivations(),
                license.getPurchasePrice(),
                license.getSoftware().getId(),
                license.getSoftware().getName(),
                owner != null ? owner.getId() : null,
                owner != null ? owner.getEmail() : null,
                license.getSecondaryImei()
        );
    }
}
