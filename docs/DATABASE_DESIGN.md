# PrintMate database design

PostgreSQL is the application database. The local profile uses persistent H2 for convenient development; the default automated suite uses isolated H2 in PostgreSQL compatibility mode. H2 is not proof of PostgreSQL compatibility. `PostgresFeatureIT` reruns the HTTP suite on PostgreSQL 16. On 18 November 2026 all 40 HTTP tests passed on PostgreSQL, and the running Compose database was inspected to confirm its nine tables.

## Tables and actual JPA mappings

| Table | Entity and key fields | Relationships |
|---|---|---|
| users | User: id, full_name, email (unique), password_hash, phone, role, enabled, created_at, updated_at | Customer of orders; uploader of documents; recipient of notifications; many-to-many access roles |
| roles | AccessRole: code primary key; ADMIN, SELLER, BUYER | Shared by users through user_roles |
| user_roles | user_id and role_code foreign keys | Join table for User.accessRoles (@ManyToMany) |
| documents | Document: id, uploaded_by, original_filename, stored_filename (unique), content_type, file_size, page_count, storage_path, uploaded_at | Many documents to one uploader; one document may be printed in several orders |
| pricing_rules | PricingRule: id, color_mode, paper_size, print_sides, price_per_page, active, updated_by, updated_at | Unique option combination and active flag; prices are copied into orders, rather than referenced by a foreign key |
| discount_policy | DiscountPolicy: singleton id (1), threshold, percentage, updated_by, updated_at, version | Shop-wide volume discount; no row means application defaults apply. Changes affect new quotes/orders only. |
| print_orders | PrintOrder: id, order_number (unique), customer_id, document_id, settings, page_start/end, selected_page_count, copies, unit_price, discount_amount, total_price, order_status, payment_status, pickup code/hash/expiry/attempts, notes, timestamps, version | Many-to-one customer and document; optimistic version prevents lost updates |
| order_status_history | OrderStatusHistory: id, order_id, previous_status, new_status, changed_by, remarks, created_at | Many audit records to one order |
| payment_records | PaymentRecord: id, order_id, amount, payment_method, payment_status, paid_at, recorded_by | One-to-one order; one settled payment per order |
| notifications | Notification: id, user_id, order_id, message, is_read, read_at, created_at | Many notifications to one user and optional order |

The default primary business roles CUSTOMER and OPERATOR map to persisted BUYER and SELLER access roles. ADMIN maps directly. `DataInitializer` creates shared roles and backfills role associations in earlier databases. `UserService` assigns the primary role and its access role together.

```mermaid
erDiagram
    USERS ||--o{ USER_ROLES : has
    ROLES ||--o{ USER_ROLES : grants
    USERS ||--o{ DOCUMENTS : uploads
    USERS ||--o{ PRINT_ORDERS : places
    DOCUMENTS ||--o{ PRINT_ORDERS : references
    PRINT_ORDERS ||--o{ ORDER_STATUS_HISTORY : tracks
    PRINT_ORDERS ||--o| PAYMENT_RECORDS : settles
    USERS ||--o{ NOTIFICATIONS : receives
    PRINT_ORDERS ||--o{ NOTIFICATIONS : triggers
```

The database demonstrates 1:M, M:1, M:M and 1:1 cardinalities. Ownership joins and pricing values are required. Indexes support email uniqueness, customer/order status lookups, date queries, and notification lookups. Consult entity annotations for exact names and column lengths; there is no checksum column or pricing-rule foreign key on an order.

## Money and history

All monetary calculations use BigDecimal and two decimal places. `total_price` is the final amount after discount; subtotal is total_price + discount_amount. Printed page count is selected_page_count × copies. An order stores its price snapshot, so editing or deleting a current rule does not rewrite previous charges.

Orders remain available after cancellation/rejection. A document used by an order cannot be deleted. A user referenced by retained data cannot be deleted; disable the account instead. Removing a user also removes that user's join-table associations, without deleting shared role records. Pickup verification, payment, status history, and notification changes are transactional. A wrong code uses a dedicated exception that commits only its attempt counter. Pessimistic row locks serialize pickup verification/code replacement; parallel attempts and duplicate settlement were tested on both databases.

Schema creation/update is handled by Hibernate (`ddl-auto=update` in application/local configuration and `create-drop` in tests). The dashboard update adds `discount_policy`, bringing the schema to ten tables; the nine-table inspections above predate that update. A versioned database migration tool is not currently used.
