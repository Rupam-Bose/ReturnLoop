package com.returnloop.wallet;

import com.returnloop.borrow.BorrowTransactionRepository;
import com.returnloop.borrow.entity.BorrowStatus;
import com.returnloop.borrow.entity.BorrowTransaction;
import com.returnloop.common.exception.InsufficientWalletBalanceException;
import com.returnloop.common.exception.ResourceNotFoundException;
import com.returnloop.common.util.Money;
import com.returnloop.user.UserRepository;
import com.returnloop.user.entity.User;
import com.returnloop.wallet.dto.LedgerEntryResponse;
import com.returnloop.wallet.dto.WalletBalanceResponse;
import com.returnloop.wallet.entity.LedgerType;
import com.returnloop.wallet.entity.WalletLedger;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class WalletLedgerServiceImpl implements WalletLedgerService {

    private static final String CURRENCY = "BDT";

    private final WalletLedgerRepository walletLedgerRepository;
    private final UserRepository userRepository;
    private final BorrowTransactionRepository borrowTransactionRepository;
    private final Clock clock;

    public WalletLedgerServiceImpl(
            WalletLedgerRepository walletLedgerRepository,
            UserRepository userRepository,
            BorrowTransactionRepository borrowTransactionRepository,
            Clock clock) {
        this.walletLedgerRepository = walletLedgerRepository;
        this.userRepository = userRepository;
        this.borrowTransactionRepository = borrowTransactionRepository;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true)
    public BigDecimal getBalance(Long userId) {
        return walletLedgerRepository
                .findTopByUserIdOrderByIdDesc(userId)
                .map(WalletLedger::getBalanceAfter)
                .map(Money::of)
                .orElse(Money.ZERO);
    }

    @Override
    @Transactional(readOnly = true)
    public WalletBalanceResponse getBalanceSummary(Long userId) {
        BigDecimal balance = getBalance(userId);
        BigDecimal lockedInEscrow = Money.of(borrowTransactionRepository.sumDepositByBuyerAndStatusIn(
                userId, List.of(BorrowStatus.ACTIVE, BorrowStatus.RETURNED)));
        return new WalletBalanceResponse(userId, balance, lockedInEscrow, CURRENCY);
    }

    @Override
    public LedgerEntryResponse topUp(Long userId, BigDecimal amount) {
        WalletLedger entry = append(userId, LedgerType.TOPUP, amount, null, "Wallet top-up");
        return toResponse(entry);
    }

    @Override
    public WalletLedger lockEscrow(Long userId, BigDecimal amount, BorrowTransaction borrow) {
        return append(
                userId,
                LedgerType.ESCROW_LOCK,
                amount,
                borrow,
                "Deposit locked for borrow #" + borrow.getId());
    }

    @Override
    public WalletLedger refund(Long userId, BigDecimal amount, BorrowTransaction borrow) {
        return append(
                userId,
                LedgerType.REFUND,
                amount,
                borrow,
                "Deposit refunded for borrow #" + borrow.getId());
    }

    @Override
    public WalletLedger recordPenalty(Long userId, BigDecimal amount, BorrowTransaction borrow) {
        return append(
                userId,
                LedgerType.PENALTY,
                amount,
                borrow,
                "Late/damage deduction for borrow #" + borrow.getId());
    }

    @Override
    @Transactional(readOnly = true)
    public List<LedgerEntryResponse> getTransactions(Long userId) {
        return walletLedgerRepository.findByUserIdOrderByIdDesc(userId).stream()
                .map(this::toResponse)
                .toList();
    }

    private WalletLedger append(
            Long userId,
            LedgerType type,
            BigDecimal rawAmount,
            BorrowTransaction borrow,
            String description) {
        if (rawAmount == null || rawAmount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Amount must be greater than zero");
        }
        BigDecimal amount = Money.of(rawAmount);

        User user = userRepository
                .findByIdForUpdate(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + userId));

        BigDecimal current = getBalance(userId);
        BigDecimal newBalance;
        if (type == LedgerType.TOPUP || type == LedgerType.REFUND) {
            newBalance = Money.of(current.add(amount));
        } else {
            if (current.compareTo(amount) < 0) {
                throw new InsufficientWalletBalanceException(
                        "Wallet balance " + current + " BDT is insufficient for " + amount + " BDT");
            }
            newBalance = Money.of(current.subtract(amount));
        }

        WalletLedger ledger = new WalletLedger();
        ledger.setUser(user);
        ledger.setReferenceBorrow(borrow);
        ledger.setTransactionType(type);
        ledger.setAmount(amount);
        ledger.setBalanceAfter(newBalance);
        ledger.setDescription(description);
        ledger.setCreatedAt(LocalDateTime.now(clock));
        return walletLedgerRepository.save(ledger);
    }

    private LedgerEntryResponse toResponse(WalletLedger ledger) {
        Long borrowId = ledger.getReferenceBorrow() != null ? ledger.getReferenceBorrow().getId() : null;
        return new LedgerEntryResponse(
                ledger.getId(),
                ledger.getTransactionType(),
                ledger.getAmount(),
                ledger.getBalanceAfter(),
                borrowId,
                ledger.getDescription(),
                ledger.getCreatedAt());
    }
}

