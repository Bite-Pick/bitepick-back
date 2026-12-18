package com.magambell.server.review.app.service;


import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.magambell.server.auth.domain.ProviderType;
import com.magambell.server.common.enums.ErrorCode;
import com.magambell.server.common.exception.DuplicateException;
import com.magambell.server.common.exception.InvalidRequestException;
import com.magambell.server.common.exception.NotFoundException;
import com.magambell.server.goods.adapter.in.web.GoodsImagesRegister;
import com.magambell.server.goods.app.port.in.dto.RegisterGoodsDTO;
import com.magambell.server.goods.domain.entity.Goods;
import com.magambell.server.goods.domain.repository.GoodsRepository;
import com.magambell.server.notification.app.port.in.NotificationUseCase;
import com.magambell.server.notification.app.port.in.request.NotifyReviewReplyRequest;
import com.magambell.server.order.app.port.in.dto.CreateOrderDTO;
import com.magambell.server.order.domain.entity.Order;
import com.magambell.server.order.domain.entity.OrderGoods;
import com.magambell.server.order.domain.repository.OrderGoodsRepository;
import com.magambell.server.order.domain.repository.OrderRepository;
import com.magambell.server.payment.domain.repository.PaymentRepository;
import com.magambell.server.review.app.port.in.dto.RegisterReviewDTO;
import com.magambell.server.review.app.port.in.request.DeleteReviewReplyServiceRequest;
import com.magambell.server.review.app.port.in.request.DeleteReviewServiceRequest;
import com.magambell.server.review.app.port.in.request.EditReviewReplyServiceRequest;
import com.magambell.server.review.app.port.in.request.RegisterReviewReplyServiceRequest;
import com.magambell.server.review.app.port.in.request.RegisterReviewServiceRequest;
import com.magambell.server.review.app.port.in.request.ReviewListServiceRequest;
import com.magambell.server.review.app.port.in.request.ReviewMyServiceRequest;
import com.magambell.server.review.app.port.in.request.ReviewRatingAllServiceRequest;
import com.magambell.server.review.app.port.in.request.ReportReviewServiceRequest;
import com.magambell.server.review.app.port.in.request.ReviewReportListServiceRequest;
import com.magambell.server.review.app.port.in.request.ReviewStoreServiceRequest;
import com.magambell.server.review.app.port.out.ReviewCommandPort;
import com.magambell.server.review.app.port.out.ReviewQueryPort;
import com.magambell.server.review.app.port.out.response.OwnerReviewCountDTO;
import com.magambell.server.review.app.port.out.response.ReviewListDTO;
import com.magambell.server.review.app.port.out.response.ReviewRatingSummaryDTO;
import com.magambell.server.review.app.port.out.response.ReviewReportListDTO;
import com.magambell.server.review.app.port.out.response.ReviewStoreItemDTO;
import com.magambell.server.review.adapter.out.persistence.ReviewStoreResponse;
import com.magambell.server.review.domain.entity.ReviewImage;
import com.magambell.server.review.domain.entity.ReviewReply;
import com.magambell.server.review.domain.enums.ReviewReplyStatus;
import com.magambell.server.review.domain.enums.ReviewStatus;
import com.magambell.server.review.domain.enums.ReviewStoreFilter;
import com.magambell.server.review.domain.entity.Review;
import com.magambell.server.review.domain.repository.ReviewImageRepository;
import com.magambell.server.review.domain.repository.ReviewReplyRepository;
import com.magambell.server.review.domain.repository.ReviewReportRepository;
import com.magambell.server.review.domain.repository.ReviewRepository;
import com.magambell.server.stock.domain.repository.StockHistoryRepository;
import com.magambell.server.stock.domain.repository.StockRepository;
import com.magambell.server.store.app.port.in.dto.RegisterStoreDTO;
import com.magambell.server.store.domain.enums.Approved;
import com.magambell.server.store.domain.enums.Bank;
import com.magambell.server.store.domain.entity.Store;
import com.magambell.server.store.domain.repository.StoreImageRepository;
import com.magambell.server.store.domain.repository.StoreRepository;
import com.magambell.server.user.app.port.in.dto.UserSocialAccountDTO;
import com.magambell.server.user.domain.enums.UserRole;
import com.magambell.server.user.domain.entity.User;
import com.magambell.server.user.domain.repository.UserRepository;
import com.magambell.server.user.domain.repository.UserSocialAccountRepository;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.transaction.TestTransaction;
import org.springframework.transaction.annotation.Transactional;

@ActiveProfiles("test")
@SpringBootTest
class ReviewServiceTest {

    @Autowired
    private UserRepository userRepository;
    @Autowired
    private UserSocialAccountRepository userSocialAccountRepository;
    @Autowired
    private StoreRepository storeRepository;
    @Autowired
    private StoreImageRepository storeImageRepository;
    @Autowired
    private GoodsRepository goodsRepository;
    @Autowired
    private StockHistoryRepository stockHistoryRepository;
    @Autowired
    private StockRepository stockRepository;
    @Autowired
    private ReviewRepository reviewRepository;
    @Autowired
    private ReviewReplyRepository reviewReplyRepository;
    @Autowired
    private ReviewReportRepository reviewReportRepository;
    @Autowired
    private ReviewImageRepository reviewImageRepository;
    @Autowired
    private ReviewService reviewService;
    @Autowired
    private ReviewCommandPort reviewCommandPort;
    @Autowired
    private ReviewQueryPort reviewQueryPort;
    @Autowired
    private OrderRepository orderRepository;
    @Autowired
    private OrderGoodsRepository orderGoodsRepository;
    @Autowired
    private PaymentRepository paymentRepository;
    @Autowired
    private JdbcTemplate jdbcTemplate;
    @MockBean
    private NotificationUseCase notificationUseCase;
    private User user;
    private User owner;
    private Goods goods;
    private Order order;
    private OrderGoods orderGoods;

