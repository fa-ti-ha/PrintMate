# PrintMate REST API

Open `/swagger-ui.html` for the generated API explorer; the JSON specification is `/api-docs`. Local-profile URLs use port 8085; Docker uses 8080.

Authentication uses a server session. Submit `email` and `password` to `POST /login`. State-changing requests need `_csrf` as a form parameter or the token/header named by the `_csrf` and `_csrf_header` HTML meta elements. POST `/logout` ends the session. JSON responses normally have `success`, `message`, and `data`; successful DELETE responses have no body.

## Endpoint directory

| Method | Path | Purpose and access |
|---|---|---|
| POST | /api/auth/register | Public customer registration; 201 |
| GET | /api/users/me | Current authenticated profile |
| POST | /api/documents | Owner PDF upload (multipart `file`); 201 |
| GET | /api/documents | Current user's document library |
| GET | /api/documents/{id} | Authorized metadata |
| GET | /api/documents/{id}/download | Authorized PDF download |
| PUT | /api/documents/{id} | Owner rename, `{filename}` |
| DELETE | /api/documents/{id} | Owner removes unused PDF; 204 |
| GET | /api/pricing/rates | Public active printing rates |
| POST | /api/pricing/quote | Public server quote with CSRF |
| POST | /api/orders | Customer places order; 201 |
| GET | /api/orders/my | Customer's orders |
| GET | /api/orders/{id} | Customer's own order |
| POST | /api/orders/{id}/cancel | Customer cancels own pending order |
| GET | /api/operator/orders?status=PENDING | Operator/admin queue, optional status |
| POST | /api/operator/orders/{id}/accept | Accept pending order |
| POST | /api/operator/orders/{id}/reject | Reject with `{reason}` |
| POST | /api/operator/orders/{id}/start-printing | Start accepted job |
| POST | /api/operator/orders/{id}/ready | Mark printing job ready and generate code |
| POST | /api/operator/orders/{id}/verify-pickup | Verify `{pickupCode}`, confirm cash, complete |
| POST | /api/admin/orders/{id}/pickup-code | Admin recovery for a ready order |
| GET | /api/notifications | Own notifications |
| PATCH | /api/notifications/{id}/read | Mark own notification read |
| GET | /api/admin/users | Admin user list |
| GET | /api/admin/users/{id} | Admin reads user |
| POST | /api/admin/operators | Admin creates staff account; 201 |
| PUT | /api/admin/users/{id} | Admin updates `{fullName, phone}` |
| DELETE | /api/admin/users/{id} | Admin deletes non-admin user without retained data; 204 |
| GET | /api/admin/pricing-rules | Admin price list |
| GET | /api/admin/pricing-rules/{id} | Admin reads rule |
| POST | /api/admin/pricing-rules | Admin creates unique option/rate combination; 201 |
| PUT | /api/admin/pricing-rules/{id} | Admin updates `{pricePerPage}` |
| DELETE | /api/admin/pricing-rules/{id} | Admin deletes current rule; 204 |
| GET | /api/admin/reports/daily | Collected revenue and completed paid orders today |
| GET | /api/admin/reports/monthly | Collected revenue and completed paid orders this month |

## Quotation example

```json
{"colorMode":"BLACK_AND_WHITE","paperSize":"A4","printSides":"SINGLE_SIDED","pageStart":2,"pageEnd":4,"totalPdfPages":7,"copies":2}
```

At the default 3 BDT rate this returns 3 selected pages, 6 billable pages, and a total of 18 BDT. Client-supplied page counts are estimates for quotations only. Order creation gets the PDF's verified page count from storage and recalculates the price.

## Order example

```json
{"documentId":1,"colorMode":"BLACK_AND_WHITE","paperSize":"A4","printSides":"SINGLE_SIDED","pageStart":2,"pageEnd":4,"copies":2}
```

Extra client price fields are ignored. The customer must own the document. Copies must be 1–100, the inclusive contiguous range must fit the PDF, and the total must fit the monetary storage limit. Rates apply per printed page for both single/double-sided jobs.

## Status and error semantics

Creation returns 201, ordinary reads/updates return 200, and deletions return 204. Invalid JSON/enums/fields/business actions return 400, unauthenticated API reads 401, forbidden access or missing CSRF 403, missing resources 404, unsupported HTTP methods 405, unsupported content types 415, and duplicate/in-use/concurrently changed records 409. Unexpected errors return a generic 500 message. The browser form for cash settlement validates the amount received; the REST verification action records collection of the exact order total.

Document, user, and pricing-rule endpoints provide full CRUD. Order history is retained using cancellation/rejection instead of destructive order deletion.
