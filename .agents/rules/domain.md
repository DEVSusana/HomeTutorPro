# Domain Layer Rules (`domain/`)

Applies when creating or modifying files under `app/src/main/java/com/devsusana/hometutorpro/domain/`.

## Principles
- **Pure Kotlin Only:** Zero dependencies on Android SDK, Room, Firestore, or UI frameworks.
- **Business Rules Compliance:** All logic and use case implementations MUST inflexibly comply with `BUSINESS_RULES.md` at the repository root.
- **Coroutines & Dispatchers:** Keep use cases suspend/Flow-based and respect structured concurrency.

## Package Structure
- `domain/entities/`: Immutable `data class` models (e.g., `User.kt`, `Student.kt`).
- `domain/usecases/`: Use case interfaces (e.g., `ISaveStudentUseCase.kt`, `IGetCurrentUserUseCase.kt`).
- `domain/usecases/implementations/`: Concrete implementations (e.g., `SaveStudentUseCase.kt`).
- `domain/repository/`: Interfaces defining contracts for data access (e.g., `StudentRepository.kt`).

## Dependency Injection
- Bind new use case implementations via Hilt (`@Module`, `@InstallIn`). Verify bindings with `check_hilt_bindings`.
