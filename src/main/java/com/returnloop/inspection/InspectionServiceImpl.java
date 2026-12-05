package com.returnloop.inspection;

import com.returnloop.borrow.BorrowTransactionRepository;
import com.returnloop.borrow.entity.BorrowStatus;
import com.returnloop.borrow.entity.BorrowTransaction;
import com.returnloop.common.exception.BusinessRuleException;
import com.returnloop.common.exception.DuplicateResourceException;
import com.returnloop.common.exception.ResourceNotFoundException;
import com.returnloop.common.util.Money;
import com.returnloop.container.ContainerService;
import com.returnloop.container.entity.Container;
import com.returnloop.deposit.DepositService;
import com.returnloop.event.InspectionCompletedEvent;
import com.returnloop.inspection.dto.InspectionRequest;
import com.returnloop.inspection.dto.InspectionResponse;
import com.returnloop.inspection.entity.ConditionStatus;
import com.returnloop.inspection.entity.InspectionLog;
import com.returnloop.partner.PartnerRepository;
import com.returnloop.partner.entity.Partner;
import com.returnloop.security.UserPrincipal;
import com.returnloop.user.UserRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class InspectionServiceImpl implements InspectionService {

    private final BorrowTransactionRepository borrowRepository;
    private final InspectionLogRepository inspectionRepository;
    private final PartnerRepository partnerRepository;
    private final UserRepository userRepository;
    private final ContainerService containerService;
    private final DepositService depositService;
    private final ApplicationEventPublisher eventPublisher;
    private final Clock clock;

    public InspectionServiceImpl(
            BorrowTransactionRepository borrowRepository, InspectionLogRepository inspectionRepository,
            PartnerRepository partnerRepository, UserRepository userRepository, ContainerService containerService,
            DepositService depositService, ApplicationEventPublisher eventPublisher, Clock clock) {
        this.borrowRepository = borrowRepository;
        this.inspectionRepository = inspectionRepository;
        this.partnerRepository = partnerRepository;
        this.userRepository = userRepository;
        this.containerService = containerService;
        this.depositService = depositService;
        this.eventPublisher = eventPublisher;
        this.clock = clock;
    }

    @Override
    public InspectionResponse inspect(InspectionRequest request, UserPrincipal inspector) {
        Long borrowId = request.borrowId();
        BorrowTransaction borrow = borrowRepository.findById(borrowId)
                .orElseThrow(() -> new ResourceNotFoundException("Borrow #" + borrowId + " not found"));
        if (borrow.getStatus() != BorrowStatus.RETURNED) {
            throw new BusinessRuleException(
                    "Borrow #" + borrowId + " is " + borrow.getStatus() + "; only RETURNED borrows can be inspected");
        }
        if (inspectionRepository.existsByBorrowId(borrowId)) {
            throw new DuplicateResourceException("Borrow #" + borrowId + " has already been inspected");
        }
        if (inspector.isSeller()) {
            requireReturnLocation(borrow, inspector);
        }

        ConditionStatus condition = request.conditionStatus();
        BigDecimal deposit = borrow.getDepositAmount();
        BigDecimal latePenalty = borrow.getPenaltyAmount();
        BigDecimal damageFee = depositService.calculateDamageFee(deposit, condition);
        BigDecimal totalDeduction = Money.min(Money.of(latePenalty.add(damageFee)), deposit);
        BigDecimal refund = deposit.subtract(totalDeduction);

        Container container = containerService.applyInspection(borrow.getContainer().getId(), condition);
        InspectionLog log = new InspectionLog();
        log.setBorrow(borrow);
        log.setContainer(container);
        log.setInspector(userRepository.getReferenceById(inspector.id()));
        log.setConditionStatus(condition);
        log.setCleaningRequired(condition != ConditionStatus.SCRAP);
        log.setDamageFee(damageFee);
        log.setNotes(request.notes());
        log.setInspectedAt(LocalDateTime.now(clock));
        InspectionLog savedLog = inspectionRepository.save(log);

        eventPublisher.publishEvent(new InspectionCompletedEvent(
                borrowId, borrow.getBuyer().getId(), container.getId(), condition,
                deposit, latePenalty, damageFee, totalDeduction, refund));
        return toResponse(savedLog, refund);
    }

    @Override
    @Transactional(readOnly = true)
    public InspectionResponse findByBorrowId(Long borrowId) {
        InspectionLog log = inspectionRepository.findByBorrowId(borrowId)
                .orElseThrow(() -> new ResourceNotFoundException("Inspection for borrow #" + borrowId + " not found"));
        return toResponse(log, log.getBorrow().getRefundAmount());
    }

    private void requireReturnLocation(BorrowTransaction borrow, UserPrincipal inspector) {
        Partner returnLocation = borrow.getReturnedToPartner();
        boolean atReturnLocation = returnLocation != null && partnerRepository.findByUserId(inspector.id())
                .filter(partner -> partner.getId().equals(returnLocation.getId()))
                .isPresent();
        if (!atReturnLocation) {
            throw new AccessDeniedException("Seller can only inspect borrows returned to their own location");
        }
    }

    private InspectionResponse toResponse(InspectionLog log, BigDecimal refund) {
        return new InspectionResponse(
                log.getId(), log.getBorrow().getId(), log.getContainer().getId(), log.getConditionStatus(),
                log.isCleaningRequired(), log.getBorrow().getPenaltyAmount(), log.getDamageFee(), refund,
                log.getContainer().getStatus(), log.getInspector().getId(), log.getNotes(), log.getInspectedAt());
    }
}
