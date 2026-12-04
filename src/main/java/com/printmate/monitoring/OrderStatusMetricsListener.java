package com.printmate.monitoring;

import com.printmate.order.OrderStatusChangedEvent;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Observer Pattern / Monitoring: Tracks business metrics for order transitions.
 */
@Component
public class OrderStatusMetricsListener {

    private final MeterRegistry meterRegistry;

    public OrderStatusMetricsListener(MeterRegistry meterRegistry) {
        this.meterRegistry = meterRegistry;
    }

    @EventListener
    public void onOrderStatusChanged(OrderStatusChangedEvent event) {
        if (meterRegistry != null) {
            String prev = event.getPreviousStatus() != null ? event.getPreviousStatus().name() : "NONE";
            String next = event.getNewStatus() != null ? event.getNewStatus().name() : "UNKNOWN";

            meterRegistry.counter("printmate.orders.status.changed",
                    "previous_status", prev,
                    "new_status", next
            ).increment();
        }
    }
}

