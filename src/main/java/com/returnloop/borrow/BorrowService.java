package com.returnloop.borrow;

import com.returnloop.borrow.dto.*;
import com.returnloop.borrow.entity.BorrowStatus;
import com.returnloop.security.UserPrincipal;
import java.util.List;

public interface BorrowService {
    BorrowResponse issue(IssueRequest request, Long sellerUserId);
    BorrowResponse returnContainer(ReturnRequest request, Long sellerUserId);
    List<BorrowResponse> myActive(Long buyerUserId);                       // ACTIVE + RETURNED
    List<BorrowResponse> history(UserPrincipal actor, BorrowStatus status); // ADMIN all, SELLER own partner
    BorrowResponse findById(Long id, UserPrincipal actor);                  // 403 if not involved and not ADMIN
}
