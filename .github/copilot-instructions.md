# LankaSpot Backend

## Build and test commands

- Java 17 and Maven are used. Prefer the Maven wrapper:
  - Build: `./mvnw clean package`
  - Compile only: `./mvnw compile`
  - Run the application: `./mvnw spring-boot:run`
  - Run the full test suite: `./mvnw test`
  - Run one test class: `./mvnw -Dtest=AdvertisementDomainModelTests test`
  - Run one test method: `./mvnw -Dtest=PropertyLocationConsentServiceTests#retrievesMessageForHighestNumericConsentVersionFromApplicationProperties test`
- No separate lint or formatting plugin is configured.
- Docker is required for the Testcontainers-backed context test. `src/test/java/com/lankaspot/server/ServerApplicationTests.java` imports `TestcontainersConfiguration`, which starts PostgreSQL, Kafka, and Redis containers.
- Use `./mvnw test -Dtest=ServerApplicationTests` only when containers are available.
- `SPRING_FLYWAY_ENABLED=false` and `SPRING_JPA_HIBERNATE_DDL_AUTO=update` are the local defaults; migrations are in `src/main/resources/db/migration/`. Set the Flyway variable explicitly when testing migration behavior.

## High-level architecture

- This is a Spring Boot 4.1.2-SNAPSHOT REST backend, organized by controller, service, repository, JPA model, DTO, event, and enum packages under `com.lankaspot.server`.
- PostgreSQL is the primary data store. JPA/Hibernate is used through Spring Data repositories, with schema migrations under `src/main/resources/db/migration/`. Flyway is disabled by default.
- Redis caches public listings and advertiser quote/list data. Listing reads use versioned keys and a short TTL; cache invalidation is coordinated through Kafka.
- Kafka handles cache invalidation, notifications, email, and analytics events. Kafka listeners retry four times and persist terminal failures in `dead_letter_events`.
- The public HTTP API is under `/api/v1`; role-protected routes are additionally guarded by `@PreAuthorize` and Keycloak realm roles converted to `ROLE_*` authorities.
- External integrations include Keycloak JWTs, Cloudinary uploads, PayHere checkout/webhooks, Geoapify geocoding, SMTP, and Redis.

### Core business flow

- `AdQuote` is the editable wizard content and immutable-version snapshot; `AdPolicy` holds commercial terms after checkout/fulfilment.
- `EntityMapping` links a quote to a policy and is the bridge used by reviewer and advertisement services.
- The quote wizard is a four-step flow: property details, media, reviewer/user confirmation, and plan/tier selection.
- Payment is deliberately two-phase:
  1. `PayhereCheckoutService` creates a signed `PaymentRegistry` snapshot from database-owned plan/tier prices.
  2. `PayhereNotifyService` verifies the PayHere webhook, locks registry/quote rows, posts the ledger, fulfils the advertisement/policy/payment, and creates the invoice.
- Duplicate PayHere callbacks must remain idempotent. Fulfilment checks registry status and `payment != null`; ledger posting checks for an existing payment-registry ledger transaction.
- Reviewer approval creates or activates the live advertisement and writes the `LiveAdCard` public listing projection. Public listing reads use `LiveAdCard`, `LiveTopAd`, Redis, and `LiveAdCardService` rather than hydrating the full domain aggregate.
- Payment and checkout changes should preserve the snapshot of plan/tier prices and never trust client-selected prices.

## Key conventions

- JWT subject names are Keycloak user IDs. Controllers receive `Authentication` and services commonly do `UUID.fromString(authentication.getName())`. Business ownership checks must compare that ID with `AdQuote.advertiserId`, `Advertisement.advertiser.keycloakUserId`, or the relevant owner field.
- Role checks use Keycloak realm roles. The expected role names are `ADVERTISER`, `REVIEWER`, `ADMIN`, and `SUPER_ADMIN`.
- API responses use `LankaspotResponse<T>` for most JSON endpoints. Success is created with `LankaspotResponse.success(...)`; expected business failures use a `LankaspotException` subclass and are converted by `GlobalExceptionHandler` with the same response shape.
- Use `@Valid` on request bodies for Jakarta validation. Validation failures are also returned by `GlobalExceptionHandler` as `VALIDATION_FAILED`.
- Keep HTTP input in DTOs and keep ownership, status-transition, and pricing rules in services/repositories. DTO records and Lombok data classes are both used; follow the package's existing style for the area being changed.
- Expected business errors belong in `com.lankaspot.server.exception` and should extend `LankaspotException`, not plain exceptions.
- Use `@Transactional(readOnly = true)` for retrievals and `@Transactional` for state changes. Use pessimistic-write repository methods such as `findByIdForUpdate` for concurrent edits to quotes and payment registries.
- Quote/status checks are status-sensitive. Editable pre-purchase statuses include `IN_COMPLETE` and `COMPLETE`; amendment flows have `REQUESTED_CHANGES` and `REJECTED` variants. Preserve those distinctions instead of treating every quote as editable.
- Property coordinates require location consent. `SavePropertyInfoRequest` and the database constraint keep both coordinates-or-neither and coordinate ranges consistent.
- The latest property-location consent is the highest numeric `PropertyLocationConsent_<number>` key in `m_application_properties`.
- Cloudinary is only for uploaded media. The asset service validates MIME type and configured size/count limits and cleans up previously uploaded assets if a batch fails.
- Cache invalidation after a database mutation should happen after commit using `TransactionSynchronizationManager.registerSynchronization(...afterCommit...)`; do not mutate Redis from inside a workflow as though a commit is guaranteed.
- Kafka cache listeners use `CacheInvalidationEventType` and may increment the public listing version or refresh feature/tier/top-ad caches. Analytics events are deduplicated by event ID and unique visitor/date data.
- Public analytics only run after consent checks and require an eligible active/approved advertisement. Engagement sessions are Redis-backed and require heartbeat timing/session ownership checks.
- Flyway migration names are versioned and additive. JPA `ddl-auto=update` is enabled by default for local work; model changes that affect production schema should include a migration.
