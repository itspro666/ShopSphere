package com.shopsphere.order.service;

import com.shopsphere.common.events.KafkaTopics;
import com.shopsphere.common.outbox.OutboxService;
import com.shopsphere.common.security.CurrentUser;
import com.shopsphere.common.security.JwtPrincipal;
import com.shopsphere.order.api.OrderDtos.AddressRequest;
import com.shopsphere.order.api.OrderDtos.CreateOrderRequest;
import com.shopsphere.order.api.OrderDtos.CancelOrderRequest;
import com.shopsphere.order.api.OrderDtos.ItemRequest;
import com.shopsphere.order.api.OrderDtos.ItemView;
import com.shopsphere.order.api.OrderDtos.OrderHistoryPage;
import com.shopsphere.order.api.OrderDtos.OrderView;
import com.shopsphere.order.api.OrderDtos.ProductView;
import com.shopsphere.order.domain.CustomerOrder;
import com.shopsphere.order.repo.OrderRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

@Service
public class OrderService {
    private static final Logger log = LoggerFactory.getLogger(OrderService.class);
    private static final int MAX_HISTORY_PAGE_SIZE = 50;

    private final OrderRepository repo;
    private final ProductClient products;
    private final UserClient users;
    private final OutboxService outbox;
    private final CartService cart;

    public OrderService(OrderRepository repo, ProductClient products, UserClient users,
                        OutboxService outbox, CartService cart) {
        this.repo = repo;
        this.products = products;
        this.users = users;
        this.outbox = outbox;
        this.cart = cart;
    }

    @Transactional
    public OrderView create(CreateOrderRequest request, String idempotencyKey, String authorization) {
        JwtPrincipal user = CurrentUser.require();
        validateIdempotencyKey(idempotencyKey);
        validateOrderRequest(request);

        String fingerprint = IdempotencyFingerprint.from(request);
        var existing = repo.findByUserIdAndIdempotencyKey(user.userId(), idempotencyKey);
        if (existing.isPresent()) return replayOrConflict(existing.get(), fingerprint);

        UserClient.UserProfile profile = users.getCurrentUser(authorization);
        validateProfile(profile, user);
        String verifiedPhone = validateDelivery(request.delivery(), request.deliveryAddress(), profile);
        return createNewOrder(request, idempotencyKey, fingerprint, user, profile.email(), verifiedPhone, null);
    }

    @Transactional
    public OrderView checkout(String paymentMethod, Boolean delivery, AddressRequest address,
                              String idempotencyKey, String authorization) {
        JwtPrincipal user = CurrentUser.require();
        validateIdempotencyKey(idempotencyKey);

        CartService.CheckoutSnapshot snapshot = cart.checkoutSnapshot();
        var existing = repo.findByUserIdAndIdempotencyKey(user.userId(), idempotencyKey);
        if (existing.isPresent()) {
            if (!snapshot.items().isEmpty()) {
                CreateOrderRequest replayRequest = new CreateOrderRequest(snapshot.items(), paymentMethod, delivery, address);
                OrderView replayed = replayOrConflict(existing.get(), IdempotencyFingerprint.from(replayRequest));
                scheduleCartClear(user.userId(), existing.get().getCartRevision(), existing.get().getId());
                return replayed;
            }
            // A retry after a committed checkout normally sees an already-cleared cart.
            // The original cart items are no longer available to rebuild the full fingerprint,
            // but the checkout options are still supplied by the caller and must match the
            // immutable order snapshot before the idempotent response is replayed.
            if (!matchesCheckoutOptions(existing.get(), paymentMethod, delivery, address)) {
                throw new IdempotencyConflictException();
            }
            scheduleCartClear(user.userId(), existing.get().getCartRevision(), existing.get().getId());
            return view(existing.get());
        }

        if (snapshot.items().isEmpty()) throw new IllegalArgumentException("Cart is empty");
        CreateOrderRequest request = new CreateOrderRequest(snapshot.items(), paymentMethod, delivery, address);
        validateOrderRequest(request);
        String fingerprint = IdempotencyFingerprint.from(request);

        UserClient.UserProfile profile = users.getCurrentUser(authorization);
        validateProfile(profile, user);
        String verifiedPhone = validateDelivery(request.delivery(), request.deliveryAddress(), profile);
        OrderView result = createNewOrder(
                request, idempotencyKey, fingerprint, user, profile.email(), verifiedPhone, snapshot.revision()
        );
        scheduleCartClear(user.userId(), snapshot.revision(), result.id());
        return result;
    }