    @BeforeEach
    void setUp() {
        // 사용자 생성
        UserSocialAccountDTO accountDTO = new UserSocialAccountDTO(
                "order@test.com", "주문자", "주문자닉", "01011112222",
                ProviderType.KAKAO,
                "socialId", UserRole.CUSTOMER
        );
        user = accountDTO.toUser();
        user.addUserSocialAccount(accountDTO.toUserSocialAccount());
        user = userRepository.save(user);

        UserSocialAccountDTO ownerAccountDTO = new UserSocialAccountDTO(
                "test@test.com", "사장님", "사장님닉네임", "01077771111",
                ProviderType.KAKAO,
                "123974",
                UserRole.OWNER
        );
        owner = ownerAccountDTO.toUser();
        owner.addUserSocialAccount(ownerAccountDTO.toUserSocialAccount());

        // 매장 생성
        RegisterStoreDTO registerStoreDTO = new RegisterStoreDTO(
                "테스트매장",
                "서울시",
                1.0, 2.0,
                "대표",
                "01099998888",
                "123123",
                Bank.KB국민,
                "9876543210",
                List.of(),
                Approved.APPROVED,
                owner,
                null,
                "주차장");
        Store store = registerStoreDTO.toEntity();

        // 상품 생성
        RegisterGoodsDTO registerGoodsDTO = new RegisterGoodsDTO(
                "상품명",
                LocalDateTime.now().minusHours(1),
                LocalDateTime.now().plusHours(2),
                10, 10000, 10, 9000,
                store,
                List.of(new GoodsImagesRegister(0, "test", "https://test.com/test.jpg", "상품명"))
        );
        goods = Goods.create(registerGoodsDTO);
        store.addGoods(goods);

        owner.addStore(store);
        userRepository.save(owner);
        CreateOrderDTO createOrderDTO = new CreateOrderDTO(user, goods, 1, 9000, LocalDateTime.now(), "test");
        Order createOrder = createOrderDTO.toOrder();
        createOrder.completed(LocalDateTime.now(java.time.ZoneOffset.UTC));
        order = orderRepository.save(createOrder);
        orderGoods = order.getOrderGoodsList().get(0);
    }

    @AfterEach
    void tearDown() {
        reviewImageRepository.deleteAllInBatch();
        reviewReplyRepository.deleteAllInBatch();
        reviewReportRepository.deleteAllInBatch();
        reviewRepository.deleteAllInBatch();
        stockHistoryRepository.deleteAllInBatch();
        stockRepository.deleteAllInBatch();
        orderGoodsRepository.deleteAllInBatch();
        paymentRepository.deleteAllInBatch();
        orderRepository.deleteAllInBatch();
        goodsRepository.deleteAllInBatch();
        storeRepository.deleteAllInBatch();
        userSocialAccountRepository.deleteAllInBatch();
        userRepository.deleteAllInBatch();
    }

    @DisplayName("리뷰를 등록한다.")
    @Test
    void registerReview() {
        // given
        RegisterReviewServiceRequest request = new RegisterReviewServiceRequest(
                orderGoods.getId(),
                2,
                "test",
                List.of()
        );

        // when
        reviewService.registerReview(request, user.getId());

        // then
        Review review = reviewRepository.findAll().get(0);
        assertThat(review).isNotNull();
        assertThat(review.getDescription()).isEqualTo("test");
    }

    @DisplayName("이미지 없이 리뷰를 등록한다.")
    @Test
    void registerReviewWithoutImages() {
        // given
        RegisterReviewServiceRequest request = new RegisterReviewServiceRequest(
                orderGoods.getId(),
                3,
                "이미지 없이 작성된 리뷰입니다.",
                null
        );

        // when
        reviewService.registerReview(request, user.getId());

        // then
        Review review = reviewRepository.findAll().get(0);
        assertThat(review).isNotNull();
        assertThat(review.getDescription()).isEqualTo("이미지 없이 작성된 리뷰입니다.");
        assertThat(review.getRating()).isEqualTo(3);
        // 이미지가 저장되지 않았는지 확인
        assertThat(reviewImageRepository.findAll()).isEmpty();
    }

    @DisplayName("리뷰 리스트를 출력한다.")
    @Test
    void getReviewList() {
        // given
        RegisterReviewDTO dto = new RegisterReviewDTO(
                orderGoods.getId(),
                2,
                "test",
                List.of(),
                user,
                orderGoods
        );
        reviewRepository.save(Review.create(dto));
        ReviewListServiceRequest request = new ReviewListServiceRequest(user.getId(), goods.getId(), false, 1, 10);

        // when
        List<ReviewListDTO> reviewList = reviewService.getReviewList(request);

        // then
        assertThat(reviewList).isNotNull();
        assertThat(reviewList.get(0).description()).isEqualTo("test");
        assertThat(reviewList.get(0).goodsId()).isEqualTo(goods.getId());
    }

    @DisplayName("리뷰를 리스트 평점별 조회")
    @Test
    void getReviewRatingAll() {
        // given
        List<Review> reviewList = IntStream.range(1, 4)
                .mapToObj(this::createReview)
                .toList();

        reviewRepository.saveAll(reviewList);

        List<Review> reviewList2 = IntStream.range(1, 3)
                .mapToObj(this::createReview)
                .toList();

        reviewRepository.saveAll(reviewList2);
        ReviewRatingAllServiceRequest request = new ReviewRatingAllServiceRequest(goods.getId(), false);

        // when
        ReviewRatingSummaryDTO reviewRatingAll = reviewService.getReviewRatingAll(request);

        // then
        assertThat(reviewRatingAll).isNotNull();
        assertThat(reviewRatingAll.averageRating()).isEqualTo(1.8);
        assertThat(reviewRatingAll.totalCount()).isEqualTo(5);
        assertThat(reviewRatingAll.rating2Count()).isEqualTo(2);
    }

