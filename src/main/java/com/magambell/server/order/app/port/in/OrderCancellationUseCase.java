package com.magambell.server.order.app.port.in;

import com.magambell.server.order.app.port.in.request.RejectOrderServiceRequest;
import com.magambell.server.order.domain.enums.RejectReason;

public interface OrderCancellationUseCase {
    /** 재확인 배치용 내부 진입점. 저장된 취소 요청 사유가 있으면 그 사유를 유지한다. */
    void reconcileCancellation(String merchantUid, RejectReason rejectReason);

    void cancelByCustomer(Long orderId, Long userId);

    void rejectByOwner(RejectOrderServiceRequest request);

    void rejectBySystem(Long orderId);
}
