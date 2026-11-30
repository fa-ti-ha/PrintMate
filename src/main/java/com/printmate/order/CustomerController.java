package com.printmate.order;

import com.printmate.auth.CustomUserDetails;
import com.printmate.common.exception.FileProcessingException;
import com.printmate.common.exception.InvalidOperationException;
import com.printmate.document.Document;
import com.printmate.document.DocumentService;
import com.printmate.notification.NotificationRepository;
import com.printmate.payment.PaymentRecord;
import com.printmate.payment.PaymentRecordRepository;
import com.printmate.pricing.*;
import com.printmate.user.User;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;

@Controller
@RequestMapping("/customer")
public class CustomerController {

    private final OrderService orderService;
    private final PrintOrderRepository printOrderRepository;
    private final DocumentService documentService;
    private final PricingService pricingService;
    private final NotificationRepository notificationRepository;
    private final PaymentRecordRepository paymentRecordRepository;

    public CustomerController(OrderService orderService,
                              PrintOrderRepository printOrderRepository,
                              DocumentService documentService,
                              PricingService pricingService,
                              NotificationRepository notificationRepository,
                              PaymentRecordRepository paymentRecordRepository) {
        this.orderService = orderService;
        this.printOrderRepository = printOrderRepository;
        this.documentService = documentService;
        this.pricingService = pricingService;
        this.notificationRepository = notificationRepository;
        this.paymentRecordRepository = paymentRecordRepository;
    }

    @GetMapping("/dashboard")
    public String dashboard(@AuthenticationPrincipal CustomUserDetails userDetails, Model model) {
        User user = userDetails.getUser();

        long totalOrders = printOrderRepository.countByCustomer(user);
        long pendingOrders = printOrderRepository.countByCustomerAndOrderStatus(user, OrderStatus.PENDING);
        long completedOrders = printOrderRepository.countByCustomerAndOrderStatus(user, OrderStatus.COMPLETED);
        long printingOrders = printOrderRepository.countByCustomerAndOrderStatus(user, OrderStatus.PRINTING);
        long readyOrders = printOrderRepository.countByCustomerAndOrderStatus(user, OrderStatus.READY_FOR_PICKUP);
        long activeOrders = pendingOrders + printingOrders + readyOrders
                + printOrderRepository.countByCustomerAndOrderStatus(user, OrderStatus.ACCEPTED);

        List<PrintOrder> recentOrders = printOrderRepository.findTop5ByCustomerOrderByCreatedAtDesc(user);
        var recentNotifications = notificationRepository.findTop10ByUserOrderByCreatedAtDesc(user);
        long unreadCount = notificationRepository.countByUserAndIsReadFalse(user);

        model.addAttribute("user", user);
        model.addAttribute("totalOrders", totalOrders);
        model.addAttribute("pendingOrders", pendingOrders);
        model.addAttribute("printingOrders", printingOrders);
        model.addAttribute("readyOrders", readyOrders);
        model.addAttribute("completedOrders", completedOrders);
        model.addAttribute("activeOrders", activeOrders);
        model.addAttribute("acceptedOrders", printOrderRepository.countByCustomerAndOrderStatus(user, OrderStatus.ACCEPTED));
        model.addAttribute("readyForPickup", printOrderRepository.findByCustomerAndOrderStatusInOrderByCreatedAtDesc(user, List.of(OrderStatus.READY_FOR_PICKUP)));
        model.addAttribute("recentOrders", recentOrders);
        model.addAttribute("notifications", recentNotifications);
        model.addAttribute("unreadCount", unreadCount);

        return "customer/dashboard";
    }

    @GetMapping("/orders/new")
    public String newOrderWizard(@AuthenticationPrincipal CustomUserDetails userDetails, Model model) {
        User user = userDetails.getUser();
        model.addAttribute("user", user);
        model.addAttribute("colorModes", ColorMode.values());
        model.addAttribute("paperSizes", PaperSize.values());
        model.addAttribute("printSides", PrintSides.values());
        model.addAttribute("recentDocuments", documentService.getUserDocuments(user));
        return "customer/new-order";
    }

