package com.returnloop.wallet;

import com.returnloop.security.UserPrincipal;
import com.returnloop.wallet.dto.LedgerEntryResponse;
import com.returnloop.wallet.dto.TopUpRequest;
import com.returnloop.wallet.dto.WalletBalanceResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/wallets")
@Tag(name = "Wallet")
public class WalletController {

    private final WalletLedgerService walletLedgerService;

    public WalletController(WalletLedgerService walletLedgerService) {
        this.walletLedgerService = walletLedgerService;
    }

    @GetMapping("/balance")
    @PreAuthorize("hasRole('BUYER')")
    public ResponseEntity<WalletBalanceResponse> getBalance(@AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(walletLedgerService.getBalanceSummary(principal.id()));
    }

    @PostMapping("/top-up")
    @PreAuthorize("hasRole('BUYER')")
    public ResponseEntity<LedgerEntryResponse> topUp(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody TopUpRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(walletLedgerService.topUp(principal.id(), request.amount()));
    }

    @GetMapping("/transactions")
    @PreAuthorize("hasAnyRole('BUYER','ADMIN')")
    public ResponseEntity<List<LedgerEntryResponse>> getTransactions(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) Long userId) {
        Long targetUserId;
        if (principal.isAdmin()) {
            if (userId == null) {
                throw new IllegalArgumentException("userId is required for ADMIN");
            }
            targetUserId = userId;
        } else {
            targetUserId = principal.id();
        }
        return ResponseEntity.ok(walletLedgerService.getTransactions(targetUserId));
    }
}

