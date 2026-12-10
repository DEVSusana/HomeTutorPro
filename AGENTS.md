# HomeTutorPro — Project Constitution (`AGENTS.md`)

**Root Package:** `com.devsusana.hometutorpro`  
**Architecture:** Monomodule Clean Architecture (`domain/`, `data/`, `presentation/`) + MVVM + Unidirectional Data Flow (UDF)

---

## 1. Mandatory Stack & Global Invariants

* **Language & UI:** Kotlin exclusive; Jetpack Compose (`material3`) for all UI.
* **Concurrency:** Kotlin Coroutines exclusively (`Dispatchers.IO` for network/DB, `Main` for UI, `Default` for CPU).
* **Persistence & Networking:** Room (local source of truth), Firebase Cloud Firestore (cloud sync), Retrofit (REST APIs).
* **Dependency Injection:** **Hilt** via constructor injection exclusively (no service locators or manual global singletons).
* **All Code in English:** Every package, class, function, variable, comment, KDoc, and log message MUST be in English.

---

## 2. Clean Code, Naming & Size Limits

* **Case Conventions:** `camelCase` (variables, functions, parameters), `PascalCase` (classes, interfaces, objects, composables, `.kt` files), `SCREAMING_SNAKE_CASE` (constants).
* **SOLID & DRY:** Single responsibility, low coupling, high cohesion; never duplicate logic.
* **Hard Size Limits:**
  * Max **300 lines** per file (excluding generated code or pure static catalogs).
  * Max **50–60 lines** per function or `@Composable`.
  * Decompose `when` / `if-else` blocks exceeding 10 branches into Strategy/handler classes.
* **Documentation:** Add concise KDoc on classes, interfaces, and public functions; avoid redundant comments.

---

## 3. Build, Navigation & Dependency Hygiene

* **Mandatory Type-Safe Navigation:** Use Kotlin `sealed class` / `data object` routes in `presentation/navigation/`. Raw string route concatenation is forbidden.
* **Centralized Dependencies:** Declare all dependencies in `gradle/libs.versions.toml` and sync after Gradle changes.
* **Build & Test Verification:** Execute `./gradlew compileDebugKotlin` and relevant `./gradlew test` after significant code changes.

---

## 4. Just-in-Time Rules Index (`.agents/rules/`)

Load ONLY the rule file(s) relevant to the layer you are modifying:

| Layer / Scope | Rule File |
| :--- | :--- |
| Business Rules (Domain Invariants) | [BUSINESS_RULES.md](BUSINESS_RULES.md) |
| Domain (`domain/`) | [.agents/rules/domain.md](.agents/rules/domain.md) |
| Data (`data/`) | [.agents/rules/data.md](.agents/rules/data.md) |
| Presentation (`presentation/`) | [.agents/rules/presentation.md](.agents/rules/presentation.md) |
| Tests (`test/`, `androidTest/`) | [.agents/rules/testing.md](.agents/rules/testing.md) |

* **AI Factory Contract:** [.agents/factory.json](.agents/factory.json) (executed via `ai-factory`; see [docs/GUIA_MAESTRA_BUCLE_AGENTICO.md](docs/GUIA_MAESTRA_BUCLE_AGENTICO.md)).
