package com.printmate.common.dto;

import com.printmate.order.OrderStatus;
import com.printmate.order.PrintOrder;
import com.printmate.payment.PaymentStatus;
import com.printmate.pricing.ColorMode;
import com.printmate.pricing.PaperSize;
import com.printmate.pricing.PrintSides;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public class OrderDtos {

    public record CreateOrderRequest(
            @NotNull(message = "Document ID is required")
            Long documentId,

            @NotNull(message = "Color mode is required")
            ColorMode colorMode,

            @NotNull(message = "Paper size is required")
            PaperSize paperSize,

            @NotNull(message = "Print sides is required")
            PrintSides printSides,

            @NotNull(message = "Page start is required")
            @Min(value = 1, message = "Page start must be at least 1")
            Integer pageStart,

            @NotNull(message = "Page end is required")
            @Min(value = 1, message = "Page end must be at least 1")
            Integer pageEnd,

            @NotNull(message = "Number of copies is required")
            @Min(value = 1, message = "Copies must be at least 1")
            Integer copies
    ) {}

    public record OrderResponse(
            Long id,
            String orderNumber,
            String customerName,
            String customerEmail,
            Long documentId,
            String documentName,
            ColorMode colorMode,
            PaperSize paperSize,
            PrintSides printSides,
            Integer pageStart,
            Integer pageEnd,
            Integer selectedPageCount,
            Integer copies,
            BigDecimal unitPrice,
            BigDecimal discountAmount,
            BigDecimal totalPrice,
            OrderStatus orderStatus,
            PaymentStatus paymentStatus,
            LocalDateTime createdAt,
            LocalDateTime acceptedAt,
            LocalDateTime completedAt,
            String operatorNotes
    ) {
        public static OrderResponse fromEntity(PrintOrder order) {
            return new OrderResponse(
                    order.getId(),
                    order.getOrderNumber(),
                    order.getCustomer().getFullName(),
                    order.getCustomer().getEmail(),
                    order.getDocument().getId(),
                    order.getDocument().getOriginalFilename(),
                    order.getColorMode(),
                    order.getPaperSize(),
                    order.getPrintSides(),
                    order.getPageStart(),
                    order.getPageEnd(),
                    order.getSelectedPageCount(),
                    order.getCopies(),
                    order.getUnitPrice(),
                    order.getDiscountAmount(),
                    order.getTotalPrice(),
                    order.getOrderStatus(),
                    order.getPaymentStatus(),
                    order.getCreatedAt(),
                    order.getAcceptedAt(),
                    order.getCompletedAt(),
                    order.getOperatorNotes()
            );
        }
    }

    public record OrderActionReasonRequest(
            @NotBlank(message = "Reason is required")
            @Size(max = 400)
            String reason
    ) {}

    public record PickupVerificationRequest(
            @NotBlank(message = "Pickup code is required")
            @Size(max = 6, message = "Pickup code must contain six digits")
            String pickupCode
    ) {}
}
