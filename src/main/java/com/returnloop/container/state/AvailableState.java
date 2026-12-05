package com.returnloop.container.state;

import com.returnloop.container.entity.ContainerStatus;

final class AvailableState extends AbstractContainerState {

    static final AvailableState INSTANCE = new AvailableState();

    private AvailableState() {
    }

    @Override
    public ContainerStatus status() {
        return ContainerStatus.AVAILABLE;
    }

    @Override
    public void borrow(ContainerContext context) {
        context.getContainer().setUsageCount(context.getContainer().getUsageCount() + 1);
        context.transitionTo(ContainerStatus.BORROWED);
    }

    @Override
    public void retire(ContainerContext context) {
        context.transitionTo(ContainerStatus.RETIRED);
    }
}
