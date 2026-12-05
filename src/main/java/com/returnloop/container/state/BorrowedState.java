package com.returnloop.container.state;

import com.returnloop.container.entity.ContainerStatus;
import com.returnloop.partner.entity.Partner;

final class BorrowedState extends AbstractContainerState {

    static final BorrowedState INSTANCE = new BorrowedState();

    private BorrowedState() {
    }

    @Override
    public ContainerStatus status() {
        return ContainerStatus.BORROWED;
    }

    @Override
    public void returnTo(ContainerContext context, Partner partner) {
        context.getContainer().setCurrentPartner(partner);
        context.transitionTo(ContainerStatus.RETURNED);
    }

    @Override
    public void reportLost(ContainerContext context) {
        context.transitionTo(ContainerStatus.RETIRED);
    }
}
