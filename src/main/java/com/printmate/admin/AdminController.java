package com.printmate.admin;

import com.printmate.auth.CustomUserDetails;
import com.printmate.common.exception.InvalidOperationException;
import com.printmate.order.OrderStatus;
import com.printmate.order.PrintOrder;
import com.printmate.order.PrintOrderRepository;
import com.printmate.pricing.PricingService;
import com.printmate.pricing.DiscountPolicyService;
import com.printmate.user.Role;
import com.printmate.user.User;
import com.printmate.user.UserRepository;
import com.printmate.user.UserService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Controller
@RequestMapping("/admin")
public class AdminController {

    private final UserRepository userRepository;
    private final UserService userService;
    private final PrintOrderRepository printOrderRepository;
    private final PricingService pricingService;
    private final DiscountPolicyService discountPolicies;
    private final String prometheusUrl;
    private final String grafanaUrl;

    @Value("${printmate.pickup-code.max-attempts:5}")
    private int maxPickupAttempts;

    public AdminController(UserRepository userRepository,
                           UserService userService,
                           PrintOrderRepository printOrderRepository,
                           PricingService pricingService,
                           DiscountPolicyService discountPolicies,
                           @Value("${printmate.monitoring.prometheus-url:}") String prometheusUrl,
                           @Value("${printmate.monitoring.grafana-url:}") String grafanaUrl) {
        this.userRepository = userRepository;
        this.userService = userService;
        this.printOrderRepository = printOrderRepository;
        this.pricingService = pricingService;
        this.discountPolicies = discountPolicies;
        this.prometheusUrl = prometheusUrl;
        this.grafanaUrl = grafanaUrl;
    }

    @GetMapping("/dashboard")
    public String dashboard(@AuthenticationPrincipal CustomUserDetails userDetails, Model model) {
        long totalCustomers = userRepository.countByRole(Role.CUSTOMER);
        long totalOperators = userRepository.countByRole(Role.OPERATOR);
        long totalOrders = printOrderRepository.count();
        long pendingOrders = printOrderRepository.countByOrderStatus(OrderStatus.PENDING);
        long completedOrders = printOrderRepository.countByOrderStatus(OrderStatus.COMPLETED);
        BigDecimal totalRevenue = printOrderRepository.calculateTotalRevenue();

        LocalDateTime startOfDay = LocalDate.now().atStartOfDay();
        LocalDateTime endOfDay = LocalDate.now().atTime(LocalTime.MAX);
        BigDecimal todayRevenue = printOrderRepository.calculateRevenueBetween(startOfDay, endOfDay);

        LocalDate now = LocalDate.now();
        LocalDateTime startOfMonth = now.withDayOfMonth(1).atStartOfDay();
        LocalDateTime endOfMonth = now.withDayOfMonth(now.lengthOfMonth()).atTime(LocalTime.MAX);
        BigDecimal monthRevenue = printOrderRepository.calculateRevenueBetween(startOfMonth, endOfMonth);

        List<PrintOrder> recentOrders = printOrderRepository.findTop10ByOrderByCreatedAtDesc();

        long totalPagesPrinted = printOrderRepository.calculateTotalPagesPrinted();
        Map<OrderStatus, Long> queueCounts = new java.util.EnumMap<>(OrderStatus.class);
        for (OrderStatus status : OrderStatus.values()) queueCounts.put(status, printOrderRepository.countByOrderStatus(status));

        model.addAttribute("admin", userDetails.getUser());
        model.addAttribute("totalCustomers", totalCustomers);
        model.addAttribute("totalOperators", totalOperators);
        model.addAttribute("totalOrders", totalOrders);
        model.addAttribute("pendingOrders", pendingOrders);
        model.addAttribute("completedOrders", completedOrders);
        model.addAttribute("totalPagesPrinted", totalPagesPrinted);
        model.addAttribute("totalRevenue", totalRevenue != null ? totalRevenue : BigDecimal.ZERO);
        model.addAttribute("todayRevenue", todayRevenue != null ? todayRevenue : BigDecimal.ZERO);
        model.addAttribute("monthRevenue", monthRevenue != null ? monthRevenue : BigDecimal.ZERO);
        model.addAttribute("recentOrders", recentOrders);
        model.addAttribute("queueCounts", queueCounts);
        model.addAttribute("activeOrders", OrderStatus.activeStatuses().stream().mapToLong(queueCounts::get).sum());
        model.addAttribute("outstandingValue", printOrderRepository.calculateOutstandingValue(OrderStatus.activeStatuses()));
        model.addAttribute("waitingCount", printOrderRepository.countByOrderStatusAndCreatedAtBefore(OrderStatus.PENDING, LocalDateTime.now().minusMinutes(30)));
        model.addAttribute("pickupIssueCount", printOrderRepository.countPickupIssues(maxPickupAttempts, LocalDateTime.now()));
        model.addAttribute("prometheusUrl", prometheusUrl);
        model.addAttribute("grafanaUrl", grafanaUrl);

        return "admin/dashboard";
    }

    @GetMapping("/users")
    public String users(Model model) {
        model.addAttribute("users", userRepository.findAll());
        return "admin/users";
    }

    @PostMapping({"/users/create-operator", "/operators/create"})
    public String createOperator(@RequestParam("fullName") String fullName,
                                 @RequestParam("email") String email,
                                 @RequestParam("password") String password,
                                 @RequestParam(value = "phone", required = false, defaultValue = "") String phone,
                                 RedirectAttributes redirectAttributes) {
        try {
            userService.createOperator(fullName, email, password, phone);
            redirectAttributes.addFlashAttribute("successMessage", "New operator created successfully.");
        } catch (InvalidOperationException e) {
            redirectAttributes.addFlashAttribute("errorMessage", e.getMessage());
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("errorMessage", "Error creating operator: " + e.getMessage());
        }
        return "redirect:/admin/users";
    }

