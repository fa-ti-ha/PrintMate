package com.printmate.admin;

import com.printmate.auth.CustomUserDetails;
import com.printmate.common.dto.AuthDtos.RegisterRequest;
import com.printmate.common.dto.AuthDtos.UserResponse;
import com.printmate.common.dto.AuthDtos.ProfileUpdateRequest;
import com.printmate.common.dto.PricingDtos.PricingRuleCreateRequest;
import com.printmate.common.dto.OrderDtos.OrderResponse;
import com.printmate.common.dto.PricingDtos.PricingRuleResponse;
import com.printmate.common.dto.PricingDtos.PricingRuleUpdateRequest;
import com.printmate.common.response.ApiResponse;
import com.printmate.order.PrintOrder;
import com.printmate.order.PrintOrderRepository;
import com.printmate.order.OrderService;
import com.printmate.pricing.PricingRule;
import com.printmate.pricing.PricingService;
import com.printmate.user.User;
import com.printmate.user.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/admin")
@Tag(name = "Administrator Operations", description = "User management, pricing administration, and financial reports")
public class AdminApiController {

    private final UserService userService;
    private final PricingService pricingService;
    private final PrintOrderRepository printOrderRepository;
    private final OrderService orderService;

    public AdminApiController(UserService userService,
                              PricingService pricingService,
                              PrintOrderRepository printOrderRepository, OrderService orderService) {
        this.userService = userService;
        this.pricingService = pricingService;
        this.printOrderRepository = printOrderRepository;
        this.orderService = orderService;
    }

    @GetMapping("/users")
    @Operation(summary = "List all registered users")
    public ResponseEntity<ApiResponse<List<UserResponse>>> getAllUsers() {
        List<UserResponse> users = userService.getAllUsers().stream()
                .map(UserResponse::fromEntity)
                .toList();
        return ResponseEntity.ok(ApiResponse.ok(users));
    }

    @PostMapping("/orders/{id}/pickup-code")
    public ResponseEntity<ApiResponse<Void>> refreshPickupCode(@PathVariable Long id, @AuthenticationPrincipal CustomUserDetails principal) {
        // Admin routes are restricted in SecurityConfig.
        // Recovery sends the new code only to the customer's notification and order page.
        orderService.refreshPickupCode(id, principal.getUsername());
        return ResponseEntity.ok(ApiResponse.ok("Replacement pickup code sent to customer", null));
    }

    @PostMapping("/operators")
    @Operation(summary = "Create a new shop operator account")
    public ResponseEntity<ApiResponse<UserResponse>> createOperator(@Valid @RequestBody RegisterRequest request) {
        User operator = userService.createOperator(
                request.fullName(),
                request.email(),
                request.password(),
                request.phone()
        );
        return ResponseEntity.status(201).body(ApiResponse.ok("Operator account created successfully", UserResponse.fromEntity(operator)));
    }

    @GetMapping("/users/{id}")
    public ResponseEntity<ApiResponse<UserResponse>> getUser(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.ok(UserResponse.fromEntity(userService.getUser(id))));
    }

    @PutMapping("/users/{id}")
    public ResponseEntity<ApiResponse<UserResponse>> updateUser(@PathVariable Long id, @Valid @RequestBody ProfileUpdateRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(UserResponse.fromEntity(userService.updateProfile(id, request.fullName(), request.phone()))));
    }

    @DeleteMapping("/users/{id}")
    public ResponseEntity<Void> deleteUser(@PathVariable Long id) {
        userService.deleteUser(id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/pricing-rules")
    public ResponseEntity<ApiResponse<List<PricingRuleResponse>>> pricingRules() {
        return ResponseEntity.ok(ApiResponse.ok(pricingService.getAllRules().stream().map(PricingRuleResponse::fromEntity).toList()));
    }

    @GetMapping("/pricing-rules/{id}")
    public ResponseEntity<ApiResponse<PricingRuleResponse>> pricingRule(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.ok(PricingRuleResponse.fromEntity(pricingService.getRule(id))));
    }

    @PostMapping("/pricing-rules")
    public ResponseEntity<ApiResponse<PricingRuleResponse>> createPricingRule(@Valid @RequestBody PricingRuleCreateRequest request,
            @AuthenticationPrincipal CustomUserDetails principal) {
        return ResponseEntity.status(201).body(ApiResponse.ok(PricingRuleResponse.fromEntity(pricingService.createRule(
                request.colorMode(), request.paperSize(), request.printSides(), request.pricePerPage(), principal.getUsername()))));
    }

    @DeleteMapping("/pricing-rules/{id}")
    public ResponseEntity<Void> deletePricingRule(@PathVariable Long id) {
        pricingService.deleteRule(id);
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/pricing-rules/{id}")
    @Operation(summary = "Update price-per-page for a pricing rule")
    public ResponseEntity<ApiResponse<PricingRuleResponse>> updatePricingRule(
            @PathVariable Long id,
            @Valid @RequestBody PricingRuleUpdateRequest request,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        PricingRule updated = pricingService.updateRulePrice(id, request.pricePerPage(), userDetails.getUsername());
        return ResponseEntity.ok(ApiResponse.ok("Pricing rule updated", PricingRuleResponse.fromEntity(updated)));
    }

    @GetMapping("/reports/daily")
    @Operation(summary = "Get daily revenue and completed orders report")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getDailyReport() {
        LocalDateTime startOfDay = LocalDate.now().atStartOfDay();
        LocalDateTime endOfDay = LocalDate.now().atTime(LocalTime.MAX);

        BigDecimal revenue = printOrderRepository.calculateRevenueBetween(startOfDay, endOfDay);
        List<PrintOrder> orders = printOrderRepository.findCompletedPaidOrdersBetween(startOfDay, endOfDay);

        Map<String, Object> report = Map.of(
                "date", LocalDate.now().toString(),
                "completedOrdersCount", orders.size(),
                "totalRevenue", revenue != null ? revenue : BigDecimal.ZERO,
                "currency", "BDT",
                "orders", orders.stream().map(OrderResponse::fromEntity).toList()
        );
        return ResponseEntity.ok(ApiResponse.ok(report));
    }

    @GetMapping("/reports/monthly")
    @Operation(summary = "Get monthly revenue and completed orders report")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getMonthlyReport() {
        LocalDate now = LocalDate.now();
        LocalDateTime startOfMonth = now.withDayOfMonth(1).atStartOfDay();
        LocalDateTime endOfMonth = now.withDayOfMonth(now.lengthOfMonth()).atTime(LocalTime.MAX);

        BigDecimal revenue = printOrderRepository.calculateRevenueBetween(startOfMonth, endOfMonth);
        List<PrintOrder> orders = printOrderRepository.findCompletedPaidOrdersBetween(startOfMonth, endOfMonth);

        Map<String, Object> report = Map.of(
                "month", now.getMonth().name() + " " + now.getYear(),
                "completedOrdersCount", orders.size(),
                "totalRevenue", revenue != null ? revenue : BigDecimal.ZERO,
                "currency", "BDT",
                "orders", orders.stream().map(OrderResponse::fromEntity).toList()
        );
        return ResponseEntity.ok(ApiResponse.ok(report));
    }
}
