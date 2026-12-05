package com.returnloop.inspection;

import com.returnloop.inspection.dto.InspectionRequest;
import com.returnloop.inspection.dto.InspectionResponse;
import com.returnloop.security.UserPrincipal;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/inspections")
@Tag(name = "Inspections")
@PreAuthorize("hasAnyRole('SELLER', 'ADMIN')")
public class InspectionController {

    private final InspectionService inspectionService;

    public InspectionController(InspectionService inspectionService) {
        this.inspectionService = inspectionService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public InspectionResponse inspect(
            @Valid @RequestBody InspectionRequest request, @AuthenticationPrincipal UserPrincipal inspector) {
        return inspectionService.inspect(request, inspector);
    }

    @GetMapping("/borrow/{borrowId}")
    public InspectionResponse findByBorrowId(@PathVariable Long borrowId) {
        return inspectionService.findByBorrowId(borrowId);
    }
}
