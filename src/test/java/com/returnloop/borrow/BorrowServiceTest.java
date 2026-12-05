package com.returnloop.borrow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.returnloop.borrow.dto.BorrowResponse;
import com.returnloop.borrow.dto.IssueRequest;
import com.returnloop.borrow.dto.ReturnRequest;
import com.returnloop.borrow.entity.BorrowStatus;
import com.returnloop.borrow.entity.BorrowTransaction;
import com.returnloop.catalog.entity.ContainerMaterial;
import com.returnloop.catalog.entity.ContainerType;
import com.returnloop.common.exception.BusinessRuleException;
import com.returnloop.container.ContainerService;
import com.returnloop.container.entity.Container;
import com.returnloop.deposit.DepositService;
import com.returnloop.event.ContainerReturnedEvent;
import com.returnloop.partner.PartnerRepository;
import com.returnloop.partner.entity.Partner;
import com.returnloop.user.UserRepository;
import com.returnloop.user.entity.Role;
import com.returnloop.user.entity.RoleName;
import com.returnloop.user.entity.User;
import com.returnloop.wallet.WalletLedgerService;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

@ExtendWith(MockitoExtension.class)
class BorrowServiceTest {

    @Mock
    private BorrowTransactionRepository borrowTransactionRepository;

    @Mock
    private PartnerRepository partnerRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private ContainerService containerService;

    @Mock
    private DepositService depositService;

    @Mock
    private WalletLedgerService walletLedgerService;

    @Mock
    private ApplicationEventPublisher publisher;

    private BorrowServiceImpl borrowService;
    private Clock fixedClock;

    private Partner partnerA;
    private Partner partnerB;
    private User buyer;
    private ContainerType bowlType;
    private Container container;
    private UUID qrUuid;

    @BeforeEach
    void setUp() {
        fixedClock = Clock.fixed(Instant.parse("2026-12-03T06:00:00Z"), ZoneId.of("Asia/Dhaka"));
        borrowService = new BorrowServiceImpl(
                borrowTransactionRepository,
                partnerRepository,
                userRepository,
                containerService,
                depositService,
                walletLedgerService,
                publisher,
                fixedClock);

        partnerA = new Partner();
        partnerA.setId(10L);
        partnerA.setBusinessName("Dhanmondi Kacchi House");
        partnerA.setActive(true);

        partnerB = new Partner();
        partnerB.setId(20L);
        partnerB.setBusinessName("Campus Cafeteria Kiosk");
        partnerB.setActive(true);

        Role buyerRole = new Role();
        buyerRole.setName(RoleName.ROLE_BUYER);

        buyer = new User();
        buyer.setId(5L);
        buyer.setEmail("buyer@returnloop.demo");
        buyer.setRole(buyerRole);

        bowlType = new ContainerType();
        bowlType.setId(1L);
        bowlType.setTypeName("Rice Bowl 750ml");
        bowlType.setMaterial(ContainerMaterial.PLASTIC);
        bowlType.setBaseDeposit(new BigDecimal("50.00"));
        bowlType.setDailyLateFee(new BigDecimal("10.00"));
        bowlType.setMaxBorrowDays(3);

        partnerA.setSupportedTypes(Set.of(bowlType));
        partnerB.setSupportedTypes(Set.of(bowlType));

        qrUuid = UUID.randomUUID();
        container = new Container();
        container.setId(100L);
        container.setQrCodeUuid(qrUuid);
        container.setType(bowlType);
        container.setCurrentPartner(partnerA);
    }