    @PostMapping("/users/{id}/toggle-status")
    public String toggleUserStatus(@PathVariable Long id, RedirectAttributes redirectAttributes) {
        try {
            User updated = userService.toggleUserEnabled(id);
            redirectAttributes.addFlashAttribute("successMessage",
                    "User " + updated.getEmail() + " status is now " + (updated.isEnabled() ? "Active" : "Disabled"));
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("errorMessage", e.getMessage());
        }
        return "redirect:/admin/users";
    }

    @GetMapping("/pricing")
    public String pricing(Model model) {
        model.addAttribute("rules", pricingService.getAllRules());
        model.addAttribute("bulkDiscount", discountPolicies.getSettings());
        return "admin/pricing";
    }

    @PostMapping("/pricing/discount")
    public String updateDiscount(@RequestParam int threshold, @RequestParam BigDecimal percentage,
                                 @AuthenticationPrincipal CustomUserDetails principal, RedirectAttributes flash) {
        try {
            discountPolicies.update(threshold, percentage, principal.getUsername());
            flash.addFlashAttribute("successMessage", "Volume discount saved. New quotes and orders use these settings; existing totals stay unchanged.");
        } catch (InvalidOperationException e) {
            flash.addFlashAttribute("errorMessage", e.getMessage());
        }
        return "redirect:/admin/pricing";
    }

    @PostMapping("/pricing/{id}/update")
    public String updatePricing(@PathVariable Long id,
                                @RequestParam("pricePerPage") BigDecimal newPrice,
                                @AuthenticationPrincipal CustomUserDetails userDetails,
                                RedirectAttributes redirectAttributes) {
        try {
            pricingService.updateRulePrice(id, newPrice, userDetails.getUsername());
            redirectAttributes.addFlashAttribute("successMessage", "Pricing rate updated successfully.");
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("errorMessage", e.getMessage());
        }
        return "redirect:/admin/pricing";
    }

    @GetMapping("/reports")
    public String reports(@RequestParam(required = false) @org.springframework.format.annotation.DateTimeFormat(iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE) LocalDate date,
                          @RequestParam(required = false) @org.springframework.format.annotation.DateTimeFormat(pattern = "yyyy-MM") java.time.YearMonth month,
                          Model model) {
        LocalDate selectedDate = date != null ? date : LocalDate.now();
        java.time.YearMonth selectedMonth = month != null ? month : java.time.YearMonth.from(selectedDate);
        LocalDateTime startOfDay = selectedDate.atStartOfDay();
        LocalDateTime endOfDay = selectedDate.atTime(LocalTime.MAX);
        List<PrintOrder> dailyOrders = printOrderRepository.findCompletedPaidOrdersBetween(startOfDay, endOfDay);
        BigDecimal dailyRevenue = printOrderRepository.calculateRevenueBetween(startOfDay, endOfDay);

        LocalDateTime startOfMonth = selectedMonth.atDay(1).atStartOfDay();
        LocalDateTime endOfMonth = selectedMonth.atEndOfMonth().atTime(LocalTime.MAX);
        List<PrintOrder> monthlyOrders = printOrderRepository.findCompletedPaidOrdersBetween(startOfMonth, endOfMonth);
        BigDecimal monthlyRevenue = printOrderRepository.calculateRevenueBetween(startOfMonth, endOfMonth);

        long dailyPages = dailyOrders.stream().mapToLong(PrintOrder::getBillablePages).sum();
        long monthlyPages = monthlyOrders.stream().mapToLong(PrintOrder::getBillablePages).sum();

        Map<String, Object> dailyReport = new HashMap<>();
        dailyReport.put("totalOrders", printOrderRepository.findOrdersCreatedBetween(startOfDay, endOfDay).size());
        dailyReport.put("completedOrders", dailyOrders.size());
        dailyReport.put("totalPagesPrinted", dailyPages);
        dailyReport.put("totalRevenue", dailyRevenue != null ? dailyRevenue : BigDecimal.ZERO);

        Map<String, Object> monthlyReport = new HashMap<>();
        var monthPlaced = printOrderRepository.findOrdersCreatedBetween(startOfMonth, endOfMonth);
        monthlyReport.put("totalOrders", monthPlaced.size());
        monthlyReport.put("completedOrders", monthlyOrders.size());
        monthlyReport.put("totalPagesPrinted", monthlyPages);
        monthlyReport.put("cancelledOrders", monthPlaced.stream().filter(o -> o.getOrderStatus() == OrderStatus.CANCELLED).count());
        monthlyReport.put("rejectedOrders", monthPlaced.stream().filter(o -> o.getOrderStatus() == OrderStatus.REJECTED).count());
        monthlyReport.put("totalRevenue", monthlyRevenue != null ? monthlyRevenue : BigDecimal.ZERO);

        model.addAttribute("selectedDate", selectedDate);
        model.addAttribute("selectedMonth", selectedMonth);
        model.addAttribute("todayDate", selectedDate);
        model.addAttribute("dailyOrders", dailyOrders);
        model.addAttribute("dailyRevenue", dailyRevenue != null ? dailyRevenue : BigDecimal.ZERO);
        model.addAttribute("dailyReport", dailyReport);

        model.addAttribute("currentMonth", selectedMonth.toString());
        model.addAttribute("monthlyOrders", monthlyOrders);
        model.addAttribute("monthlyRevenue", monthlyRevenue != null ? monthlyRevenue : BigDecimal.ZERO);
        model.addAttribute("monthlyReport", monthlyReport);

        return "admin/reports";
    }
}
