package com.returnloop.catalog;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.returnloop.catalog.entity.ContainerMaterial;
import com.returnloop.catalog.entity.ContainerType;
import com.returnloop.common.exception.BusinessRuleException;
import com.returnloop.container.ContainerRepository;
import java.math.BigDecimal;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ContainerTypeServiceTest {

    @Mock
    private ContainerTypeRepository containerTypeRepository;

    @Mock
    private ContainerRepository containerRepository;

    @InjectMocks
    private ContainerTypeService containerTypeService;

    @Test
    void delete_typeInUse_throwsBusinessRuleException() {
        ContainerType type = new ContainerType();
        type.setId(7L);
        type.setTypeName("Bowl 500ml");
        type.setMaterial(ContainerMaterial.PLASTIC);
        type.setBaseDeposit(new BigDecimal("50.00"));
        type.setDailyLateFee(new BigDecimal("5.00"));
        type.setMaxBorrowDays(3);

        when(containerTypeRepository.findById(7L)).thenReturn(Optional.of(type));
        when(containerRepository.existsByTypeId(7L)).thenReturn(true);

        assertThatThrownBy(() -> containerTypeService.delete(7L))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("Bowl 500ml")
                .hasMessageContaining("in use by containers");

        verify(containerTypeRepository, never()).delete(any(ContainerType.class));
    }
}
