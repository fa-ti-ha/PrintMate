package com.printmate.integration;

import com.printmate.document.Document;
import com.printmate.document.DocumentRepository;
import com.printmate.document.DocumentService;
import com.printmate.notification.NotificationRepository;
import com.printmate.order.OrderStatus;
import com.printmate.order.OrderService;
import com.printmate.order.PrintOrder;
import com.printmate.order.PrintOrderRepository;
import com.printmate.payment.PaymentStatus;
import com.printmate.pricing.ColorMode;
import com.printmate.pricing.PaperSize;
import com.printmate.pricing.PrintSides;
import com.printmate.testutil.TestPdfHelper;
import com.printmate.user.Role;
import com.printmate.user.User;
import com.printmate.user.UserRepository;
import com.printmate.user.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class PrintMateIntegrationTest {

    @Autowired
    private UserService userService;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private DocumentService documentService;
    @Autowired
    private DocumentRepository documentRepository;
    @Autowired
    private OrderService orderService;
    @Autowired
    private PrintOrderRepository orderRepository;
    @Autowired
    private NotificationRepository notificationRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;

    private User testCustomer1;
    private User testCustomer2;

    @BeforeEach
    void setUp() {
        testCustomer1 = userService.registerCustomer("Alice Test", "alice@test.com", "Secret@123", "+8801711111111");
        testCustomer2 = userService.registerCustomer("Bob Test", "bob@test.com", "Secret@456", "+8801722222222");
    }

    @Test
    @DisplayName("Integration Test 1: Customer registration persists user with BCrypt password hash")
    void testCustomerRegistrationPersistence() {
        User user = userRepository.findByEmailIgnoreCase("alice@test.com").orElse(null);

        assertNotNull(user);
        assertEquals("Alice Test", user.getFullName());
        assertEquals(Role.CUSTOMER, user.getRole());
        assertTrue(user.isEnabled());
        assertNotEquals("Secret@123", user.getPasswordHash());
        assertTrue(passwordEncoder.matches("Secret@123", user.getPasswordHash()));
    }

    @Test
    @DisplayName("Integration Test 2: Valid PDF upload parses pages and persists document metadata")
    void testValidPdfUploadAndPageCount() throws Exception {
        byte[] pdfBytes = TestPdfHelper.createDummyPdf(7);
        MockMultipartFile file = new MockMultipartFile("file", "assignment.pdf", "application/pdf", pdfBytes);

        Document doc = documentService.uploadPdf(file, testCustomer1);

        assertNotNull(doc.getId());
        assertEquals("assignment.pdf", doc.getOriginalFilename());
        assertEquals(7, doc.getPageCount());
        assertEquals(testCustomer1.getId(), doc.getUploadedBy().getId());
        assertTrue(documentRepository.existsById(doc.getId()));
    }

    @Test
    @DisplayName("Integration Test 3: Invalid corrupted PDF file upload is safely rejected")
    void testInvalidPdfRejection() {
        byte[] corruptBytes = "Not a valid PDF header or content".getBytes();
        MockMultipartFile file = new MockMultipartFile("file", "bad.pdf", "application/pdf", corruptBytes);

        assertThrows(Exception.class, () -> documentService.uploadPdf(file, testCustomer1));
    }

    @Test
    @DisplayName("Integration Test 4: Customer cannot access another customer's document or order")
    void testCustomerAuthorizationIsolation() throws Exception {
        byte[] pdfBytes = TestPdfHelper.createDummyPdf(4);
        MockMultipartFile file = new MockMultipartFile("file", "alice_private.pdf", "application/pdf", pdfBytes);
        Document doc1 = documentService.uploadPdf(file, testCustomer1);

        // Bob attempting to download Alice's document must fail
        assertThrows(Exception.class, () -> documentService.loadFileAsResource(doc1.getId(), testCustomer2));

        // Create Alice's order
        PrintOrder order1 = orderService.createOrder(
                testCustomer1, doc1.getId(), ColorMode.BLACK_AND_WHITE,
                PaperSize.A4, PrintSides.SINGLE_SIDED, 1, 4, 1
        );

        // Bob attempting to view Alice's order must fail
        assertThrows(Exception.class, () -> orderService.getOrderAuthorized(order1.getId(), testCustomer2));
    }

    @Test
    @DisplayName("Integration Test 5: Order creation persists order entity and pricing snapshot")
    void testOrderCreationAndPricingSnapshot() throws Exception {
        byte[] pdfBytes = TestPdfHelper.createDummyPdf(10);
        MockMultipartFile file = new MockMultipartFile("file", "thesis.pdf", "application/pdf", pdfBytes);
        Document doc = documentService.uploadPdf(file, testCustomer1);

        PrintOrder order = orderService.createOrder(
                testCustomer1, doc.getId(), ColorMode.BLACK_AND_WHITE,
                PaperSize.A4, PrintSides.SINGLE_SIDED, 1, 10, 1
        );

        assertNotNull(order.getId());
        assertNotNull(order.getOrderNumber());
        assertTrue(order.getOrderNumber().startsWith("PM-"));
        assertEquals(OrderStatus.PENDING, order.getOrderStatus());
        assertEquals(PaymentStatus.UNPAID, order.getPaymentStatus());
        assertEquals(new BigDecimal("3.00"), order.getUnitPrice());
        assertEquals(new BigDecimal("30.00"), order.getTotalPrice());
    }

    @Test
    @DisplayName("Integration Test 6: Complete operator workflow from acceptance to pickup verification and cash payment")
    void testCompleteOperatorWorkflow() throws Exception {
        byte[] pdfBytes = TestPdfHelper.createDummyPdf(5);
        MockMultipartFile file = new MockMultipartFile("file", "lab_report.pdf", "application/pdf", pdfBytes);
        Document doc = documentService.uploadPdf(file, testCustomer1);

        PrintOrder order = orderService.createOrder(
                testCustomer1, doc.getId(), ColorMode.BLACK_AND_WHITE,
                PaperSize.A4, PrintSides.SINGLE_SIDED, 1, 5, 2
        );
        Long orderId = order.getId();

        // 1. Operator accepts
        orderService.acceptOrder(orderId, "operator@printmate.com");
        PrintOrder accepted = orderRepository.findById(orderId).orElseThrow();
        assertEquals(OrderStatus.ACCEPTED, accepted.getOrderStatus());

        // 2. Operator starts printing
        orderService.startPrinting(orderId, "operator@printmate.com");
        PrintOrder printing = orderRepository.findById(orderId).orElseThrow();
        assertEquals(OrderStatus.PRINTING, printing.getOrderStatus());

        // 3. Operator marks ready for pickup & generates secure code
        String plainCode = orderService.markReadyForPickup(orderId, "operator@printmate.com");
        assertNotNull(plainCode);
        assertEquals(6, plainCode.length());

        PrintOrder ready = orderRepository.findById(orderId).orElseThrow();
        assertEquals(OrderStatus.READY_FOR_PICKUP, ready.getOrderStatus());
        assertNotNull(ready.getPickupCodeHash());

        // Verify customer received an in-app notification with the pickup code
        var notifs = notificationRepository.findByUserOrderByCreatedAtDesc(testCustomer1);
        assertFalse(notifs.isEmpty());
        assertTrue(notifs.get(0).getMessage().contains(plainCode));

        // 4. Operator verifies pickup with code and records cash payment
        orderService.verifyPickupAndComplete(orderId, plainCode, "operator@printmate.com");

        PrintOrder completed = orderRepository.findById(orderId).orElseThrow();
        assertEquals(OrderStatus.COMPLETED, completed.getOrderStatus());
        assertEquals(PaymentStatus.PAID, completed.getPaymentStatus());
        assertNotNull(completed.getCompletedAt());
    }
}