    @DisplayName("내가 작성한 리뷰 목록")
    @Test
    void getReviewListByUser() {
        // given
        RegisterReviewDTO dto = new RegisterReviewDTO(
                order.getId(),
                2,
                "test",
                List.of(),
                user,
                orderGoods
        );
        reviewRepository.save(Review.create(dto));
        ReviewMyServiceRequest request = new ReviewMyServiceRequest(1, 10, user.getId());

        // when
        List<ReviewListDTO> reviewList = reviewService.getReviewListByUser(request);

        // then
        assertThat(reviewList).isNotNull();
        assertThat(reviewList.get(0).description()).isEqualTo("test");
        assertThat(reviewList.get(0).nickName()).isEqualTo(user.getNickName());
    }

    @DisplayName("내가 작성한 리뷰 삭제")
    @Test
    void deleteReview() {
        // given
        RegisterReviewDTO dto = new RegisterReviewDTO(
                order.getId(),
                2,
                "test",
                List.of(),
                user,
                orderGoods
        );
        Review review = reviewRepository.save(Review.create(dto));

        // when
        reviewService.deleteReview(new DeleteReviewServiceRequest(review.getId(), user.getId()));

        // then
        List<Review> reviewAll = reviewRepository.findAll();
        assertThat(reviewAll).hasSize(1);
        assertThat(reviewAll.get(0).getReviewStatus()).isEqualTo(ReviewStatus.DELETED);
    }

    @DisplayName("사장님이 본인 매장 리뷰에 답글을 작성한다.")
    @Transactional
    @Test
    void registerReviewReply() {
        // given
        Review review = saveReview();
        RegisterReviewReplyServiceRequest request = new RegisterReviewReplyServiceRequest(
                review.getId(),
                owner.getId(),
                "방문해 주셔서 감사합니다."
        );

        // when
        reviewService.registerReviewReply(request);

        // then
        ReviewReply reply = reviewReplyRepository.findAll().get(0);
        assertThat(reply.getReview().getId()).isEqualTo(review.getId());
        assertThat(reply.getContent()).isEqualTo("방문해 주셔서 감사합니다.");
        assertThat(reply.getReplyStatus()).isEqualTo(ReviewReplyStatus.ACTIVE);
        verifyNoInteractions(notificationUseCase);

        TestTransaction.flagForCommit();
        TestTransaction.end();

        verify(notificationUseCase).notifyReviewReply(argThat(notificationRequest ->
                notificationRequest.reviewAuthor().getId().equals(user.getId())
                        && notificationRequest.store().getId().equals(goods.getStore().getId())
        ));
    }

    @DisplayName("답글 트랜잭션이 롤백되면 고객 알림을 호출하지 않는다.")
    @Transactional
    @Test
    void registerReviewReplyDoesNotNotifyCustomerAfterRollback() {
        // given
        Review review = saveReview();
        RegisterReviewReplyServiceRequest request = new RegisterReviewReplyServiceRequest(
                review.getId(),
                owner.getId(),
                "방문해 주셔서 감사합니다."
        );

        // when
        reviewService.registerReviewReply(request);
        verifyNoInteractions(notificationUseCase);

        TestTransaction.flagForRollback();
        TestTransaction.end();

        // then
        verifyNoInteractions(notificationUseCase);
    }

    @DisplayName("삭제된 답글을 재등록하면 고객 알림을 다시 호출한다.")
    @Test
    void registerReviewReply_notifiesCustomerWhenReplyRestored() {
        // given
        Review review = saveReview();
        reviewService.registerReviewReply(new RegisterReviewReplyServiceRequest(
                review.getId(),
                owner.getId(),
                "첫 번째 답글"
        ));
        reviewService.deleteReviewReply(new DeleteReviewReplyServiceRequest(review.getId(), owner.getId()));

        // when
        reviewService.registerReviewReply(new RegisterReviewReplyServiceRequest(
                review.getId(),
                owner.getId(),
                "다시 작성한 답글"
        ));

        // then
        ReviewReply reply = reviewReplyRepository.findAll().get(0);
        assertThat(reply.getReplyStatus()).isEqualTo(ReviewReplyStatus.ACTIVE);
        assertThat(reply.getContent()).isEqualTo("다시 작성한 답글");
        verify(notificationUseCase, times(2)).notifyReviewReply(any(NotifyReviewReplyRequest.class));
    }

    @DisplayName("이미 ACTIVE 답글이 있으면 중복 답글 작성에 실패한다.")
    @Test
    void registerReviewReply_throwsWhenDuplicateActiveReply() {
        // given
        Review review = saveReview();
        reviewService.registerReviewReply(new RegisterReviewReplyServiceRequest(
                review.getId(),
                owner.getId(),
                "첫 번째 답글"
        ));

        // when & then
        assertThatThrownBy(() -> reviewService.registerReviewReply(new RegisterReviewReplyServiceRequest(
                review.getId(),
                owner.getId(),
                "두 번째 답글"
        ))).isInstanceOf(DuplicateException.class);
    }

    @DisplayName("리뷰 답글 review_id unique 제약 위반은 중복 답글 예외로 변환된다.")
    @Test
    void saveReviewReply_translatesReviewIdUniqueConstraintViolation() {
        // given
        Review review = saveReview();
        ReviewReply firstReply = ReviewReply.create("첫 번째 답글");
        firstReply.addReview(review);
        reviewReplyRepository.saveAndFlush(firstReply);

        ReviewReply duplicateReply = ReviewReply.create("두 번째 답글");
        duplicateReply.addReview(review);

        // when & then
        assertThatThrownBy(() -> reviewCommandPort.saveReviewReply(duplicateReply))
                .isInstanceOf(DuplicateException.class);
    }

