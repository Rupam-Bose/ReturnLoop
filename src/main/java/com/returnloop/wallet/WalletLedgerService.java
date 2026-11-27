package com.returnloop.wallet;

import com.returnloop.borrow.entity.BorrowTransaction;
import com.returnloop.wallet.dto.LedgerEntryResponse;
import com.returnloop.wallet.dto.WalletBalanceResponse;
import com.returnloop.wallet.entity.WalletLedger;
import java.math.BigDecimal;
import java.util.List;

public interface WalletLedgerService {
    BigDecimal getBalance(Long userId);                                  // latest balanceAfter or 0.00
    WalletBalanceResponse getBalanceSummary(Long userId);                // balance + lockedInEscrow + "BDT"
    LedgerEntryResponse topUp(Long userId, BigDecimal amount);           // TOPUP row

    // Mutating methods lock the user row (UserRepository.findByIdForUpdate) and must run in the caller's transaction.
    WalletLedger lockEscrow(Long userId, BigDecimal amount, BorrowTransaction borrow);    // ESCROW_LOCK; 422 if balance < amount
    WalletLedger refund(Long userId, BigDecimal amount, BorrowTransaction borrow);        // REFUND (+)
    WalletLedger recordPenalty(Long userId, BigDecimal amount, BorrowTransaction borrow); // PENALTY (-), never below 0 -> 422
    List<LedgerEntryResponse> getTransactions(Long userId);              // newest first
}
