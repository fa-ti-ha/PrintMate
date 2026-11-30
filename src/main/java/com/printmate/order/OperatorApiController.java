package com.printmate.order;

import com.printmate.auth.CustomUserDetails;
import com.printmate.common.dto.OrderDtos.OrderActionReasonRequest;
import com.printmate.common.dto.OrderDtos.OrderResponse;
import com.printmate.common.dto.OrderDtos.PickupVerificationRequest;
import com.printmate.common.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/operator")
@Tag(name = "Operator Operations", description = "Order queue management, printing workflow, and pickup verification")
public class OperatorApiController {

    private final OrderService orderService;
    private final PrintOrderRepository printOrderRepository;

    public OperatorApiController(OrderService orderService, PrintOrderRepository printOrderRepository) {
        this.orderService = orderService;
        this.printOrderRepository = printOrderRepository;
    }

    @GetMapping("/orders")
    @Operation(summary = "Get order queue with optional status filter")
    public ResponseEntity<ApiResponse<List<OrderResponse>>> getOrders(
            @RequestParam(required = false) OrderStatus status) {
        List<PrintOrder> orders = (status != null)
                ? printOrderRepository.findByOrderStatusOrderByCreatedAtAsc(status)
                : printOrderRepository.findAllByOrderByCreatedAtDesc();

        return ResponseEntity.ok(ApiResponse.ok(orders.stream().map(OrderResponse::fromEntity).toList()));
    }

    @PostMapping("/orders/{id}/accept")
    @Operation(summary = "Accept a pending order")
    public ResponseEntity<ApiResponse<Void>> acceptOrder(
            @PathVariable Long id,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        orderService.acceptOrder(id, userDetails.getUsername());
        return ResponseEntity.ok(ApiResponse.ok("Order accepted successfully", null));
    }

    @PostMapping("/orders/{id}/reject")
    @Operation(summary = "Reject a pending order with reason")
    public ResponseEntity<ApiResponse<Void>> rejectOrder(
            @PathVariable Long id,
            @Valid @RequestBody OrderActionReasonRequest request,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        orderService.rejectOrder(id, request.reason(), userDetails.getUsername());
        return ResponseEntity.ok(ApiResponse.ok("Order rejected", null));
    }

    @PostMapping("/orders/{id}/start-printing")
    @Operation(summary = "Mark an accepted order as printing")
    public ResponseEntity<ApiResponse<Void>> startPrinting(
            @PathVariable Long id,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        orderService.startPrinting(id, userDetails.getUsername());
        return ResponseEntity.ok(ApiResponse.ok("Printing initiated", null));
    }

    @PostMapping("/orders/{id}/ready")
    @Operation(summary = "Mark order ready for pickup and generate secure pickup code")
    public ResponseEntity<ApiResponse<Map<String, String>>> markReady(
            @PathVariable Long id,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        String code = orderService.markReadyForPickup(id, userDetails.getUsername());
        return ResponseEntity.ok(ApiResponse.ok("Order is ready for pickup", Map.of("pickupCode", code)));
    }

    @PostMapping("/orders/{id}/verify-pickup")
    @Operation(summary = "Verify customer pickup code, record cash payment, and complete order")
    public ResponseEntity<ApiResponse<Void>> verifyPickupAndComplete(
            @PathVariable Long id,
            @Valid @RequestBody PickupVerificationRequest request,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        orderService.verifyPickupAndComplete(id, request.pickupCode(), userDetails.getUsername());
        return ResponseEntity.ok(ApiResponse.ok("Pickup verified and order completed successfully", null));
    }
}

