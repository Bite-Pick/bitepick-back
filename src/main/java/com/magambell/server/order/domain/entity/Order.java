package com.magambell.server.order.domain.entity;

import com.magambell.server.common.BaseTimeEntity;
import com.magambell.server.common.enums.ErrorCode;
import com.magambell.server.common.exception.InvalidRequestException;
import com.magambell.server.coupon.domain.entity.MemberCoupon;
import com.magambell.server.coupon.domain.enums.MemberCouponStatus;
import com.magambell.server.coupon.domain.value.CouponDiscountResult;
import com.magambell.server.order.app.port.in.dto.CreateOrderDTO;
import com.magambell.server.order.domain.enums.OrderStatus;
import com.magambell.server.order.domain.enums.PickupNotificationStatus;
import com.magambell.server.order.domain.enums.RejectReason;
import com.magambell.server.order.domain.enums.ReviewReminderStatus;
import com.magambell.server.payment.domain.entity.Payment;
import com.magambell.server.payment.domain.enums.PaymentCompletionType;
import com.magambell.server.user.domain.entity.User;
import io.hypersistence.utils.hibernate.id.Tsid;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.ColumnDefault;

@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(name = "orders", indexes = @Index(name = "idx_order_member_coupon", columnList = "member_coupon_id"))
@Entity
public class Order extends BaseTimeEntity {

    @Column(name = "order_id")
    @Tsid
    @Id
    private Long id;

    @Enumerated(EnumType.STRING)
    private OrderStatus orderStatus;
    private Integer totalPrice;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "member_coupon_id", foreignKey = @ForeignKey(name = "fk_order_member_coupon"))
    private MemberCoupon memberCoupon;

    @Column(nullable = false)
    @ColumnDefault("0")
    private int couponDiscountAmount;

    // 기존 주문은 null을 유지한다. 조회 시 기존 totalPrice를 사용한다.
    private Integer paymentAmount;

    @Column(nullable = false)
    @ColumnDefault("0")
    private int platformDiscountAmount;

    @Column(nullable = false)
    @ColumnDefault("0")
    private int storeDiscountAmount;
    private LocalDateTime pickupTime;
    // UTC 기준 픽업 완료 시각. 기존 완료 주문은 null을 유지한다.
    @Column(name = "completed_at")
    private LocalDateTime completedAt;
    @Enumerated(EnumType.STRING)
    @Column(name = "review_reminder_status", nullable = false, length = 20)
    private ReviewReminderStatus reviewReminderStatus = ReviewReminderStatus.NOT_PROCESSED;
    @Enumerated(EnumType.STRING)
    private PickupNotificationStatus pickupNotificationStatus;
    @Enumerated(EnumType.STRING)
    private RejectReason rejectReason;
    private String memo;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL)
    private List<OrderGoods> orderGoodsList = new ArrayList<>();

    @OneToOne(mappedBy = "order", cascade = CascadeType.ALL)
    private Payment payment;

    @Builder(access = AccessLevel.PRIVATE)
    private Order(final OrderStatus orderStatus, final Integer totalPrice, final LocalDateTime pickupTime,
                  final PickupNotificationStatus pickupNotificationStatus,
                  final String memo) {
        this.orderStatus = orderStatus;
        this.totalPrice = totalPrice;
        this.paymentAmount = totalPrice;
        this.pickupTime = pickupTime;
        this.pickupNotificationStatus = pickupNotificationStatus;
        this.memo = memo;
    }

    public static Order create(final CreateOrderDTO dto, final OrderStatus orderStatus) {
        Order order = Order.builder()
                .orderStatus(orderStatus)
                .totalPrice(dto.totalPrice())
                .pickupTime(dto.pickupTime())
                .pickupNotificationStatus(PickupNotificationStatus.NOT_SENT)
                .memo(dto.memo())
                .build();

        OrderGoods orderGoods = dto.toOrderGoods();

        order.addUser(dto.user());
        order.addOrderGoods(orderGoods);
        orderGoods.addGoods(dto.goods());

        return order;
    }

    public void addUser(final User user) {
        this.user = user;
        user.addOrder(this);
    }

    public void addOrderGoods(final OrderGoods orderGoods) {
        this.orderGoodsList.add(orderGoods);
        orderGoods.addOrder(this);
    }

    public void addPayment(final Payment payment) {
        this.payment = payment;
    }

    public Integer getPaymentAmount() {
        return paymentAmount == null ? totalPrice : paymentAmount;
    }

    public void validateCouponReservation() {
        if (id == null || id <= 0 || user == null || user.getId() == null || totalPrice == null || totalPrice < 0
                || orderStatus != OrderStatus.PENDING || memberCoupon != null || payment != null) {
            throw new InvalidRequestException(ErrorCode.INVALID_COUPON_RESERVATION);
        }
    }

    /** 예약과 같은 트랜잭션에서 발급 당시 정책으로 확정한 금액을 한 번만 연결한다. */
    public void applyReservedCoupon(MemberCoupon coupon, CouponDiscountResult amounts) {
        validateCouponReservation();
        if (coupon == null || coupon.getId() == null || amounts == null
                || !Objects.equals(coupon.getUser().getId(), user.getId())
                || coupon.getStatus() != MemberCouponStatus.RESERVED || !Objects.equals(coupon.getReservedOrderId(), id)
                || amounts.orderAmount() != totalPrice || amounts.discountAmount() <= 0 || amounts.paymentAmount() <= 0) {
            throw new InvalidRequestException(ErrorCode.INVALID_COUPON_RESERVATION);
        }
        memberCoupon = coupon;
        couponDiscountAmount = amounts.discountAmount();
        paymentAmount = amounts.paymentAmount();
        platformDiscountAmount = amounts.platformDiscountAmount();
        storeDiscountAmount = amounts.storeDiscountAmount();
    }

    public void paid() {
        this.orderStatus = OrderStatus.PAID;
    }

    public void accepted() {
        this.orderStatus = OrderStatus.ACCEPTED;
    }

    public void rejected(final RejectReason rejectReason) {
        this.orderStatus = OrderStatus.REJECTED;
        this.rejectReason = rejectReason;
        this.payment.cancel(PaymentCompletionType.REDIRECT);
    }

    public void completed(final LocalDateTime completedAt) {
        this.orderStatus = OrderStatus.COMPLETED;
        this.completedAt = completedAt;
    }

    public void cancelled(final PaymentCompletionType paymentCompletionType) {
        this.orderStatus = OrderStatus.CANCELED;
        this.payment.cancel(paymentCompletionType);
    }

    public void failed() {
        this.orderStatus = OrderStatus.FAILED;
    }

    public boolean isOwner(final User user) {
        return this.getOrderGoodsList().get(0)
                .getGoods()
                .getStore()
                .getUser()
                .equals(user);
    }

    public Set<User> getOrderStoreOwner() {
        return orderGoodsList.stream()
                .map(orderGoods -> orderGoods.getGoods().getStore().getUser())
                .collect(Collectors.toSet());
    }

    public void markPickupNotificationSent() {
        this.pickupNotificationStatus = PickupNotificationStatus.SENT;
    }
}
