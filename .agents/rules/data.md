# Data Layer Rules (`data/`)

Applies when creating or modifying files under `app/src/main/java/com/devsusana/hometutorpro/data/`.

## Principles
- **Repository Pattern:** Implement interfaces defined in `domain/repository/`. Abstract local/remote data sources completely from `domain/`.
- **Offline-First & Sync:** Room Database is the local source of truth; Firebase Cloud Firestore handles cloud persistence/sync; Retrofit is preferred for external REST APIs.
- **Global Error Handling:** Catch data-source errors as close to the source as possible and map them into domain-level errors/results.
- **Concurrency:** Execute I/O operations on `Dispatchers.IO` using Kotlin Coroutines.

## Package Structure
- `data/repository/`: Repository implementations (e.g., `StudentRepositoryImpl.kt`).
- `data/local/`: Room database, `dao/`, `entities/`, `migrations/`.
- `data/remote/`: Remote data sources (Firestore, REST APIs).
- `data/models/`: Layer-specific data transfer/DB models.
- `data/mappers/`: Mappers converting between `data` models and `domain` entities (e.g., `StudentMapper.kt`).
