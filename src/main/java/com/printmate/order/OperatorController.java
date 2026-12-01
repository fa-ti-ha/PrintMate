package com.printmate.order;

import com.printmate.auth.CustomUserDetails;
import com.printmate.common.exception.InvalidOperationException;
import com.printmate.payment.PaymentRecord;
import com.printmate.payment.PaymentRecordRepository;
import com.printmate.user.User;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;
import java.time.LocalDateTime;

@Controller
@RequestMapping("/operator")
public class OperatorController {

    private final OrderService orderService;
    private final PrintOrderRepository printOrderRepository;
    private final PaymentRecordRepository paymentRecordRepository;

    @Value("${printmate.pickup-code.max-attempts:5}")
    private int maxPickupAttempts;

    public OperatorController(OrderService orderService,
                              PrintOrderRepository printOrderRepository,
                              PaymentRecordRepository paymentRecordRepository) {
        this.orderService = orderService;
        this.printOrderRepository = printOrderRepository;
        this.paymentRecordRepository = paymentRecordRepository;
    }

    @GetMapping("/dashboard")
    public String dashboard(@RequestParam(value = "status", required = false) OrderStatus statusFilter,
                            @RequestParam(defaultValue = "") String search,
                            @RequestParam(defaultValue = "active") String view,
                            @AuthenticationPrincipal CustomUserDetails userDetails,
                            Model model) {
        User operator = userDetails.getUser();

        long pendingCount = printOrderRepository.countByOrderStatus(OrderStatus.PENDING);
        long acceptedCount = printOrderRepository.countByOrderStatus(OrderStatus.ACCEPTED);
        long printingCount = printOrderRepository.countByOrderStatus(OrderStatus.PRINTING);
        long readyCount = printOrderRepository.countByOrderStatus(OrderStatus.READY_FOR_PICKUP);
        long completedCount = printOrderRepository.countByOrderStatus(OrderStatus.COMPLETED);

        if (!List.of("active", "all").contains(view)) throw new InvalidOperationException("Choose an active or all-orders queue.");
        List<OrderStatus> statuses = statusFilter != null ? List.of(statusFilter)
                : "all".equals(view) ? List.of(OrderStatus.values()) : OrderStatus.activeStatuses();
        List<PrintOrder> orders = printOrderRepository.findQueue(statuses, search.trim());

        model.addAttribute("operator", operator);
        model.addAttribute("orders", orders);
        model.addAttribute("statusFilter", statusFilter);
        model.addAttribute("search", search);
        model.addAttribute("queueView", view);
        model.addAttribute("statuses", OrderStatus.values());
        model.addAttribute("activeCount", pendingCount + acceptedCount + printingCount + readyCount);
        model.addAttribute("waitingCount", printOrderRepository.countByOrderStatusAndCreatedAtBefore(OrderStatus.PENDING, LocalDateTime.now().minusMinutes(30)));
        model.addAttribute("pickupIssueCount", printOrderRepository.countPickupIssues(maxPickupAttempts, LocalDateTime.now()));
        model.addAttribute("pendingCount", pendingCount);
        model.addAttribute("acceptedCount", acceptedCount);
        model.addAttribute("printingCount", printingCount);
        model.addAttribute("readyCount", readyCount);
        model.addAttribute("completedCount", completedCount);

        return "operator/dashboard";
    }

    @GetMapping("/orders/{id}")
    public String orderDetails(@PathVariable Long id,
                               @AuthenticationPrincipal CustomUserDetails userDetails,
                               Model model) {
        PrintOrder order = orderService.getOrderById(id);
        var history = orderService.getOrderHistory(order);
        PaymentRecord paymentRecord = paymentRecordRepository.findByOrder(order).orElse(null);

        model.addAttribute("operator", userDetails.getUser());
        model.addAttribute("order", order);
        model.addAttribute("history", history);
        model.addAttribute("statusHistories", history);
        model.addAttribute("paymentRecord", paymentRecord);
        return "operator/order-details";
    }

