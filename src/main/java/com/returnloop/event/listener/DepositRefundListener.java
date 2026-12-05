package com.returnloop.event.listener;

import com.returnloop.borrow.BorrowTransactionRepository;
import com.returnloop.borrow.entity.BorrowStatus;
import com.returnloop.borrow.entity.BorrowTransaction;
import com.returnloop.common.exception.ResourceNotFoundException;
import com.returnloop.common.util.Money;
import com.returnloop.event.InspectionCompletedEvent;
import com.returnloop.wallet.WalletLedgerService;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Component
public class DepositRefundListener {

    private final BorrowTransactionRepository borrowTransactionRepository;
    private final WalletLedgerService walletLedgerService;
    private final Clock clock;

    public DepositRefundListener(
            BorrowTransactionRepository borrowTransactionRepository,
            WalletLedgerService walletLedgerService,
            Clock clock) {
        this.borrowTransactionRepository = borrowTransactionRepository;
        this.walletLedgerService = walletLedgerService;
        this.clock = clock;
    }

    @EventListener
    public void onInspectionCompleted(InspectionCompletedEvent event) {
        BorrowTransaction borrow = borrowTransactionRepository
                .findById(event.borrowId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Borrow transaction not found: " + event.borrowId()));

        walletLedgerService.refund(event.buyerId(), event.depositAmount(), borrow);
        if (event.totalDeduction() != null && event.totalDeduction().compareTo(BigDecimal.ZERO) > 0) {
            walletLedgerService.recordPenalty(event.buyerId(), event.totalDeduction(), borrow);
        }

        borrow.setDamageFee(Money.of(event.damageFee()));
        borrow.setRefundAmount(Money.of(event.refundAmount()));
        borrow.setCompletedAt(LocalDateTime.now(clock));
        borrow.setStatus(BorrowStatus.COMPLETED);
        borrowTransactionRepository.save(borrow);
    }
}
