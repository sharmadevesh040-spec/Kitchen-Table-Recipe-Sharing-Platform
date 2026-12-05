# Kitchen Table

Server-rendered recipe sharing platform built with Java 17, Spring Boot 3.5.16, Spring MVC, Thymeleaf, Spring Security 6, and Spring Data JPA.

## How to Run

### Default (H2 file-mode database, zero setup)

On Windows:

```powershell
.\mvnw.cmd spring-boot:run
```

On macOS / Linux:

```bash
./mvnw spring-boot:run
```

Then open `http://localhost:8080`. The database is stored in `./data/` and uploaded photos in `./uploads/` (both git-ignored).

### Verification suite

```powershell
.\mvnw.cmd verify
```

### MySQL profile

```bash
MYSQL_URL=jdbc:mysql://localhost:3306/kitchentable \
MYSQL_USER=kitchentable \
MYSQL_PASSWORD=secret \
./mvnw spring-boot:run -Dspring-boot.run.profiles=mysql
```

### Seeded Accounts (Development Defaults)

Seeded automatically on first startup when the `users` table is empty (`app.seed.enabled=true`):

| Role | Email | Password |
|---|---|---|
| Admin | `admin@kitchentable.test` | `Admin@12345` (override via `APP_ADMIN_PASSWORD`) |
| User | `ananya@kitchentable.test` | `Cook@12345` |
| User | `kabir@kitchentable.test` | `Cook@12345` |
| User | `meera@kitchentable.test` | `Cook@12345` |
| User | `rohan@kitchentable.test` | `Cook@12345` |
| User | `priya@kitchentable.test` | `Cook@12345` |

### Environment Variables

- `APP_ADMIN_PASSWORD`: Password for the seeded admin account (defaults to `Admin@12345` for local development).
- `APP_UPLOAD_DIR`: Directory for uploaded recipe photos (defaults to `./uploads`).
- `APP_TIMEZONE`: Time zone ID for per-day statistics grouping (defaults to `ZoneId.systemDefault()`).
- `MYSQL_URL`, `MYSQL_USER`, `MYSQL_PASSWORD`: Connection settings when running with `-Dspring-boot.run.profiles=mysql`.

## Decisions

- **Immediate session revocation (`ActiveUserRefreshFilter`)**: Authenticated requests reload the `User` row by ID in a Spring Security filter after `SecurityContextHolderFilter`. If the account was deleted or disabled, the security context is cleared and the HTTP session is invalidated immediately; role or display-name updates refresh in place.
- **Schema management**: `spring.jpa.hibernate.ddl-auto=update` is used for H2 file mode and the `mysql` profile; tests run on in-memory H2 with `create-drop` and `app.seed.enabled=false`.
- **Calculated aggregates (`@Formula`)**: `Recipe.averageRating`, `Recipe.ratingCount`, and `Recipe.commentCount` use Hibernate `@Formula` subqueries with `r.stars * 1.0` so H2 averages preserve decimals and sorting via `Specification` + `Pageable` works without denormalized columns.
- **No-JS inline confirmations**: Delete confirmations and recipe rejection forms use native HTML `<details>` disclosure panels so moderation and deletion confirmations work without JavaScript, matching the CSS radio-button star rating picker.
- **Post-commit photo file deletion**: Deleting a recipe or user publishes `PhotoFilesDeleteEvent`, handled by `@TransactionalEventListener(AFTER_COMMIT)` so rolled-back transactions never delete files from disk. Newly uploaded files on rolled-back saves are cleaned up via `TransactionSynchronization.afterCompletion`.
- **Policy and visibility status codes**: Non-approved (`PENDING`/`REJECTED`) recipes return styled `404` to non-owners and non-admins so their existence is not disclosed. Disabled features (`ratings.enabled`, `comments.enabled`), admin attempts to submit/rate/comment/`/my`, and rating one's own recipe return styled `403`.
- **Record checkbox binding**: Form records with optional checkboxes (`AdminUserCreateForm`, `AdminUserEditForm`, `SettingsForm`) use `Boolean` components with primitive accessor helpers so unchecked submissions bind cleanly to `false`.
- **Timezone configuration**: `app.timezone` defaults to `ZoneId.systemDefault()` when empty and `UTC` in `src/test/resources/application.properties`.
- **Java runtime**: `pom.xml` sets `java.version = 17` and Spring Boot `3.5.16`; `mvnw.cmd` runs with `JAVA_HOME` (OpenJDK 21.0.9 on the build machine).
- **Color contrast**: All palette pairs from `:root` and added surface tints (`#F2ECE1`, `#ECF4EB`, `#FBEDED`) were checked and exceed 4.5:1 contrast (minimum 5.03:1 for `#6A635B` on `#F2ECE1`, 5.58:1 on `#FAF8F4`, 5.69:1 for white on `#8A5E0F`).

