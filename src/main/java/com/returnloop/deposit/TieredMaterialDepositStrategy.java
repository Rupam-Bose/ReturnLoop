package com.returnloop.deposit;

import com.returnloop.catalog.entity.ContainerMaterial;
import com.returnloop.catalog.entity.ContainerType;
import com.returnloop.common.util.Money;
import java.math.BigDecimal;
import java.util.EnumMap;
import java.util.Map;
import org.springframework.stereotype.Component;

@Component
public class TieredMaterialDepositStrategy implements DepositCalculationStrategy {

    private static final EnumMap<ContainerMaterial, BigDecimal> MULTIPLIERS = new EnumMap<>(Map.of(
            ContainerMaterial.PLASTIC, new BigDecimal("1.00"),
            ContainerMaterial.SILICONE, new BigDecimal("1.20"),
            ContainerMaterial.GLASS, new BigDecimal("1.30"),
            ContainerMaterial.STEEL, new BigDecimal("1.50")));

    @Override
    public BigDecimal calculate(DepositContext context) {
        ContainerType type = context.containerType();
        return Money.of(type.getBaseDeposit().multiply(MULTIPLIERS.get(type.getMaterial())));
    }
}
