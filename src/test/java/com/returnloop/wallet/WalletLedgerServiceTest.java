package com.returnloop.wallet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.returnloop.borrow.BorrowTransactionRepository;
import com.returnloop.borrow.entity.BorrowTransaction;
import com.returnloop.common.exception.InsufficientWalletBalanceException;
import com.returnloop.user.UserRepository;
import com.returnloop.user.entity.User;
import com.returnloop.wallet.dto.LedgerEntryResponse;
import com.returnloop.wallet.entity.LedgerType;
import com.returnloop.wallet.entity.WalletLedger;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class WalletLedgerServiceTest {

    @Mock
    private WalletLedgerRepository walletLedgerRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private BorrowTransactionRepository borrowTransactionRepository;

    private WalletLedgerServiceImpl walletLedgerService;

    private User buyer;

    @BeforeEach
    void setUp() {
        Clock fixedClock = Clock.fixed(Instant.parse("2026-12-03T06:00:00Z"), ZoneId.of("Asia/Dhaka"));
        walletLedgerService = new WalletLedgerServiceImpl(
                walletLedgerRepository, userRepository, borrowTransactionRepository, fixedClock);

        buyer = new User();
        buyer.setId(1L);
        buyer.setEmail("buyer@returnloop.demo");
    }

    @Test
    void topUp_increasesBalanceAndWritesTopupRow() {
        when(userRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(buyer));
        when(walletLedgerRepository.findTopByUserIdOrderByIdDesc(1L)).thenReturn(Optional.empty());
        when(walletLedgerRepository.save(any(WalletLedger.class))).thenAnswer(inv -> inv.getArgument(0));

        LedgerEntryResponse response = walletLedgerService.topUp(1L, new BigDecimal("200.00"));

        assertThat(response.type()).isEqualTo(LedgerType.TOPUP);
        assertThat(response.amount()).isEqualByComparingTo("200.00");
        assertThat(response.balanceAfter()).isEqualByComparingTo("200.00");
        assertThat(response.description()).isEqualTo("Wallet top-up");

        ArgumentCaptor<WalletLedger> captor = ArgumentCaptor.forClass(WalletLedger.class);
        verify(walletLedgerRepository).save(captor.capture());
        assertThat(captor.getValue().getTransactionType()).isEqualTo(LedgerType.TOPUP);
        assertThat(captor.getValue().getBalanceAfter()).isEqualByComparingTo("200.00");
    }

    @Test
    void lockEscrow_deductsDepositFromBalance() {
        WalletLedger latest = new WalletLedger();
        latest.setBalanceAfter(new BigDecimal("200.00"));

        BorrowTransaction borrow = new BorrowTransaction();
        borrow.setId(10L);

        when(userRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(buyer));
        when(walletLedgerRepository.findTopByUserIdOrderByIdDesc(1L)).thenReturn(Optional.of(latest));
        when(walletLedgerRepository.save(any(WalletLedger.class))).thenAnswer(inv -> inv.getArgument(0));

        WalletLedger saved = walletLedgerService.lockEscrow(1L, new BigDecimal("50.00"), borrow);

        assertThat(saved.getTransactionType()).isEqualTo(LedgerType.ESCROW_LOCK);
        assertThat(saved.getAmount()).isEqualByComparingTo("50.00");
        assertThat(saved.getBalanceAfter()).isEqualByComparingTo("150.00");
        assertThat(saved.getReferenceBorrow()).isSameAs(borrow);
    }

    @Test
    void lockEscrow_insufficientBalance_throwsInsufficientWalletBalanceException() {
        WalletLedger latest = new WalletLedger();
        latest.setBalanceAfter(new BigDecimal("20.00"));

        BorrowTransaction borrow = new BorrowTransaction();
        borrow.setId(11L);

        when(userRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(buyer));
        when(walletLedgerRepository.findTopByUserIdOrderByIdDesc(1L)).thenReturn(Optional.of(latest));

        assertThatThrownBy(() -> walletLedgerService.lockEscrow(1L, new BigDecimal("50.00"), borrow))
                .isInstanceOf(InsufficientWalletBalanceException.class);

        verify(walletLedgerRepository, never()).save(any());
    }

    @Test
    void refundThenPenalty_netEffectIsDepositMinusDeduction() {
        WalletLedger afterLock = new WalletLedger();
        afterLock.setBalanceAfter(new BigDecimal("450.00"));

        WalletLedger afterRefund = new WalletLedger();
        afterRefund.setBalanceAfter(new BigDecimal("500.00"));

        BorrowTransaction borrow = new BorrowTransaction();
        borrow.setId(12L);

        when(userRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(buyer));
        when(walletLedgerRepository.findTopByUserIdOrderByIdDesc(1L))
                .thenReturn(Optional.of(afterLock))
                .thenReturn(Optional.of(afterRefund));
        when(walletLedgerRepository.save(any(WalletLedger.class))).thenAnswer(inv -> inv.getArgument(0));

        walletLedgerService.refund(1L, new BigDecimal("50.00"), borrow);
        walletLedgerService.recordPenalty(1L, new BigDecimal("30.00"), borrow);

        ArgumentCaptor<WalletLedger> captor = ArgumentCaptor.forClass(WalletLedger.class);
        verify(walletLedgerRepository, times(2)).save(captor.capture());

        List<WalletLedger> savedRows = captor.getAllValues();
        assertThat(savedRows.get(0).getTransactionType()).isEqualTo(LedgerType.REFUND);
        assertThat(savedRows.get(0).getBalanceAfter()).isEqualByComparingTo("500.00");
        assertThat(savedRows.get(1).getTransactionType()).isEqualTo(LedgerType.PENALTY);
        assertThat(savedRows.get(1).getBalanceAfter()).isEqualByComparingTo("470.00");
    }
}
