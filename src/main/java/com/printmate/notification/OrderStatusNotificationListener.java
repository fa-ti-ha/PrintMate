package com.printmate.notification;

import com.printmate.order.OrderStatus;
import com.printmate.order.OrderStatusChangedEvent;
import com.printmate.order.PrintOrderRepository;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Observer Pattern: Listens to OrderStatusChangedEvent and creates persistent in-app notifications.
 */
@Component
public class OrderStatusNotificationListener {

    private final NotificationRepository notificationRepository;
    private final PrintOrderRepository printOrderRepository;

    public OrderStatusNotificationListener(NotificationRepository notificationRepository,
                                           PrintOrderRepository printOrderRepository) {
        this.notificationRepository = notificationRepository;
        this.printOrderRepository = printOrderRepository;
    }

    @EventListener
    @Transactional(propagation = Propagation.MANDATORY)
    public void onOrderStatusChanged(OrderStatusChangedEvent event) {
        String message = buildNotificationMessage(event);

        var orderOptional = printOrderRepository.findById(event.getOrderId());
        Notification notification = new Notification(
                event.getCustomer(),
                orderOptional.orElse(null),
                message
        );
        notificationRepository.save(notification);
    }

    private String buildNotificationMessage(OrderStatusChangedEvent event) {
        String orderNum = event.getOrderNumber();
        OrderStatus newStatus = event.getNewStatus();

        return switch (newStatus) {
            case ACCEPTED -> "Your order #" + orderNum + " has been accepted by the print shop.";
            case PRINTING -> "Your order #" + orderNum + " is currently printing.";
            case READY_FOR_PICKUP -> {
                String code = event.getPlainPickupCode() != null ? event.getPlainPickupCode() : "available in order details";
                yield "Your order #" + orderNum + " is ready for pickup! Pickup verification code: " + code;
            }
            case COMPLETED -> "Your order #" + orderNum + " has been completed and picked up. Thank you!";
            case REJECTED -> "Your order #" + orderNum + " was rejected. Reason: " + (event.getRemarks() != null ? event.getRemarks() : "Not specified");
            case CANCELLED -> "Order #" + orderNum + " has been cancelled.";
            default -> "Status of order #" + orderNum + " updated to " + newStatus.getDisplayName();
        };
    }
}

