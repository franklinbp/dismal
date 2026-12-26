package com.dismal.distribuciones.modules.pricing.controller;

import com.dismal.distribuciones.modules.pricing.domain.PriceList;
import com.dismal.distribuciones.modules.pricing.domain.PriceListItem;
import com.dismal.distribuciones.modules.pricing.domain.PriceListType;
import com.dismal.distribuciones.modules.pricing.repository.PriceListItemRepository;
import com.dismal.distribuciones.modules.pricing.repository.PriceListRepository;
import com.dismal.distribuciones.modules.security.domain.CustomerType;
import com.dismal.distribuciones.modules.security.domain.Role;
import com.dismal.distribuciones.modules.security.domain.User;
import com.dismal.distribuciones.modules.security.repository.UserRepository;
import com.dismal.distribuciones.modules.store.domain.Software;
import com.dismal.distribuciones.modules.store.repository.SoftwareRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class PublicCatalogControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private SoftwareRepository softwareRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PriceListRepository priceListRepository;

    @Autowired
    private PriceListItemRepository priceListItemRepository;

    @BeforeEach
    void setUp() {
        priceListItemRepository.deleteAll();
        priceListRepository.deleteAll();
        softwareRepository.deleteAll();
        userRepository.deleteAll();
    }

    @Test
    void anonymousUserGetsPublicPrice() throws Exception {
        Software software = softwareRepository.save(Software.builder()
                .name("iPhone")
                .physicalProduct(true)
                .price(new BigDecimal("120.00"))
                .build());
        seedPrice(PriceListType.EC_FINAL, software, new BigDecimal("120.00"));

        mockMvc.perform(get("/api/public/products/" + software.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.publicPrice").value(120.0))
                .andExpect(jsonPath("$.effectivePrice").value(120.0))
                .andExpect(jsonPath("$.finalPrice").value(120.0))
                .andExpect(jsonPath("$.wholesalePrice").isEmpty())
                .andExpect(jsonPath("$.priceType").value("EC_FINAL"));
    }

    @Test
    @WithMockUser(username = "dist@example.com", authorities = "USER")
    void distributorGetsDistributorPrice() throws Exception {
        userRepository.save(User.builder()
                .firstname("Dist")
                .lastname("User")
                .email("dist@example.com")
                .password("secret")
                .role(Role.USER)
                .customerType(CustomerType.DISTRIBUTOR)
                .enabled(true)
                .build());

        Software software = softwareRepository.save(Software.builder()
                .name("Samsung Galaxy")
                .physicalProduct(true)
                .price(new BigDecimal("200.00"))
                .build());

        seedPrice(PriceListType.EC_FINAL, software, new BigDecimal("200.00"));
        seedPrice(PriceListType.EC_DISTRIBUTOR, software, new BigDecimal("150.00"));

        mockMvc.perform(get("/api/public/products/" + software.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.publicPrice").value(200.0))
                .andExpect(jsonPath("$.effectivePrice").value(150.0))
                .andExpect(jsonPath("$.finalPrice").value(200.0))
                .andExpect(jsonPath("$.wholesalePrice").value(150.0))
                .andExpect(jsonPath("$.priceType").value("EC_DISTRIBUTOR"));
    }

    @Test
    void publicCatalogAlwaysUsesEcuadorPrices() throws Exception {
        Software software = softwareRepository.save(Software.builder()
                .name("Cargador USB-C")
                .physicalProduct(true)
                .price(new BigDecimal("25.00"))
                .build());

        seedPrice(PriceListType.EC_FINAL, software, new BigDecimal("29.90"));
        seedPrice(PriceListType.PE_FINAL, software, new BigDecimal("99.90"));

        mockMvc.perform(get("/api/public/products/" + software.getId()).param("country", "PE"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/public/products/" + software.getId()).param("country", "EC"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.effectivePrice").value(29.90))
                .andExpect(jsonPath("$.finalPrice").value(29.90))
                .andExpect(jsonPath("$.wholesalePrice").isEmpty())
                .andExpect(jsonPath("$.priceType").value("EC_FINAL"));
    }

    @Test
    @WithMockUser(authorities = "ADMIN")
    void publishesPhysicalProductFromAdministration() throws Exception {
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/v1/store/products")
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"iPhone 16","brand":"Apple","model":"iPhone 16","variant":"128 GB negro",
                                 "color":"Negro","storageCapacity":"128 GB",
                                 "sku":"IPH16-128-BLK","imageUrl":"https://example.com/iphone.jpg",
                                 "physicalProduct":true,"stockQuantity":0,"ecFinalPrice":599.00}
                                """))
                .andExpect(status().isCreated());
        mockMvc.perform(get("/api/public/products")
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.anonymous()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].sku").value("IPH16-128-BLK"))
                .andExpect(jsonPath("$[0].model").value("iPhone 16"))
                .andExpect(jsonPath("$[0].variant").value("128 GB negro"))
                .andExpect(jsonPath("$[0].color").value("Negro"))
                .andExpect(jsonPath("$[0].storageCapacity").value("128 GB"))
                .andExpect(jsonPath("$[0].availableQuantity").value(0))
                .andExpect(jsonPath("$[0].inStock").value(false))
                .andExpect(jsonPath("$[0].effectivePrice").value(599.0));
    }

    private void seedPrice(PriceListType type, Software software, BigDecimal price) {
        PriceList priceList = priceListRepository.save(PriceList.builder()
                .type(type)
                .name(type.name())
                .enabled(true)
                .build());

        priceListItemRepository.save(PriceListItem.builder()
                .priceList(priceList)
                .software(software)
                .price(price)
                .build());
    }
}
