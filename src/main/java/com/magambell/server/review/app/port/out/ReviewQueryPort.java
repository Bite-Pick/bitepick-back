package com.magambell.server.review.app.port.out;

import com.magambell.server.order.domain.entity.OrderGoods;
import com.magambell.server.review.app.port.in.request.ReviewListServiceRequest;
import com.magambell.server.review.app.port.in.request.ReviewRatingAllServiceRequest;
import com.magambell.server.review.app.port.in.request.ReviewReportListServiceRequest;
import com.magambell.server.review.app.port.in.request.ReviewStoreServiceRequest;
import com.magambell.server.review.app.port.out.response.OwnerReviewCountDTO;
import com.magambell.server.review.app.port.out.response.ReviewListDTO;
import com.magambell.server.review.app.port.out.response.ReviewRatingSummaryDTO;
import com.magambell.server.review.app.port.out.response.ReviewReportListDTO;
import com.magambell.server.review.app.port.out.response.ReviewStoreItemDTO;
import com.magambell.server.review.app.port.out.response.ReviewStoreSummaryDTO;
import com.magambell.server.review.domain.entity.Review;
import com.magambell.server.user.domain.entity.User;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.data.domain.Pageable;

public interface ReviewQueryPort {
    // 삭제된 리뷰를 포함해 주문 전체의 작성 이력을 확인한다.
    boolean existsReviewHistoryByOrderId(Long orderId);

    boolean existsOrderAndReview(OrderGoods orderGoods, User user);

    List<ReviewListDTO> getReviewList(ReviewListServiceRequest request, Pageable pageable);

    ReviewRatingSummaryDTO getReviewRatingAll(ReviewRatingAllServiceRequest request);

    List<ReviewListDTO> getReviewListByUser(User user, Pageable pageable);

    List<ReviewStoreItemDTO> getStoreReviewList(ReviewStoreServiceRequest request, Long storeId);

    ReviewStoreSummaryDTO getStoreReviewSummary(Long storeId);

    Review findByIdAndUserId(Long reviewId, Long userId);

    Review findById(Long reviewId);

    List<ReviewReportListDTO> getReviewReportList(ReviewReportListServiceRequest request, Pageable pageable);

    List<OwnerReviewCountDTO> getOwnerReviewCounts(LocalDateTime startAt, LocalDateTime endAt);

}
