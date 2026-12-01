package com.printmate.user;

import com.printmate.auth.CustomUserDetails;
import com.printmate.notification.NotificationRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

import java.time.LocalDateTime;

/** Shared navigation and attention indicators for server-rendered pages. */
@ControllerAdvice(basePackages = {"com.printmate.user", "com.printmate.order", "com.printmate.admin"})
public class DashboardAdvice {
    private final NotificationRepository notifications;
    private final int maxPickupAttempts;

    public DashboardAdvice(NotificationRepository notifications,
                           @Value("${printmate.pickup-code.max-attempts:5}") int maxPickupAttempts) {
        this.notifications = notifications;
        this.maxPickupAttempts = maxPickupAttempts;
    }

    @ModelAttribute
    public void navigation(@AuthenticationPrincipal CustomUserDetails principal, Model model) {
        LocalDateTime now = LocalDateTime.now();
        model.addAttribute("dashboardNow", now);
        model.addAttribute("waitingBefore", now.minusMinutes(30));
        model.addAttribute("maxPickupAttempts", maxPickupAttempts);
        if (principal != null) {
            model.addAttribute("dashboardPath", principal.getUser().getRole().getDashboardPath());
            if (principal.getUser().getRole() == Role.CUSTOMER) {
                model.addAttribute("unreadCount", notifications.countByUserAndIsReadFalse(principal.getUser()));
            }
        }
    }
}
