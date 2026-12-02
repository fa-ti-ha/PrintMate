# PrintMate architecture

PrintMate is a single-shop layered Spring Boot application using Java 21. Thymeleaf and Bootstrap provide the light web interface; REST controllers expose the same underlying services. PostgreSQL is the primary database. H2 profiles support local development and tests.

```mermaid
flowchart TD
    Browser --> Security[Spring Security / CSRF / account status filter]
    Security --> MVC[Thymeleaf controllers]
    Security --> REST[REST controllers and DTO validation]
    MVC --> Services[Application services]
    REST --> Services
    Services --> Patterns[Pricing Strategy / Order State / Event Observer]
    Services --> Repositories[Spring Data JPA repositories]
    Repositories --> PostgreSQL[(PostgreSQL)]
    Services --> PDFs[Private PDF storage and PDFBox]
    Services --> Events[OrderStatusChangedEvent]
    Events --> Notifications[Persisted in-app notifications]
    Events --> Metrics[Micrometer counters]
    Metrics --> Actuator --> Prometheus --> Grafana
```

Feature packages group authentication, users/roles, documents, pricing, orders/states, payments, notifications, administration, and monitoring. Common DTOs and global exception handlers provide consistent API responses. There are seven REST controllers and four MVC controllers.

OrderService controls transactional business actions and emits status events. PricingService uses BigDecimal and policy strategies. DocumentService validates PDFs and keeps storage operations coordinated with database commit/rollback. UserService normalizes accounts and assigns access roles. Repositories provide query-specific entity graphs where views/DTOs need document/customer data after the transaction has ended; open-in-view remains disabled.

User access roles use a many-to-many join with shared ADMIN, SELLER, BUYER records. A primary CUSTOMER, OPERATOR, or ADMIN business role selects the interface. Owners control their documents/orders. Operators process all orders in this one shop; this is not a multi-shop marketplace.

The supported production workflow is PENDING → ACCEPTED → PRINTING → READY_FOR_PICKUP → COMPLETED. Rejection/cancellation are terminal alternatives from PENDING. Cash is recorded at pickup; there is no external payment gateway, email/SMS delivery, or connection to printer hardware. Notifications are in-app. The operator downloads the PDF and performs physical printing.

Docker Compose configures PostgreSQL, the application, Prometheus, and Grafana. The image build, PostgreSQL HTTP tests, four-service Compose stack, restart persistence, and live monitoring were verified. Deployment and GitHub administration were outside the requested review.
