package com.returnloop.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.returnloop.user.entity.Role;
import com.returnloop.user.entity.RoleName;
import com.returnloop.user.entity.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class JwtTokenProviderTest {

    private static final String TEST_SECRET =
            "cmV0dXJubG9vcC10ZXN0LW9ubHktaG1hYy1rZXktMDEyMzQ1Njc4OWFiY2RlZg==";

    private JwtTokenProvider provider;
    private User user;

    @BeforeEach
    void setUp() {
        provider = new JwtTokenProvider(new JwtProperties(TEST_SECRET, 3600000L));
        provider.init();

        Role role = new Role();
        role.setId(1L);
        role.setName(RoleName.ROLE_SELLER);

        user = new User();
        user.setId(42L);
        user.setEmail("seller@returnloop.local");
        user.setRole(role);
    }

    @Test
    void generateToken_thenParse_returnsSameIdEmailAndRole() {
        String token = provider.generateToken(user);

        assertThat(provider.validateToken(token)).isTrue();
        UserPrincipal principal = provider.toPrincipal(token);
        assertThat(principal.id()).isEqualTo(42L);
        assertThat(principal.email()).isEqualTo("seller@returnloop.local");
        assertThat(principal.role()).isEqualTo("SELLER");
    }

    @Test
    void validateToken_tamperedOrExpired_returnsFalse() {
        String token = provider.generateToken(user);
        int signatureStart = token.lastIndexOf('.') + 1;
        int tamperAt = signatureStart + (token.length() - signatureStart) / 2;
        char original = token.charAt(tamperAt);
        char flipped = (original == 'a') ? 'b' : 'a';
        String tampered = token.substring(0, tamperAt) + flipped + token.substring(tamperAt + 1);

        assertThat(provider.validateToken(tampered)).isFalse();

        JwtTokenProvider expiredProvider = new JwtTokenProvider(new JwtProperties(TEST_SECRET, -1000L));
        expiredProvider.init();
        String expiredToken = expiredProvider.generateToken(user);

        assertThat(provider.validateToken(expiredToken)).isFalse();
    }
}
