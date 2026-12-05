package com.returnloop.partner;

import com.returnloop.catalog.ContainerTypeRepository;
import com.returnloop.catalog.dto.ContainerTypeSummary;
import com.returnloop.catalog.entity.ContainerType;
import com.returnloop.common.exception.DuplicateResourceException;
import com.returnloop.common.exception.ResourceNotFoundException;
import com.returnloop.partner.dto.PartnerRequest;
import com.returnloop.partner.dto.PartnerResponse;
import com.returnloop.partner.dto.PartnerUpdateRequest;
import com.returnloop.partner.entity.Partner;
import com.returnloop.security.UserPrincipal;
import com.returnloop.user.UserRepository;
import com.returnloop.user.entity.RoleName;
import com.returnloop.user.entity.User;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class PartnerService {

    private final PartnerRepository partnerRepository;
    private final UserRepository userRepository;
    private final ContainerTypeRepository containerTypeRepository;
    private final Clock clock;

    public PartnerService(PartnerRepository partnerRepository,
                          UserRepository userRepository,
                          ContainerTypeRepository containerTypeRepository,
                          Clock clock) {
        this.partnerRepository = partnerRepository;
        this.userRepository = userRepository;
        this.containerTypeRepository = containerTypeRepository;
        this.clock = clock;
    }

    public PartnerResponse create(PartnerRequest request) {
        User user = userRepository.findById(request.userId())
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + request.userId()));
        if (user.getRole().getName() != RoleName.ROLE_SELLER) {
            throw new IllegalArgumentException("User " + user.getId() + " is not a SELLER");
        }
        if (partnerRepository.existsByUserId(user.getId())) {
            throw new DuplicateResourceException("Partner already exists for user: " + user.getId());
        }

        Partner partner = new Partner();
        partner.setUser(user);
        partner.setBusinessName(request.businessName().trim());
        partner.setAddress(request.address().trim());
        partner.setContactNumber(request.contactNumber());
        partner.setActive(true);
        partner.setCreatedAt(LocalDateTime.now(clock));
        partner.setSupportedTypes(resolveTypes(request.supportedTypeIds()));
        return toResponse(partnerRepository.save(partner));
    }

    @Transactional(readOnly = true)
    public List<PartnerResponse> findAll() {
        return partnerRepository.findAll().stream()
                .sorted(Comparator.comparing(Partner::getId))
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public PartnerResponse findById(Long id) {
        return toResponse(getEntity(id));
    }

    public PartnerResponse update(Long id, PartnerUpdateRequest request, UserPrincipal actor) {
        Partner partner = getEntity(id);
        boolean isOwner = partner.getUser().getId().equals(actor.id());
        if (!actor.isAdmin() && !(actor.isSeller() && isOwner)) {
            throw new AccessDeniedException("You can only update your own partner profile");
        }

        partner.setBusinessName(request.businessName().trim());
        partner.setAddress(request.address().trim());
        partner.setContactNumber(request.contactNumber());
        partner.setSupportedTypes(resolveTypes(request.supportedTypeIds()));
        if (actor.isAdmin() && request.active() != null) {
            partner.setActive(request.active());
        }
        return toResponse(partnerRepository.save(partner));
    }

    public void deactivate(Long id) {
        Partner partner = getEntity(id);
        partner.setActive(false);
        partnerRepository.save(partner);
    }

    private Partner getEntity(Long id) {
        return partnerRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Partner not found: " + id));
    }

    private Set<ContainerType> resolveTypes(Set<Long> typeIds) {
        if (typeIds == null || typeIds.isEmpty()) {
            return new HashSet<>();
        }
        List<ContainerType> found = containerTypeRepository.findAllById(typeIds);
        if (found.size() != typeIds.size()) {
            Set<Long> missing = new HashSet<>(typeIds);
            found.forEach(t -> missing.remove(t.getId()));
            throw new ResourceNotFoundException("Container type(s) not found: " + missing);
        }
        return new HashSet<>(found);
    }

    private PartnerResponse toResponse(Partner partner) {
        List<ContainerTypeSummary> types = partner.getSupportedTypes().stream()
                .sorted(Comparator.comparing(ContainerType::getTypeName))
                .map(t -> new ContainerTypeSummary(t.getId(), t.getTypeName()))
                .toList();
        return new PartnerResponse(
                partner.getId(),
                partner.getUser().getId(),
                partner.getUser().getEmail(),
                partner.getBusinessName(),
                partner.getAddress(),
                partner.getContactNumber(),
                partner.isActive(),
                types);
    }
}
