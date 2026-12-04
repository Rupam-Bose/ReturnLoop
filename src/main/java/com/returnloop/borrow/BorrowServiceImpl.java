package com.returnloop.borrow;

import com.returnloop.borrow.dto.BorrowResponse;
import com.returnloop.borrow.dto.IssueRequest;
import com.returnloop.borrow.dto.ReturnRequest;
import com.returnloop.borrow.entity.BorrowStatus;
import com.returnloop.borrow.entity.BorrowTransaction;
import com.returnloop.catalog.entity.ContainerType;
import com.returnloop.common.exception.BusinessRuleException;
import com.returnloop.common.exception.ResourceNotFoundException;
import com.returnloop.common.util.Money;
import com.returnloop.container.ContainerService;
import com.returnloop.container.entity.Container;
import com.returnloop.deposit.DepositService;
import com.returnloop.event.ContainerReturnedEvent;
import com.returnloop.partner.PartnerRepository;
import com.returnloop.partner.entity.Partner;
import com.returnloop.security.UserPrincipal;
import com.returnloop.user.UserRepository;
import com.returnloop.user.entity.RoleName;
import com.returnloop.user.entity.User;
import com.returnloop.wallet.WalletLedgerService;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class BorrowServiceImpl implements BorrowService {

    private final BorrowTransactionRepository borrowTransactionRepository;
    private final PartnerRepository partnerRepository;
    private final UserRepository userRepository;
    private final ContainerService containerService;
    private final DepositService depositService;
    private final WalletLedgerService walletLedgerService;
    private final ApplicationEventPublisher publisher;
    private final Clock clock;

    public BorrowServiceImpl(
            BorrowTransactionRepository borrowTransactionRepository,
            PartnerRepository partnerRepository,
            UserRepository userRepository,
            ContainerService containerService,
            DepositService depositService,
            WalletLedgerService walletLedgerService,
            ApplicationEventPublisher publisher,
            Clock clock) {
        this.borrowTransactionRepository = borrowTransactionRepository;
        this.partnerRepository = partnerRepository;
        this.userRepository = userRepository;
        this.containerService = containerService;
        this.depositService = depositService;
        this.walletLedgerService = walletLedgerService;
        this.publisher = publisher;
        this.clock = clock;
    }

    @Override
    public BorrowResponse issue(IssueRequest request, Long sellerUserId) {
        Partner partner = requireActivePartner(sellerUserId);

        String normalizedEmail = request.buyerEmail().trim().toLowerCase(Locale.ROOT);
        User buyer = userRepository
                .findByEmail(normalizedEmail)
                .orElseThrow(() -> new ResourceNotFoundException("Buyer not found: " + normalizedEmail));
        if (buyer.getRole() == null || buyer.getRole().getName() != RoleName.ROLE_BUYER) {
            throw new BusinessRuleException(normalizedEmail + " is not a buyer account");
        }

        Container container = containerService.getEntityByQrUuid(request.containerQrUuid());
        Partner stockPartner = container.getCurrentPartner();
        if (stockPartner == null || !Objects.equals(stockPartner.getId(), partner.getId())) {
            String otherName = stockPartner != null ? stockPartner.getBusinessName() : "unassigned";
            throw new BusinessRuleException(
                    "Container #" + container.getId() + " is stocked at " + otherName + ", not at your location");
        }

        containerService.markBorrowed(container.getId());

        BigDecimal deposit = Money.of(depositService.calculateDeposit(container.getType()));
        LocalDateTime now = LocalDateTime.now(clock);

        BorrowTransaction borrow = new BorrowTransaction();
        borrow.setBuyer(buyer);
        borrow.setContainer(container);
        borrow.setIssuedByPartner(partner);
        borrow.setDepositAmount(deposit);
        borrow.setBorrowedAt(now);
        borrow.setDueDate(now.plusDays(container.getType().getMaxBorrowDays()));
        borrow.setStatus(BorrowStatus.ACTIVE);

        BorrowTransaction saved = borrowTransactionRepository.save(borrow);
        walletLedgerService.lockEscrow(buyer.getId(), deposit, saved);
        return toResponse(saved);
    }

    @Override
    public BorrowResponse returnContainer(ReturnRequest request, Long sellerUserId) {
        Partner returnPartner = requireActivePartner(sellerUserId);
        Container container = containerService.getEntityByQrUuid(request.containerQrUuid());

        BorrowTransaction borrow = borrowTransactionRepository
                .findByContainerIdAndStatus(container.getId(), BorrowStatus.ACTIVE)
                .orElseThrow(() -> new BusinessRuleException(
                        "Container #" + container.getId() + " has no active borrow"));

        ContainerType type = container.getType();
        boolean acceptsType = returnPartner.getSupportedTypes().contains(type)
                || returnPartner.getSupportedTypes().stream()
                        .anyMatch(t -> t.getId() != null && Objects.equals(t.getId(), type.getId()));
        if (!acceptsType) {
            throw new BusinessRuleException(
                    returnPartner.getBusinessName() + " does not accept " + type.getTypeName());
        }

        LocalDateTime now = LocalDateTime.now(clock);
        BigDecimal penalty = Money.of(depositService.calculateLatePenalty(
                borrow.getDepositAmount(), type, borrow.getDueDate(), now));
        long daysLate = 0L;
        if (penalty.compareTo(BigDecimal.ZERO) > 0 && now.isAfter(borrow.getDueDate())) {
            long minutesLate = Duration.between(borrow.getDueDate(), now).toMinutes();
            daysLate = Math.max(1L, (minutesLate + 1439L) / 1440L);
        }

        containerService.markReturned(container.getId(), returnPartner);

        borrow.setReturnedToPartner(returnPartner);
        borrow.setReturnedAt(now);
        borrow.setPenaltyAmount(penalty);
        borrow.setStatus(BorrowStatus.RETURNED);

        BorrowTransaction saved = borrowTransactionRepository.save(borrow);

        boolean crossLocation = !Objects.equals(borrow.getIssuedByPartner().getId(), returnPartner.getId());
        publisher.publishEvent(new ContainerReturnedEvent(
                saved.getId(),
                borrow.getBuyer().getId(),
                container.getId(),
                borrow.getIssuedByPartner().getId(),
                returnPartner.getId(),
                crossLocation,
                daysLate,
                penalty));

        return toResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public List<BorrowResponse> myActive(Long buyerUserId) {
        return borrowTransactionRepository
                .findByBuyerIdAndStatusInOrderByBorrowedAtDesc(
                        buyerUserId, List.of(BorrowStatus.ACTIVE, BorrowStatus.RETURNED))
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<BorrowResponse> history(UserPrincipal actor, BorrowStatus status) {
        List<BorrowTransaction> transactions;
        if (actor.isAdmin()) {
            transactions = borrowTransactionRepository.findAllByOrderByBorrowedAtDesc();
        } else if (actor.isSeller()) {
            Partner partner = partnerRepository
                    .findByUserId(actor.id())
                    .orElseThrow(() -> new BusinessRuleException("Seller has no partner profile"));
            transactions = borrowTransactionRepository
                    .findByIssuedByPartnerIdOrReturnedToPartnerIdOrderByBorrowedAtDesc(
                            partner.getId(), partner.getId());
        } else {
            throw new AccessDeniedException("Only ADMIN or SELLER can view borrow history");
        }

        return transactions.stream()
                .filter(b -> status == null || b.getStatus() == status)
                .map(this::toResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public BorrowResponse findById(Long id, UserPrincipal actor) {
        BorrowTransaction borrow = borrowTransactionRepository
                .findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Borrow transaction not found: " + id));

        if (!isAuthorized(borrow, actor)) {
            throw new AccessDeniedException("You do not have permission to view borrow #" + id);
        }
        return toResponse(borrow);
    }

    private Partner requireActivePartner(Long sellerUserId) {
        Partner partner = partnerRepository
                .findByUserId(sellerUserId)
                .orElseThrow(() -> new BusinessRuleException("Seller has no partner profile"));
        if (!partner.isActive()) {
            throw new BusinessRuleException("Partner is not active");
        }
        return partner;
    }

    private boolean isAuthorized(BorrowTransaction borrow, UserPrincipal actor) {
        if (actor.isAdmin()) {
            return true;
        }
        if (Objects.equals(borrow.getBuyer().getId(), actor.id())) {
            return true;
        }
        if (actor.isSeller()) {
            return partnerRepository
                    .findByUserId(actor.id())
                    .map(p -> Objects.equals(borrow.getIssuedByPartner().getId(), p.getId())
                            || (borrow.getReturnedToPartner() != null
                                    && Objects.equals(borrow.getReturnedToPartner().getId(), p.getId())))
                    .orElse(false);
        }
        return false;
    }

    private BorrowResponse toResponse(BorrowTransaction b) {
        Partner returnedTo = b.getReturnedToPartner();
        return new BorrowResponse(
                b.getId(),
                b.getContainer().getId(),
                b.getContainer().getQrCodeUuid(),
                b.getContainer().getType().getTypeName(),
                b.getBuyer().getId(),
                b.getBuyer().getEmail(),
                b.getIssuedByPartner().getId(),
                b.getIssuedByPartner().getBusinessName(),
                returnedTo != null ? returnedTo.getId() : null,
                returnedTo != null ? returnedTo.getBusinessName() : null,
                b.getDepositAmount(),
                b.getPenaltyAmount(),
                b.getDamageFee(),
                b.getRefundAmount(),
                b.getBorrowedAt(),
                b.getDueDate(),
                b.getReturnedAt(),
                b.getCompletedAt(),
                b.getStatus());
    }
}
