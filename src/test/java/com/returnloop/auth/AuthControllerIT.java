package com.returnloop.auth;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.returnloop.auth.dto.LoginRequest;
import com.returnloop.auth.dto.RegisterRequest;
import com.returnloop.notification.NotificationChannel;
import com.returnloop.support.IntegrationTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

class AuthControllerIT extends IntegrationTestBase {

    @Test
    void register_validBuyer_returns201() throws Exception {
        RegisterRequest req = new RegisterRequest(
                "Test Buyer",
                "newbuyer@test.local",
                "Passw0rd!",
                "01712345678",
                "BUYER",
                null,
                null,
                NotificationChannel.EMAIL
        );

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("BUYER"))
                .andExpect(jsonPath("$.email").value("newbuyer@test.local"));
    }

    @Test
    void login_validCredentials_returns200WithJwt() throws Exception {
        registerAndLogin("BUYER", "loginbuyer@test.local");

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new LoginRequest("loginbuyer@test.local", "Passw0rd!"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.tokenType").value("Bearer"));
    }

    @Test
    void login_wrongPassword_returns401() throws Exception {
        registerAndLogin("BUYER", "wrongpw@test.local");

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new LoginRequest("wrongpw@test.local", "WrongPass99!"))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
    }
}
