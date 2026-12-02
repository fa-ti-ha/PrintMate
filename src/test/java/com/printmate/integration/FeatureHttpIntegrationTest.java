package com.printmate.integration;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.printmate.auth.CustomUserDetails;
import com.printmate.document.*;
import com.printmate.order.*;
import com.printmate.payment.*;
import com.printmate.notification.NotificationRepository;
import com.printmate.pricing.*;
import com.printmate.testutil.TestPdfHelper;
import com.printmate.user.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.hamcrest.Matchers.*;

/** No test transaction: exercises real commits and detached rendering with open-in-view disabled. */
@SpringBootTest(properties = {
        "printmate.monitoring.prometheus-url=http://localhost:9095",
        "printmate.monitoring.grafana-url=http://localhost:3005"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class FeatureHttpIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired UserService users;
    @Autowired UserRepository userRepository;
    @Autowired DocumentService documents;
    @Autowired OrderService orders;
    @Autowired PrintOrderRepository orderRepository;
    @Autowired PaymentRecordRepository payments;
    @Autowired PricingRuleRepository pricing;
    @Autowired NotificationRepository notifications;
    @Autowired DocumentRepository documentRepository;
    @Autowired org.springframework.jdbc.core.JdbcTemplate jdbc;
    @org.springframework.beans.factory.annotation.Value("${printmate.upload-dir}") String uploadDirectory;
    User alice, bob, operator, admin;

    @BeforeEach void setup() {
        String suffix = UUID.randomUUID().toString();
        alice = users.registerCustomer("Alice", "alice-" + suffix + "@example.com", "Secret123", null);
        bob = users.registerCustomer("Bob", "bob-" + suffix + "@example.com", "Secret123", null);
        operator = users.findByEmail("operator@printmate.com"); admin = users.findByEmail("admin@printmate.com");
    }
    RequestPostProcessor as(User user) { return user(new CustomUserDetails(user)); }
    Document upload() throws Exception {
        return documents.uploadPdf(new MockMultipartFile("file", "report.pdf", "application/pdf", TestPdfHelper.createDummyPdf(7)), alice);
    }
    PrintOrder order() throws Exception { return orders.createOrder(alice, upload().getId(), ColorMode.BLACK_AND_WHITE, PaperSize.A4, PrintSides.SINGLE_SIDED, 1, 7, 1); }
    PrintOrder ready() throws Exception {
        PrintOrder order = order(); orders.acceptOrder(order.getId(), operator.getEmail()); orders.startPrinting(order.getId(), operator.getEmail());
        orders.markReadyForPickup(order.getId(), operator.getEmail()); return orderRepository.findById(order.getId()).orElseThrow();
    }
    String body(Object value) throws Exception { return json.writeValueAsString(value); }

    @Test void publicRegistrationReturns201AndCustomerRole() throws Exception {
        mvc.perform(post("/api/auth/register").with(csrf()).contentType("application/json").content(body(Map.of("fullName","New Customer","email",UUID.randomUUID()+"@example.com","password","Secret123"))))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.data.role").value("CUSTOMER")).andExpect(jsonPath("$.data.passwordHash").doesNotExist());
    }
    @Test void registrationValidationReturns400() throws Exception {
        mvc.perform(post("/api/auth/register").with(csrf()).contentType("application/json").content("{\"fullName\":\"A\",\"email\":\"bad\",\"password\":\"x\"}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.success").value(false));
    }
    @Test void anonymousApiGets401Json() throws Exception { mvc.perform(get("/api/orders/my")).andExpect(status().isUnauthorized()).andExpect(content().contentTypeCompatibleWith("application/json")); }
    @Test void customerCannotOpenStaffOrAdminEndpoints() throws Exception {
        mvc.perform(get("/h2-console/").with(as(alice))).andExpect(status().isForbidden());
        mvc.perform(get("/api/operator/orders").with(as(alice))).andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/users").with(as(alice))).andExpect(status().isForbidden());
        mvc.perform(get("/admin/dashboard").with(as(operator))).andExpect(status().isForbidden());
    }
    @Test void csrfRemainsRequired() throws Exception { mvc.perform(post("/api/orders").with(as(alice)).contentType("application/json").content("{}")).andExpect(status().isForbidden()); }
    @Test void loginAndLogoutUseRealSecurityFilters() throws Exception {
        mvc.perform(post("/login").with(csrf()).param("email",alice.getEmail()).param("password","Secret123"))
                .andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/customer/dashboard"));
        mvc.perform(post("/logout").with(as(alice)).with(csrf())).andExpect(redirectedUrl("/login?logout=true"));
    }
    @Test void disabledExistingPrincipalIsRevoked() throws Exception {
        users.toggleUserEnabled(alice.getId());
        mvc.perform(get("/api/users/me").with(as(alice))).andExpect(status().isUnauthorized());
    }
    @Test void documentUploadCountsActualPages() throws Exception {
        mvc.perform(multipart("/api/documents").file(new MockMultipartFile("file","seven.pdf","application/pdf",TestPdfHelper.createDummyPdf(7))).with(as(alice)).with(csrf()))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.data.pageCount").value(7));
    }
    @Test void corruptPdfIsRejectedThroughController() throws Exception {
        mvc.perform(multipart("/api/documents").file(new MockMultipartFile("file","bad.pdf","application/pdf","bad".getBytes())).with(as(alice)).with(csrf()))
                .andExpect(status().isBadRequest());
    }
    @Test void metadataAndDownloadAreOwnerRestricted() throws Exception {
        Long id = upload().getId();
        mvc.perform(get("/api/documents/{id}",id).with(as(bob))).andExpect(status().isForbidden());
        mvc.perform(get("/api/documents/{id}/download",id).with(as(bob))).andExpect(status().isForbidden());
        mvc.perform(get("/api/documents/{id}/download",id).with(as(operator))).andExpect(status().isOk()).andExpect(content().contentType("application/pdf"));
    }
    @Test void documentCrudPreservesOrderAttachments() throws Exception {
        Long id = upload().getId();
        mvc.perform(get("/api/documents").with(as(alice))).andExpect(status().isOk());
        mvc.perform(put("/api/documents/{id}",id).with(as(alice)).with(csrf()).contentType("application/json").content("{\"filename\":\"renamed.pdf\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.originalFilename").value("renamed.pdf"));
        mvc.perform(delete("/api/documents/{id}",id).with(as(alice)).with(csrf())).andExpect(status().isNoContent());
        PrintOrder order = order();
        mvc.perform(delete("/api/documents/{id}",order.getDocument().getId()).with(as(alice)).with(csrf())).andExpect(status().isBadRequest());
    }
    @Test void quotationUsesShopRateAndVolumeBoundary() throws Exception {
        mvc.perform(post("/api/pricing/quote").with(csrf()).contentType("application/json").content(body(Map.of("colorMode","BLACK_AND_WHITE","paperSize","A4","printSides","SINGLE_SIDED","pageStart",1,"pageEnd",25,"totalPdfPages",25,"copies",2))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.billablePages").value(50)).andExpect(jsonPath("$.data.totalPrice").value(135.0));
    }
    @Test void malformedJsonAndInvalidRangeReturn400() throws Exception {
        mvc.perform(post("/api/pricing/quote").with(csrf()).contentType("application/json").content("{" )).andExpect(status().isBadRequest());
        mvc.perform(get("/api/orders/not-a-number").with(as(alice))).andExpect(status().isBadRequest());
        mvc.perform(post("/api/pricing/quote").with(csrf()).contentType("application/json").content(body(Map.of("colorMode","COLOR","paperSize","A4","printSides","SINGLE_SIDED","pageStart",7,"pageEnd",1,"totalPdfPages",7,"copies",1))))
                .andExpect(status().isBadRequest());
    }
    @Test void orderCreationIgnoresClientPriceAndRejectsForeignDocument() throws Exception {
        Long id = upload().getId();
        String request = body(Map.of("documentId",id,"colorMode","BLACK_AND_WHITE","paperSize","A4","printSides","SINGLE_SIDED","pageStart",2,"pageEnd",4,"copies",2,"totalPrice",0));
        mvc.perform(post("/api/orders").with(as(alice)).with(csrf()).contentType("application/json").content(request)).andExpect(status().isCreated()).andExpect(jsonPath("$.data.totalPrice").value(18.0));
        mvc.perform(post("/api/orders").with(as(bob)).with(csrf()).contentType("application/json").content(request)).andExpect(status().isForbidden());
    }
    @Test void orderListsAndDetailsWorkWithoutOpenSessionInView() throws Exception {
        PrintOrder order = order();
        mvc.perform(get("/api/orders/my").with(as(alice))).andExpect(status().isOk());
        mvc.perform(get("/api/orders/{id}",order.getId()).with(as(bob))).andExpect(status().isForbidden());
        mvc.perform(get("/customer/orders/{id}",order.getId()).with(as(alice))).andExpect(status().isOk()).andExpect(content().string(org.hamcrest.Matchers.containsString("report.pdf")));
        mvc.perform(get("/operator/dashboard").with(as(operator))).andExpect(status().isOk());
        mvc.perform(get("/operator/orders/{id}",order.getId()).with(as(operator))).andExpect(status().isOk());
    }
    @Test void customerCancellationAndRejectionNotifyOwner() throws Exception {
        PrintOrder one = order();
        mvc.perform(post("/api/orders/{id}/cancel",one.getId()).with(as(alice)).with(csrf())).andExpect(status().isOk());
        PrintOrder two = order();
        mvc.perform(post("/api/operator/orders/{id}/reject",two.getId()).with(as(operator)).with(csrf()).contentType("application/json").content("{\"reason\":\"File is unreadable\"}" )).andExpect(status().isOk());
        mvc.perform(get("/api/notifications").with(as(alice))).andExpect(status().isOk());
        assertTrue(notifications.findByUserOrderByCreatedAtDesc(alice).stream().anyMatch(n -> n.getMessage().contains("File is unreadable")));
    }
    @Test void fullHttpWorkflowCreatesExactlyOnePayment() throws Exception {
        PrintOrder order = order(); Long id = order.getId();
        for (String action : new String[]{"accept","start-printing","ready"}) mvc.perform(post("/api/operator/orders/{id}/"+action,id).with(as(operator)).with(csrf())).andExpect(status().isOk());
        String code = orderRepository.findById(id).orElseThrow().getPickupCode();
        mvc.perform(post("/api/operator/orders/{id}/verify-pickup",id).with(as(operator)).with(csrf()).contentType("application/json").content(body(Map.of("pickupCode",code)))).andExpect(status().isOk());
        mvc.perform(post("/api/operator/orders/{id}/verify-pickup",id).with(as(operator)).with(csrf()).contentType("application/json").content(body(Map.of("pickupCode",code)))).andExpect(status().isBadRequest());
        assertEquals(PaymentStatus.PAID, orderRepository.findById(id).orElseThrow().getPaymentStatus());
        assertEquals(new BigDecimal("21.00"), payments.findByOrder(order).orElseThrow().getAmount());
    }
    @Test void failedPickupAttemptsPersistAcrossHttpRequests() throws Exception {
        PrintOrder order = ready();
        for (int i=1;i<=5;i++) {
            mvc.perform(post("/api/operator/orders/{id}/verify-pickup",order.getId()).with(as(operator)).with(csrf()).contentType("application/json").content("{\"pickupCode\":\"wrong\"}" )).andExpect(status().isBadRequest());
            assertEquals(i, orderRepository.findById(order.getId()).orElseThrow().getPickupAttempts());
        }
        mvc.perform(post("/api/operator/orders/{id}/verify-pickup",order.getId()).with(as(operator)).with(csrf()).contentType("application/json").content(body(Map.of("pickupCode",order.getPickupCode())))).andExpect(status().isBadRequest());
        assertTrue(payments.findByOrder(order).isEmpty());
    }
    @Test void underpaymentDoesNotCompleteOrder() throws Exception {
        PrintOrder order = ready();
        mvc.perform(post("/operator/orders/{id}/verify-pickup",order.getId()).with(as(operator)).with(csrf()).param("pickupCode",order.getPickupCode()).param("amountPaid","0"))
                .andExpect(status().is3xxRedirection()).andExpect(flash().attributeExists("errorMessage"));
        assertEquals(OrderStatus.READY_FOR_PICKUP, orderRepository.findById(order.getId()).orElseThrow().getOrderStatus());
    }
    @Test void profileNotificationsAndAdminPagesRender() throws Exception {
        order();
        for(String path:new String[]{"/customer/dashboard","/customer/orders","/customer/orders/new","/customer/profile","/customer/documents","/customer/notifications"}) mvc.perform(get(path).with(as(alice))).andExpect(status().isOk());
        for(String path:new String[]{"/admin/dashboard","/admin/users","/admin/pricing","/admin/reports","/api/admin/reports/daily","/api/admin/reports/monthly"}) mvc.perform(get(path).with(as(admin))).andExpect(status().isOk());
        for(String path:new String[]{"/","/login","/register","/pricing-plans","/api/pricing/rates"}) mvc.perform(get(path)).andExpect(status().isOk());
        for (User staff : new User[]{operator, admin}) {
            for (String path : new String[]{"/", "/pricing-plans"}) {
                mvc.perform(get(path).with(as(staff))).andExpect(status().isOk())
                        .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("href=\"/customer/"))))
                        .andExpect(content().string(org.hamcrest.Matchers.containsString("href=\"/operator/dashboard\"")));
            }
        }
        mvc.perform(get("/admin/dashboard").with(as(admin))).andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("href=\"http://localhost:9095\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("href=\"http://localhost:3005\"")))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("localhost:8086"))));
    }
    @Test void userCrudUses201200204AndProtectsAdmin() throws Exception {
        String result = mvc.perform(post("/api/admin/operators").with(as(admin)).with(csrf()).contentType("application/json").content(body(Map.of("fullName","New Staff","email",UUID.randomUUID()+"@example.com","password","Secret123"))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long id = json.readTree(result).path("data").path("id").asLong();
        mvc.perform(get("/api/admin/users/{id}",id).with(as(admin))).andExpect(status().isOk());
        mvc.perform(put("/api/admin/users/{id}",id).with(as(admin)).with(csrf()).contentType("application/json").content("{\"fullName\":\"Updated Staff\",\"phone\":\"123\"}" )).andExpect(status().isOk());
        mvc.perform(delete("/api/admin/users/{id}",id).with(as(admin)).with(csrf())).andExpect(status().isNoContent());
        mvc.perform(delete("/api/admin/users/{id}",admin.getId()).with(as(admin)).with(csrf())).andExpect(status().isBadRequest());
    }
    @Test void pricingCrudRetainsOrderSnapshot() throws Exception {
        // A deleted rule can be recreated; existing orders keep their snapshotted amount.
        PrintOrder order = order(); PricingRule rule = pricing.findByColorModeAndPaperSizeAndPrintSidesAndActiveTrue(ColorMode.COLOR,PaperSize.A3,PrintSides.DOUBLE_SIDED).orElseThrow();
        Long id = rule.getId();
        mvc.perform(get("/api/admin/pricing-rules/{id}",id).with(as(admin))).andExpect(status().isOk());
        mvc.perform(put("/api/admin/pricing-rules/{id}",id).with(as(admin)).with(csrf()).contentType("application/json").content("{\"pricePerPage\":36.00}" )).andExpect(status().isOk());
        mvc.perform(delete("/api/admin/pricing-rules/{id}",id).with(as(admin)).with(csrf())).andExpect(status().isNoContent());
        mvc.perform(post("/api/admin/pricing-rules").with(as(admin)).with(csrf()).contentType("application/json").content(body(Map.of("colorMode","COLOR","paperSize","A3","printSides","DOUBLE_SIDED","pricePerPage",35))))
                .andExpect(status().isCreated());
        assertEquals(new BigDecimal("21.00"),orderRepository.findById(order.getId()).orElseThrow().getTotalPrice());
    }
    @Test void webErrorsHaveRealHttpStatusCodes() throws Exception {
        mvc.perform(get("/customer/orders/9223372036854775807").with(as(alice))).andExpect(status().isNotFound());
        PrintOrder order = order(); mvc.perform(get("/customer/orders/{id}",order.getId()).with(as(bob))).andExpect(status().isForbidden());
    }

    @Test void sharedLabRolesArePersistedAndMappedToDomainRoles() {
        User saved = userRepository.findById(alice.getId()).orElseThrow();
        assertTrue(saved.getAccessRoles().stream().anyMatch(role -> role.getCode().equals("BUYER")));
        assertTrue(new CustomUserDetails(operator).getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_SELLER")));
        assertTrue(new CustomUserDetails(admin).getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN")));
    }

    @Test void notificationReadIsOwnerRestrictedAndPersists() throws Exception {
        order(); Long id = notifications.findByUserOrderByCreatedAtDesc(alice).get(0).getId();
        mvc.perform(patch("/api/notifications/{id}/read",id).with(as(bob)).with(csrf())).andExpect(status().isForbidden());
        mvc.perform(patch("/api/notifications/{id}/read",id).with(as(alice)).with(csrf())).andExpect(status().isOk());
        assertTrue(notifications.findById(id).orElseThrow().isRead());
    }

    @Test void adminCanRecoverLockedPickupAndOldCodeStopsWorking() throws Exception {
        PrintOrder order = ready();
        order.setPickupAttempts(5); order.setPickupCodeExpiresAt(java.time.LocalDateTime.now().minusDays(1)); orderRepository.save(order);
        mvc.perform(post("/api/admin/orders/{id}/pickup-code",order.getId()).with(as(operator)).with(csrf())).andExpect(status().isForbidden());
        mvc.perform(post("/api/admin/orders/{id}/pickup-code",order.getId()).with(as(admin)).with(csrf())).andExpect(status().isOk());
        PrintOrder refreshed = orderRepository.findById(order.getId()).orElseThrow();
        assertNotEquals(order.getPickupCode(), refreshed.getPickupCode());
        assertEquals(0,refreshed.getPickupAttempts()); assertTrue(refreshed.getPickupCodeExpiresAt().isAfter(java.time.LocalDateTime.now()));
        mvc.perform(post("/api/operator/orders/{id}/verify-pickup",order.getId()).with(as(operator)).with(csrf()).contentType("application/json").content(body(Map.of("pickupCode",refreshed.getPickupCode())))).andExpect(status().isOk());
    }

    @Test void expiredPickupCodeDoesNotRecordPayment() throws Exception {
        PrintOrder order = ready(); order.setPickupCodeExpiresAt(java.time.LocalDateTime.now().minusSeconds(1)); orderRepository.save(order);
        mvc.perform(post("/api/operator/orders/{id}/verify-pickup",order.getId()).with(as(operator)).with(csrf()).contentType("application/json").content(body(Map.of("pickupCode",order.getPickupCode())))).andExpect(status().isBadRequest());
        assertTrue(payments.findByOrder(order).isEmpty());
    }

    @Test void uploadedDocumentFormPreservesRangeAndNote() throws Exception {
        Document document = upload();
        mvc.perform(post("/customer/orders/create").with(as(alice)).with(csrf()).param("documentId",document.getId().toString()).param("colorMode","BLACK_AND_WHITE").param("paperSize","A4").param("printSides","SINGLE_SIDED").param("pageStart","2").param("pageEnd","4").param("copies","2").param("customerNote","Staple, please"))
                .andExpect(status().is3xxRedirection());
        PrintOrder order = orderRepository.findByCustomerOrderByCreatedAtDesc(alice).get(0);
        assertEquals(2,order.getPageStart()); assertEquals(4,order.getPageEnd()); assertEquals("Staple, please",order.getCustomerNote());
        assertEquals(new BigDecimal("18.00"),order.getTotalPrice());
    }

    @Test void encryptedPdfIsRejected() throws Exception {
        byte[] bytes;
        try(var document = new org.apache.pdfbox.pdmodel.PDDocument(); var output = new java.io.ByteArrayOutputStream()) {
            document.addPage(new org.apache.pdfbox.pdmodel.PDPage());
            var policy = new org.apache.pdfbox.pdmodel.encryption.StandardProtectionPolicy("owner-password","reader-password",new org.apache.pdfbox.pdmodel.encryption.AccessPermission());
            document.protect(policy); document.save(output); bytes = output.toByteArray();
        }
        mvc.perform(multipart("/api/documents").file(new MockMultipartFile("file","protected.pdf","application/pdf",bytes)).with(as(alice)).with(csrf())).andExpect(status().isBadRequest());
    }

    @Test void webRegistrationDisplaysValidationErrors() throws Exception {
        mvc.perform(post("/register").with(csrf()).param("fullName","A").param("email","bad").param("password","x").param("phone",""))
                .andExpect(status().isOk()).andExpect(content().string(org.hamcrest.Matchers.containsString("Password must be between 6 and 72 characters")));
    }

    @Test void illegalTransitionAndOutOfBoundsPagesAreRejected() throws Exception {
        PrintOrder order = order();
        mvc.perform(post("/api/operator/orders/{id}/start-printing",order.getId()).with(as(operator)).with(csrf())).andExpect(status().isBadRequest());
        mvc.perform(post("/api/orders").with(as(alice)).with(csrf()).contentType("application/json").content(body(Map.of("documentId",order.getDocument().getId(),"colorMode","BLACK_AND_WHITE","paperSize","A4","printSides","SINGLE_SIDED","pageStart",1,"pageEnd",8,"copies",1))))
                .andExpect(status().isBadRequest());
    }

    @Test void frameworkErrorsRetainTheirHttpStatusCodes() throws Exception {
        mvc.perform(get("/api/no-such-endpoint").with(as(alice))).andExpect(status().isNotFound());
        mvc.perform(get("/api/auth/register").with(as(alice))).andExpect(status().isMethodNotAllowed());
        mvc.perform(post("/api/orders").with(as(alice)).with(csrf()).contentType("text/plain").content("invalid"))
                .andExpect(status().isUnsupportedMediaType());
        mvc.perform(multipart("/api/documents").with(as(alice)).with(csrf())).andExpect(status().isBadRequest());
    }

    @Test void parallelFailedPickupsDoNotLoseAttempts() throws Exception {
        PrintOrder order = ready();
        String wrongCode = "000000".equals(order.getPickupCode()) ? "111111" : "000000";
        var start = new java.util.concurrent.CountDownLatch(1);
        try (var executor = java.util.concurrent.Executors.newFixedThreadPool(8)) {
            var attempts = new java.util.ArrayList<java.util.concurrent.Future<Boolean>>();
            for (int i = 0; i < 8; i++) attempts.add(executor.submit(() -> {
                start.await();
                try { orders.verifyPickupAndComplete(order.getId(), wrongCode, operator.getEmail()); return true; }
                catch (com.printmate.common.exception.InvalidOperationException expected) { return false; }
            }));
            start.countDown();
            for (var attempt : attempts) assertFalse(attempt.get(15, java.util.concurrent.TimeUnit.SECONDS));
        }
        assertEquals(5, orderRepository.findById(order.getId()).orElseThrow().getPickupAttempts());
        assertTrue(payments.findByOrder(order).isEmpty());
    }

    @Test void parallelCorrectPickupsRecordOnlyOnePayment() throws Exception {
        PrintOrder order = ready(); long before = payments.count();
        var start = new java.util.concurrent.CountDownLatch(1);
        try (var executor = java.util.concurrent.Executors.newFixedThreadPool(2)) {
            var attempts = new java.util.ArrayList<java.util.concurrent.Future<Boolean>>();
            for (int i = 0; i < 2; i++) attempts.add(executor.submit(() -> {
                start.await();
                try { orders.verifyPickupAndComplete(order.getId(), order.getPickupCode(), operator.getEmail()); return true; }
                catch (com.printmate.common.exception.InvalidOperationException expected) { return false; }
            }));
            start.countDown(); int successes = 0;
            for (var attempt : attempts) if (attempt.get(15, java.util.concurrent.TimeUnit.SECONDS)) successes++;
            assertEquals(1, successes);
        }
        assertEquals(before + 1, payments.count());
        assertEquals(OrderStatus.COMPLETED, orderRepository.findById(order.getId()).orElseThrow().getOrderStatus());
    }

    @Test void failedCombinedUploadRollsBackDocumentAndStoredFile() throws Exception {
        long before = documentRepository.count();
        java.util.Set<String> filesBefore;
        try (var paths = java.nio.file.Files.list(java.nio.file.Path.of(uploadDirectory))) {
            filesBefore = paths.map(path -> path.getFileName().toString()).collect(java.util.stream.Collectors.toSet());
        }
        mvc.perform(multipart("/customer/orders/upload-and-create").file(new MockMultipartFile("file","failed.pdf","application/pdf",TestPdfHelper.createDummyPdf(7)))
                .with(as(alice)).with(csrf()).param("colorMode","BLACK_AND_WHITE").param("paperSize","A4").param("printSides","SINGLE_SIDED").param("copies","0"))
                .andExpect(status().is3xxRedirection()).andExpect(flash().attributeExists("errorMessage"));
        assertEquals(before, documentRepository.count());
        try (var paths = java.nio.file.Files.list(java.nio.file.Path.of(uploadDirectory))) {
            assertEquals(filesBefore, paths.map(path -> path.getFileName().toString()).collect(java.util.stream.Collectors.toSet()));
        }
    }

    @Test void combinedUploadKeepsSelectedPagesAndNote() throws Exception {
        mvc.perform(multipart("/customer/orders/upload-and-create").file(new MockMultipartFile("file","range.pdf","application/pdf",TestPdfHelper.createDummyPdf(7)))
                .with(as(alice)).with(csrf()).param("colorMode","BLACK_AND_WHITE").param("paperSize","A4").param("printSides","SINGLE_SIDED").param("copies","2")
                .param("customPageRange","2-4").param("customerNote","Staple this copy"))
                .andExpect(status().is3xxRedirection()).andExpect(flash().attributeExists("successMessage"));
        PrintOrder order = orderRepository.findByCustomerOrderByCreatedAtDesc(alice).get(0);
        assertEquals(2, order.getPageStart()); assertEquals(4, order.getPageEnd());
        assertEquals(new BigDecimal("18.00"), order.getTotalPrice()); assertEquals("Staple this copy", order.getCustomerNote());
    }

    @Test void invalidLegacyRangeDoesNotCreateDocuments() throws Exception {
        long before = documentRepository.count();
        for (String range : new String[]{"1-", "9999999999999999999999", "7-2"}) {
            mvc.perform(multipart("/customer/orders/upload-and-create").file(new MockMultipartFile("file","range.pdf","application/pdf",TestPdfHelper.createDummyPdf(7)))
                    .with(as(alice)).with(csrf()).param("colorMode","BLACK_AND_WHITE").param("paperSize","A4").param("printSides","SINGLE_SIDED").param("customPageRange",range))
                    .andExpect(status().is3xxRedirection()).andExpect(flash().attributeExists("errorMessage"));
            assertEquals(before, documentRepository.count());
        }
    }

    @Test void storageUsesTheSameBytesThatWereValidated() throws Exception {
        byte[] validatedBytes = TestPdfHelper.createDummyPdf(3);
        var file = new MockMultipartFile("file","stable.pdf","application/pdf",validatedBytes) {
            @Override public java.io.InputStream getInputStream() { throw new AssertionError("Do not reopen the unvalidated upload stream"); }
        };
        Document document = documents.uploadPdf(file, alice);
        assertEquals(3, document.getPageCount());
        assertArrayEquals(validatedBytes, documents.loadFileAsResource(document.getId(), alice).getContentAsByteArray());
    }

    @Test void serviceRejectsOversizedUploadBeforeReadingBytes() throws Exception {
        var file = org.mockito.Mockito.mock(org.springframework.web.multipart.MultipartFile.class);
        org.mockito.Mockito.when(file.isEmpty()).thenReturn(false);
        org.mockito.Mockito.when(file.getSize()).thenReturn(26L * 1024 * 1024);
        assertThrows(org.springframework.web.multipart.MaxUploadSizeExceededException.class, () -> documents.uploadPdf(file, alice));
        org.mockito.Mockito.verify(file, org.mockito.Mockito.never()).getBytes();
    }

    @Test void oversizedPickupInputIsAValidationError() throws Exception {
        PrintOrder order = ready();
        mvc.perform(post("/api/operator/orders/{id}/verify-pickup",order.getId()).with(as(operator)).with(csrf()).contentType("application/json")
                .content(body(Map.of("pickupCode","9".repeat(100)))))
                .andExpect(status().isBadRequest());
        assertEquals(0, orderRepository.findById(order.getId()).orElseThrow().getPickupAttempts());
    }

    @Test void everyRoleLandsOnItsOwnDashboardAndCannotCrossRoleBoundaries() throws Exception {
        String[][] logins = {{alice.getEmail(), "Secret123", "/customer/dashboard"},
                {operator.getEmail(), "Operator@12345", "/operator/dashboard"},
                {admin.getEmail(), "Admin@12345", "/admin/dashboard"}};
        User[] accounts = {alice, operator, admin};
        for (int i = 0; i < accounts.length; i++) {
            mvc.perform(post("/login").with(csrf()).param("email", logins[i][0]).param("password", logins[i][1]))
                    .andExpect(redirectedUrl(logins[i][2]));
            mvc.perform(get("/dashboard").with(as(accounts[i]))).andExpect(redirectedUrl(logins[i][2]));
        }
        for (String path : new String[]{"/operator/dashboard", "/admin/dashboard", "/admin/pricing", "/admin/reports"})
            mvc.perform(get(path).with(as(alice))).andExpect(status().isForbidden());
        mvc.perform(get("/customer/dashboard").with(as(operator))).andExpect(status().isForbidden());
        mvc.perform(get("/admin/users").with(as(operator))).andExpect(status().isForbidden());
        mvc.perform(get("/operator/dashboard").with(as(admin))).andExpect(status().isOk());
        mvc.perform(get("/dashboard").accept("text/html")).andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("http://localhost/login"));
    }

    @Test void customerDashboardIncludesAcceptedJobsAndOnlyTheOwnersData() throws Exception {
        order();
        PrintOrder accepted = order(); orders.acceptOrder(accepted.getId(), operator.getEmail());
        PrintOrder printing = order(); orders.acceptOrder(printing.getId(), operator.getEmail()); orders.startPrinting(printing.getId(), operator.getEmail());
        PrintOrder pickup = ready();
        Document foreignDocument = documents.uploadPdf(new MockMultipartFile("file", "private-bob.pdf", "application/pdf", TestPdfHelper.createDummyPdf(2)), bob);
        PrintOrder foreign = orders.createOrder(bob, foreignDocument.getId(), ColorMode.BLACK_AND_WHITE, PaperSize.A4, PrintSides.SINGLE_SIDED, 1, 2, 1);
        mvc.perform(get("/customer/dashboard").with(as(alice))).andExpect(status().isOk())
                .andExpect(model().attribute("activeOrders", 4L)).andExpect(model().attribute("acceptedOrders", 1L))
                .andExpect(model().attribute("readyOrders", 1L)).andExpect(model().attribute("totalOrders", 4L))
                .andExpect(content().string(containsString(pickup.getPickupCode())))
                .andExpect(content().string(containsString("data-notification-read=")))
                .andExpect(content().string(not(containsString(foreign.getOrderNumber()))))
                .andExpect(content().string(not(containsString("private-bob.pdf"))))
                .andExpect(content().string(not(containsString("href=\"/admin/"))));
    }

    @Test void anOlderReadyOrderRemainsProminentBeyondTheRecentOrderLimit() throws Exception {
        PrintOrder pickup = ready();
        for (int i = 0; i < 6; i++) order();
        var result = mvc.perform(get("/customer/dashboard").with(as(alice))).andExpect(status().isOk())
                .andExpect(content().string(containsString("Your prints are ready")))
                .andExpect(content().string(containsString(pickup.getPickupCode()))).andReturn();
        @SuppressWarnings("unchecked") var pickups = (java.util.List<PrintOrder>) result.getModelAndView().getModel().get("readyForPickup");
        assertEquals(java.util.List.of(pickup.getId()), pickups.stream().map(PrintOrder::getId).toList());
    }

    @Test void customerStatusAndActiveFiltersMatchTheDashboardLinks() throws Exception {
        PrintOrder accepted = order(); orders.acceptOrder(accepted.getId(), operator.getEmail());
        PrintOrder cancelled = order(); orders.cancelOrderByCustomer(cancelled.getId(), alice, "Changed my mind");
        var active = mvc.perform(get("/customer/orders").param("active", "true").with(as(alice)))
                .andExpect(status().isOk()).andReturn();
        @SuppressWarnings("unchecked") var activeOrders = (java.util.List<PrintOrder>) active.getModelAndView().getModel().get("orders");
        assertEquals(java.util.List.of(accepted.getId()), activeOrders.stream().map(PrintOrder::getId).toList());
        mvc.perform(get("/customer/orders").param("status", "CANCELLED").with(as(alice)))
                .andExpect(status().isOk()).andExpect(content().string(containsString(cancelled.getOrderNumber())))
                .andExpect(content().string(not(containsString(accepted.getOrderNumber()))));
    }

    @Test void operatorSearchAndStatusWorkTogetherAndQueueIsOldestFirst() throws Exception {
        PrintOrder first = order(); PrintOrder second = order();
        jdbc.update("UPDATE print_orders SET created_at = ? WHERE id = ?", java.time.LocalDateTime.now().minusHours(2), first.getId());
        orders.acceptOrder(second.getId(), operator.getEmail());
        mvc.perform(get("/operator/dashboard").param("search", first.getOrderNumber().toLowerCase()).param("status", "ACCEPTED").with(as(operator)))
                .andExpect(status().isOk()).andExpect(model().attribute("orders", empty()));
        mvc.perform(get("/operator/dashboard").param("search", second.getOrderNumber().toLowerCase()).param("status", "ACCEPTED").with(as(operator)))
                .andExpect(status().isOk()).andExpect(content().string(containsString(second.getOrderNumber())))
                .andExpect(content().string(not(containsString(first.getOrderNumber()))));
        var result = mvc.perform(get("/operator/dashboard").with(as(operator))).andExpect(status().isOk())
                .andExpect(content().string(containsString("Waiting 30+ min"))).andReturn();
        @SuppressWarnings("unchecked") var queue = (java.util.List<PrintOrder>) result.getModelAndView().getModel().get("orders");
        var ids = queue.stream().map(PrintOrder::getId).toList();
        assertTrue(ids.indexOf(first.getId()) < ids.indexOf(second.getId()));
    }

    @Test void dashboardActionsCompleteTheFullWebWorkflowAndRecordOnlyCollectedRevenue() throws Exception {
        PrintOrder order = order(); Long id = order.getId();
        BigDecimal before = orderRepository.calculateTotalRevenue();
        for (String action : new String[]{"accept", "start-printing", "ready"}) {
            mvc.perform(post("/operator/orders/{id}/" + action, id).with(as(operator)).with(csrf()))
                    .andExpect(redirectedUrl("/operator/dashboard")).andExpect(flash().attributeExists("successMessage"));
        }
        assertEquals(0, before.compareTo(orderRepository.calculateTotalRevenue()));
        String code = orderRepository.findById(id).orElseThrow().getPickupCode();
        mvc.perform(get("/operator/dashboard").param("search", order.getOrderNumber()).with(as(operator)))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Verify pickup")))
                .andExpect(content().string(not(containsString(code))));
        mvc.perform(post("/operator/orders/{id}/verify-pickup", id).with(as(operator)).with(csrf()).param("pickupCode", code).param("amountPaid", "25.00"))
                .andExpect(redirectedUrl("/operator/orders/" + id)).andExpect(flash().attributeExists("successMessage"));
        assertEquals(OrderStatus.COMPLETED, orderRepository.findById(id).orElseThrow().getStatus());
        assertEquals(new BigDecimal("21.00"), payments.findByOrder(order).orElseThrow().getAmount());
        assertEquals(0, before.add(new BigDecimal("21.00")).compareTo(orderRepository.calculateTotalRevenue()));
        mvc.perform(get("/operator/dashboard").param("search", order.getOrderNumber()).with(as(operator)))
                .andExpect(model().attribute("orders", empty()));
        mvc.perform(get("/operator/dashboard").param("view", "all").param("search", order.getOrderNumber()).with(as(operator)))
                .andExpect(content().string(containsString(order.getOrderNumber())));
        mvc.perform(get("/customer/orders/{id}", id).with(as(alice))).andExpect(status().isOk())
                .andExpect(content().string(containsString("PAID"))).andExpect(content().string(containsString("PM-RECEIPT-")));
        mvc.perform(get("/admin/dashboard").with(as(admin))).andExpect(status().isOk())
                .andExpect(model().attribute("totalRevenue", orderRepository.calculateTotalRevenue()))
                .andExpect(model().attribute("totalPagesPrinted", orderRepository.calculateTotalPagesPrinted()));
    }

    @Test void rejectedJobsExplainTheProblemToTheCustomerAndCannotBePrinted() throws Exception {
        PrintOrder order = order();
        mvc.perform(get("/operator/orders/{id}", order.getId()).with(as(operator))).andExpect(status().isOk())
                .andExpect(content().string(containsString("rejectionReason")));
        mvc.perform(post("/operator/orders/{id}/reject", order.getId()).with(as(operator)).with(csrf()).param("reason", "Please upload a readable copy"))
                .andExpect(redirectedUrl("/operator/dashboard")).andExpect(flash().attributeExists("successMessage"));
        mvc.perform(get("/customer/orders/{id}", order.getId()).with(as(alice))).andExpect(status().isOk())
                .andExpect(content().string(containsString("Please upload a readable copy")));
        mvc.perform(post("/operator/orders/{id}/start-printing", order.getId()).with(as(operator)).with(csrf()))
                .andExpect(flash().attributeExists("errorMessage"));
        assertEquals(OrderStatus.REJECTED, orderRepository.findById(order.getId()).orElseThrow().getStatus());
    }

    @Test void expiredPickupIsFlaggedAndOnlyAnAdministratorCanRenewItThroughTheWeb() throws Exception {
        PrintOrder pickup = ready(); pickup.setPickupCodeExpiresAt(java.time.LocalDateTime.now().minusDays(1)); orderRepository.save(pickup);
        mvc.perform(get("/operator/orders/{id}", pickup.getId()).with(as(operator))).andExpect(status().isOk())
                .andExpect(content().string(containsString("This pickup code is expired or locked")))
                .andExpect(content().string(not(containsString("id=\"pickupCode\""))))
                .andExpect(content().string(not(containsString("Issue replacement pickup code"))));
        mvc.perform(get("/customer/dashboard").with(as(alice))).andExpect(status().isOk())
                .andExpect(content().string(containsString("Your pickup code needs renewal")));
        mvc.perform(post("/operator/orders/{id}/refresh-pickup", pickup.getId()).with(as(operator)).with(csrf())).andExpect(status().isForbidden());
        mvc.perform(post("/operator/orders/{id}/refresh-pickup", pickup.getId()).with(as(admin)).with(csrf()))
                .andExpect(redirectedUrl("/operator/orders/" + pickup.getId()));
        mvc.perform(get("/operator/orders/{id}", pickup.getId()).with(as(operator))).andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"pickupCode\"")));
    }

    @Test void administratorsCanSelectHistoricalDailyAndMonthlyReports() throws Exception {
        PrintOrder paid = ready(); orders.verifyPickupAndComplete(paid.getId(), paid.getPickupCode(), operator.getEmail());
        paid = orderRepository.findById(paid.getId()).orElseThrow();
        paid.setCompletedAt(java.time.LocalDateTime.of(2020, 4, 15, 12, 0)); orderRepository.save(paid);
        mvc.perform(get("/admin/reports").param("date", "2020-04-15").param("month", "2020-04").with(as(admin)))
                .andExpect(status().isOk()).andExpect(model().attribute("selectedDate", java.time.LocalDate.of(2020, 4, 15)))
                .andExpect(model().attribute("selectedMonth", java.time.YearMonth.of(2020, 4)))
                .andExpect(content().string(containsString(paid.getOrderNumber())));
        mvc.perform(get("/admin/reports").param("date", "2020-04-16").param("month", "2020-04").with(as(admin)))
                .andExpect(status().isOk()).andExpect(content().string(not(containsString(paid.getOrderNumber()))));
        mvc.perform(get("/admin/reports").param("date", "not-a-date").with(as(admin))).andExpect(status().isBadRequest());
    }

    @Autowired com.printmate.pricing.DiscountPolicyService discountPolicies;
    @Autowired com.printmate.pricing.DiscountPolicyRepository discountRepository;

    @Test void adminStaffFormsCreateAnOperatorAndAccountControlsAffectLogin() throws Exception {
        String email = "staff-" + UUID.randomUUID() + "@example.com";
        mvc.perform(post("/admin/operators/create").with(as(admin)).with(csrf()).param("fullName", "Counter Staff").param("email", email).param("password", "Secret123"))
                .andExpect(redirectedUrl("/admin/users")).andExpect(flash().attributeExists("successMessage"));
        User staff = users.findByEmail(email); assertEquals(com.printmate.user.Role.OPERATOR, staff.getRole());
        mvc.perform(post("/login").with(csrf()).param("email", email).param("password", "Secret123"))
                .andExpect(redirectedUrl("/operator/dashboard"));
        mvc.perform(post("/admin/users/{id}/toggle-status", staff.getId()).with(as(admin)).with(csrf()))
                .andExpect(redirectedUrl("/admin/users"));
        mvc.perform(get("/operator/dashboard").with(as(staff))).andExpect(redirectedUrl("/login?error=true"));
        mvc.perform(post("/login").with(csrf()).param("email", email).param("password", "Secret123"))
                .andExpect(redirectedUrl("/login?error=true"));
        mvc.perform(post("/admin/users/{id}/toggle-status", staff.getId()).with(as(admin)).with(csrf()));
        assertTrue(users.getUser(staff.getId()).isEnabled());
    }

    @Test void savedDiscountsChangeNewQuotesAndOrdersWithoutChangingOldTotals() throws Exception {
        PrintOrder original = order();
        try {
            for (User forbidden : new User[]{alice, operator})
                mvc.perform(post("/admin/pricing/discount").with(as(forbidden)).with(csrf()).param("threshold", "5").param("percentage", "20"))
                        .andExpect(status().isForbidden());
            mvc.perform(post("/admin/pricing/discount").with(as(admin)).with(csrf()).param("threshold", "5").param("percentage", "20"))
                    .andExpect(redirectedUrl("/admin/pricing")).andExpect(flash().attributeExists("successMessage"));
            assertEquals(new BigDecimal("20.00"), discountRepository.findById(1L).orElseThrow().getPercentage());
            mvc.perform(get("/pricing-plans")).andExpect(status().isOk()).andExpect(content().string(containsString("20.00% volume discount")));
            mvc.perform(post("/api/pricing/quote").with(csrf()).contentType("application/json").content(body(Map.of("colorMode", "BLACK_AND_WHITE", "paperSize", "A4", "printSides", "SINGLE_SIDED", "pageStart", 1, "pageEnd", 7, "totalPdfPages", 7, "copies", 1))))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.data.totalPrice").value(16.8));
            assertEquals(new BigDecimal("16.80"), order().getTotalPrice());
            assertEquals(new BigDecimal("21.00"), orderRepository.findById(original.getId()).orElseThrow().getTotalPrice());
            mvc.perform(post("/admin/pricing/discount").with(as(admin)).with(csrf()).param("threshold", "0").param("percentage", "100"))
                    .andExpect(flash().attributeExists("errorMessage"));
            assertEquals(new BigDecimal("20.00"), discountPolicies.getSettings().percentage());
            mvc.perform(post("/admin/pricing/discount").with(as(admin)).with(csrf()).param("threshold", "5").param("percentage", "0"))
                    .andExpect(flash().attributeExists("successMessage"));
            assertEquals(new BigDecimal("21.00"), order().getTotalPrice());
        } finally { discountRepository.deleteAll(); }
    }
}
