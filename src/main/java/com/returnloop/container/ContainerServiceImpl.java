package com.returnloop.container;

import com.returnloop.catalog.ContainerTypeRepository;
import com.returnloop.catalog.entity.ContainerType;
import com.returnloop.common.exception.BusinessRuleException;
import com.returnloop.common.exception.ResourceNotFoundException;
import com.returnloop.container.dto.ContainerCreateRequest;
import com.returnloop.container.dto.ContainerResponse;
import com.returnloop.container.dto.ContainerUpdateRequest;
import com.returnloop.container.entity.Container;
import com.returnloop.container.entity.ContainerStatus;
import com.returnloop.container.state.ContainerContext;
import com.returnloop.inspection.entity.ConditionStatus;
import com.returnloop.partner.PartnerRepository;
import com.returnloop.partner.entity.Partner;
import com.returnloop.security.UserPrincipal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class ContainerServiceImpl implements ContainerService {

    private final ContainerRepository containerRepository;
    private final ContainerTypeRepository typeRepository;
    private final PartnerRepository partnerRepository;
    private final QrCodeService qrCodeService;
    private final Clock clock;

    public ContainerServiceImpl(
            ContainerRepository containerRepository, ContainerTypeRepository typeRepository,
            PartnerRepository partnerRepository, QrCodeService qrCodeService, Clock clock) {
        this.containerRepository = containerRepository;
        this.typeRepository = typeRepository;
        this.partnerRepository = partnerRepository;
        this.qrCodeService = qrCodeService;
        this.clock = clock;
    }

    @Override
    public ContainerResponse create(ContainerCreateRequest request) {
        ContainerType type = findType(request.typeId());
        Partner partner = requireAcceptingPartner(request.partnerId(), type);
        Container container = new Container();
        container.setType(type);
        container.setCurrentPartner(partner);
        container.setQrCodeUuid(UUID.randomUUID());
        container.setCreatedAt(LocalDateTime.now(clock));
        return toResponse(containerRepository.save(container));
    }

    @Override
    @Transactional(readOnly = true)
    public List<ContainerResponse> findAll(ContainerStatus status, Long partnerId) {
        List<Container> containers;
        if (partnerId != null) {
            containers = containerRepository.findByCurrentPartnerId(partnerId);
        } else if (status != null) {
            containers = containerRepository.findByStatus(status);
        } else {
            containers = containerRepository.findAll();
        }

        return containers.stream()
                .filter(container -> status == null || container.getStatus() == status)
                .map(this::toResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public ContainerResponse findById(Long id) {
        return toResponse(findContainer(id));
    }

    @Override
    @Transactional(readOnly = true)
    public ContainerResponse findByQrUuid(UUID qrUuid) {
        return toResponse(getEntityByQrUuid(qrUuid));
    }

    @Override
    public ContainerResponse update(Long id, ContainerUpdateRequest request) {
        Container container = findContainer(id);
        if (container.getStatus() != ContainerStatus.AVAILABLE) {
            throw new BusinessRuleException("Container #" + id + " can only be updated while AVAILABLE");
        }
        ContainerType type = findType(request.typeId());
        Partner partner = requireAcceptingPartner(request.partnerId(), type);
        container.setType(type);
        container.setCurrentPartner(partner);
        return toResponse(containerRepository.save(container));
    }

    @Override
    public ContainerResponse applyConditionAction(Long id, ConditionAction action, UserPrincipal actor) {
        Container container = findContainer(id);
        if (actor.isSeller()) {
            requireSellerLocation(actor, container);
        }

        ContainerContext context = new ContainerContext(container);
        switch (action) {
            case COMPLETE_CLEANING -> context.completeSanitization();
            case REPAIR -> context.repair();
            case RETIRE -> context.retire();
        }
        return toResponse(containerRepository.save(container));
    }

    @Override
    public void retire(Long id) {
        Container container = findContainer(id);
        new ContainerContext(container).retire();
        containerRepository.save(container);
    }

    @Override
    @Transactional(readOnly = true)
    public byte[] qrImage(Long id) {
        return qrCodeService.generatePng(findContainer(id).getQrCodeUuid().toString(), 300);
    }

    @Override
    @Transactional(readOnly = true)
    public Container getEntityByQrUuid(UUID qrUuid) {
        return containerRepository.findByQrCodeUuid(qrUuid)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Container with QR " + qrUuid + " is not registered in the network"));
    }

    @Override
    public Container markBorrowed(Long containerId) {
        Container container = findContainer(containerId);
        new ContainerContext(container).borrow();
        return containerRepository.save(container);
    }

    @Override
    public Container markReturned(Long containerId, Partner returnPartner) {
        Container container = findContainer(containerId);
        new ContainerContext(container).returnTo(returnPartner);
        return containerRepository.save(container);
    }

    @Override
    public Container applyInspection(Long containerId, ConditionStatus condition) {
        Container container = findContainer(containerId);
        new ContainerContext(container).inspect(condition);
        return containerRepository.save(container);
    }

    private Container findContainer(Long id) {
        return containerRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Container #" + id + " not found"));
    }

    private ContainerType findType(Long id) {
        return typeRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Container type #" + id + " not found"));
    }

    private Partner requireAcceptingPartner(Long id, ContainerType type) {
        Partner partner = partnerRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Partner #" + id + " not found"));
        if (!partner.isActive() || !partner.getSupportedTypes().contains(type)) {
            throw new BusinessRuleException(
                    "Partner " + id + " does not accept container type " + type.getId());
        }
        return partner;
    }

    private void requireSellerLocation(UserPrincipal actor, Container container) {
        Partner location = container.getCurrentPartner();
        boolean ownsLocation = location != null && partnerRepository.findByUserId(actor.id())
                .filter(partner -> partner.getId().equals(location.getId()))
                .isPresent();
        if (!ownsLocation) {
            throw new AccessDeniedException("Seller can only manage containers at their own location");
        }
    }

    private ContainerResponse toResponse(Container container) {
        ContainerType type = container.getType();
        Partner location = container.getCurrentPartner();
        return new ContainerResponse(
                container.getId(), container.getQrCodeUuid(), type.getId(), type.getTypeName(), type.getMaterial(),
                location == null ? null : location.getId(),
                location == null ? null : location.getBusinessName(),
                container.getStatus(), container.getUsageCount(), container.getCreatedAt());
    }
}
