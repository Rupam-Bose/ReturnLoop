package com.returnloop.inspection;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.returnloop.borrow.BorrowTransactionRepository;
import com.returnloop.borrow.entity.BorrowStatus;
import com.returnloop.borrow.entity.BorrowTransaction;
import com.returnloop.common.exception.BusinessRuleException;
import com.returnloop.common.util.Money;
import com.returnloop.container.ContainerService;
import com.returnloop.container.entity.Container;
import com.returnloop.container.entity.ContainerStatus;
import com.returnloop.deposit.DepositService;
import com.returnloop.event.InspectionCompletedEvent;
import com.returnloop.inspection.dto.InspectionRequest;
import com.returnloop.inspection.dto.InspectionResponse;
import com.returnloop.inspection.entity.ConditionStatus;
import com.returnloop.inspection.entity.InspectionLog;
import com.returnloop.partner.PartnerRepository;
import com.returnloop.security.UserPrincipal;
import com.returnloop.user.UserRepository;
import com.returnloop.user.entity.User;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

@ExtendWith(MockitoExtension.class)
class InspectionServiceTest {

    @Mock private BorrowTransactionRepository borrowRepository;
    @Mock private InspectionLogRepository inspectionRepository;
    @Mock private PartnerRepository partnerRepository;
    @Mock private UserRepository userRepository;
    @Mock private ContainerService containerService;
    @Mock private DepositService depositService;
    @Mock private ApplicationEventPublisher eventPublisher;

    private final Clock clock = Clock.fixed(Instant.parse("2026-12-05T06:00:00Z"), ZoneOffset.UTC);
    private final UserPrincipal admin = new UserPrincipal(5L, "admin@test.local", "ADMIN");
    private InspectionService service;

    @BeforeEach
    void setUp() {
        service = new InspectionServiceImpl(borrowRepository, inspectionRepository, partnerRepository,
                userRepository, containerService, depositService, eventPublisher, clock);
    }

    @Test
    void inspect_pass_movesContainerAndPublishesEventWithFullRefund() {
        BigDecimal deposit = new BigDecimal("50.00");
        Container container = new Container();
        container.setId(20L);
        container.setStatus(ContainerStatus.RETURNED);
        User buyer = new User();
        buyer.setId(7L);
        User inspector = new User();
        inspector.setId(admin.id());
        BorrowTransaction borrow = new BorrowTransaction();
        borrow.setId(10L);
        borrow.setBuyer(buyer);
        borrow.setContainer(container);
        borrow.setStatus(BorrowStatus.RETURNED);
        borrow.setDepositAmount(deposit);
        when(borrowRepository.findById(10L)).thenReturn(Optional.of(borrow));
        when(depositService.calculateDamageFee(deposit, ConditionStatus.PASS)).thenReturn(Money.ZERO);
        when(userRepository.getReferenceById(admin.id())).thenReturn(inspector);
        when(containerService.applyInspection(20L, ConditionStatus.PASS)).thenAnswer(invocation -> {
            container.setStatus(ContainerStatus.CLEANING);
            return container;
        });
        when(inspectionRepository.save(any(InspectionLog.class))).thenAnswer(invocation -> {
            InspectionLog log = invocation.getArgument(0);
            log.setId(30L);
            return log;
        });

        InspectionResponse response = service.inspect(new InspectionRequest(10L, ConditionStatus.PASS, "Intact"), admin);

        verify(containerService).applyInspection(20L, ConditionStatus.PASS);
        var published = ArgumentCaptor.forClass(InspectionCompletedEvent.class);
        verify(eventPublisher).publishEvent(published.capture());
        assertThat(published.getValue()).isEqualTo(new InspectionCompletedEvent(
                10L, 7L, 20L, ConditionStatus.PASS, deposit, Money.ZERO, Money.ZERO, Money.ZERO, deposit));
        assertThat(response).isEqualTo(new InspectionResponse(
                30L, 10L, 20L, ConditionStatus.PASS, true, Money.ZERO, Money.ZERO, deposit,
                ContainerStatus.CLEANING, admin.id(), "Intact", LocalDateTime.now(clock)));
        assertThat(borrow.getStatus()).isEqualTo(BorrowStatus.RETURNED);
    }

    @Test
    void inspect_borrowNotReturned_throwsBusinessRuleException() {
        BorrowTransaction borrow = new BorrowTransaction();
        borrow.setId(10L);
        borrow.setStatus(BorrowStatus.ACTIVE);
        when(borrowRepository.findById(10L)).thenReturn(Optional.of(borrow));

        assertThatThrownBy(() -> service.inspect(new InspectionRequest(10L, ConditionStatus.PASS, null), admin))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Borrow #10 is ACTIVE; only RETURNED borrows can be inspected");
        verifyNoInteractions(eventPublisher, inspectionRepository, containerService);
    }
}
