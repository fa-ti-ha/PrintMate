package com.printmate.order;

import com.printmate.common.exception.InvalidOperationException;
import com.printmate.document.DocumentService;
import com.printmate.order.state.*;
import com.printmate.payment.PaymentRecordRepository;
import com.printmate.payment.PaymentStatus;
import com.printmate.pricing.PricingService;
import com.printmate.user.Role;
import com.printmate.user.User;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OrderStateAndLifecycleUnitTest {

    @Mock
    private PrintOrderRepository printOrderRepository;
    @Mock
    private OrderStatusHistoryRepository historyRepository;
    @Mock
    private PaymentRecordRepository paymentRecordRepository;
    @Mock
    private DocumentService documentService;
    @Mock
    private PricingService pricingService;
    @Mock
    private ApplicationEventPublisher eventPublisher;
    @Mock
    private PasswordEncoder passwordEncoder;

    private OrderStateFactory stateFactory;
    private OrderService orderService;
    private User testCustomer;

    @BeforeEach
    void setUp() {
        stateFactory = new OrderStateFactory(List.of(
                new PendingOrderState(),
                new AcceptedOrderState(),
                new PrintingOrderState(),
                new ReadyForPickupOrderState(),
                new CompletedOrderState(),
                new RejectedOrderState(),
                new CancelledOrderState()
        ));

        orderService = new OrderService(
                printOrderRepository,
                historyRepository,
                paymentRecordRepository,
                documentService,
                pricingService,
                stateFactory,
                eventPublisher,
                passwordEncoder,
                new SimpleMeterRegistry(),
                72,
                5
        );

        testCustomer = new User("John Doe", "john@example.com", "hash", "12345", Role.CUSTOMER);
        testCustomer.setId(10L);
    }

    @Test
    @DisplayName("Unit Test 9: Valid order status transitions lifecycle")
    void testValidOrderStatusTransitions() {
        PrintOrder order = new PrintOrder();
        order.setOrderStatus(OrderStatus.PENDING);

        // 1. Pending -> Accepted
        OrderState pendingState = stateFactory.getState(order.getOrderStatus());
        pendingState.accept(order, "operator@printmate.com");
        assertEquals(OrderStatus.ACCEPTED, order.getOrderStatus());
        assertNotNull(order.getAcceptedAt());

        // 2. Accepted -> Printing
        OrderState acceptedState = stateFactory.getState(order.getOrderStatus());
        acceptedState.startPrinting(order, "operator@printmate.com");
        assertEquals(OrderStatus.PRINTING, order.getOrderStatus());

        // 3. Printing -> Ready for Pickup
        OrderState printingState = stateFactory.getState(order.getOrderStatus());
        printingState.markReadyForPickup(order, "codeHash123", LocalDateTime.now().plusHours(24), "operator@printmate.com");
        assertEquals(OrderStatus.READY_FOR_PICKUP, order.getOrderStatus());
        assertEquals("codeHash123", order.getPickupCodeHash());

        // 4. Ready for Pickup -> Completed (with payment = PAID)
        order.setPaymentStatus(PaymentStatus.PAID);
        OrderState readyState = stateFactory.getState(order.getOrderStatus());
        readyState.complete(order, "operator@printmate.com");
        assertEquals(OrderStatus.COMPLETED, order.getOrderStatus());
        assertNotNull(order.getCompletedAt());
    }

    @Test
    @DisplayName("Unit Test 10: Invalid order status transition throws InvalidOperationException")
    void testInvalidOrderStatusTransition() {
        PrintOrder order = new PrintOrder();
        order.setOrderStatus(OrderStatus.PENDING);

        OrderState pendingState = stateFactory.getState(order.getOrderStatus());

        // Attempting to complete directly from PENDING must fail
        assertThrows(InvalidOperationException.class, () ->
                pendingState.complete(order, "operator@printmate.com"));

        // Attempting to start printing directly from PENDING must fail
        assertThrows(InvalidOperationException.class, () ->
                pendingState.startPrinting(order, "operator@printmate.com"));
    }

    @Test
    @DisplayName("Unit Test 11: Invalid pickup code rejection")
    void testInvalidPickupCodeRejection() {
        PrintOrder order = new PrintOrder();
        order.setId(1L);
        order.setOrderStatus(OrderStatus.READY_FOR_PICKUP);
        order.setPickupCodeHash("encodedHash");
        order.setPickupCodeExpiresAt(LocalDateTime.now().plusHours(24));
        order.setPickupAttempts(0);
        order.setTotalPrice(new BigDecimal("25.00"));

        when(printOrderRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(order));
        when(passwordEncoder.matches("wrongCode", "encodedHash")).thenReturn(false);

        InvalidOperationException ex = assertThrows(InvalidOperationException.class, () ->
                orderService.verifyPickupAndComplete(1L, "wrongCode", "operator@printmate.com"));

        assertTrue(ex.getMessage().contains("Invalid pickup code"));
        assertEquals(1, order.getPickupAttempts());
    }

    @Test
    @DisplayName("Unit Test 12: Expired pickup code rejection")
    void testExpiredPickupCodeRejection() {
        PrintOrder order = new PrintOrder();
        order.setId(2L);
        order.setOrderStatus(OrderStatus.READY_FOR_PICKUP);
        order.setPickupCodeHash("hash");
        order.setPickupCodeExpiresAt(LocalDateTime.now().minusHours(1)); // Expired

        when(printOrderRepository.findByIdForUpdate(2L)).thenReturn(Optional.of(order));

        InvalidOperationException ex = assertThrows(InvalidOperationException.class, () ->
                orderService.verifyPickupAndComplete(2L, "123456", "operator@printmate.com"));

        assertTrue(ex.getMessage().contains("expired"));
    }

    @Test
    @DisplayName("Unit Test 13: Customer can cancel only PENDING orders")
    void testCustomerCancellationRules() {
        PrintOrder order = new PrintOrder();
        order.setId(3L);
        order.setCustomer(testCustomer);
        order.setOrderStatus(OrderStatus.ACCEPTED); // Already accepted, cannot cancel

        when(printOrderRepository.findById(3L)).thenReturn(Optional.of(order));

        assertThrows(InvalidOperationException.class, () ->
                orderService.cancelOrderByCustomer(3L, testCustomer, "Changed mind"));
    }

    @Test
    @DisplayName("Unit Test 14: Payment required before order can become COMPLETED")
    void testPaymentRequiredBeforeCompletion() {
        PrintOrder order = new PrintOrder();
        order.setOrderStatus(OrderStatus.READY_FOR_PICKUP);
        order.setPaymentStatus(PaymentStatus.UNPAID); // Unpaid

        OrderState readyState = stateFactory.getState(OrderStatus.READY_FOR_PICKUP);
        assertThrows(InvalidOperationException.class, () ->
                readyState.complete(order, "operator@printmate.com"));
    }
}
