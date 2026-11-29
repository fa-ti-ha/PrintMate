package com.printmate.order;

import com.printmate.common.exception.InvalidOperationException;
import com.printmate.common.exception.ResourceNotFoundException;
import com.printmate.common.exception.UnauthorizedAccessException;
import com.printmate.document.Document;
import com.printmate.document.DocumentService;
import com.printmate.order.state.OrderState;
import com.printmate.order.state.OrderStateFactory;
import com.printmate.payment.PaymentMethod;
import com.printmate.payment.PaymentRecord;
import com.printmate.payment.PaymentRecordRepository;
import com.printmate.payment.PaymentStatus;
import com.printmate.pricing.*;
import com.printmate.user.Role;
import com.printmate.user.User;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.security.SecureRandom;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.UUID;

@Service
public class OrderService {

    private final PrintOrderRepository printOrderRepository;
    private final OrderStatusHistoryRepository historyRepository;
    private final PaymentRecordRepository paymentRecordRepository;
    private final DocumentService documentService;
    private final PricingService pricingService;
    private final OrderStateFactory orderStateFactory;
    private final ApplicationEventPublisher eventPublisher;
    private final PasswordEncoder passwordEncoder;
    private final MeterRegistry meterRegistry;

    private final int pickupValidityHours;
    private final int maxPickupAttempts;
    private final SecureRandom secureRandom = new SecureRandom();

    public OrderService(PrintOrderRepository printOrderRepository,
                        OrderStatusHistoryRepository historyRepository,
                        PaymentRecordRepository paymentRecordRepository,
                        DocumentService documentService,
                        PricingService pricingService,
                        OrderStateFactory orderStateFactory,
                        ApplicationEventPublisher eventPublisher,
                        PasswordEncoder passwordEncoder,
                        MeterRegistry meterRegistry,
                        @Value("${printmate.pickup-code.validity-hours:72}") int pickupValidityHours,
                        @Value("${printmate.pickup-code.max-attempts:5}") int maxPickupAttempts) {
        this.printOrderRepository = printOrderRepository;
        this.historyRepository = historyRepository;
        this.paymentRecordRepository = paymentRecordRepository;
        this.documentService = documentService;
        this.pricingService = pricingService;
        this.orderStateFactory = orderStateFactory;
        this.eventPublisher = eventPublisher;
        this.passwordEncoder = passwordEncoder;
        this.meterRegistry = meterRegistry;
        this.pickupValidityHours = pickupValidityHours;
        this.maxPickupAttempts = maxPickupAttempts;
    }

    @Transactional
    public PrintOrder createOrder(User customer, Long documentId, ColorMode colorMode,
                                  PaperSize paperSize, PrintSides printSides,
                                  int pageStart, int pageEnd, int copies) {
        Document document = documentService.getDocumentById(documentId);

        // Verify document ownership
        if (!document.getUploadedBy().getId().equals(customer.getId())) {
            throw new UnauthorizedAccessException("You cannot create an order using another customer's document.");
        }

        // Validate and calculate server-side price snapshot
        PricingQuote quote = pricingService.calculateQuote(
                colorMode, paperSize, printSides,
                pageStart, pageEnd, document.getPageCount(), copies
        );

        String orderNumber = generateOrderNumber();

        PrintOrder order = new PrintOrder();
        order.setOrderNumber(orderNumber);
        order.setCustomer(customer);
        order.setDocument(document);
        order.setColorMode(colorMode);
        order.setPaperSize(paperSize);
        order.setPrintSides(printSides);
        order.setPageStart(pageStart);
        order.setPageEnd(pageEnd);
        order.setSelectedPageCount(quote.selectedPageCount());
        order.setCopies(copies);
        order.setUnitPrice(quote.unitPrice());
        order.setDiscountAmount(quote.discountAmount());
        order.setTotalPrice(quote.totalPrice());
        order.setOrderStatus(OrderStatus.PENDING);
        order.setPaymentStatus(PaymentStatus.UNPAID);

        PrintOrder savedOrder = printOrderRepository.save(order);

        // Record initial status history
        recordHistory(savedOrder, null, OrderStatus.PENDING, customer.getEmail(), "Order created by customer");

        // Publish event
        eventPublisher.publishEvent(new OrderStatusChangedEvent(
                this, savedOrder.getId(), savedOrder.getOrderNumber(), customer,
                null, OrderStatus.PENDING, customer.getEmail(), "Order placed", null
        ));

        if (meterRegistry != null) {
            meterRegistry.counter("printmate.orders.created",
                    "color_mode", colorMode.name(),
                    "paper_size", paperSize.name()
            ).increment();
        }

        return savedOrder;
    }

    @Transactional
    public PrintOrder createOrderWithNote(User customer, Long documentId, ColorMode colorMode,
            PaperSize paperSize, PrintSides printSides, int pageStart, int pageEnd, int copies, String note) {
        if (note != null && note.length() > 1000) throw new InvalidOperationException("Notes must be at most 1000 characters.");
        PrintOrder order = createOrder(customer, documentId, colorMode, paperSize, printSides, pageStart, pageEnd, copies);
        order.setCustomerNote(note == null ? null : note.trim());
        return order;
    }

