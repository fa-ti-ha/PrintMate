package com.printmate.pricing;

import com.printmate.common.dto.PricingDtos.PricingRuleResponse;
import com.printmate.common.dto.PricingDtos.QuoteRequest;
import com.printmate.common.dto.PricingDtos.QuoteResponse;
import com.printmate.common.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/pricing")
@Tag(name = "Pricing", description = "Pricing rules and dynamic quotation calculation")
public class PricingApiController {

    private final PricingService pricingService;

    public PricingApiController(PricingService pricingService) {
        this.pricingService = pricingService;
    }

    @GetMapping("/rates")
    @Operation(summary = "Get all active printing rates")
    public ResponseEntity<ApiResponse<List<PricingRuleResponse>>> getActiveRates() {
        List<PricingRuleResponse> rules = pricingService.getAllRules().stream()
                .filter(PricingRule::isActive)
                .map(PricingRuleResponse::fromEntity)
                .toList();
        return ResponseEntity.ok(ApiResponse.ok(rules));
    }

    @PostMapping("/quote")
    @Operation(summary = "Calculate an automatic print price quotation")
    public ResponseEntity<ApiResponse<QuoteResponse>> calculateQuote(@Valid @RequestBody QuoteRequest request) {
        PricingQuote quote = pricingService.calculateQuote(
                request.colorMode(),
                request.paperSize(),
                request.printSides(),
                request.pageStart(),
                request.pageEnd(),
                request.totalPdfPages(),
                request.copies()
        );
        return ResponseEntity.ok(ApiResponse.ok(QuoteResponse.fromQuote(quote)));
    }
}