    @Transactional
    public OrderView cancel(String id, CancelOrderRequest request) {
        JwtPrincipal user = CurrentUser.require();
        CustomerOrder order = repo.findLockedById(id)
                .filter(existing -> Objects.equals(existing.getUserId(), user.userId()))
                .orElseThrow(() -> new java.util.NoSuchElementException("Order not found"));

        if ("CANCELLED".equals(order.getStatus())) {
            return view(order);
        }

        try {
            order.cancelByCustomer(request.reason());
        } catch (IllegalStateException exception) {
            throw new OrderOperationConflictException(exception.getMessage());
        }

        outbox.publishLater(
                KafkaTopics.ORDER_EVENTS,
                "OrderCancelled",
                order.getId(),
                Map.of("orderId", order.getId(),
                        "userEmail", order.getUserEmail(),
                        "reason", order.getCancellationReason(),
                        "source", "CUSTOMER")
        );
        return view(order);
    }

    @Transactional(readOnly = true)
    public OrderView get(String id) {
        JwtPrincipal user = CurrentUser.require();
        CustomerOrder order = repo.findByIdAndUserId(id, user.userId())
                .orElseThrow(() -> new java.util.NoSuchElementException("Order not found"));
        return view(order);
    }

    @Transactional(readOnly = true)
    public OrderHistoryPage adminHistory(int page, int size, String status, String paymentMethod) {
        if (page < 0) throw new IllegalArgumentException("Page must be zero or greater");
        if (size < 1) throw new IllegalArgumentException("Page size must be at least 1");
        String normalizedStatus = normalizeAdminStatus(status);
        String normalizedPaymentMethod = normalizeAdminPaymentMethod(paymentMethod);
        Page<CustomerOrder> orders = repo.findAdminOrders(
                normalizedStatus,
                normalizedPaymentMethod,
                PageRequest.of(page, Math.min(size, MAX_HISTORY_PAGE_SIZE)));
        return new OrderHistoryPage(
                orders.getContent().stream().map(this::view).toList(),
                orders.getNumber(),
                orders.getSize(),
                orders.getTotalElements(),
                orders.getTotalPages(),
                orders.isLast()
        );
    }

    private String normalizeAdminStatus(String status) {
        if (status == null || status.isBlank()) return null;
        String normalized = status.trim().toUpperCase(java.util.Locale.ROOT);
        if (!Set.of("PENDING_INVENTORY", "PAYMENT_PENDING", "AWAITING_PAYMENT", "CONFIRMED", "CANCELLED")
                .contains(normalized)) {
            throw new IllegalArgumentException("Unsupported order status filter");
        }
        return normalized;
    }

    private String normalizeAdminPaymentMethod(String paymentMethod) {
        if (paymentMethod == null || paymentMethod.isBlank()) return null;
        String normalized = paymentMethod.trim().toUpperCase(java.util.Locale.ROOT);
        if (!Set.of("COD", "RAZORPAY").contains(normalized)) {
            throw new IllegalArgumentException("Unsupported payment method filter");
        }
        return normalized;
    }

    @Transactional(readOnly = true)
    public OrderHistoryPage history(int page, int size) {
        if (page < 0) throw new IllegalArgumentException("Page must be zero or greater");
        if (size < 1) throw new IllegalArgumentException("Page size must be at least 1");
        int boundedSize = Math.min(size, MAX_HISTORY_PAGE_SIZE);
        String userId = CurrentUser.require().userId();
        Page<CustomerOrder> orders = repo.findAllByUserIdOrderByCreatedAtDescIdDesc(
                userId, PageRequest.of(page, boundedSize));
        return new OrderHistoryPage(
                orders.getContent().stream().map(this::view).toList(),
                orders.getNumber(),
                orders.getSize(),
                orders.getTotalElements(),
                orders.getTotalPages(),
                orders.isLast()
        );
    }