    @Transactional
    public PrintOrder uploadAndCreateOrder(User customer, MultipartFile file, ColorMode colorMode,
            PaperSize paperSize, PrintSides printSides, int pageStart, int pageEnd, int copies, String note) {
        Document document = documentService.uploadPdf(file, customer);
        return createOrderWithNote(customer, document.getId(), colorMode, paperSize, printSides,
                pageStart, pageEnd == 0 ? document.getPageCount() : pageEnd, copies, note);
    }

    @Transactional
    public void cancelOrderByCustomer(Long orderId, User customer, String reason) {
        validateReason(reason);
        PrintOrder order = getOrderById(orderId);

        if (!order.getCustomer().getId().equals(customer.getId())) {
            throw new UnauthorizedAccessException("You are not authorized to cancel this order.");
        }

        OrderStatus prevStatus = order.getOrderStatus();
        OrderState state = orderStateFactory.getState(prevStatus);
        state.cancel(order, reason, customer.getEmail());

        printOrderRepository.save(order);
        recordHistory(order, prevStatus, OrderStatus.CANCELLED, customer.getEmail(), "Cancelled by customer: " + reason);

        eventPublisher.publishEvent(new OrderStatusChangedEvent(
                this, order.getId(), order.getOrderNumber(), order.getCustomer(),
                prevStatus, OrderStatus.CANCELLED, customer.getEmail(), reason, null
        ));
    }

    @Transactional
    public void acceptOrder(Long orderId, String operatorEmail) {
        PrintOrder order = getOrderById(orderId);
        OrderStatus prevStatus = order.getOrderStatus();
        OrderState state = orderStateFactory.getState(prevStatus);
        state.accept(order, operatorEmail);

        printOrderRepository.save(order);
        recordHistory(order, prevStatus, OrderStatus.ACCEPTED, operatorEmail, "Order accepted by operator");

        eventPublisher.publishEvent(new OrderStatusChangedEvent(
                this, order.getId(), order.getOrderNumber(), order.getCustomer(),
                prevStatus, OrderStatus.ACCEPTED, operatorEmail, "Accepted", null
        ));
    }

    @Transactional
    public void rejectOrder(Long orderId, String reason, String operatorEmail) {
        validateReason(reason);
        PrintOrder order = getOrderById(orderId);
        OrderStatus prevStatus = order.getOrderStatus();
        OrderState state = orderStateFactory.getState(prevStatus);
        state.reject(order, reason, operatorEmail);

        printOrderRepository.save(order);
        recordHistory(order, prevStatus, OrderStatus.REJECTED, operatorEmail, "Rejected by operator: " + reason);

        eventPublisher.publishEvent(new OrderStatusChangedEvent(
                this, order.getId(), order.getOrderNumber(), order.getCustomer(),
                prevStatus, OrderStatus.REJECTED, operatorEmail, reason, null
        ));
    }

    @Transactional
    public void startPrinting(Long orderId, String operatorEmail) {
        PrintOrder order = getOrderById(orderId);
        OrderStatus prevStatus = order.getOrderStatus();
        OrderState state = orderStateFactory.getState(prevStatus);
        state.startPrinting(order, operatorEmail);

        printOrderRepository.save(order);
        recordHistory(order, prevStatus, OrderStatus.PRINTING, operatorEmail, "Printing started");

        eventPublisher.publishEvent(new OrderStatusChangedEvent(
                this, order.getId(), order.getOrderNumber(), order.getCustomer(),
                prevStatus, OrderStatus.PRINTING, operatorEmail, "Printing", null
        ));
    }

    @Transactional
    public String markReadyForPickup(Long orderId, String operatorEmail) {
        PrintOrder order = getOrderById(orderId);
        OrderStatus prevStatus = order.getOrderStatus();
        OrderState state = orderStateFactory.getState(prevStatus);

        // Generate 6-digit secure pickup code
        String plainPickupCode = String.format("%06d", secureRandom.nextInt(1_000_000));
        String codeHash = passwordEncoder.encode(plainPickupCode);
        LocalDateTime expiresAt = LocalDateTime.now().plusHours(pickupValidityHours);

        state.markReadyForPickup(order, codeHash, expiresAt, operatorEmail);
        order.setPickupCode(plainPickupCode);
        printOrderRepository.save(order);

        recordHistory(order, prevStatus, OrderStatus.READY_FOR_PICKUP, operatorEmail, "Order is ready for pickup");

        // Event includes plain pickup code so customer notification can display it securely to owner
        eventPublisher.publishEvent(new OrderStatusChangedEvent(
                this, order.getId(), order.getOrderNumber(), order.getCustomer(),
                prevStatus, OrderStatus.READY_FOR_PICKUP, operatorEmail, "Ready for pickup", plainPickupCode
        ));

        return plainPickupCode;
    }

