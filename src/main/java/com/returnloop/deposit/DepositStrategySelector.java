package com.returnloop.deposit;

import com.returnloop.catalog.entity.ContainerMaterial;
import com.returnloop.catalog.entity.ContainerType;
import org.springframework.stereotype.Component;

@Component
public class DepositStrategySelector {

    private final StandardDepositStrategy standardStrategy;
    private final TieredMaterialDepositStrategy tieredStrategy;

    public DepositStrategySelector(StandardDepositStrategy standardStrategy,
                                   TieredMaterialDepositStrategy tieredStrategy) {
        this.standardStrategy = standardStrategy;
        this.tieredStrategy = tieredStrategy;
    }

    public DepositCalculationStrategy select(ContainerType type) {
        return type.getMaterial() == ContainerMaterial.PLASTIC ? standardStrategy : tieredStrategy;
    }
}
