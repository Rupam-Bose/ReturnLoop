package com.returnloop.wallet;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.returnloop.support.IntegrationTestBase;
import com.returnloop.wallet.dto.TopUpRequest;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

class WalletControllerIT extends IntegrationTestBase {

    @Test
    void topUp_validAmount_returns201AndUpdatesBalance() throws Exception {
        String buyerToken = registerAndLogin("BUYER");

        mockMvc.perform(post("/api/v1/wallets/top-up")
                        .header("Authorization", bearer(buyerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new TopUpRequest(new BigDecimal("100.00")))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.type").value("TOPUP"))
                .andExpect(jsonPath("$.balanceAfter").value(100.0));

        mockMvc.perform(get("/api/v1/wallets/balance")
                        .header("Authorization", bearer(buyerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value(100.0));
    }

    @Test
    void topUp_negativeAmount_returns400() throws Exception {
        String buyerToken = registerAndLogin("BUYER");

        mockMvc.perform(post("/api/v1/wallets/top-up")
                        .header("Authorization", bearer(buyerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new TopUpRequest(new BigDecimal("-10.00")))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.amount").exists());
    }
}