    @Transactional(noRollbackFor = InvalidPickupCodeException.class)
    public void verifyPickupAndComplete(Long orderId, String inputCode, String operatorEmail) {
        PrintOrder order = getOrderForUpdate(orderId);

        if (order.getOrderStatus() != OrderStatus.READY_FOR_PICKUP) {
            recordPickupMetric("failure_invalid_state");
            throw new InvalidOperationException("Order is not ready for pickup. Current status: " + order.getOrderStatus());
        }

        if (order.getPickupCodeExpiresAt() != null && LocalDateTime.now().isAfter(order.getPickupCodeExpiresAt())) {
            recordPickupMetric("failure_expired");
            throw new InvalidOperationException("The pickup verification code has expired.");
        }

        if (order.getPickupAttempts() >= maxPickupAttempts) {
            recordPickupMetric("failure_max_attempts");
            throw new InvalidOperationException("Maximum pickup verification attempts exceeded. Please contact admin.");
        }

        boolean matchesHash = (inputCode != null && order.getPickupCodeHash() != null && passwordEncoder.matches(inputCode.trim(), order.getPickupCodeHash()));
        if (!matchesHash) {
            order.setPickupAttempts(order.getPickupAttempts() + 1);
            printOrderRepository.save(order);
            recordPickupMetric("failure_mismatch");
            int remaining = maxPickupAttempts - order.getPickupAttempts();
            throw new InvalidPickupCodeException("Invalid pickup code. Remaining attempts: " + remaining);
        }

        // Record cash payment
        PaymentRecord paymentRecord = new PaymentRecord(
                order,
                order.getTotalPrice(),
                PaymentMethod.CASH,
                PaymentStatus.PAID,
                operatorEmail
        );
        paymentRecordRepository.save(paymentRecord);
        order.setPaymentStatus(PaymentStatus.PAID);

        // Transition to COMPLETED
        OrderStatus prevStatus = order.getOrderStatus();
        OrderState state = orderStateFactory.getState(prevStatus);
        state.complete(order, operatorEmail);

        printOrderRepository.save(order);
        recordHistory(order, prevStatus, OrderStatus.COMPLETED, operatorEmail,
                "Pickup verified and cash payment of " + order.getTotalPrice() + " BDT received");

        eventPublisher.publishEvent(new OrderStatusChangedEvent(
                this, order.getId(), order.getOrderNumber(), order.getCustomer(),
                prevStatus, OrderStatus.COMPLETED, operatorEmail, "Completed & Paid", null
        ));

        recordPickupMetric("success");
    }

    @Transactional
    public void refreshPickupCode(Long orderId, String adminEmail) {
        PrintOrder order = getOrderForUpdate(orderId);
        if (order.getOrderStatus() != OrderStatus.READY_FOR_PICKUP) throw new InvalidOperationException("Only a ready order can receive a replacement pickup code.");
        String code;
        do {
            code = String.format("%06d", secureRandom.nextInt(1_000_000));
        } while (code.equals(order.getPickupCode()));
        order.setPickupCode(code);
        order.setPickupCodeHash(passwordEncoder.encode(code));
        order.setPickupCodeExpiresAt(LocalDateTime.now().plusHours(pickupValidityHours));
        order.setPickupAttempts(0);
        recordHistory(order, OrderStatus.READY_FOR_PICKUP, OrderStatus.READY_FOR_PICKUP, adminEmail, "Administrator issued a replacement pickup code");
        eventPublisher.publishEvent(new OrderStatusChangedEvent(this, order.getId(), order.getOrderNumber(), order.getCustomer(),
                OrderStatus.READY_FOR_PICKUP, OrderStatus.READY_FOR_PICKUP, adminEmail, "Replacement pickup code", code));
    }

    @Transactional(readOnly = true)
    public PrintOrder getOrderById(Long id) {
        return printOrderRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found with ID: " + id));
    }

    private PrintOrder getOrderForUpdate(Long id) {
        return printOrderRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found with ID: " + id));
    }

    @Transactional(readOnly = true)
    public PrintOrder getOrderAuthorized(Long id, User user) {
        PrintOrder order = getOrderById(id);
        if (user.getRole() == Role.CUSTOMER && !order.getCustomer().getId().equals(user.getId())) {
            throw new UnauthorizedAccessException("You are not authorized to view this order.");
        }
        return order;
    }

    @Transactional(readOnly = true)
    public List<OrderStatusHistory> getOrderHistory(PrintOrder order) {
        return historyRepository.findByOrderOrderByCreatedAtAsc(order);
    }

    private void recordHistory(PrintOrder order, OrderStatus prev, OrderStatus next, String by, String remarks) {
        OrderStatusHistory history = new OrderStatusHistory(order, prev, next, by, remarks);
        historyRepository.save(history);
    }

    private void validateReason(String reason) {
        if (reason == null || reason.isBlank() || reason.length() > 400) {
            throw new InvalidOperationException("Provide a reason of at most 400 characters.");
        }
    }

    private String generateOrderNumber() {
        String datePart = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyyMMdd"));
        String randPart = UUID.randomUUID().toString().replace("-", "").substring(0, 20);
        return "PM-" + datePart + "-" + randPart;
    }

    private void recordPickupMetric(String result) {
        if (meterRegistry != null) {
            meterRegistry.counter("printmate.pickup.verifications", "result", result).increment();
        }
    }
}
