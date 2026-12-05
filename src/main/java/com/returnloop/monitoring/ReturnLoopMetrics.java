package com.returnloop.monitoring;

import com.returnloop.borrow.BorrowTransactionRepository;
import com.returnloop.borrow.entity.BorrowStatus;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.binder.MeterBinder;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class ReturnLoopMetrics implements MeterBinder {

    private static final List<BorrowStatus> ESCROW_STATUSES = List.of(BorrowStatus.ACTIVE, BorrowStatus.RETURNED);

    private final BorrowTransactionRepository borrows;

    public ReturnLoopMetrics(BorrowTransactionRepository borrows) {
        this.borrows = borrows;
    }

    @Override
    public void bindTo(MeterRegistry registry) {
        Gauge.builder("returnloop.active.borrows", borrows, repository -> repository.countByStatus(BorrowStatus.ACTIVE))
                .description("Number of active borrows")
                .register(registry);
        Gauge.builder("returnloop.escrow.liability.bdt", borrows,
                        repository -> repository.sumDepositByStatusIn(ESCROW_STATUSES).doubleValue())
                .description("Deposits held in escrow for active and returned borrows in BDT")
                .register(registry);
    }
}
