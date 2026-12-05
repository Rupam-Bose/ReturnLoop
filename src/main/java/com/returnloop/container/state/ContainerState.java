package com.returnloop.container.state;

import com.returnloop.container.entity.ContainerStatus;
import com.returnloop.inspection.entity.ConditionStatus;
import com.returnloop.partner.entity.Partner;

public interface ContainerState {

    ContainerStatus status();

    void borrow(ContainerContext context);

    void returnTo(ContainerContext context, Partner partner);

    void inspect(ContainerContext context, ConditionStatus condition);

    void completeSanitization(ContainerContext context);

    void repair(ContainerContext context);

    void retire(ContainerContext context);

    void reportLost(ContainerContext context);
}
