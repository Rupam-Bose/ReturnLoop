package com.returnloop.container.state;

import com.returnloop.common.exception.InvalidStateTransitionException;
import com.returnloop.inspection.entity.ConditionStatus;
import com.returnloop.partner.entity.Partner;

abstract class AbstractContainerState implements ContainerState {

    @Override
    public void borrow(ContainerContext context) {
        throw invalidTransition(context, "borrowed");
    }

    @Override
    public void returnTo(ContainerContext context, Partner partner) {
        throw invalidTransition(context, "returned");
    }

    @Override
    public void inspect(ContainerContext context, ConditionStatus condition) {
        throw invalidTransition(context, "inspected");
    }

    @Override
    public void completeSanitization(ContainerContext context) {
        throw invalidTransition(context, "sanitized");
    }

    @Override
    public void repair(ContainerContext context) {
        throw invalidTransition(context, "repaired");
    }

    @Override
    public void retire(ContainerContext context) {
        throw invalidTransition(context, "retired");
    }

    @Override
    public void reportLost(ContainerContext context) {
        throw invalidTransition(context, "reported lost");
    }

    private InvalidStateTransitionException invalidTransition(ContainerContext context, String verb) {
        return new InvalidStateTransitionException(
                "Container #" + context.getContainer().getId() + " in " + status()
                        + " state cannot be " + verb);
    }
}
