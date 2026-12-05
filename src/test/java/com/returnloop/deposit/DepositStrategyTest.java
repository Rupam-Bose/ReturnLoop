package com.returnloop.deposit;

import static org.assertj.core.api.Assertions.assertThat;

import com.returnloop.catalog.entity.ContainerMaterial;
import com.returnloop.catalog.entity.ContainerType;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;

class DepositStrategyTest {

    @Test
    void standardStrategy_plastic_returnsBaseDeposit() {
        ContainerType type = new ContainerType();
        type.setMaterial(ContainerMaterial.PLASTIC);
        type.setBaseDeposit(new BigDecimal("50.00"));

        assertThat(new StandardDepositStrategy().calculate(DepositContext.forDeposit(type)))
                .isEqualByComparingTo("50.00");
    }

    @Test
    void selector_steel_usesTieredStrategyWithOnePointFiveMultiplier() {
        ContainerType type = new ContainerType();
        type.setMaterial(ContainerMaterial.STEEL);
        type.setBaseDeposit(new BigDecimal("100.00"));
        var selector = new DepositStrategySelector(new StandardDepositStrategy(), new TieredMaterialDepositStrategy());

        DepositCalculationStrategy strategy = selector.select(type);

        assertThat(strategy).isInstanceOf(TieredMaterialDepositStrategy.class);
        assertThat(strategy.calculate(DepositContext.forDeposit(type))).isEqualByComparingTo("150.00");
    }

    @Test
    void latePenalty_daysTimesFee_zeroWhenOnTime_cappedAtDeposit() {
        ContainerType type = new ContainerType();
        type.setDailyLateFee(new BigDecimal("10.00"));
        var strategy = new LatePenaltyDeductionStrategy();
        var deposit = new BigDecimal("50.00");
        var due = LocalDateTime.of(2026, 12, 5, 12, 0);

        assertThat(strategy.calculate(DepositContext.forPenalty(type, deposit, due, due.minusDays(1))))
                .isEqualByComparingTo("0.00");
        assertThat(strategy.calculate(DepositContext.forPenalty(type, deposit, due, due)))
                .isEqualByComparingTo("0.00");
        assertThat(strategy.calculate(DepositContext.forPenalty(type, deposit, due, due.plusDays(2).plusHours(1))))
                .isEqualByComparingTo("30.00");
        assertThat(strategy.calculate(DepositContext.forPenalty(type, deposit, due, due.plusDays(20))))
                .isEqualByComparingTo("50.00");
        assertThat(strategy.daysLate(due, due.plusDays(1))).isEqualTo(1);
        assertThat(strategy.daysLate(due, due.plusDays(1).plusMinutes(1))).isEqualTo(2);
    }
}
