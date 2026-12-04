package com.returnloop.deposit;

import com.returnloop.common.util.Money;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;
import org.springframework.stereotype.Component;

@Component
public class LatePenaltyDeductionStrategy implements DepositCalculationStrategy {

    private static final long MINUTES_PER_DAY = Duration.ofDays(1).toMinutes();

    @Override
    public BigDecimal calculate(DepositContext context) {
        long daysLate = daysLate(context.dueDate(), context.returnedAt());
        if (daysLate == 0) {
            return Money.ZERO;
        }
        BigDecimal penalty = context.containerType().getDailyLateFee().multiply(BigDecimal.valueOf(daysLate));
        return Money.min(Money.of(penalty), context.depositAmount());
    }

    public long daysLate(LocalDateTime due, LocalDateTime returned) {
        long lateMinutes = Duration.between(due, returned).toMinutes();
        return Math.max(0, Math.ceilDiv(lateMinutes, MINUTES_PER_DAY));
    }
}
