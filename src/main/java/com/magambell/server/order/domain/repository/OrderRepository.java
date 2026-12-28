package com.magambell.server.order.domain.repository;

import com.magambell.server.order.app.port.out.response.CompletedOrderDTO;
import com.magambell.server.order.domain.entity.Order;
import com.magambell.server.user.domain.entity.User;
import java.util.List;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface OrderRepository extends JpaRepository<Order, Long>, OrderRepositoryCustom {
    List<Order> user(User user);

    @Query("select new com.magambell.server.order.app.port.out.response.CompletedOrderDTO(o.id, p.merchantUid) "
            + "from Payment p join p.order o where o.user.id = :customerId and o.completedAt is not null "
            + "order by o.completedAt, o.id")
    List<CompletedOrderDTO> findCompletedOrders(@Param("customerId") Long customerId, Limit limit);
}
