# Testing Strategy Rules (`test/` & `androidTest/`)

Applies when creating or modifying tests in `app/src/test/` or `app/src/androidTest/`, or when verifying new production logic.

## Testing Pyramid
Generate high-quality tests for every new or modified component, prioritizing fast unit tests:

1. **Unit Tests (`app/src/test/java/com/devsusana/hometutorpro/`):**
   - **Domain Layer:** Use cases and entities MUST have comprehensive unit tests with mocked repositories.
   - **Presentation Layer:** ViewModels MUST be unit tested with mocked use cases.
   - **Tools:** JUnit 5 (preferred), MockK/Mockito for mocking, Turbine for testing Kotlin `Flow`/`StateFlow`.
   - **Principles:** Deterministic, fast, isolated.

2. **Integration Tests:**
   - Test real component interactions (e.g., ViewModel + real UseCase + mocked Repository in `test/`, or Repository + in-memory Room DB in `androidTest/`).

3. **UI Tests (`app/src/androidTest/java/com/devsusana/hometutorpro/`):**
   - Test key user flows on `Screen` and `Content` composables using `androidx.compose.ui.test` (`findNodeWithTag`, `performClick`, `assertIsDisplayed`).
