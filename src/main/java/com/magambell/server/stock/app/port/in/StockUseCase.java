package com.magambell.server.stock.app.port.in;

import com.magambell.server.payment.domain.entity.Payment;
import com.magambell.server.order.domain.entity.Order;

public interface StockUseCase {
    boolean canFulfill(Order order);

    void decreaseForPayment(Payment payment);

    void restoreStockIfNecessary(Payment payment);
}
