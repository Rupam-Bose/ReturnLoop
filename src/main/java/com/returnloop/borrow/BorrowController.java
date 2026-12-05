package com.returnloop.borrow;

import com.returnloop.borrow.dto.BorrowResponse;
import com.returnloop.borrow.dto.IssueRequest;
import com.returnloop.borrow.dto.ReturnRequest;
import com.returnloop.borrow.entity.BorrowStatus;
import com.returnloop.security.UserPrincipal;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/borrows")
@Tag(name = "Borrows")
public class BorrowController {

    private final BorrowService borrowService;

    public BorrowController(BorrowService borrowService) {
        this.borrowService = borrowService;
    }

    @PostMapping("/issue")
    @PreAuthorize("hasRole('SELLER')")
    public ResponseEntity<BorrowResponse> issue(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody IssueRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(borrowService.issue(request, principal.id()));
    }

    @PostMapping("/return")
    @PreAuthorize("hasRole('SELLER')")
    public ResponseEntity<BorrowResponse> returnContainer(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody ReturnRequest request) {
        return ResponseEntity.ok(borrowService.returnContainer(request, principal.id()));
    }

    @GetMapping("/my-active")
    @PreAuthorize("hasRole('BUYER')")
    public ResponseEntity<List<BorrowResponse>> myActive(@AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(borrowService.myActive(principal.id()));
    }

    @GetMapping("/history")
    @PreAuthorize("hasAnyRole('ADMIN','SELLER')")
    public ResponseEntity<List<BorrowResponse>> history(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) BorrowStatus status) {
        return ResponseEntity.ok(borrowService.history(principal, status));
    }

    @GetMapping("/{id}")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<BorrowResponse> findById(
            @PathVariable Long id,
            @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(borrowService.findById(id, principal));
    }
}