    @DisplayName("답글 내용이 blank이면 작성에 실패한다.")
    @Test
    void registerReviewReply_throwsWhenContentBlank() {
        // given
        Review review = saveReview();

        // when & then
        assertThatThrownBy(() -> reviewService.registerReviewReply(new RegisterReviewReplyServiceRequest(
                review.getId(),
                owner.getId(),
                "   "
        )))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessage(ErrorCode.INVALID_REVIEW_REPLY_CONTENT.getMessage());
    }

    @DisplayName("답글 내용이 500자를 초과하면 작성에 실패한다.")
    @Test
    void registerReviewReply_throwsWhenContentTooLong() {
        // given
        Review review = saveReview();
        String content = "a".repeat(501);

        // when & then
        assertThatThrownBy(() -> reviewService.registerReviewReply(new RegisterReviewReplyServiceRequest(
                review.getId(),
                owner.getId(),
                content
        )))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessage(ErrorCode.INVALID_REVIEW_REPLY_CONTENT.getMessage());
    }

    @DisplayName("타 매장 사장님은 답글 작성에 실패한다.")
    @Test
    void registerReviewReply_throwsWhenNotStoreOwner() {
        // given
        Review review = saveReview();
        User otherOwner = saveOwner("other-owner@test.com", "other-owner-social-id");

        // when & then
        assertThatThrownBy(() -> reviewService.registerReviewReply(new RegisterReviewReplyServiceRequest(
                review.getId(),
                otherOwner.getId(),
                "타 매장 답글"
        ))).isInstanceOf(InvalidRequestException.class);
    }

    @DisplayName("사장님이 본인 매장 리뷰의 활성 답글을 수정한다.")
    @Test
    void editReviewReply() {
        // given
        Review review = saveReview();
        reviewService.registerReviewReply(new RegisterReviewReplyServiceRequest(
                review.getId(),
                owner.getId(),
                "수정 전 답글"
        ));
        ReviewReply savedReply = reviewReplyRepository.findAll().get(0);
        Long replyId = savedReply.getId();

        // when
        reviewService.editReviewReply(new EditReviewReplyServiceRequest(
                review.getId(),
                owner.getId(),
                "  수정된 답글  "
        ));

        // then
        List<ReviewReply> replies = reviewReplyRepository.findAll();
        assertThat(replies).hasSize(1);
        assertThat(replies.get(0).getId()).isEqualTo(replyId);
        assertThat(replies.get(0).getContent()).isEqualTo("수정된 답글");
        assertThat(replies.get(0).getReplyStatus()).isEqualTo(ReviewReplyStatus.ACTIVE);
    }

    @DisplayName("동일한 내용으로 답글을 수정해도 정상 처리한다.")
    @Test
    void editReviewReplyWithSameContent() {
        // given
        Review review = saveReview();
        reviewService.registerReviewReply(new RegisterReviewReplyServiceRequest(
                review.getId(),
                owner.getId(),
                "동일한 답글"
        ));

        // when
        reviewService.editReviewReply(new EditReviewReplyServiceRequest(
                review.getId(),
                owner.getId(),
                "동일한 답글"
        ));

        // then
        assertThat(reviewReplyRepository.findAll()).singleElement()
                .extracting(ReviewReply::getContent)
                .isEqualTo("동일한 답글");
    }

    @DisplayName("답글이 없는 리뷰의 답글 수정에 실패한다.")
    @Test
    void editReviewReplyThrowsWhenReplyDoesNotExist() {
        // given
        Review review = saveReview();

        // when & then
        assertThatThrownBy(() -> reviewService.editReviewReply(new EditReviewReplyServiceRequest(
                review.getId(),
                owner.getId(),
                "수정할 답글"
        )))
                .isInstanceOf(NotFoundException.class)
                .hasMessage(ErrorCode.REVIEW_REPLY_NOT_FOUND.getMessage());
    }

    @DisplayName("삭제된 답글 수정에 실패한다.")
    @Test
    void editReviewReplyThrowsWhenReplyIsDeleted() {
        // given
        Review review = saveReview();
        reviewService.registerReviewReply(new RegisterReviewReplyServiceRequest(
                review.getId(),
                owner.getId(),
                "삭제할 답글"
        ));
        reviewService.deleteReviewReply(new DeleteReviewReplyServiceRequest(review.getId(), owner.getId()));

        // when & then
        assertThatThrownBy(() -> reviewService.editReviewReply(new EditReviewReplyServiceRequest(
                review.getId(),
                owner.getId(),
                "수정할 답글"
        )))
                .isInstanceOf(NotFoundException.class)
                .hasMessage(ErrorCode.REVIEW_REPLY_NOT_FOUND.getMessage());
    }

    @DisplayName("타 매장 사장님은 답글 수정에 실패한다.")
    @Test
    void editReviewReplyThrowsWhenNotStoreOwner() {
        // given
        Review review = saveReview();
        reviewService.registerReviewReply(new RegisterReviewReplyServiceRequest(
                review.getId(),
                owner.getId(),
                "수정 전 답글"
        ));
        User otherOwner = saveOwner("edit-other-owner@test.com", "edit-other-owner-social-id");

        // when & then
        assertThatThrownBy(() -> reviewService.editReviewReply(new EditReviewReplyServiceRequest(
                review.getId(),
                otherOwner.getId(),
                "권한 없는 수정"
        )))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessage(ErrorCode.INVALID_STORE_OWNER.getMessage());
    }

    @DisplayName("고객은 답글 수정에 실패한다.")
    @Test
    void editReviewReplyThrowsWhenRequesterIsCustomer() {
        // given
        Review review = saveReview();
        reviewService.registerReviewReply(new RegisterReviewReplyServiceRequest(
                review.getId(),
                owner.getId(),
                "수정 전 답글"
        ));

        // when & then
        assertThatThrownBy(() -> reviewService.editReviewReply(new EditReviewReplyServiceRequest(
                review.getId(),
                user.getId(),
                "고객의 수정 요청"
        )))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessage(ErrorCode.INVALID_STORE_OWNER.getMessage());
    }

