# Migration Strategy

1. **Immutable History:** Existing Flyway migrations `V1` through `V20` in `backend/src/main/resources/db/migration/` must never be edited once applied.
2. **Forward-Only Changes:** Any future schema modification must be added as `V21__<description>.sql` or higher.
3. **Strict Validation:** `spring.jpa.hibernate.ddl-auto` is set to `validate` so application startup fails immediately on any entity/schema drift.
4. **PostgreSQL Requirements:** `V7` requires the `btree_gist` extension (`CREATE EXTENSION IF NOT EXISTS btree_gist;`) for venue time-overlap exclusion constraints.
