package com.magambell.server.stock.adapter.out.persistence;

import com.magambell.server.common.annotation.Adapter;
import com.magambell.server.common.enums.ErrorCode;
import com.magambell.server.common.exception.NotFoundException;
import com.magambell.server.stock.app.port.out.StockQueryPort;
import com.magambell.server.stock.domain.entity.Stock;
import com.magambell.server.stock.domain.repository.StockRepository;
import lombok.RequiredArgsConstructor;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;

@RequiredArgsConstructor
@Adapter
public class StockQueryAdapter implements StockQueryPort {

    private final StockRepository stockRepository;
    private final EntityManager entityManager;

    @Override
    public Stock findByGoodsIdWithLock(final Long goodsId) {
        entityManager.flush();
        Stock stock = stockRepository.findByGoodsIdWithLock(goodsId)
                .orElseThrow(() -> new NotFoundException(ErrorCode.STOCK_NOT_FOUND));
        entityManager.refresh(stock, LockModeType.PESSIMISTIC_WRITE);
        return stock;
    }
}
