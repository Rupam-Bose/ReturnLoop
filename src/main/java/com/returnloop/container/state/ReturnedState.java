package com.returnloop.container.state;

import com.returnloop.container.entity.ContainerStatus;
import com.returnloop.inspection.entity.ConditionStatus;

final class ReturnedState extends AbstractContainerState {

    static final ReturnedState INSTANCE = new ReturnedState();

    private ReturnedState() {
    }

    @Override
    public ContainerStatus status() {
        return ContainerStatus.RETURNED;
    }

    @Override
    public void inspect(ContainerContext context, ConditionStatus condition) {
        ContainerStatus nextStatus = switch (condition) {
            case PASS -> ContainerStatus.CLEANING;
            case DAMAGED -> ContainerStatus.DAMAGED;
            case SCRAP -> ContainerStatus.RETIRED;
        };
        context.transitionTo(nextStatus);
    }
}
