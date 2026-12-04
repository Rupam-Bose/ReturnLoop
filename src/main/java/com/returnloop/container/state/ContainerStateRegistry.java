package com.returnloop.container.state;

import com.returnloop.container.entity.ContainerStatus;
import java.util.EnumMap;
import java.util.Map;

public final class ContainerStateRegistry {

    private static final EnumMap<ContainerStatus, ContainerState> STATES = new EnumMap<>(Map.of(
            ContainerStatus.AVAILABLE, AvailableState.INSTANCE,
            ContainerStatus.BORROWED, BorrowedState.INSTANCE,
            ContainerStatus.RETURNED, ReturnedState.INSTANCE,
            ContainerStatus.CLEANING, CleaningState.INSTANCE,
            ContainerStatus.DAMAGED, DamagedState.INSTANCE,
            ContainerStatus.RETIRED, RetiredState.INSTANCE));

    private ContainerStateRegistry() {
    }

    public static ContainerState of(ContainerStatus status) {
        return STATES.get(status);
    }
}