    @PostMapping("/orders/{id}/accept")
    public String acceptOrder(@PathVariable Long id,
                              @AuthenticationPrincipal CustomUserDetails userDetails,
                              RedirectAttributes redirectAttributes) {
        try {
            orderService.acceptOrder(id, userDetails.getUsername());
            redirectAttributes.addFlashAttribute("successMessage", "Order #" + id + " has been accepted into printing queue.");
        } catch (InvalidOperationException e) {
            redirectAttributes.addFlashAttribute("errorMessage", e.getMessage());
        }
        return "redirect:/operator/dashboard";
    }

    @PostMapping("/orders/{id}/reject")
    public String rejectOrder(@PathVariable Long id,
                              @RequestParam("reason") String reason,
                              @AuthenticationPrincipal CustomUserDetails userDetails,
                              RedirectAttributes redirectAttributes) {
        try {
            orderService.rejectOrder(id, reason, userDetails.getUsername());
            redirectAttributes.addFlashAttribute("successMessage", "Order #" + id + " has been rejected.");
        } catch (InvalidOperationException e) {
            redirectAttributes.addFlashAttribute("errorMessage", e.getMessage());
        }
        return "redirect:/operator/dashboard";
    }

    @PostMapping("/orders/{id}/start-printing")
    public String startPrinting(@PathVariable Long id,
                                @AuthenticationPrincipal CustomUserDetails userDetails,
                                RedirectAttributes redirectAttributes) {
        try {
            orderService.startPrinting(id, userDetails.getUsername());
            redirectAttributes.addFlashAttribute("successMessage", "Order #" + id + " is now PRINTING.");
        } catch (InvalidOperationException e) {
            redirectAttributes.addFlashAttribute("errorMessage", e.getMessage());
        }
        return "redirect:/operator/dashboard";
    }

    @PostMapping({"/orders/{id}/ready", "/orders/{id}/mark-ready"})
    public String markReady(@PathVariable Long id,
                            @AuthenticationPrincipal CustomUserDetails userDetails,
                            RedirectAttributes redirectAttributes) {
        try {
            orderService.markReadyForPickup(id, userDetails.getUsername());
            redirectAttributes.addFlashAttribute("successMessage",
                    "Order #" + id + " is ready for pickup. The pickup code is available in the customer's account and notifications.");
        } catch (InvalidOperationException e) {
            redirectAttributes.addFlashAttribute("errorMessage", e.getMessage());
        }
        return "redirect:/operator/dashboard";
    }

    @PostMapping("/orders/{id}/verify-pickup")
    public String verifyPickup(@PathVariable Long id,
                               @RequestParam("pickupCode") String pickupCode,
                               @RequestParam("amountPaid") java.math.BigDecimal amountPaid,
                               @AuthenticationPrincipal CustomUserDetails userDetails,
                               RedirectAttributes redirectAttributes) {
        try {
            if (amountPaid.compareTo(orderService.getOrderById(id).getTotalPrice()) < 0) {
                throw new InvalidOperationException("Cash received is less than the amount due.");
            }
            orderService.verifyPickupAndComplete(id, pickupCode, userDetails.getUsername());
            redirectAttributes.addFlashAttribute("successMessage",
                    "Pickup code verified successfully! Cash payment recorded and order completed.");
        } catch (InvalidOperationException e) {
            redirectAttributes.addFlashAttribute("errorMessage", e.getMessage());
        }
        return "redirect:/operator/orders/" + id;
    }

    @PostMapping("/orders/{id}/refresh-pickup")
    @org.springframework.security.access.prepost.PreAuthorize("hasRole('ADMIN')")
    public String refreshPickup(@PathVariable Long id, @AuthenticationPrincipal CustomUserDetails principal, RedirectAttributes flash) {
        orderService.refreshPickupCode(id, principal.getUsername());
        flash.addFlashAttribute("successMessage", "A replacement pickup code was sent to the customer. Previous attempts have been reset.");
        return "redirect:/operator/orders/" + id;
    }
}