    @PostMapping("/orders/upload-and-create")
    public String uploadAndCreateOrder(
            @RequestParam("file") MultipartFile file,
            @RequestParam("colorMode") ColorMode colorMode,
            @RequestParam("paperSize") PaperSize paperSize,
            @RequestParam("printSides") PrintSides printSides,
            @RequestParam(value = "pageStart", required = false, defaultValue = "1") Integer pageStart,
            @RequestParam(value = "pageEnd", required = false, defaultValue = "0") Integer pageEnd,
            @RequestParam(value = "customPageRange", required = false) String customPageRange,
            @RequestParam(value = "copies", defaultValue = "1") int copies,
            @RequestParam(value = "customerNote", required = false) String customerNote,
            @AuthenticationPrincipal CustomUserDetails userDetails,
            RedirectAttributes redirectAttributes) {

        User user = userDetails.getUser();
        try {
            if (file == null || file.isEmpty()) {
                redirectAttributes.addFlashAttribute("errorMessage", "Please select a valid PDF document to upload.");
                return "redirect:/customer/orders/new";
            }

            int start = pageStart;
            int end = pageEnd;

            if (customPageRange != null && !customPageRange.isBlank()) {
                String range = customPageRange.trim();
                if (!range.matches("\\d+(\\s*-\\s*\\d+)?")) throw new InvalidOperationException("Use a page range such as 1-5 or a single page such as 3.");
                String[] parts = range.split("-");
                start = Integer.parseInt(parts[0].trim());
                end = parts.length == 2 ? Integer.parseInt(parts[1].trim()) : start;
            }
            if (customerNote != null && customerNote.length() > 1000) throw new InvalidOperationException("Notes must be at most 1000 characters.");
            PrintOrder order = orderService.uploadAndCreateOrder(
                    user, file, colorMode, paperSize, printSides, start, end, copies, customerNote
            );
            redirectAttributes.addFlashAttribute("successMessage",
                    "Order #" + order.getOrderNumber() + " submitted successfully! Track its status below.");
            return "redirect:/customer/orders/" + order.getId();
        } catch (InvalidOperationException | FileProcessingException e) {
            redirectAttributes.addFlashAttribute("errorMessage", e.getMessage());
            return "redirect:/customer/orders/new";
        } catch (NumberFormatException e) {
            redirectAttributes.addFlashAttribute("errorMessage", "Use valid page numbers within the document.");
            return "redirect:/customer/orders/new";
        }
    }

    @GetMapping("/orders")
    public String ordersList(@RequestParam(value = "status", required = false) OrderStatus status,
                             @RequestParam(defaultValue = "false") boolean active,
                             @AuthenticationPrincipal CustomUserDetails userDetails, Model model) {
        User user = userDetails.getUser();
        List<PrintOrder> orders = status != null
                ? printOrderRepository.findByCustomerAndOrderStatusInOrderByCreatedAtDesc(user, List.of(status))
                : active ? printOrderRepository.findByCustomerAndOrderStatusInOrderByCreatedAtDesc(user, OrderStatus.activeStatuses())
                : printOrderRepository.findByCustomerOrderByCreatedAtDesc(user);
        model.addAttribute("user", user);
        model.addAttribute("orders", orders);
        model.addAttribute("statusFilter", status);
        model.addAttribute("activeFilter", active && status == null);
        model.addAttribute("statuses", OrderStatus.values());
        return "customer/orders";
    }

    @GetMapping("/profile")
    public String profile(@AuthenticationPrincipal CustomUserDetails principal, Model model) {
        model.addAttribute("user", principal.getUser());
        return "customer/profile";
    }

    @GetMapping("/documents")
    public String documents(@AuthenticationPrincipal CustomUserDetails principal, Model model) {
        model.addAttribute("documents", documentService.getUserDocuments(principal.getUser()));
        return "customer/documents";
    }

    @GetMapping("/notifications")
    public String notifications(@AuthenticationPrincipal CustomUserDetails principal, Model model) {
        model.addAttribute("notifications", notificationRepository.findByUserOrderByCreatedAtDesc(principal.getUser()));
        return "customer/notifications";
    }

    @PostMapping("/orders/create")
    public String createUploadedOrder(@RequestParam Long documentId, @RequestParam ColorMode colorMode,
            @RequestParam PaperSize paperSize, @RequestParam PrintSides printSides,
            @RequestParam int pageStart, @RequestParam int pageEnd, @RequestParam int copies,
            @RequestParam(defaultValue = "") String customerNote,
            @AuthenticationPrincipal CustomUserDetails principal, RedirectAttributes flash) {
        if (customerNote.length() > 1000) throw new InvalidOperationException("Notes must be at most 1000 characters.");
        PrintOrder order = orderService.createOrderWithNote(principal.getUser(), documentId, colorMode, paperSize,
                printSides, pageStart, pageEnd, copies, customerNote);
        flash.addFlashAttribute("successMessage", "Your order is in the queue. We will notify you when it is ready.");
        return "redirect:/customer/orders/" + order.getId();
    }

    @GetMapping("/orders/{id}")
    public String orderDetails(@PathVariable Long id,
                               @AuthenticationPrincipal CustomUserDetails userDetails,
                               Model model) {
        User user = userDetails.getUser();
        PrintOrder order = orderService.getOrderAuthorized(id, user);
        var history = orderService.getOrderHistory(order);
        PaymentRecord paymentRecord = paymentRecordRepository.findByOrder(order).orElse(null);

        model.addAttribute("user", user);
        model.addAttribute("order", order);
        model.addAttribute("history", history);
        model.addAttribute("statusHistories", history);
        model.addAttribute("paymentRecord", paymentRecord);
        return "customer/order-details";
    }

    @PostMapping("/orders/{id}/cancel")
    public String cancelOrder(@PathVariable Long id,
                              @RequestParam(value = "reason", required = false, defaultValue = "Cancelled by customer") String reason,
                              @AuthenticationPrincipal CustomUserDetails userDetails,
                              RedirectAttributes redirectAttributes) {
        try {
            orderService.cancelOrderByCustomer(id, userDetails.getUser(), reason);
            redirectAttributes.addFlashAttribute("successMessage", "Order has been cancelled.");
        } catch (InvalidOperationException e) {
            redirectAttributes.addFlashAttribute("errorMessage", e.getMessage());
        }
        return "redirect:/customer/orders/" + id;
    }
}
