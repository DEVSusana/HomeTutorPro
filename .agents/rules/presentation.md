# Presentation Layer Rules (`presentation/`)

Applies when creating or modifying files under `app/src/main/java/com/devsusana/hometutorpro/presentation/`.

## Jetpack Compose Guidelines
- **Compose API Guidelines:** Strictly follow [Android Compose API Guidelines](https://android.googlesource.com/platform/frameworks/support/+/androidx-main/compose/docs/compose-api-guidelines.md).
- **Mandatory Libraries:** Use `material3` and Compose extended icons.
- **Mandatory Previews:** Every significant visual `@Composable` (especially `Screen` and `Content`) MUST include at least one `@Preview`.

## Screen vs. Content Pattern (Strict State Hoisting)
- **`<Feature>Screen`:** Entry point that obtains the `@HiltViewModel`, collects `StateFlow`, manages `Scaffold`/`SnackbarHost`, and passes state + event lambdas down.
- **`<Feature>Content`:** Purely presentational, stateless `@Composable`. Does NOT reference ViewModels or business logic. Uses `rememberSaveable` only for transient UI state that must survive recreations.

## Layout & Tree Efficiency
- Use `Row`, `Column`, or `Box` for clear, shallow layouts; use `ConstraintLayout` for complex cross-alignments.
- Keep hierarchies flat, use `Lazy*` lists where appropriate, and place shared UI atoms in `presentation/ui/components/`.

## State Management (UDF) & Navigation
- **Unidirectional Data Flow (UDF):** ViewModels expose a single immutable `StateFlow` (e.g., `StateFlow<MyUiState>` or `UiState<T>` with `Loading`/`Success`/`Error`), and one-off effects via `SharedFlow` or `Channel`.
- **Mandatory Type-Safe Navigation (`presentation/navigation/`):** Define routes and arguments with Kotlin `sealed class` / `data object` types. Manual raw-string route concatenation is strictly forbidden.

## Dependency Injection (`presentation/di/`)
- Use **Hilt** (`@AndroidEntryPoint`, `@HiltViewModel`, `@Module`, `@InstallIn`). Do not mix DI frameworks or use manual global singletons.