    @Test
    void issue_success_locksDepositAndMarksContainerBorrowed() {
        when(partnerRepository.findByUserId(101L)).thenReturn(Optional.of(partnerA));
        when(userRepository.findByEmail("buyer@returnloop.demo")).thenReturn(Optional.of(buyer));
        when(containerService.getEntityByQrUuid(qrUuid)).thenReturn(container);
        when(depositService.calculateDeposit(bowlType)).thenReturn(new BigDecimal("50.00"));
        when(borrowTransactionRepository.save(any(BorrowTransaction.class))).thenAnswer(inv -> {
            BorrowTransaction tx = inv.getArgument(0);
            tx.setId(99L);
            return tx;
        });

        BorrowResponse response = borrowService.issue(new IssueRequest(qrUuid, "buyer@returnloop.demo"), 101L);

        verify(containerService).markBorrowed(100L);
        verify(walletLedgerService).lockEscrow(eq(5L), eq(new BigDecimal("50.00")), any(BorrowTransaction.class));

        LocalDateTime expectedNow = LocalDateTime.now(fixedClock);
        assertThat(response.status()).isEqualTo(BorrowStatus.ACTIVE);
        assertThat(response.depositAmount()).isEqualByComparingTo("50.00");
        assertThat(response.dueDate()).isEqualTo(expectedNow.plusDays(3));
    }

    @Test
    void issue_containerAtOtherPartner_throwsBusinessRuleException() {
        container.setCurrentPartner(partnerB);

        when(partnerRepository.findByUserId(101L)).thenReturn(Optional.of(partnerA));
        when(userRepository.findByEmail("buyer@returnloop.demo")).thenReturn(Optional.of(buyer));
        when(containerService.getEntityByQrUuid(qrUuid)).thenReturn(container);

        assertThatThrownBy(() -> borrowService.issue(new IssueRequest(qrUuid, "buyer@returnloop.demo"), 101L))
                .isInstanceOf(BusinessRuleException.class);

        verify(containerService, never()).markBorrowed(any());
        verify(walletLedgerService, never()).lockEscrow(any(), any(), any());
    }

    @Test
    void return_lateAtDifferentPartner_storesPenaltyAndPublishesEvent() {
        LocalDateTime now = LocalDateTime.now(fixedClock);
        BorrowTransaction activeBorrow = new BorrowTransaction();
        activeBorrow.setId(55L);
        activeBorrow.setBuyer(buyer);
        activeBorrow.setContainer(container);
        activeBorrow.setIssuedByPartner(partnerA);
        activeBorrow.setDepositAmount(new BigDecimal("50.00"));
        activeBorrow.setBorrowedAt(now.minusDays(6));
        activeBorrow.setDueDate(now.minusDays(3));
        activeBorrow.setStatus(BorrowStatus.ACTIVE);

        when(partnerRepository.findByUserId(202L)).thenReturn(Optional.of(partnerB));
        when(containerService.getEntityByQrUuid(qrUuid)).thenReturn(container);
        when(borrowTransactionRepository.findByContainerIdAndStatus(100L, BorrowStatus.ACTIVE))
                .thenReturn(Optional.of(activeBorrow));
        when(depositService.calculateLatePenalty(
                        eq(new BigDecimal("50.00")), eq(bowlType), eq(activeBorrow.getDueDate()), eq(now)))
                .thenReturn(new BigDecimal("30.00"));
        when(borrowTransactionRepository.save(any(BorrowTransaction.class))).thenAnswer(inv -> inv.getArgument(0));

        BorrowResponse response = borrowService.returnContainer(new ReturnRequest(qrUuid), 202L);

        assertThat(response.status()).isEqualTo(BorrowStatus.RETURNED);
        assertThat(response.penaltyAmount()).isEqualByComparingTo("30.00");
        assertThat(response.returnedToPartnerId()).isEqualTo(20L);
        verify(containerService).markReturned(100L, partnerB);

        ArgumentCaptor<ContainerReturnedEvent> eventCaptor = ArgumentCaptor.forClass(ContainerReturnedEvent.class);
        verify(publisher).publishEvent(eventCaptor.capture());

        ContainerReturnedEvent event = eventCaptor.getValue();
        assertThat(event.crossLocation()).isTrue();
        assertThat(event.latePenalty()).isEqualByComparingTo("30.00");
        assertThat(event.daysLate()).isEqualTo(3L);
    }
}
