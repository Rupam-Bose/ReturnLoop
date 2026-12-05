package com.returnloop.container.state;

import com.returnloop.container.entity.ContainerStatus;

final class RetiredState extends AbstractContainerState {

    static final RetiredState INSTANCE = new RetiredState();

    private RetiredState() {
    }

    @Override
    public ContainerStatus status() {
        return ContainerStatus.RETIRED;
    }
}
