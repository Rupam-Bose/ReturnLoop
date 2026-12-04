package com.returnloop.catalog;

import com.returnloop.catalog.dto.ContainerTypeRequest;
import com.returnloop.catalog.dto.ContainerTypeResponse;
import com.returnloop.catalog.entity.ContainerType;
import com.returnloop.common.exception.BusinessRuleException;
import com.returnloop.common.exception.DuplicateResourceException;
import com.returnloop.common.exception.ResourceNotFoundException;
import com.returnloop.common.util.Money;
import com.returnloop.container.ContainerRepository;
import java.util.List;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class ContainerTypeService {

    private final ContainerTypeRepository containerTypeRepository;
    private final ContainerRepository containerRepository;

    public ContainerTypeService(ContainerTypeRepository containerTypeRepository,
                                ContainerRepository containerRepository) {
        this.containerTypeRepository = containerTypeRepository;
        this.containerRepository = containerRepository;
    }

    public ContainerTypeResponse create(ContainerTypeRequest request) {
        String name = request.typeName().trim();
        if (containerTypeRepository.existsByTypeNameIgnoreCase(name)) {
            throw new DuplicateResourceException("Container type already exists: " + name);
        }
        ContainerType type = new ContainerType();
        apply(type, request, name);
        return toResponse(containerTypeRepository.save(type));
    }

    @Transactional(readOnly = true)
    public List<ContainerTypeResponse> findAll() {
        return containerTypeRepository.findAll(Sort.by("typeName")).stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public ContainerTypeResponse findById(Long id) {
        return toResponse(getEntity(id));
    }

    public ContainerTypeResponse update(Long id, ContainerTypeRequest request) {
        ContainerType type = getEntity(id);
        String name = request.typeName().trim();
        boolean renamed = !type.getTypeName().equalsIgnoreCase(name);
        if (renamed && containerTypeRepository.existsByTypeNameIgnoreCase(name)) {
            throw new DuplicateResourceException("Container type already exists: " + name);
        }
        apply(type, request, name);
        return toResponse(containerTypeRepository.save(type));
    }

    public void delete(Long id) {
        ContainerType type = getEntity(id);
        if (containerRepository.existsByTypeId(id)) {
            throw new BusinessRuleException(
                    "Container type " + type.getTypeName() + " is in use by containers");
        }
        containerTypeRepository.delete(type);
    }

    private ContainerType getEntity(Long id) {
        return containerTypeRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Container type not found: " + id));
    }

    private void apply(ContainerType type, ContainerTypeRequest request, String name) {
        type.setTypeName(name);
        type.setMaterial(request.material());
        type.setBaseDeposit(Money.of(request.baseDeposit()));
        type.setDailyLateFee(Money.of(request.dailyLateFee()));
        type.setMaxBorrowDays(request.maxBorrowDays());
    }

    private ContainerTypeResponse toResponse(ContainerType type) {
        return new ContainerTypeResponse(
                type.getId(),
                type.getTypeName(),
                type.getMaterial(),
                type.getBaseDeposit(),
                type.getDailyLateFee(),
                type.getMaxBorrowDays());
    }
}
