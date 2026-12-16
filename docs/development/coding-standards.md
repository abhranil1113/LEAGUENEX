# Backend Coding Standards

1. **Layered Modular Monolith:** Controllers (`api`) must delegate to services (`application`); never inject repositories directly into controllers.
2. **Constructor Injection & DTOs:** Use constructor injection and Java `record` DTOs with Jakarta Bean Validation (`@NotBlank`, `@NotNull`, `@Size`, `@Pattern`). Never expose JPA entities from controllers.
3. **Response Envelope:** Return `ApiResponse<T>` and `PageResponse<T>` consistently; let `GlobalExceptionHandler` map domain exceptions to `ApiError`.
4. **Security & Tenant Isolation:** Always pair `@PreAuthorize` permission checks with `ScopedAccessService` resource-scope verification (`organization`, `league`, `club`, `team`, `athlete`).
5. **Parameterized SQL & Locking:** Never concatenate user input into SQL strings. Use `FOR UPDATE` / `FOR UPDATE SKIP LOCKED` for state transitions, token rotation, outbox claiming, and DLQ resolution.
6. **Auditability:** Record administrative mutations in `audit_logs` and never log raw tokens, passwords, or secrets.
