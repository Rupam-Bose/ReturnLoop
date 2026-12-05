package com.returnloop.deposit;

import com.returnloop.common.util.Money;
import java.math.BigDecimal;
import org.springframework.stereotype.Component;

@Component
public class StandardDepositStrategy implements DepositCalculationStrategy {

    @Override
    public BigDecimal calculate(DepositContext context) {
        return Money.of(context.containerType().getBaseDeposit());
    }
}
