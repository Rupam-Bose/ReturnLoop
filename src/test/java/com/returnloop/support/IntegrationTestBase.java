package com.returnloop.support;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.returnloop.auth.dto.LoginRequest;
import com.returnloop.auth.dto.RegisterRequest;
import com.returnloop.notification.NotificationChannel;
import com.returnloop.partner.PartnerRepository;
import com.returnloop.partner.entity.Partner;
import com.returnloop.user.UserRepository;
import com.returnloop.user.entity.User;
import java.util.Locale;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
public abstract class IntegrationTestBase {

    @Autowired
    protected MockMvc mockMvc;

    @Autowired
    protected ObjectMapper objectMapper;

    @Autowired
    protected UserRepository userRepository;

    @Autowired
    protected PartnerRepository partnerRepository;

    protected String adminToken() throws Exception {
        return login("admin@test.local", "Admin@12345");
    }

    protected String registerAndLogin(String role) throws Exception {
        String email = role.toLowerCase(Locale.ROOT) + "-" + UUID.randomUUID() + "@test.local";
        return registerAndLogin(role, email);
    }

    protected String registerAndLogin(String role, String email) throws Exception {
        String businessName = "SELLER".equals(role) ? "Test Partner " + UUID.randomUUID() : null;
        String address = "SELLER".equals(role) ? "Dhaka" : null;
        RegisterRequest registerRequest = new RegisterRequest(
                "Test " + role,
                email,
                "Passw0rd!",
                "01700000000",
                role,
                businessName,
                address,
                NotificationChannel.EMAIL
        );

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(registerRequest)))
                .andExpect(status().isCreated());

        return login(email, "Passw0rd!");
    }

    protected Long userIdOf(String email) {
        return userRepository.findByEmail(email.trim().toLowerCase(Locale.ROOT))
                .map(User::getId)
                .orElseThrow(() -> new IllegalStateException("User not found: " + email));
    }

    protected Partner partnerOfSeller(String email) {
        Long userId = userIdOf(email);
        return partnerRepository.findByUserId(userId)
                .orElseThrow(() -> new IllegalStateException("Partner not found for seller: " + email));
    }

    protected String bearer(String token) {
        return "Bearer " + token;
    }

    protected String json(Object body) throws Exception {
        return objectMapper.writeValueAsString(body);
    }

    private String login(String email, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new LoginRequest(email, password))))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode node = objectMapper.readTree(result.getResponse().getContentAsString());
        return node.get("accessToken").asText();
    }
}
