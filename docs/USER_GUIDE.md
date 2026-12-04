# PrintMate user guide

## After signing in

Customers land on `/customer/dashboard`, operators on `/operator/dashboard`, and administrators on `/admin/dashboard`. The shared `/dashboard` entry point and PrintMate logo lead to the signed-in account's own dashboard. Dashboard links and server permissions follow the account's role; administrators can also use the operator queue.

## Customer

1. Register with your name, email, password, and optional phone number. Sign in using your email.
2. Choose New Order. Upload a PDF up to 25 MB or choose an existing PDF from your library. Wait for the verified page count.
3. Select paper size, ink color, print sides, first/last page, and 1–100 copies. Add a note if needed. Review the itemized server quote and place the order.
4. Check My Orders for progress. A pending order can be cancelled; accepted/printing jobs cannot be cancelled through the customer workflow.
5. Open Notifications for updates and mark messages read. Once ready, your order page and notification show the pickup code. Bring it to the counter and pay the displayed amount.
6. In Documents, download or rename a PDF. Unused documents can be deleted; documents attached to orders remain available for history. Your profile is accessible from your name in the navigation.

The dashboard counts accepted jobs as active, shows all orders awaiting pickup even when they are older than the five recent orders, and displays the latest notifications with mark-read actions. Summary cards open the matching order filters. The notification bell shows the unread count throughout customer pages. Order details include a progress indicator, payment status, receipt reference after payment, and status history. Expired or locked pickup codes show a renewal message.

Rates are per printed page. The selected inclusive range multiplied by copies determines the billable page count. Duplex changes the applicable shop rate; it does not divide the billable page count. A default 10% volume discount applies from 50 billable pages.

## Operator

Sign in with a shop-provisioned operator account. The dashboard opens the active queue, with oldest submissions first. Choose All orders to include history. Search by full order number (case insensitive), combine it with a status filter, and use Reset to clear the view. Pending jobs waiting at least 30 minutes and pickup codes needing administrator renewal are flagged. This age indicator is a review prompt, not a promised turnaround time.

Open a job to review settings, the selected range, instructions, and the downloadable PDF. Accept a pending job, or enter a rejection reason on its detail page to notify the customer. Start printing an accepted job and mark a printing job ready. Physical printing is performed by the shop outside the app.

At pickup, enter the customer's six-digit code and cash received. The web form rejects an amount below the amount due. A valid code records the exact order total as a cash receipt and completes the job. Any change is handled at the counter. Incorrect codes use an attempt, and five attempts lock verification. Expired/locked codes require an administrator to issue a replacement.

## Administrator

The admin dashboard shows today's, this month's, and all-time collected cash separately from unpaid active order value. It also shows customer/operator counts, completed billable pages, the ten latest orders, all queue status counts, and attention prompts. Click a workload count to open that queue. Monitoring tools are kept in an expandable panel and only display configured monitoring links.

User management creates operator accounts and enables/disables non-admin accounts. Disabling a user revokes access on the next authenticated request. Administrators may also operate the printing queue and replace expired/locked pickup codes from a ready order's detail page.

Pricing edits affect new quotes/orders; historical order totals remain unchanged. Pricing configuration also saves a shop-wide discount threshold and percentage (0% disables the discount); these settings persist in the database and the public rates page displays them. Until saved, the configuration defaults apply: 10% from 50 billable pages.

Reports accept a daily date and a calendar month. They distinguish orders submitted during the period from paid jobs completed during the period and include the selected day's pickup list. API documentation demonstrates document, user, and pricing-rule CRUD operations. Deletion of accounts/documents referenced by order history is restricted.

## Local demo access

Run with the local profile and open http://localhost:8085. The demo admin is admin@example.com / Admin@123; the operator is operator@example.com / Operator@123. Register a customer yourself. Those are local demonstration credentials only. Docker staff credentials are supplied through .env, and Docker normally uses port 8080.
