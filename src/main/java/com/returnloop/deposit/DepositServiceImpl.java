package com.returnloop.deposit;

import com.returnloop.catalog.entity.ContainerType;
import com.returnloop.common.util.Money;
import com.returnloop.inspection.entity.ConditionStatus;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import org.springframework.stereotype.Service;

@Service
public class DepositServiceImpl implements DepositService {

    private static final BigDecimal DAMAGE_RATE = new BigDecimal("0.50");

    private final DepositStrategySelector selector;
    private final LatePenaltyDeductionStrategy latePenaltyStrategy;

    public DepositServiceImpl(DepositStrategySelector selector, LatePenaltyDeductionStrategy latePenaltyStrategy) {
        this.selector = selector;
        this.latePenaltyStrategy = latePenaltyStrategy;
    }

    @Override
    public BigDecimal calculateDeposit(ContainerType type) {
        return selector.select(type).calculate(DepositContext.forDeposit(type));
    }

    @Override
    public BigDecimal calculateLatePenalty(BigDecimal depositAmount, ContainerType type,
                                           LocalDateTime dueDate, LocalDateTime returnedAt) {
        return latePenaltyStrategy.calculate(DepositContext.forPenalty(type, depositAmount, dueDate, returnedAt));
    }

    @Override
    public BigDecimal calculateDamageFee(BigDecimal depositAmount, ConditionStatus condition) {
        return switch (condition) {
            case PASS -> Money.ZERO;
            case DAMAGED -> Money.of(depositAmount.multiply(DAMAGE_RATE));
            case SCRAP -> Money.of(depositAmount);
        };
    }
}