    @DisplayName("존재하지 않는 리뷰의 답글 수정에 실패한다.")
    @Test
    void editReviewReplyThrowsWhenReviewDoesNotExist() {
        // when & then
        assertThatThrownBy(() -> reviewService.editReviewReply(new EditReviewReplyServiceRequest(
                Long.MAX_VALUE,
                owner.getId(),
                "수정할 답글"
        )))
                .isInstanceOf(NotFoundException.class)
                .hasMessage(ErrorCode.REVIEW_NOT_FOUND.getMessage());
    }

    @DisplayName("삭제된 리뷰의 답글 수정에 실패한다.")
    @Test
    void editReviewReplyThrowsWhenReviewIsDeleted() {
        // given
        Review review = saveReview();
        reviewService.registerReviewReply(new RegisterReviewReplyServiceRequest(
                review.getId(),
                owner.getId(),
                "수정 전 답글"
        ));
        reviewService.deleteReview(new DeleteReviewServiceRequest(review.getId(), user.getId()));

        // when & then
        assertThatThrownBy(() -> reviewService.editReviewReply(new EditReviewReplyServiceRequest(
                review.getId(),
                owner.getId(),
                "수정할 답글"
        )))
                .isInstanceOf(NotFoundException.class)
                .hasMessage(ErrorCode.REVIEW_NOT_FOUND.getMessage());
    }

    @DisplayName("답글 수정 내용이 blank이면 실패한다.")
    @Test
    void editReviewReplyThrowsWhenContentBlank() {
        // given
        Review review = saveReview();
        reviewService.registerReviewReply(new RegisterReviewReplyServiceRequest(
                review.getId(),
                owner.getId(),
                "수정 전 답글"
        ));

        // when & then
        assertThatThrownBy(() -> reviewService.editReviewReply(new EditReviewReplyServiceRequest(
                review.getId(),
                owner.getId(),
                "   "
        )))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessage(ErrorCode.INVALID_REVIEW_REPLY_CONTENT.getMessage());
    }

    @DisplayName("답글 수정 내용이 500자를 초과하면 실패한다.")
    @Test
    void editReviewReplyThrowsWhenContentTooLong() {
        // given
        Review review = saveReview();
        reviewService.registerReviewReply(new RegisterReviewReplyServiceRequest(
                review.getId(),
                owner.getId(),
                "수정 전 답글"
        ));

        // when & then
        assertThatThrownBy(() -> reviewService.editReviewReply(new EditReviewReplyServiceRequest(
                review.getId(),
                owner.getId(),
                "a".repeat(501)
        )))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessage(ErrorCode.INVALID_REVIEW_REPLY_CONTENT.getMessage());
    }

    @DisplayName("답글 수정 내용은 500자까지 허용한다.")
    @Test
    void editReviewReplyAllowsContentWithMaxLength() {
        // given
        Review review = saveReview();
        reviewService.registerReviewReply(new RegisterReviewReplyServiceRequest(
                review.getId(),
                owner.getId(),
                "수정 전 답글"
        ));
        String content = "a".repeat(500);

        // when
        reviewService.editReviewReply(new EditReviewReplyServiceRequest(
                review.getId(),
                owner.getId(),
                content
        ));

        // then
        assertThat(reviewReplyRepository.findAll()).singleElement()
                .extracting(ReviewReply::getContent)
                .isEqualTo(content);
    }

    @DisplayName("사장님이 본인 매장 리뷰 답글을 삭제한다.")
    @Test
    void deleteReviewReply() {
        // given
        Review review = saveReview();
        reviewService.registerReviewReply(new RegisterReviewReplyServiceRequest(
                review.getId(),
                owner.getId(),
                "삭제할 답글"
        ));

        // when
        reviewService.deleteReviewReply(new DeleteReviewReplyServiceRequest(review.getId(), owner.getId()));

        // then
        ReviewReply reply = reviewReplyRepository.findAll().get(0);
        assertThat(reply.getReplyStatus()).isEqualTo(ReviewReplyStatus.DELETED);
    }

    @DisplayName("리뷰를 삭제하면 연결된 답글도 DELETED 상태로 변경된다.")
    @Test
    void deleteReview_deletesReviewReply() {
        // given
        Review review = saveReview();
        reviewService.registerReviewReply(new RegisterReviewReplyServiceRequest(
                review.getId(),
                owner.getId(),
                "리뷰 삭제 시 함께 삭제될 답글"
        ));

        // when
        reviewService.deleteReview(new DeleteReviewServiceRequest(review.getId(), user.getId()));

        // then
        ReviewReply reply = reviewReplyRepository.findAll().get(0);
        assertThat(reply.getReplyStatus()).isEqualTo(ReviewReplyStatus.DELETED);
    }

    @DisplayName("사장님이 본인 매장 리뷰 목록을 조회한다.")
    @Test
    void getStoreReviewList() {
        // given
        Review review = saveReviewWithOrderGoods(createCompletedOrderGoods(), 3, "사장님 목록 리뷰");
        review.addReviewImage(ReviewImage.create("review-image-1.jpg", 1));
        reviewRepository.saveAndFlush(review);

        ReviewStoreServiceRequest request = new ReviewStoreServiceRequest(
                owner.getId(),
                ReviewStoreFilter.ALL,
                null,
                20
        );

        // when
        ReviewStoreResponse response = reviewService.getStoreReviewList(request);

        // then
        assertThat(response.items()).hasSize(1);
        ReviewStoreItemDTO item = response.items().get(0);
        assertThat(item.reviewId()).isEqualTo(review.getId());
        assertThat(item.rating()).isEqualTo(3);
        assertThat(item.description()).isEqualTo("사장님 목록 리뷰");
        assertThat(item.productName()).isEqualTo(goods.getName());
        assertThat(item.nickName()).isEqualTo(user.getNickName());
        assertThat(item.orderedAt()).isNotNull();
        assertThat(item.imageUrls()).containsExactly("review-image-1.jpg");
        assertThat(response.hasNext()).isFalse();
        assertThat(response.nextCursor()).isNull();
    }