    private OrderView createNewOrder(CreateOrderRequest request, String idempotencyKey,
                                     String fingerprint, JwtPrincipal user, String verifiedEmail,
                                     String verifiedPhone, Long cartRevision) {
        Set<String> uniqueProductIds = new HashSet<>();
        Map<String, ProductView> productSnapshots = new LinkedHashMap<>();
        BigDecimal total = BigDecimal.ZERO;

        for (ItemRequest item : request.items()) {
            if (!uniqueProductIds.add(item.productId())) {
                throw new IllegalArgumentException("Each product may appear only once in an order; combine its quantity");
            }
            ProductView product = products.get(item.productId());
            if (product.price() == null || product.price().signum() <= 0 || product.availableStock() < 0) {
                throw new IllegalStateException("Catalog returned invalid price or stock data for product " + item.productId());
            }
            if (product.availableStock() < item.quantity()) {
                throw new IllegalArgumentException("Insufficient stock for " + product.name());
            }
            productSnapshots.put(product.id(), product);
            total = total.add(product.price().multiply(BigDecimal.valueOf(item.quantity())));
        }
        if (total.signum() <= 0 || total.precision() > 12 || total.scale() > 2) {
            throw new IllegalArgumentException("Order total is outside the supported INR amount range");
        }

        CustomerOrder order = new CustomerOrder(
                user.userId(), verifiedEmail, request.paymentMethod(), total, idempotencyKey,
                Boolean.TRUE.equals(request.delivery()) ? request.deliveryAddress() : null,
                Boolean.TRUE.equals(request.delivery()) ? verifiedPhone : null,
                fingerprint,
                cartRevision
        );

        List<Map<String, Object>> eventItems = new ArrayList<>();
        for (ItemRequest item : request.items()) {
            ProductView product = productSnapshots.get(item.productId());
            order.addItem(product.id(), product.name(), item.quantity(), product.price());
            eventItems.add(Map.of("productId", product.id(), "quantity", item.quantity()));
        }

        repo.save(order);
        // Deliberately do not publish delivery address or phone into Kafka events.
        outbox.publishLater(
                KafkaTopics.ORDER_EVENTS,
                "OrderPlaced",
                order.getId(),
                Map.of(
                        "orderId", order.getId(),
                        "userId", user.userId(),
                        "userEmail", verifiedEmail,
                        "totalAmount", total,
                        "paymentMethod", request.paymentMethod(),
                        "items", eventItems
                )
        );
        return view(order);
    }

