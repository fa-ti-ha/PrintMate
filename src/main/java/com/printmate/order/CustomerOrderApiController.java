package com.printmate.order;

import com.printmate.auth.CustomUserDetails;
import com.printmate.common.dto.OrderDtos.CreateOrderRequest;
import com.printmate.common.dto.OrderDtos.OrderActionReasonRequest;
import com.printmate.common.dto.OrderDtos.OrderResponse;
import com.printmate.common.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/orders")
@Tag(name = "Customer Orders", description = "Order placement, customer tracking, and cancellation")
public class CustomerOrderApiController {

    private final OrderService orderService;
    private final PrintOrderRepository printOrderRepository;

    public CustomerOrderApiController(OrderService orderService, PrintOrderRepository printOrderRepository) {
        this.orderService = orderService;
        this.printOrderRepository = printOrderRepository;
    }

    @PostMapping
    @Operation(summary = "Submit a new print order")
    public ResponseEntity<ApiResponse<OrderResponse>> createOrder(
            @Valid @RequestBody CreateOrderRequest request,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        PrintOrder order = orderService.createOrder(
                userDetails.getUser(),
                request.documentId(),
                request.colorMode(),
                request.paperSize(),
                request.printSides(),
                request.pageStart(),
                request.pageEnd(),
                request.copies()
        );
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Order submitted successfully", OrderResponse.fromEntity(order)));
    }

    @GetMapping("/my")
    @Operation(summary = "List all orders of the logged-in customer")
    public ResponseEntity<ApiResponse<List<OrderResponse>>> getMyOrders(
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        List<OrderResponse> orders = printOrderRepository.findByCustomerOrderByCreatedAtDesc(userDetails.getUser())
                .stream()
                .map(OrderResponse::fromEntity)
                .toList();
        return ResponseEntity.ok(ApiResponse.ok(orders));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get detailed information of a specific order")
    public ResponseEntity<ApiResponse<OrderResponse>> getOrder(
            @PathVariable Long id,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        PrintOrder order = orderService.getOrderAuthorized(id, userDetails.getUser());
        return ResponseEntity.ok(ApiResponse.ok(OrderResponse.fromEntity(order)));
    }

    @PostMapping("/{id}/cancel")
    @Operation(summary = "Cancel an order (only allowed when PENDING)")
    public ResponseEntity<ApiResponse<Void>> cancelOrder(
            @PathVariable Long id,
            @RequestBody(required = false) OrderActionReasonRequest request,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        String reason = (request != null && request.reason() != null && !request.reason().isBlank())
                ? request.reason() : "Cancelled by customer";
        orderService.cancelOrderByCustomer(id, userDetails.getUser(), reason);
        return ResponseEntity.ok(ApiResponse.ok("Order cancelled successfully", null));
    }
}

