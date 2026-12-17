---
name: kotlin-android-master
description: Project-specific Kotlin + Jetpack Compose Android architecture, Hilt/SQLDelight/Retrofit conventions, and Table-Driven Testing for banana-project-mobile. Use when creating or refactoring Android screens, ViewModels, repositories, or Kotlin unit tests.
---

# Kotlin + Jetpack Compose Standards (`banana-project-mobile`)

Project-specific conventions for `app/` (`compileSdk 36`, `minSdk 33`, `JDK 17`). Real stack: **Jetpack Compose + Material 3**, **Hilt (KSP)**, **Voyager Navigator**, **Retrofit + `kotlinx.serialization`**, **SQLDelight (`BananaDatabase`)**, **Coil**, **`androidx.security.crypto`**, and **JUnit + `kotlinx-coroutines-test`**.

## 1. Architecture & Dependency Injection

- **Unidirectional Data Flow (UDF):** ViewModels expose read-only `StateFlow` / `SharedFlow` and receive UI actions through explicit methods or sealed events; Composables remain stateless where possible and render state cleanly.
- **Dependency Injection:** Inject repositories, services, and dispatchers via Hilt constructor injection (`@Inject`, `@HiltViewModel`). Never instantiate network/database clients inside ViewModels or Composables.
- **Persistence & Networking:** Keep local queries in SQLDelight (`src/main/sqldelight/`) and network DTOs annotated with `@Serializable` (`kotlinx.serialization`, not GSON) so serialization stays R8-safe.

## 2. Lifecycle, Compose Stability & UI Scaling

- **Lifecycle-Safe Flows:** Use `viewModelScope` in ViewModels and `collectAsStateWithLifecycle()` (or `repeatOnLifecycle(Lifecycle.State.STARTED)`) in Compose. Clean up listeners/callbacks in `DisposableEffect`.
- **Recomposition Discipline:** Annotate immutable UI state models with `@Immutable` / `@Stable` where helpful and avoid allocating heavy objects inside Composable bodies.
- **Responsive Layout & Assets:** Support compact/expanded layouts with `WindowWidthSizeClass`, flexible modifiers (`Modifier.weight()`, `fillMaxWidth()`), scalable `sp` typography, and vector drawables (`VectorDrawable`) over large rasters.

## 3. Table-Driven Unit Tests (`*Test.kt`)

Add or update companion JUnit tests (`app/src/test/`) for modified ViewModels, repositories, and helpers using Table-Driven Tests (`data class TestCase(...)`, `listOf(...)`, `testCases.forEach { tc -> ... }`) with `kotlinx-coroutines-test` (`runTest`) covering both happy and failure/edge paths.

## 4. Verification (Matches `.github/workflows/mobile-ci.yml`)

```bash
./gradlew testDebugUnitTest --no-daemon
```