    @DisplayName("사장님 리뷰 목록에서 미답변 리뷰만 조회한다.")
    @Test
    void getStoreReviewListNoReplyFilter() {
        // given
        Review repliedReview = saveReviewWithOrderGoods(createCompletedOrderGoods(), 3, "답변 완료 리뷰");
        reviewService.registerReviewReply(new RegisterReviewReplyServiceRequest(
                repliedReview.getId(),
                owner.getId(),
                "답변입니다."
        ));
        Review noReplyReview = saveReviewWithOrderGoods(createCompletedOrderGoods(), 2, "미답변 리뷰");

        ReviewStoreServiceRequest request = new ReviewStoreServiceRequest(
                owner.getId(),
                ReviewStoreFilter.NO_REPLY,
                null,
                20
        );

        // when
        ReviewStoreResponse response = reviewService.getStoreReviewList(request);

        // then
        assertThat(response.items()).hasSize(1);
        assertThat(response.items().get(0).reviewId()).isEqualTo(noReplyReview.getId());
        assertThat(response.items().get(0).reply()).isNull();
    }

    @DisplayName("사장님 리뷰 목록은 cursor 기반으로 다음 페이지를 조회한다.")
    @Test
    void getStoreReviewListCursorPagination() {
        // given
        Review first = saveReviewWithOrderGoods(createCompletedOrderGoods(), 1, "첫 번째 리뷰");
        Review second = saveReviewWithOrderGoods(createCompletedOrderGoods(), 2, "두 번째 리뷰");
        Review third = saveReviewWithOrderGoods(createCompletedOrderGoods(), 3, "세 번째 리뷰");

        ReviewStoreServiceRequest firstPageRequest = new ReviewStoreServiceRequest(
                owner.getId(),
                ReviewStoreFilter.ALL,
                null,
                2
        );

        // when
        ReviewStoreResponse firstPage = reviewService.getStoreReviewList(firstPageRequest);
        ReviewStoreResponse secondPage = reviewService.getStoreReviewList(new ReviewStoreServiceRequest(
                owner.getId(),
                ReviewStoreFilter.ALL,
                firstPage.nextCursor(),
                2
        ));

        // then
        assertThat(firstPage.items()).extracting(ReviewStoreItemDTO::reviewId)
                .containsExactly(third.getId(), second.getId());
        assertThat(firstPage.hasNext()).isTrue();
        assertThat(firstPage.nextCursor()).isEqualTo(second.getId());

        assertThat(secondPage.items()).extracting(ReviewStoreItemDTO::reviewId)
                .containsExactly(first.getId());
        assertThat(secondPage.hasNext()).isFalse();
        assertThat(secondPage.nextCursor()).isNull();
    }

    @DisplayName("cursor가 양수가 아니면 매장 리뷰 조회에 실패한다.")
    @Test
    void getStoreReviewList_throwsWhenCursorNotPositive() {
        // when & then
        assertThatThrownBy(() -> reviewService.getStoreReviewList(
                new ReviewStoreServiceRequest(owner.getId(), ReviewStoreFilter.ALL, 0L, 20)))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessage(ErrorCode.INVALID_CURSOR.getMessage());

        assertThatThrownBy(() -> reviewService.getStoreReviewList(
                new ReviewStoreServiceRequest(owner.getId(), ReviewStoreFilter.ALL, -1L, 20)))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessage(ErrorCode.INVALID_CURSOR.getMessage());
    }

    @DisplayName("매장이 없는 사용자는 리뷰 조회에 실패한다.")
    @Test
    void getStoreReviewList_throwsWhenStoreNotFound() {
        // given
        User ownerWithoutStore = saveOwner("owner-without-store@test.com", "owner-without-store-social-id");

        // when & then
        assertThatThrownBy(() -> reviewService.getStoreReviewList(
                new ReviewStoreServiceRequest(ownerWithoutStore.getId(), ReviewStoreFilter.ALL, null, 20)))
                .isInstanceOf(NotFoundException.class)
                .hasMessage(ErrorCode.STORE_NOT_FOUND.getMessage());
    }

    @DisplayName("사장님 리뷰 목록 summary 값을 조회한다.")
    @Test
    void getStoreReviewListSummary() {
        // given
        saveReviewWithOrderGoods(createCompletedOrderGoods(), 1, "1점 리뷰");
        saveReviewWithOrderGoods(createCompletedOrderGoods(), 2, "2점 리뷰");
        Review review3 = saveReviewWithOrderGoods(createCompletedOrderGoods(), 3, "3점 리뷰");
        reviewService.registerReviewReply(new RegisterReviewReplyServiceRequest(
                review3.getId(),
                owner.getId(),
                "답변입니다."
        ));

        ReviewStoreServiceRequest request = new ReviewStoreServiceRequest(
                owner.getId(),
                ReviewStoreFilter.ALL,
                null,
                20
        );

        // when
        ReviewStoreResponse response = reviewService.getStoreReviewList(request);

        // then
        assertThat(response.summary().averageRating()).isEqualTo(2.0);
        assertThat(response.summary().totalCount()).isEqualTo(3);
        assertThat(response.summary().noReplyCount()).isEqualTo(2);
    }

