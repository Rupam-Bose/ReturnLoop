package com.returnloop.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.returnloop.auth.dto.AuthResponse;
import com.returnloop.auth.dto.LoginRequest;
import com.returnloop.auth.dto.RegisterRequest;
import com.returnloop.auth.dto.UserResponse;
import com.returnloop.common.exception.DuplicateResourceException;
import com.returnloop.notification.NotificationChannel;
import com.returnloop.partner.PartnerRepository;
import com.returnloop.partner.entity.Partner;
import com.returnloop.security.JwtTokenProvider;
import com.returnloop.user.RoleRepository;
import com.returnloop.user.UserRepository;
import com.returnloop.user.entity.Role;
import com.returnloop.user.entity.RoleName;
import com.returnloop.user.entity.User;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private RoleRepository roleRepository;
    @Mock
    private PartnerRepository partnerRepository;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private AuthenticationManager authenticationManager;
    @Mock
    private JwtTokenProvider jwtTokenProvider;

    private Clock fixedClock;
    private AuthService authService;

    @BeforeEach
    void setUp() {
        fixedClock = Clock.fixed(Instant.parse("2026-11-29T04:00:00Z"), ZoneId.of("Asia/Dhaka"));
        authService = new AuthService(
                userRepository,
                roleRepository,
                partnerRepository,
                passwordEncoder,
                authenticationManager,
                jwtTokenProvider,
                fixedClock
        );
    }

    @Test
    void register_buyer_encodesPasswordAndAssignsBuyerRole() {
        Role buyerRole = new Role();
        buyerRole.setId(3L);
        buyerRole.setName(RoleName.ROLE_BUYER);

        when(userRepository.existsByEmail("buyer@test.local")).thenReturn(false);
        when(roleRepository.findByName(RoleName.ROLE_BUYER)).thenReturn(Optional.of(buyerRole));
        when(passwordEncoder.encode("Passw0rd!")).thenReturn("$2a$12$encoded");
        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            u.setId(10L);
            return u;
        });

        RegisterRequest req = new RegisterRequest(
                "Alice Buyer", "Buyer@Test.Local", "Passw0rd!", "01711111111", "BUYER", null, null, null);

        UserResponse res = authService.register(req);

        assertThat(res.id()).isEqualTo(10L);
        assertThat(res.email()).isEqualTo("buyer@test.local");
        assertThat(res.role()).isEqualTo("BUYER");
        assertThat(res.notificationChannel()).isEqualTo(NotificationChannel.EMAIL);
        assertThat(res.partnerId()).isNull();

        ArgumentCaptor<User> userCaptor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(userCaptor.capture());
        assertThat(userCaptor.getValue().getPasswordHash()).isEqualTo("$2a$12$encoded");
    }

    @Test
    void register_seller_createsPartnerProfile() {
        Role sellerRole = new Role();
        sellerRole.setId(2L);
        sellerRole.setName(RoleName.ROLE_SELLER);

        when(userRepository.existsByEmail("seller@test.local")).thenReturn(false);
        when(roleRepository.findByName(RoleName.ROLE_SELLER)).thenReturn(Optional.of(sellerRole));
        when(passwordEncoder.encode("Passw0rd!")).thenReturn("$2a$12$encoded");
        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            u.setId(11L);
            return u;
        });
        when(partnerRepository.save(any(Partner.class))).thenAnswer(inv -> {
            Partner p = inv.getArgument(0);
            p.setId(20L);
            return p;
        });

        RegisterRequest req = new RegisterRequest(
                "Bob Seller", "seller@test.local", "Passw0rd!", "01722222222", "SELLER",
                "Green Bowl Cafe", "Dhanmondi, Dhaka", NotificationChannel.SMS);

        UserResponse res = authService.register(req);

        assertThat(res.id()).isEqualTo(11L);
        assertThat(res.role()).isEqualTo("SELLER");
        assertThat(res.partnerId()).isEqualTo(20L);
        verify(partnerRepository).save(any(Partner.class));
    }

    @Test
    void register_duplicateEmail_throwsDuplicateResourceException() {
        when(userRepository.existsByEmail("dup@test.local")).thenReturn(true);

        RegisterRequest req = new RegisterRequest(
                "Dup User", "dup@test.local", "Passw0rd!", null, "BUYER", null, null, null);

        assertThatThrownBy(() -> authService.register(req))
                .isInstanceOf(DuplicateResourceException.class)
                .hasMessageContaining("dup@test.local");
    }

    @Test
    void register_sellerWithoutBusinessName_throwsIllegalArgumentException() {
        when(userRepository.existsByEmail("seller@test.local")).thenReturn(false);

        RegisterRequest req = new RegisterRequest(
                "No Biz", "seller@test.local", "Passw0rd!", null, "SELLER", "  ", "Dhaka", null);

        assertThatThrownBy(() -> authService.register(req))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("businessName and address are required for SELLER");
    }

    @Test
    void login_validCredentials_returnsTokenAndUser() {
        Role buyerRole = new Role();
        buyerRole.setId(3L);
        buyerRole.setName(RoleName.ROLE_BUYER);

        User user = new User();
        user.setId(15L);
        user.setEmail("buyer@test.local");
        user.setFullName("Alice Buyer");
        user.setRole(buyerRole);
        user.setNotificationChannel(NotificationChannel.EMAIL);

        when(userRepository.findByEmail("buyer@test.local")).thenReturn(Optional.of(user));
        when(jwtTokenProvider.generateToken(user)).thenReturn("jwt-token-123");
        when(jwtTokenProvider.getExpirationSeconds()).thenReturn(3600L);
        when(partnerRepository.findByUserId(15L)).thenReturn(Optional.empty());

        AuthResponse res = authService.login(new LoginRequest("buyer@test.local", "Passw0rd!"));

        verify(authenticationManager).authenticate(
                new UsernamePasswordAuthenticationToken("buyer@test.local", "Passw0rd!"));
        assertThat(res.accessToken()).isEqualTo("jwt-token-123");
        assertThat(res.tokenType()).isEqualTo("Bearer");
        assertThat(res.expiresIn()).isEqualTo(3600L);
        assertThat(res.user().email()).isEqualTo("buyer@test.local");
    }
}
