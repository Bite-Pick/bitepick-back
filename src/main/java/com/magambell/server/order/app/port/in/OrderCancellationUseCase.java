package com.magambell.server.order.app.port.in;

import com.magambell.server.order.app.port.in.request.RejectOrderServiceRequest;

public interface OrderCancellationUseCase {
    void cancelByCustomer(Long orderId, Long userId);

    void rejectByOwner(RejectOrderServiceRequest request);

    void rejectBySystem(Long orderId);
}
