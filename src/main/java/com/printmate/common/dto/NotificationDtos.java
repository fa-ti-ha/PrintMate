package com.printmate.common.dto;

import com.printmate.notification.Notification;
import java.time.LocalDateTime;

public class NotificationDtos {

    public record NotificationResponse(
            Long id,
            Long orderId,
            String message,
            boolean isRead,
            LocalDateTime createdAt
    ) {
        public static NotificationResponse fromEntity(Notification notif) {
            return new NotificationResponse(
                    notif.getId(),
                    notif.getOrder() != null ? notif.getOrder().getId() : null,
                    notif.getMessage(),
                    notif.isRead(),
                    notif.getCreatedAt()
            );
        }
    }
}

