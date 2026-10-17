package com.dismal.distribuciones.modules.store;

import com.dismal.distribuciones.exception.ConflictException;
import com.dismal.distribuciones.modules.store.domain.Software;
import com.dismal.distribuciones.modules.store.dto.CreateLicenseRequest;
import com.dismal.distribuciones.modules.store.dto.BulkLicenseRequest;
import com.dismal.distribuciones.modules.store.repository.SoftwareRepository;
import com.dismal.distribuciones.modules.store.repository.LicenseRepository;
import com.dismal.distribuciones.modules.store.service.InventoryService;
import com.dismal.distribuciones.modules.store.service.StoreService;
import com.dismal.distribuciones.modules.sales.service.SalesService;
import com.dismal.distribuciones.modules.sales.dto.CreateSaleRequest;
import com.dismal.distribuciones.modules.sales.dto.SaleItemRequest;
import com.dismal.distribuciones.modules.sales.domain.SaleType;
import com.dismal.distribuciones.modules.security.domain.User;
import com.dismal.distribuciones.modules.security.domain.Role;
import com.dismal.distribuciones.modules.security.repository.UserRepository;
import com.dismal.distribuciones.modules.storefront.domain.StorefrontCountry;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import static org.assertj.core.api.Assertions.*;

@SpringBootTest
@Transactional
@WithMockUser(authorities = "ADMIN")
class SerializedInventoryIntegrationTest {
    @Autowired InventoryService inventory;
    @Autowired StoreService store;
    @Autowired SalesService sales;
    @Autowired SoftwareRepository products;
    @Autowired LicenseRepository licenses;
    @Autowired UserRepository users;

    private Software product() {
        return products.saveAndFlush(Software.builder().name("Equipo " + UUID.randomUUID())
                .price(new BigDecimal("30.00")).physicalProduct(true).serialTracked(true).build());
    }

    @Test
    void addsIndividualSeriesAndUpdatesPhysicalStock() {
        var product = product();
        var first = inventory.createLicense(new CreateLicenseRequest(product.getId(), "SN-" + UUID.randomUUID(), BigDecimal.TEN, 1));
        assertThat(products.findById(product.getId()).orElseThrow().getStockQuantity()).isEqualTo(1);
        inventory.deleteLicense(first.id());
        assertThat(products.findById(product.getId()).orElseThrow().getStockQuantity()).isZero();
    }

    @Test
    void rejectsDuplicateSeriesDespiteEncryptedStorage() {
        var product = product();
        String serial = "SN-" + UUID.randomUUID();
        inventory.createLicense(new CreateLicenseRequest(product.getId(), serial, BigDecimal.TEN, 1));
        assertThatThrownBy(() -> inventory.createLicense(new CreateLicenseRequest(product.getId(), serial.toLowerCase(), BigDecimal.TEN, 1)))
                .isInstanceOf(ConflictException.class);
        assertThat(licenses.countBySoftwareId(product.getId())).isEqualTo(1);
    }

    @Test
    void saleAssignsOnePhysicalSeriesAndCancellationRestoresIt() {
        var product = product();
        String serial = "SN-" + UUID.randomUUID();
        var unit = inventory.createLicense(new CreateLicenseRequest(product.getId(), serial, BigDecimal.TEN, 1));
        var client = users.saveAndFlush(User.builder().firstname("Cliente").lastname("Ecuador")
                .email(UUID.randomUUID() + "@example.com").password("test").role(Role.CUSTOMER).enabled(true).build());
        var sale = sales.createSale(new CreateSaleRequest(client.getId(), SaleType.CASH, StorefrontCountry.EC,
                List.of(new SaleItemRequest(product.getId(), 1, new BigDecimal("30.00"), List.of(unit.id())))));
        sales.confirmSale(sale.id());
        assertThat(licenses.findById(unit.id()).orElseThrow().getUsedActivations()).isEqualTo(1);
        assertThat(products.findById(product.getId()).orElseThrow().getStockQuantity()).isZero();
        assertThat(inventory.listLicenseAssignments(unit.id())).hasSize(1);
        assertThatThrownBy(() -> inventory.deleteLicense(unit.id())).isInstanceOf(ConflictException.class);
        sales.cancelSale(sale.id());
        assertThat(products.findById(product.getId()).orElseThrow().getStockQuantity()).isEqualTo(1);
    }

    @Test
    void productWithoutSalesCanBeDeletedWithItsConfiguredPrices() {
        var saved = store.saveSoftware(Software.builder().name("Borrable").price(BigDecimal.TEN).build(), BigDecimal.TEN, new BigDecimal("8"));
        store.deleteSoftware(saved.getId());
        products.flush();
        assertThat(products.findById(saved.getId())).isEmpty();
    }
}
