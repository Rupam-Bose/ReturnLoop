package com.returnloop.container;

import com.returnloop.container.dto.*;
import com.returnloop.container.entity.Container;
import com.returnloop.container.entity.ContainerStatus;
import com.returnloop.inspection.entity.ConditionStatus;
import com.returnloop.partner.entity.Partner;
import com.returnloop.security.UserPrincipal;
import java.util.List;
import java.util.UUID;

public interface ContainerService {
    // ---- CRUD used by ContainerController ----
    ContainerResponse create(ContainerCreateRequest request);          // 404 type/partner, 409 partner does not accept type
    List<ContainerResponse> findAll(ContainerStatus status, Long partnerId); // both filters optional (null = no filter)
    ContainerResponse findById(Long id);                               // 404
    ContainerResponse findByQrUuid(UUID qrUuid);                       // 404
    ContainerResponse update(Long id, ContainerUpdateRequest request); // 409 unless AVAILABLE
    ContainerResponse applyConditionAction(Long id, ConditionAction action, UserPrincipal actor); // SELLER only at own location
    void retire(Long id);                                              // via State Pattern; 409 if illegal
    byte[] qrImage(Long id);                                           // 300x300 PNG of qrCodeUuid

    // ---- Lifecycle contract used by BorrowServiceImpl (Rupam) and InspectionServiceImpl (Sami) ----
    // Must be called inside the caller's @Transactional method. Status changes go through ContainerContext.
    Container getEntityByQrUuid(UUID qrUuid);                                // 404 ResourceNotFoundException
    Container markBorrowed(Long containerId);                                // AVAILABLE -> BORROWED, usageCount++, else 409
    Container markReturned(Long containerId, Partner returnPartner);         // BORROWED -> RETURNED, currentPartner = returnPartner
    Container applyInspection(Long containerId, ConditionStatus condition);  // RETURNED -> CLEANING | DAMAGED | RETIRED
}
