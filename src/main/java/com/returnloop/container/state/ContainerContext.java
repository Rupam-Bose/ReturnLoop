package com.returnloop.container.state;

import com.returnloop.container.entity.Container;
import com.returnloop.container.entity.ContainerStatus;
import com.returnloop.inspection.entity.ConditionStatus;
import com.returnloop.partner.entity.Partner;

public class ContainerContext {

    private final Container container;

    public ContainerContext(Container container) {
        this.container = container;
    }

    public Container getContainer() {
        return container;
    }

    public void borrow() {
        state().borrow(this);
    }

    public void returnTo(Partner partner) {
        state().returnTo(this, partner);
    }

    public void inspect(ConditionStatus condition) {
        state().inspect(this, condition);
    }

    public void completeSanitization() {
        state().completeSanitization(this);
    }

    public void repair() {
        state().repair(this);
    }

    public void retire() {
        state().retire(this);
    }

    public void reportLost() {
        state().reportLost(this);
    }

    void transitionTo(ContainerStatus status) {
        container.setStatus(status);
    }

    private ContainerState state() {
        return ContainerStateRegistry.of(container.getStatus());
    }
}
