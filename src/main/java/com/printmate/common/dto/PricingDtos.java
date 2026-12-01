package com.printmate.common.dto;

import com.printmate.pricing.*;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Digits;
import java.math.BigDecimal;

public class PricingDtos {

    public record QuoteRequest(
            @NotNull(message = "Color mode is required")
            ColorMode colorMode,

            @NotNull(message = "Paper size is required")
            PaperSize paperSize,

            @NotNull(message = "Print sides option is required")
            PrintSides printSides,

            @NotNull(message = "Start page is required")
            @Min(value = 1, message = "Start page must be at least 1")
            Integer pageStart,

            @NotNull(message = "End page is required")
            @Min(value = 1, message = "End page must be at least 1")
            Integer pageEnd,

            @NotNull(message = "Document total page count is required")
            @Min(value = 1, message = "Document total pages must be at least 1")
            Integer totalPdfPages,

            @NotNull(message = "Number of copies is required")
            @Min(value = 1, message = "Copies must be at least 1")
            Integer copies
    ) {}

    public record QuoteResponse(
            int selectedPageCount,
            int copies,
            int billablePages,
            BigDecimal unitPrice,
            BigDecimal subtotal,
            BigDecimal discountAmount,
            BigDecimal totalPrice,
            String appliedStrategy
    ) {
        public static QuoteResponse fromQuote(PricingQuote quote) {
            return new QuoteResponse(
                    quote.selectedPageCount(),
                    quote.copies(),
                    quote.billablePages(),
                    quote.unitPrice(),
                    quote.subtotal(),
                    quote.discountAmount(),
                    quote.totalPrice(),
                    quote.appliedStrategy()
            );
        }
    }

    public record PricingRuleResponse(
            Long id,
            ColorMode colorMode,
            PaperSize paperSize,
            PrintSides printSides,
            BigDecimal pricePerPage,
            boolean active
    ) {
        public static PricingRuleResponse fromEntity(PricingRule rule) {
            return new PricingRuleResponse(
                    rule.getId(),
                    rule.getColorMode(),
                    rule.getPaperSize(),
                    rule.getPrintSides(),
                    rule.getPricePerPage(),
                    rule.isActive()
            );
        }
    }

    public record PricingRuleUpdateRequest(
            @NotNull(message = "Price is required")
            @DecimalMin(value = "0.01", message = "Price per page must be greater than zero")
            @Digits(integer = 8, fraction = 2)
            BigDecimal pricePerPage
    ) {}

    public record PricingRuleCreateRequest(@NotNull ColorMode colorMode, @NotNull PaperSize paperSize,
            @NotNull PrintSides printSides, @NotNull @DecimalMin("0.01") @Digits(integer = 8, fraction = 2) BigDecimal pricePerPage) {}
}
