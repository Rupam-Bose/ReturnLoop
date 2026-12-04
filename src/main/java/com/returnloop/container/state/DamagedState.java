package com.returnloop.container.state;

import com.returnloop.container.entity.ContainerStatus;

final class DamagedState extends AbstractContainerState {

    static final DamagedState INSTANCE = new DamagedState();

    private DamagedState() {
    }

    @Override
    public ContainerStatus status() {
        return ContainerStatus.DAMAGED;
    }

    @Override
    public void repair(ContainerContext context) {
        context.transitionTo(ContainerStatus.CLEANING);
    }

    @Override
    public void retire(ContainerContext context) {
        context.transitionTo(ContainerStatus.RETIRED);
    }
}
