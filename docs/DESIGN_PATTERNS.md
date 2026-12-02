# PrintMate design patterns

Three patterns separate pricing policy, order workflow, and reactions to status changes.

## Strategy for prices

`pricing/PricingStrategy.java` defines `supports(int billablePages)` and `calculate(int selectedPageCount, int copies, BigDecimal pricePerPage)`. Spring injects an ordered list into `PricingServiceImpl`.

`BulkDiscountPricingStrategy` has priority 10 and matches at the configured threshold (50 printed pages by default), applying a 10% discount. `StandardPricingStrategy` has priority 100 and acts as the fallback. The service validates page ranges/copies, finds the shop's active option-specific rate, selects a strategy, and returns an itemized `PricingQuote`. Both UI calculators call the same REST quotation service; order creation recalculates and stores its own trusted snapshot.

An additional pricing policy can implement the interface and set an appropriate priority without changing the controllers. Unit tests cover standard/color/duplex pricing, range/copy validation, missing rates, and volume discounts.

## State for order progress

`order/state/OrderState.java` defines actions on a PrintOrder. `AbstractOrderState` rejects unsupported actions with InvalidOperationException. `OrderStateFactory` maps an OrderStatus to the appropriate component.

```mermaid
stateDiagram-v2
    [*] --> PENDING
    PENDING --> ACCEPTED : Operator accepts
    PENDING --> REJECTED : Operator rejects with reason
    PENDING --> CANCELLED : Customer cancels
    ACCEPTED --> PRINTING : Operator starts printing
    PRINTING --> READY_FOR_PICKUP : Generate pickup code
    READY_FOR_PICKUP --> COMPLETED : Verify code and record cash
    COMPLETED --> [*]
    REJECTED --> [*]
    CANCELLED --> [*]
```

`OrderService` retrieves the state and delegates each transition. It also handles authorization, history, pricing snapshots, pickup verification, and transaction boundaries. The ready state requires PAID before completion. Admin code replacement retains READY_FOR_PICKUP and records another audit entry. Terminal states reject further workflow actions.

## Observer for notifications and metrics

`OrderService` publishes `OrderStatusChangedEvent`. `notification/OrderStatusNotificationListener` observes it with @EventListener and writes a customer notification inside the existing transaction (Propagation.MANDATORY). Pickup-ready events include the customer-visible code. If the transaction fails, its database notification/history/payment changes also roll back.

`monitoring/OrderStatusMetricsListener` independently observes the event and increments Micrometer transition counters. This keeps notification and metric concerns outside the workflow service. Metrics are event counters rather than a financial ledger; the database reports remain the source for collected revenue.

Controller integration tests exercise complete HTTP workflows, invalid transitions, owner isolation, lockout persistence, expiry/recovery, and duplicate-payment prevention. Mockito service tests verify error paths without starting Spring.