    @DisplayName("고객 리뷰 조회 응답에 사장님 답글을 포함한다.")
    @Test
    void getReviewListContainsReply() {
        // given
        Review review = saveReviewWithOrderGoods(orderGoods, 2, "답글 포함 리뷰");
        reviewService.registerReviewReply(new RegisterReviewReplyServiceRequest(
                review.getId(),
                owner.getId(),
                "방문해 주셔서 감사합니다."
        ));
        ReviewListServiceRequest request = new ReviewListServiceRequest(user.getId(), goods.getId(), false, 1, 10);

        // when
        List<ReviewListDTO> reviewList = reviewService.getReviewList(request);

        // then
        assertThat(reviewList).hasSize(1);
        assertThat(reviewList.get(0).reply()).isNotNull();
        assertThat(reviewList.get(0).reply().content()).isEqualTo("방문해 주셔서 감사합니다.");
    }

    @DisplayName("고객 리뷰 조회 응답의 이미지 목록은 ReviewImage.order 기준으로 정렬된다.")
    @Test
    void getReviewListSortsImageUrlsByReviewImageOrder() {
        // given
        Review review = saveReviewWithOrderGoods(orderGoods, 2, "이미지 정렬 리뷰");
        review.addReviewImage(ReviewImage.create("second.jpg", 2));
        review.addReviewImage(ReviewImage.create("first.jpg", 1));
        review.addReviewImage(ReviewImage.create("third.jpg", 3));
        reviewRepository.saveAndFlush(review);

        ReviewListServiceRequest request = new ReviewListServiceRequest(user.getId(), goods.getId(), false, 1, 10);

        // when
        List<ReviewListDTO> reviewList = reviewService.getReviewList(request);

        // then
        assertThat(reviewList).hasSize(1);
        assertThat(reviewList.get(0).imageUrls())
                .containsExactly("first.jpg", "second.jpg", "third.jpg");
    }

    @DisplayName("사장님이 본인 매장 리뷰를 신고한다.")
    @Test
    void ownerReportsOwnStoreReview() {
        // given
        Review review = saveReviewWithOrderGoods(orderGoods, 2, "사장님 신고 리뷰");

        // when
        reviewService.reportReview(new ReportReviewServiceRequest(
                review.getId(),
                owner.getId()
        ));

        // then
        List<ReviewReportListDTO> reportList = reviewService.getReviewReportList(
                new ReviewReportListServiceRequest(review.getId(), 1, 10));
        assertThat(reportList).hasSize(1);
        assertThat(reportList.get(0).userId()).isEqualTo(owner.getId());
        assertThat(reportList.get(0).userRole()).isEqualTo(UserRole.OWNER);
    }

    @DisplayName("타 매장 사장님은 리뷰 신고에 실패한다.")
    @Test
    void ownerCannotReportOtherStoreReview() {
        // given
        Review review = saveReviewWithOrderGoods(orderGoods, 2, "other owner report review");
        User otherOwner = saveOwner("report-other-owner@test.com", "report-other-owner-social-id");

        // when & then
        assertThatThrownBy(() -> reviewService.reportReview(new ReportReviewServiceRequest(
                review.getId(),
                otherOwner.getId()
        )))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessage(ErrorCode.INVALID_STORE_OWNER.getMessage());
    }

    @DisplayName("관리자는 리뷰 신고에 실패한다.")
    @Test
    void adminCannotReportReview() {
        // given
        Review review = saveReviewWithOrderGoods(orderGoods, 2, "admin report blocked review");
        User admin = saveAdmin("report-admin@test.com", "report-admin-social-id");

        // when & then
        assertThatThrownBy(() -> reviewService.reportReview(new ReportReviewServiceRequest(
                review.getId(),
                admin.getId()
        )))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessage(ErrorCode.INVALID_USER_ROLE.getMessage());
    }

    @DisplayName("관리자 신고 목록에 신고자 role을 노출한다.")
    @Test
    void getReviewReportListContainsReporterRole() {
        // given
        Review review = saveReviewWithOrderGoods(orderGoods, 2, "신고자 role 리뷰");
        reviewService.reportReview(new ReportReviewServiceRequest(
                review.getId(),
                user.getId()
        ));

        // when
        List<ReviewReportListDTO> reportList = reviewService.getReviewReportList(
                new ReviewReportListServiceRequest(review.getId(), 1, 10));

        // then
        assertThat(reportList).hasSize(1);
        assertThat(reportList.get(0).userId()).isEqualTo(user.getId());
        assertThat(reportList.get(0).nickName()).isEqualTo(user.getNickName());
        assertThat(reportList.get(0).userRole()).isEqualTo(UserRole.CUSTOMER);
    }

    @DisplayName("Review.createdAt 범위의 ACTIVE 리뷰를 사장님별로 집계한다.")
    @Test
    void getOwnerReviewCounts() {
        // given
        LocalDateTime startAt = LocalDateTime.of(2026, 9, 16, 0, 0);
        LocalDateTime endAt = LocalDateTime.of(2026, 9, 17, 0, 0);

        Review atStart = saveReviewWithOrderGoods(createCompletedOrderGoods(), 3, "시작 경계 리뷰");
        updateReviewCreatedAt(atStart, startAt);

        Review beforeEnd = saveReviewWithOrderGoods(createCompletedOrderGoods(), 2, "종료 직전 리뷰");
        updateReviewCreatedAt(beforeEnd, endAt.minusSeconds(1));

        Review atEnd = saveReviewWithOrderGoods(createCompletedOrderGoods(), 1, "종료 경계 리뷰");
        updateReviewCreatedAt(atEnd, endAt);

        Review beforeStart = saveReviewWithOrderGoods(createCompletedOrderGoods(), 1, "이전 날짜 리뷰");
        updateReviewCreatedAt(beforeStart, startAt.minusSeconds(1));

        Review deleted = saveReviewWithOrderGoods(createCompletedOrderGoods(), 1, "삭제된 리뷰");
        deleted.delete();
        reviewRepository.saveAndFlush(deleted);
        updateReviewCreatedAt(deleted, startAt.plusHours(1));

        Goods otherOwnerGoods = createAndSaveOwnerGoods("summary");
        Review otherOwnerReview = saveReviewWithOrderGoods(
                createCompletedOrderGoods(otherOwnerGoods), 3, "다른 사장님 리뷰");
        updateReviewCreatedAt(otherOwnerReview, startAt.plusHours(2));

        // when
        List<OwnerReviewCountDTO> result = reviewQueryPort.getOwnerReviewCounts(startAt, endAt);

        // then
        assertThat(result).containsExactlyInAnyOrder(
                new OwnerReviewCountDTO(owner.getId(), goods.getStore().getId(), 2L),
                new OwnerReviewCountDTO(
                        otherOwnerGoods.getStore().getUser().getId(),
                        otherOwnerGoods.getStore().getId(),
                        1L
                )
        );
    }

