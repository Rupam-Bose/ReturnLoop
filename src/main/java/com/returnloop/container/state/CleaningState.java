package com.returnloop.container.state;

import com.returnloop.container.entity.ContainerStatus;

final class CleaningState extends AbstractContainerState {

    static final CleaningState INSTANCE = new CleaningState();

    private CleaningState() {
    }

    @Override
    public ContainerStatus status() {
        return ContainerStatus.CLEANING;
    }

    @Override
    public void completeSanitization(ContainerContext context) {
        context.transitionTo(ContainerStatus.AVAILABLE);
    }
}