    private void scheduleCartClear(String userId, Long expectedRevision, String orderId) {
        if (expectedRevision == null) return;
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                try {
                    cart.clearIfUnchanged(userId, expectedRevision);
                } catch (RuntimeException exception) {
                    // The order is committed. A retry with the same idempotency key can
                    // attempt the same compare-and-delete safely without clearing a newer cart.
                    log.warn("Order {} committed but its Redis cart could not be cleared", orderId, exception);
                }
            }
        });
    }

    static boolean matchesCheckoutOptions(CustomerOrder existing, String paymentMethod,
                                           Boolean delivery, AddressRequest address) {
        if (existing == null || delivery == null) return false;
        String normalizedMethod = paymentMethod == null
                ? null : paymentMethod.trim().toUpperCase(java.util.Locale.ROOT);
        if (!Objects.equals(existing.getPaymentMethod(), normalizedMethod)) return false;

        var savedAddress = existing.getDeliveryAddress();
        if (!delivery) return address == null && savedAddress == null;
        if (address == null || savedAddress == null) return false;

        return Objects.equals(savedAddress.recipientName(), address.recipientName())
                && Objects.equals(savedAddress.addressLine1(), address.addressLine1())
                && Objects.equals(savedAddress.addressLine2(), address.addressLine2())
                && Objects.equals(savedAddress.city(), address.city())
                && Objects.equals(savedAddress.state(), address.state())
                && Objects.equals(savedAddress.postalCode(), address.postalCode())
                && Objects.equals(savedAddress.country(), address.country())
                && Objects.equals(savedAddress.landmark(), address.landmark());
    }

    private OrderView replayOrConflict(CustomerOrder existing, String requestedFingerprint) {
        String storedFingerprint = existing.getRequestFingerprint();
        if (storedFingerprint != null && !Objects.equals(storedFingerprint, requestedFingerprint)) {
            throw new IdempotencyConflictException();
        }
        return view(existing);
    }

    private void validateOrderRequest(CreateOrderRequest request) {
        if (request == null || request.items() == null || request.items().isEmpty()) {
            throw new IllegalArgumentException("At least one order item is required");
        }
        if (request.paymentMethod() == null
                || !("COD".equals(request.paymentMethod()) || "RAZORPAY".equals(request.paymentMethod()))) {
            throw new IllegalArgumentException("Unsupported payment method");
        }
        if (request.delivery() == null) throw new IllegalArgumentException("Delivery selection is required");
        if (Boolean.TRUE.equals(request.delivery()) && request.deliveryAddress() == null) {
            throw new IllegalArgumentException("A delivery address is required");
        }
        if (Boolean.FALSE.equals(request.delivery()) && request.deliveryAddress() != null) {
            throw new IllegalArgumentException("A delivery address must not be supplied for a non-delivery order");
        }
        if (request.items().size() > 20) throw new IllegalArgumentException("An order may contain at most 20 distinct products");
        Set<String> productIds = new HashSet<>();
        for (ItemRequest item : request.items()) {
            if (item == null || item.productId() == null || item.productId().isBlank()
                    || item.quantity() < 1 || item.quantity() > 25) {
                throw new IllegalArgumentException("Each order item requires a product ID and quantity between 1 and 25");
            }
            if (!productIds.add(item.productId())) {
                throw new IllegalArgumentException("Each product may appear only once in an order; combine its quantity");
            }
        }
    }

    private void validateProfile(UserClient.UserProfile profile, JwtPrincipal principal) {
        if (!Objects.equals(profile.id(), principal.userId())) {
            throw new IllegalStateException("User Service returned a profile that does not match the authenticated account");
        }
        if (!profile.emailVerified() || profile.email() == null || profile.email().isBlank()) {
            throw new IllegalArgumentException("A verified email account is required to place an order");
        }
    }

    private String validateDelivery(Boolean delivery, AddressRequest address, UserClient.UserProfile profile) {
        if (Boolean.TRUE.equals(delivery)) {
            if (!profile.phoneVerified() || profile.phone() == null || profile.phone().isBlank()) {
                throw new IllegalArgumentException("Verify a delivery phone number before placing a delivery order");
            }
            if (address == null) throw new IllegalArgumentException("A delivery address is required");
            return profile.phone().trim();
        }
        if (address != null) throw new IllegalArgumentException("A delivery address must not be supplied for a non-delivery order");
        return null;
    }

    private void validateIdempotencyKey(String key) {
        if (key == null || key.isBlank() || key.length() > 100) {
            throw new IllegalArgumentException("A valid Idempotency-Key header is required");
        }
    }

    private OrderView view(CustomerOrder order) {
        return new OrderView(
                order.getId(),
                order.getUserId(),
                order.getUserEmail(),
                order.getStatus(),
                order.getPaymentMethod(),
                order.getTotalAmount(),
                order.getCurrency(),
                order.getProviderOrderId(),
                order.getPaymentKeyId(),
                order.getFailureReason(),
                order.getCancellationReason(),
                order.getCancelledAt(),
                order.getCreatedAt(),
                order.getItems().stream()
                        .map(item -> new ItemView(item.getProductId(), item.getProductName(), item.getQuantity(), item.getUnitPrice()))
                        .toList(),
                order.getDeliveryAddress()
        );
    }
}
