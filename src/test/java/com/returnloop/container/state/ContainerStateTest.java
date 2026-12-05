package com.returnloop.container.state;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.returnloop.common.exception.InvalidStateTransitionException;
import com.returnloop.container.entity.Container;
import com.returnloop.container.entity.ContainerStatus;
import com.returnloop.inspection.entity.ConditionStatus;
import com.returnloop.partner.entity.Partner;
import org.junit.jupiter.api.Test;

class ContainerStateTest {

    @Test
    void available_borrow_movesToBorrowedAndIncrementsUsage() {
        Container container = new Container();
        container.setStatus(ContainerStatus.AVAILABLE);
        container.setUsageCount(2);

        new ContainerContext(container).borrow();

        assertThat(container.getStatus()).isEqualTo(ContainerStatus.BORROWED);
        assertThat(container.getUsageCount()).isEqualTo(3);
    }

    @Test
    void borrowed_returnTo_movesToReturnedAndChangesLocation() {
        Container container = new Container();
        container.setStatus(ContainerStatus.BORROWED);
        container.setCurrentPartner(new Partner());
        Partner returnLocation = new Partner();

        new ContainerContext(container).returnTo(returnLocation);

        assertThat(container.getStatus()).isEqualTo(ContainerStatus.RETURNED);
        assertThat(container.getCurrentPartner()).isSameAs(returnLocation);
    }

    @Test
    void returned_inspectPass_movesToCleaning_thenSanitizeMakesAvailable() {
        Container container = new Container();
        container.setStatus(ContainerStatus.RETURNED);
        ContainerContext context = new ContainerContext(container);

        context.inspect(ConditionStatus.PASS);
        assertThat(container.getStatus()).isEqualTo(ContainerStatus.CLEANING);

        context.completeSanitization();
        assertThat(container.getStatus()).isEqualTo(ContainerStatus.AVAILABLE);
    }

    @Test
    void damaged_borrow_throwsInvalidStateTransitionException() {
        Container container = new Container();
        container.setId(42L);
        container.setStatus(ContainerStatus.DAMAGED);
        ContainerContext context = new ContainerContext(container);

        assertThatThrownBy(context::borrow)
                .isInstanceOf(InvalidStateTransitionException.class)
                .hasMessage("Container #42 in DAMAGED state cannot be borrowed");
        assertThat(container.getStatus()).isEqualTo(ContainerStatus.DAMAGED);
        assertThat(container.getUsageCount()).isZero();
    }
}