## Acceptance Checklist (Section 10)

Checks below were executed against the running application on `http://localhost:8080` using `curl` with separate cookie jars (**HTTP-level checks**), in addition to the 34 automated `.\mvnw.cmd verify` tests. Browser-based visual inspection was not run because the browser subagent session was cancelled at user request.

| # | Spec item | Where it lives | How checked | Result |
|---|---|---|---|---|
| 1 | Admin creates, edits, deletes user with exact confirmations | `AdminUserController`, `AdminUserService` | HTTP-level check (`curl` + cookie jar) | Pass |
| 2 | Last-admin and self-delete guards error and change nothing | `AdminUserService`, `/admin/users` | HTTP-level check (`curl` + cookie jar) | Pass |
| 3 | Admin approves/rejects recipe; status badge & rejection reason visible | `AdminRecipeController`, `AdminRecipeService` | HTTP-level check (`curl` + cookie jar) | Pass |
| 4 | Admin saves settings and each setting changes observable behavior | `AdminSettingsController`, `SettingsService` | HTTP-level check (`curl` + cookie jar) | Pass |
| 5 | Invalid settings show field errors and are not saved | `AdminSettingsController`, `SettingsForm` | HTTP-level check (`curl` + cookie jar) | Pass |
| 6 | `/admin` has 5-section sidebar, 4 counts, 5 oldest pending Review links | `AdminDashboardController`, `admin/dashboard.html` | HTTP-level check (`curl` + cookie jar) | Pass |
| 7 | `/admin/statistics` shows 4 charts & 3 server-rendered tables | `AdminDashboardController`, `StatisticsService` | HTTP-level check (`curl` + cookie jar) | Pass (JSON `/admin/statistics/data` and server tables verified; canvas draw not checked in browser) |
| 8 | `/admin/activity` streams live SSE events from a second session | `ActivityBroadcaster`, `/admin/activity/stream` | HTTP-level check (2 `curl` sessions: SSE listener + second cookie jar action) | Pass (SSE stream received `COMMENT_ADDED`; `Live` badge DOM update not checked in browser) |
| 9 | User shares recipe with 2 photos, sees pending in My recipes, hidden publicly | `MyRecipesController`, `RecipeService` | HTTP-level check (`curl` multipart + cookie jar) | Pass |
| 10 | User edits approved recipe -> returns PENDING; delete removes disk files | `MyRecipesController`, `PhotoCleanupListener` | HTTP-level check (`curl` + disk file check) | Pass |
| 11 | Search, filters, sort, and pagination preserve filter params | `RecipeDiscoveryController`, `RecipeSpecifications` | HTTP-level check (`curl`) | Pass |
| 12 | User rates, updates rating, comments, deletes comment; own note; admin view | `FeedbackController`, `RecipeDiscoveryService` | HTTP-level check (`curl` + cookie jar) | Pass (saved, updated, posted, deleted, own-recipe note, admin review link verified) |
| 13 | `/my` shows owner counts, avg rating, rejected reasons, recent feedback; 403 for admin | `MyRecipesController`, `RecipeService` | HTTP-level check (`curl` + cookie jar) | Pass |
| 14 | Anon `/admin` -> login; USER `/admin` -> 403; unknown id -> 404; `/error` -> 500 | `SecurityConfig`, `GlobalExceptionHandler`, `AppErrorController` | HTTP-level check (`curl`) | Pass |
| 15 | Missing CSRF refused; fake PNG rejected; `<script>` escaped; H2 off; identical login errors | `SecurityConfig`, `PhotoStorageService`, Thymeleaf `th:text` | HTTP-level check (`curl`) | Pass |
| 16 | Responsive layout at 375px & 1280px, sidebar->topbar, visible focus | `static/css/app.css`, `fragments/layout.html` | Not checked in live browser (browser subagent cancelled by user; CSS rules inspected) | Not checked in browser |
| 17 | Fresh start after deleting `./data` and `./uploads` gives identical seed counts | `SeedDataInitializer`, `seed/recipes.json` | HTTP-level check (restarted app after wiping `./data` & `./uploads`) | Pass |
