package com.returnloop.borrow;

import static org.hamcrest.Matchers.hasItems;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.returnloop.borrow.dto.IssueRequest;
import com.returnloop.borrow.dto.ReturnRequest;
import com.returnloop.catalog.ContainerTypeRepository;
import com.returnloop.catalog.entity.ContainerMaterial;
import com.returnloop.catalog.entity.ContainerType;
import com.returnloop.container.dto.ContainerCreateRequest;
import com.returnloop.inspection.dto.InspectionRequest;
import com.returnloop.inspection.entity.ConditionStatus;
import com.returnloop.partner.entity.Partner;
import com.returnloop.support.IntegrationTestBase;
import com.returnloop.wallet.dto.TopUpRequest;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

class BorrowControllerIT extends IntegrationTestBase {

    @Autowired
    private ContainerTypeRepository containerTypeRepository;

    private String sellerAToken;
    private String sellerBToken;
    private Partner partnerB;
    private String buyerEmail;
    private String buyerToken;
    private UUID containerQrUuid;

    @BeforeEach
    void setUpBorrowFixture() throws Exception {
        ContainerType type = new ContainerType();
        type.setTypeName("IT Bowl");
        type.setMaterial(ContainerMaterial.PLASTIC);
        type.setBaseDeposit(new BigDecimal("50.00"));
        type.setDailyLateFee(new BigDecimal("10.00"));
        type.setMaxBorrowDays(3);
        ContainerType savedType = containerTypeRepository.save(type);

        String sellerAEmail = "seller-a-" + UUID.randomUUID() + "@test.local";
        String sellerBEmail = "seller-b-" + UUID.randomUUID() + "@test.local";
        sellerAToken = registerAndLogin("SELLER", sellerAEmail);
        sellerBToken = registerAndLogin("SELLER", sellerBEmail);

        Partner partnerA = partnerOfSeller(sellerAEmail);
        partnerB = partnerOfSeller(sellerBEmail);
        partnerA.getSupportedTypes().add(savedType);
        partnerB.getSupportedTypes().add(savedType);
        partnerRepository.save(partnerA);
        partnerRepository.save(partnerB);

        String admin = adminToken();
        MvcResult containerResult = mockMvc.perform(post("/api/v1/containers")
                        .header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new ContainerCreateRequest(savedType.getId(), partnerA.getId()))))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode containerJson = objectMapper.readTree(containerResult.getResponse().getContentAsString());
        containerQrUuid = UUID.fromString(containerJson.get("qrCodeUuid").asText());

        buyerEmail = "buyer-" + UUID.randomUUID() + "@test.local";
        buyerToken = registerAndLogin("BUYER", buyerEmail);
    }

    @Test
    void fullFlow_issue_crossLocationReturn_inspectPass_refundsDeposit() throws Exception {
        mockMvc.perform(post("/api/v1/wallets/top-up")
                        .header("Authorization", bearer(buyerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new TopUpRequest(new BigDecimal("200.00")))))
                .andExpect(status().isCreated());

        MvcResult issueResult = mockMvc.perform(post("/api/v1/borrows/issue")
                        .header("Authorization", bearer(sellerAToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new IssueRequest(containerQrUuid, buyerEmail))))
                .andExpect(status().isCreated())
                .andReturn();
        long borrowId = objectMapper.readTree(issueResult.getResponse().getContentAsString()).get("id").asLong();

        mockMvc.perform(get("/api/v1/wallets/balance")
                        .header("Authorization", bearer(buyerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value(150.0));

        mockMvc.perform(post("/api/v1/borrows/return")
                        .header("Authorization", bearer(sellerBToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new ReturnRequest(containerQrUuid))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RETURNED"))
                .andExpect(jsonPath("$.returnedToPartnerName").value(partnerB.getBusinessName()));

        mockMvc.perform(post("/api/v1/inspections")
                        .header("Authorization", bearer(sellerBToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new InspectionRequest(borrowId, ConditionStatus.PASS, "Clean condition"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.newContainerStatus").value("CLEANING"));

        mockMvc.perform(get("/api/v1/wallets/balance")
                        .header("Authorization", bearer(buyerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value(200.0));

        mockMvc.perform(get("/api/v1/wallets/transactions")
                        .header("Authorization", bearer(buyerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].type", hasItems("REFUND", "ESCROW_LOCK", "TOPUP")));
    }

    @Test
    void issue_insufficientBalance_returns422() throws Exception {
        mockMvc.perform(post("/api/v1/borrows/issue")
                        .header("Authorization", bearer(sellerAToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new IssueRequest(containerQrUuid, buyerEmail))))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.status").value(422));
    }

    @Test
    void issue_asBuyer_returns403() throws Exception {
        mockMvc.perform(post("/api/v1/borrows/issue")
                        .header("Authorization", bearer(buyerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new IssueRequest(containerQrUuid, buyerEmail))))
                .andExpect(status().isForbidden());
    }
}