    @DisplayName("조회 범위에 리뷰가 없으면 사장님별 리뷰 집계 결과가 비어 있다.")
    @Test
    void getOwnerReviewCountsReturnsEmptyWhenNoReviewsExist() {
        // given
        LocalDateTime startAt = LocalDateTime.of(2040, 1, 1, 0, 0);
        LocalDateTime endAt = startAt.plusDays(1);

        // when
        List<OwnerReviewCountDTO> result = reviewQueryPort.getOwnerReviewCounts(startAt, endAt);

        // then
        assertThat(result).isEmpty();
    }

    private Review createReview(int i) {
        CreateOrderDTO createOrderDTO = new CreateOrderDTO(user, goods, 1, 9000, LocalDateTime.now(), "test");
        Order createOrder = createOrderDTO.toOrder();
        createOrder.completed(LocalDateTime.now(java.time.ZoneOffset.UTC));
        order = orderRepository.save(createOrder);
        orderGoods = order.getOrderGoodsList().get(0);

        RegisterReviewDTO dto = new RegisterReviewDTO(
                order.getOrderGoodsList().get(0).getId(),
                i,
                "test",
                List.of(),
                user,
                orderGoods
        );

        return Review.create(dto);
    }

    private Review saveReview() {
        RegisterReviewDTO dto = new RegisterReviewDTO(
                orderGoods.getId(),
                2,
                "test",
                List.of(),
                user,
                orderGoods
        );
        return reviewRepository.save(Review.create(dto));
    }

    private User saveOwner(final String email, final String socialId) {
        UserSocialAccountDTO ownerAccountDTO = new UserSocialAccountDTO(
                email,
                "다른 사장님",
                "다른 사장님 닉네임",
                "01088889999",
                ProviderType.KAKAO,
                socialId,
                UserRole.OWNER
        );
        User otherOwner = ownerAccountDTO.toUser();
        otherOwner.addUserSocialAccount(ownerAccountDTO.toUserSocialAccount());
        return userRepository.save(otherOwner);
    }

    private User saveAdmin(final String email, final String socialId) {
        UserSocialAccountDTO adminAccountDTO = new UserSocialAccountDTO(
                email,
                "admin",
                "admin nickname",
                "01099990000",
                ProviderType.KAKAO,
                socialId,
                UserRole.ADMIN
        );
        User admin = adminAccountDTO.toUser();
        admin.addUserSocialAccount(adminAccountDTO.toUserSocialAccount());
        return userRepository.save(admin);
    }

    private OrderGoods createCompletedOrderGoods() {
        return createCompletedOrderGoods(goods);
    }

    private OrderGoods createCompletedOrderGoods(final Goods targetGoods) {
        CreateOrderDTO createOrderDTO = new CreateOrderDTO(
                user, targetGoods, 1, targetGoods.getSalePrice(), LocalDateTime.now(), "test");
        Order createOrder = createOrderDTO.toOrder();
        createOrder.completed(LocalDateTime.now(java.time.ZoneOffset.UTC));
        Order savedOrder = orderRepository.save(createOrder);
        return savedOrder.getOrderGoodsList().get(0);
    }

    private Goods createAndSaveOwnerGoods(final String suffix) {
        UserSocialAccountDTO ownerAccountDTO = new UserSocialAccountDTO(
                "owner-" + suffix + "@test.com",
                "집계 사장님",
                "집계 사장님 닉네임",
                "01033334444",
                ProviderType.KAKAO,
                "owner-social-" + suffix,
                UserRole.OWNER
        );
        User targetOwner = ownerAccountDTO.toUser();
        targetOwner.addUserSocialAccount(ownerAccountDTO.toUserSocialAccount());

        RegisterStoreDTO storeDTO = new RegisterStoreDTO(
                "집계 매장 " + suffix,
                "서울시",
                1.0,
                2.0,
                "대표",
                "01033334444",
                "business-" + suffix,
                Bank.KB국민,
                "1234567890",
                List.of(),
                Approved.APPROVED,
                targetOwner,
                null,
                "주차장"
        );
        Store targetStore = storeDTO.toEntity();

        RegisterGoodsDTO goodsDTO = new RegisterGoodsDTO(
                "집계 상품 " + suffix,
                LocalDateTime.now().minusHours(1),
                LocalDateTime.now().plusHours(2),
                10,
                10000,
                10,
                9000,
                targetStore,
                List.of()
        );
        Goods targetGoods = Goods.create(goodsDTO);
        targetStore.addGoods(targetGoods);
        targetOwner.addStore(targetStore);
        userRepository.save(targetOwner);
        return targetGoods;
    }

    private void updateReviewCreatedAt(final Review review, final LocalDateTime createdAt) {
        jdbcTemplate.update(
                "UPDATE review SET created_at = ? WHERE review_id = ?",
                Timestamp.valueOf(createdAt),
                review.getId()
        );
    }

    private Review saveReviewWithOrderGoods(final OrderGoods targetOrderGoods, final int rating,
                                            final String description) {
        RegisterReviewDTO dto = new RegisterReviewDTO(
                targetOrderGoods.getId(),
                rating,
                description,
                List.of(),
                user,
                targetOrderGoods
        );
        return reviewRepository.saveAndFlush(Review.create(dto));
    }
}
