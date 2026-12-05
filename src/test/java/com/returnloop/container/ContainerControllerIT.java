package com.returnloop.container;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.returnloop.catalog.ContainerTypeRepository;
import com.returnloop.catalog.entity.ContainerMaterial;
import com.returnloop.catalog.entity.ContainerType;
import com.returnloop.container.dto.ContainerCreateRequest;
import com.returnloop.partner.entity.Partner;
import com.returnloop.support.IntegrationTestBase;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

class ContainerControllerIT extends IntegrationTestBase {

    private static final String CONTAINERS = "/api/v1/containers";

    @Autowired
    private ContainerTypeRepository typeRepository;

    @Test
    void createContainer_asAdmin_returns201WithQrUuid() throws Exception {
        ContainerCreateRequest request = createStockRequest();

        mockMvc.perform(post(CONTAINERS)
                        .header(HttpHeaders.AUTHORIZATION, bearer(adminToken()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.qrCodeUuid").isNotEmpty())
                .andExpect(jsonPath("$.status").value("AVAILABLE"));
    }

    @Test
    void createContainer_asBuyer_returns403() throws Exception {
        ContainerCreateRequest request = createStockRequest();
        String buyerToken = registerAndLogin("BUYER");

        mockMvc.perform(post(CONTAINERS)
                        .header(HttpHeaders.AUTHORIZATION, bearer(buyerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(request)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
    }

    @Test
    void listContainers_withoutToken_returns401() throws Exception {
        mockMvc.perform(get(CONTAINERS))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    void getByQr_unknownUuid_returns404() throws Exception {
        mockMvc.perform(get(CONTAINERS + "/qr/{uuid}", UUID.randomUUID())
                        .header(HttpHeaders.AUTHORIZATION, bearer(adminToken())))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    private ContainerCreateRequest createStockRequest() throws Exception {
        ContainerType type = new ContainerType();
        type.setTypeName("IT Bowl");
        type.setMaterial(ContainerMaterial.PLASTIC);
        type.setBaseDeposit(new BigDecimal("50.00"));
        type.setDailyLateFee(new BigDecimal("10.00"));
        type.setMaxBorrowDays(3);
        ContainerType savedType = typeRepository.save(type);

        String sellerEmail = "container-it-" + UUID.randomUUID() + "@test.local";
        registerAndLogin("SELLER", sellerEmail);
        Partner partner = partnerOfSeller(sellerEmail);
        partner.getSupportedTypes().add(savedType);
        partnerRepository.save(partner);

        return new ContainerCreateRequest(savedType.getId(), partner.getId());
    }
}
