# BrewBuddy — Developer Architecture Guide

A personal Android application for tracking coffee: roasters, bags, and brews.
Built with Kotlin, Jetpack Compose, Room, Hilt, and MVVM architecture.

---

## Table of Contents

1. [Project Overview](#1-project-overview)
2. [Tech Stack and Dependencies](#2-tech-stack-and-dependencies)
3. [Project Structure](#3-project-structure)
4. [Architecture Pattern (MVVM)](#4-architecture-pattern-mvvm)
5. [Data Layer — Room Database](#5-data-layer--room-database)
6. [ViewModel Layer](#6-viewmodel-layer)
7. [UI Layer — Navigation](#7-ui-layer--navigation)
8. [UI Layer — Theming](#8-ui-layer--theming)
9. [UI Layer — Screens and Compose Patterns](#9-ui-layer--screens-and-compose-patterns)
10. [Dependency Injection (Hilt)](#10-dependency-injection-hilt)
11. [Data Flow: End to End](#11-data-flow-end-to-end)
12. [Best Practices Audit and Improvement Suggestions](#12-best-practices-audit-and-improvement-suggestions)

---

## 1. Project Overview

BrewBuddy is a single-activity Android app with two top-level destinations, switched with a bottom navigation bar:

| Destination | What it does |
|---|---|
| **Coffee** | Records the three-level hierarchy: Roasters → Coffee bags → Individual brews with brew parameters and ratings |
| **Insights** | Read-only charts and summary figures derived from those records |

Within Coffee, content is organized into tabs (Brews / Bags / Roasters). Adding and editing records is done via modal bottom sheets that slide up over the list.

> **History:** the app began life as "ManzerTracker" and also tracked fitness workouts. That feature was removed in schema version 5. The Kotlin package (`com.supermanzer.manzertracker`), `applicationId`, and database file name (`manzer_tracker_db`) keep the old name on purpose — see [5.4](#54-appdatabase-and-singleton-pattern).

---

## 2. Tech Stack and Dependencies

All dependency versions are centralized in `gradle/libs.versions.toml` (the Gradle version catalog). This is the modern replacement for hardcoding version strings in each `build.gradle` file.

| Library | Purpose |
|---|---|
| **Jetpack Compose + Material3** | Declarative UI toolkit. Replaces XML layouts entirely. |
| **Compose BOM** | Bill of Materials — ensures all Compose libraries use compatible versions without specifying each individually. |
| **Navigation Compose** | In-app routing between the Coffee and Insights destinations. |
| **Room** | SQLite ORM. Provides compile-time SQL validation, DAO interfaces, and reactive `Flow`-based queries. |
| **Hilt** | Dependency injection. Generates the code that builds the database, DAO, repository and ViewModels at compile time. |
| **Hilt Navigation Compose** | Provides `hiltViewModel()`, which retrieves a Hilt-built ViewModel scoped to the current navigation destination. |
| **KSP (Kotlin Symbol Processing)** | Code generator used by both Room and Hilt at build time. Replaces the older KAPT. |
| **Lifecycle ViewModel Compose** | Provides the plain `viewModel()` composable. Still declared, though the screens now call `hiltViewModel()`. |
| **Material Icons Extended** | The wider icon set, for icons such as `Coffee` and `BarChart`. |
| **JUnit + kotlinx-coroutines-test** | JVM unit tests, including the ViewModel tests. |

**Build tooling:**
- `compileSdk = 35`, `targetSdk = 35`, `minSdk = 26` (Android 8.0+)
- Hilt needs its Gradle plugin (`com.google.dagger.hilt.android`) as well as the library and the `ksp(...)` compiler.
- `android.disallowKotlinSourceSets=false` in `gradle.properties` lets KSP register its generated sources alongside AGP's built-in Kotlin support.
- `isMinifyEnabled = false` on the release build — code shrinking is disabled, which is fine for personal apps but should be enabled before any production release.

---

## 3. Project Structure

```
app/src/main/java/com/supermanzer/manzertracker/
├── BrewBuddyApplication.kt         # @HiltAndroidApp — root of the dependency graph
├── MainActivity.kt                 # @AndroidEntryPoint — theme, bottom navigation bar, NavHost
│
├── di/
│   └── DatabaseModule.kt           # Hilt module: how to build AppDatabase and CoffeeDao
│
├── data/                           # Data layer
│   ├── AppDatabase.kt              # @Database declaration, migrations, singleton factory
│   ├── Converters.kt               # TypeConverters: Instant / LocalDate <-> Long
│   ├── CoffeeEntities.kt           # @Entity: Roaster, CoffeeBag, CoffeeBrew; BrewMethod enum
│   ├── CoffeeDao.kt                # @Dao: CRUD + Flow queries for coffee
│   ├── CoffeeRepository.kt         # The only way ViewModels reach coffee data
│   └── BrewInsights.kt             # Pure functions: Insights summaries and the fresh-bag recipe suggestion
│
└── ui/
    ├── navigation/
    │   └── Screen.kt               # Sealed class defining routes and nav bar items
    ├── theme/
    │   ├── Color.kt                # Color constants for the coffee theme and chart marks
    │   ├── Type.kt                 # Typography scale
    │   └── Theme.kt                # BrewBuddyTheme, color schemes, screen gradient, chart colour
    ├── viewmodels/
    │   ├── CoffeeUiState.kt        # CoffeeUiState, plus the CoffeeTab and CoffeeFormType enums
    │   ├── CoffeeViewModel.kt      # State + actions for coffee data
    │   └── InsightsViewModel.kt    # Combines the three tables into one BrewInsights state
    ├── components/                 # One composable per file
    │   ├── BrewItem.kt / BagItem.kt / RoasterItem.kt        # List cards
    │   ├── BrewDetail.kt / BagDetail.kt / RoasterDetail.kt  # Bottom sheet detail views
    │   ├── DetailSection.kt / DetailRow.kt                  # Building blocks for detail views
    │   ├── DropdownField.kt / WheelNumberPicker.kt / WheelPickerField.kt  # Reusable form inputs
    │   └── StatTile.kt / ChartCard.kt / RatingLineChart.kt / RatingBarList.kt / BrewConfigList.kt  # Insights building blocks
    └── screens/
        ├── CoffeeScreen.kt         # Tab host, FAB, bottom sheet orchestration
        ├── CoffeeForms.kt          # CoffeeBrewForm, RoasterForm, CoffeeBagForm
        └── InsightsScreen.kt       # Stat tiles and rating charts

app/src/test/java/com/supermanzer/manzertracker/
├── BrewInsightsTest.kt             # The pure aggregation functions
├── CoffeeViewModelTest.kt          # Sheet, tab, save and delete behaviour
├── InsightsViewModelTest.kt        # Opening and closing the bag detail
├── FakeCoffeeDao.kt                # In-memory CoffeeDao
└── MainDispatcherRule.kt           # Stands in for Dispatchers.Main on the JVM
```

---

## 4. Architecture Pattern (MVVM)

The app follows **MVVM (Model-View-ViewModel)** with a clear separation of concerns:

```
┌───────────────────────────────────┐
│           UI (Compose)            │  Draws state, reports events
│    Screens / Components / Forms   │
└──────┬─────────────────────▲──────┘
       │ events              │ state (StateFlow)
       │ (function calls)    │
┌──────▼─────────────────────┴──────┐
│             ViewModel             │  Holds UI state, launches coroutines
│ CoffeeViewModel / Insights...     │
└──────┬─────────────────────▲──────┘
       │ suspend calls       │ Flow<List<T>>
┌──────▼─────────────────────┴──────┐
│          CoffeeRepository         │  The app's data API
└──────┬─────────────────────▲──────┘
       │                     │
┌──────▼─────────────────────┴──────┐
│    CoffeeDao → Room → SQLite      │  SQL queries
└───────────────────────────────────┘

Hilt builds the lower objects and passes each one into the layer above it.
```

**Key principle: unidirectional data flow.** State travels down and events travel up. A composable never edits the data it is showing; it calls a ViewModel function, the ViewModel (or the database behind it) changes, and the new state flows back down. This works because there is exactly one owner for each piece of state, so two parts of the screen cannot disagree about it, and every change has one traceable path.

Each layer knows only about the one directly below it: the UI never touches the repository or DAO, and ViewModels never touch the DAO.

---

## 5. Data Layer — Room Database

### 5.1 Entities

Entities are plain Kotlin `data class` objects annotated with `@Entity`. Room maps each class to a database table.

The schema has three tables in a strict hierarchy:

```
Roaster ──(1:many)──> CoffeeBag ──(1:many)──> CoffeeBrew
```

```kotlin
@Entity(tableName = "roasters")
data class Roaster(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val location: String? = null
)
```

- `@PrimaryKey(autoGenerate = true)` tells Room to assign IDs automatically. Default of `0` means "new record" — Room replaces 0 with the real auto-incremented value.
- `val location: String? = null` — nullable fields become `NULL`-able columns.

`CoffeeBag` and `CoffeeBrew` use `@ForeignKey` to enforce referential integrity:

```kotlin
@Entity(
    tableName = "coffee_bags",
    foreignKeys = [
        ForeignKey(
            entity = Roaster::class,
            parentColumns = ["id"],
            childColumns = ["roasterId"],
            onDelete = ForeignKey.CASCADE   // deleting a Roaster deletes its bags
        )
    ],
    indices = [Index("roasterId")]          // index required to avoid a Room warning AND improves join performance
)
```

> **Why the `Index`?** SQLite requires an index on foreign key columns for efficient lookups. Without it, every query joining on `roasterId` does a full table scan. Room will emit a warning at build time if you omit it.

### 5.2 TypeConverters

Room can only store primitive types (Int, Long, String, etc.) natively. `java.time.Instant` and `LocalDate` are objects, so they must be converted:

```kotlin
class Converters {
    @TypeConverter
    fun fromInstant(instant: Instant?): Long? = instant?.toEpochMilli()

    @TypeConverter
    fun toInstant(value: Long?): Instant? = value?.let { Instant.ofEpochMilli(it) }

    // LocalDate is stored as UTC-midnight epoch millis
    ...
}
```

Both types are stored as epoch milliseconds — a `Long`. The converters are registered on the database:

```kotlin
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase()
```

### 5.3 DAOs (Data Access Objects)

DAOs are Kotlin `interface`s annotated with `@Dao`. Room generates the implementation class at compile time via KSP.

**Reactive queries with Flow:**

```kotlin
@Query("SELECT * FROM roasters ORDER BY name ASC")
fun getAllRoasters(): Flow<List<Roaster>>
```

`Flow<T>` is a Kotlin coroutines concept. Think of it as a stream that automatically emits a new list every time the underlying table changes. The UI subscribes to this stream and redraws whenever new data arrives — no manual refresh needed.

Note that `Flow`-returning queries are **not** `suspend` functions. `suspend` is used only for one-shot write operations:

```kotlin
@Insert(onConflict = OnConflictStrategy.REPLACE)
suspend fun insertRoaster(roaster: Roaster): Long   // suspend, one-shot, returns the new row ID

@Query("SELECT * FROM roasters ORDER BY name ASC")
fun getAllRoasters(): Flow<List<Roaster>>            // NOT suspend — ongoing stream
```

### 5.4 AppDatabase and Singleton Pattern

```kotlin
@Database(entities = [Roaster::class, CoffeeBag::class, CoffeeBrew::class], version = 6, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun coffeeDao(): CoffeeDao

    companion object {
        @Volatile
        private var Instance: AppDatabase? = null

        fun getDatabase(context: Context): AppDatabase {
            return Instance ?: synchronized(this) {
                Room.databaseBuilder(context, AppDatabase::class.java, "manzer_tracker_db")
                    .addMigrations(MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6)
                    .build()
                    .also { Instance = it }
            }
        }
    }
}
```

- `@Volatile` ensures the `Instance` variable is always read from main memory, not a thread-local CPU cache. This makes the null-check safe across threads.
- `synchronized(this)` prevents two threads from simultaneously creating two database instances (double-checked locking pattern).
- `addMigrations(...)` registers explicit `Migration` objects. There is no `fallbackToDestructiveMigration()`, so a version bump without a matching migration crashes at startup rather than silently wiping data.
- `exportSchema = false` suppresses Room's schema export file generation. Best practice is to set this to `true` and commit the schema files, which serve as a migration audit trail.

**Why the version went 4 → 5 when fitness was removed.** Room hashes the entity list into an *identity hash* stored in the database file. Removing entities changes that hash, so opening an existing version-4 file with the new code would fail with "Room cannot verify the data integrity". `MIGRATION_4_5` drops the five fitness tables (children first, so no foreign key is left dangling) and leaves the coffee tables untouched.

**Version 5 → 6** added `CoffeeBrew.nextBrewIdeas`, a nullable note on what to change next time. Adding a nullable column is the gentlest kind of migration: one `ALTER TABLE ... ADD COLUMN`, and existing rows simply read as `NULL`.

**Names that deliberately still say "manzertracker".** Android identifies an installed app by its `applicationId`, and Room identifies the database by its file name. Changing either would make the rebranded build look like a brand-new app with an empty database. The user-facing name comes from `app_name` in `strings.xml`, which is independent of both.

### 5.5 CoffeeRepository

```kotlin
class CoffeeRepository @Inject constructor(private val coffeeDao: CoffeeDao) {

    val allRoasters: Flow<List<Roaster>> = coffeeDao.getAllRoasters()
    // allBags, allBrews likewise

    suspend fun addRoaster(roaster: Roaster) = coffeeDao.insertRoaster(roaster)
    // add / update / delete for roasters, bags and brews
}
```

This is the **repository pattern**: callers ask for "all brews" or "save this brew" without knowing where the data lives. Today every function is a one-line pass-through, which is expected for an app with a single local source. The value is in the seam. Caching, a network sync, or a query that spans several tables would go here, and no ViewModel would change. Both ViewModels also share one data API this way.

The repository holds no state of its own (Room is the source of truth), so it does not need to be a singleton: two instances reading the same DAO behave identically.

It is a concrete class, not an interface. Tests substitute one level lower, by giving a real repository a `FakeCoffeeDao`. An interface would earn its place once there is a second implementation.

---

## 6. ViewModel Layer

### 6.1 Purpose

ViewModels bridge the data and UI layers. They:
- Convert `Flow<T>` from the repository into `StateFlow<T>` that the UI can `collectAsState()`
- Hold UI state, such as the selected tab and the open sheet
- Expose one function per user action, and launch coroutines for writes so the UI stays responsive
- Survive configuration changes (screen rotation): they are scoped to the navigation destination, not to the `Activity` instance that rotation destroys

### 6.2 StateFlow and `stateIn`

```kotlin
val allRoasters: StateFlow<List<Roaster>> = repository.allRoasters
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
```

Breaking this down:
- `repository.allRoasters` is a `Flow<List<Roaster>>`, a cold stream from Room
- `.stateIn(...)` converts it to a `StateFlow`, a **hot** stream that always has a current value
- `viewModelScope` is the coroutine scope tied to this ViewModel's lifetime
- `SharingStarted.WhileSubscribed(5000)` keeps the upstream Flow active only while there are subscribers. The `5000` millisecond grace period means it stays alive for 5 seconds after the last one leaves (e.g. during rotation), preventing a restart if the UI comes back quickly
- `emptyList()` is the initial value before any database results arrive

UI state that does not come from the database has to be held somewhere writable. `CoffeeViewModel` keeps it in a `SavedStateHandle`, a key-value map that Hilt supplies and that Android writes into the saved instance state `Bundle`:

```kotlin
val uiState: StateFlow<CoffeeUiState> = savedState.getStateFlow(UI_STATE_KEY, CoffeeUiState())

private fun updateState(transform: (CoffeeUiState) -> CoffeeUiState) {
    savedState[UI_STATE_KEY] = transform(uiState.value)
}

fun selectTab(tab: CoffeeTab) = updateState { it.copy(selectedTab = tab) }
```

The screen gets a read-only `StateFlow` and the write function is private, which is what enforces unidirectional flow: the screen can observe `uiState` but can only change it by calling a function. `copy` replaces the whole immutable object, so observers never see a half-applied change. `CoffeeUiState` implements `Serializable` so that it fits in a `Bundle`.

`InsightsViewModel` uses plain `MutableStateFlow`s for its selections, since nothing is typed there and losing them costs one tap.

### 6.3 Write Operations

```kotlin
fun addBrew(brew: CoffeeBrew) {
    dismissSheet()
    viewModelScope.launch {
        repository.addBrew(brew)
    }
}
```

`viewModelScope.launch` starts a coroutine, and Room runs the `suspend` DAO function off the main thread. The UI calls `viewModel.addBrew(...)` and returns immediately. Every add and update closes the sheet itself, so "saving closes the form" is a rule in one testable place rather than something each caller must remember.

`confirmDelete()` receives no entity. It reads `selectedId` and `activeForm` from its own state, then looks the record up with `repository.allBrews.first()` (or bags, or roasters). `first()` reads from the database directly. `allBrews.value` would not be safe here: with `WhileSubscribed`, a `StateFlow` that nobody is collecting still holds its initial empty list.

### 6.4 Creating ViewModels with Hilt

Android creates ViewModels, so a ViewModel with constructor parameters needs a factory. Hilt generates that factory from two annotations, and there is no hand-written `ViewModelProvider.Factory` in the project:

```kotlin
@HiltViewModel
class CoffeeViewModel @Inject constructor(
    private val repository: CoffeeRepository
) : ViewModel()
```

The screens ask for their ViewModel as a default parameter:

```kotlin
@Composable
fun CoffeeScreen(viewModel: CoffeeViewModel = hiltViewModel()) { ... }
```

`hiltViewModel()` returns the existing instance for the current navigation back stack entry, or has Hilt build one. Because it is a *default* argument, a test or preview can pass a ViewModel in instead.

---

## 7. UI Layer — Navigation

### 7.1 Screen Sealed Class

```kotlin
sealed class Screen(val route: String, val title: String, val icon: ImageVector) {
    object Coffee : Screen("coffee", "Coffee", Icons.Default.Coffee)
    object Insights : Screen("insights", "Insights", Icons.Default.BarChart)
}

val items = listOf(Screen.Coffee, Screen.Insights)
```

A `sealed class` restricts which subclasses can exist. `object` singletons are used because routes are stateless. Adding a top-level destination means adding an `object` here, adding it to `items`, and adding a `composable(...)` entry to the `NavHost`.

### 7.2 NavHost Setup in MainActivity

```kotlin
Scaffold(
    bottomBar = { NavigationBar { items.forEach { screen -> NavigationBarItem(...) } } }
) { innerPadding ->
    NavHost(
        navController, startDestination = Screen.Coffee.route,
        modifier = Modifier.padding(innerPadding).consumeWindowInsets(innerPadding)
    ) {
        composable(Screen.Coffee.route) { CoffeeScreen() }
        composable(Screen.Insights.route) { InsightsScreen() }
    }
}
```

- `popUpTo(startDestination) { saveState = true }`, `launchSingleTop`, and `restoreState` on each `navigate` call keep one copy of each destination and bring it back as you left it. The selected tab lives in `CoffeeViewModel`, which is retained with the destination; scroll positions are restored from saved instance state.
- Each `composable(...)` destination is its own ViewModel scope, which is what `hiltViewModel()` attaches to. `MainActivity` must be annotated `@AndroidEntryPoint` for that to work.
- `consumeWindowInsets(innerPadding)` matters because `CoffeeScreen` has its own `Scaffold` for the FAB. Without it the inner Scaffold would pad for the system bars a second time.

> Material guidance suggests a navigation bar for three to five destinations. Two is below that; it is used here because the two sections are genuinely separate jobs (recording vs. reviewing).

---

## 8. UI Layer — Theming

### 8.1 Material3 Color Scheme

The app defines two `ColorScheme` objects:

| Scheme | When applied |
|---|---|
| `CoffeeLightColorScheme` | System light mode |
| `CoffeeDarkColorScheme` | System dark mode |

`BrewBuddyTheme` selects between them:

```kotlin
@Composable
fun BrewBuddyTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) CoffeeDarkColorScheme else CoffeeLightColorScheme,
        typography = Typography,
        content = content
    )
}
```

### 8.2 Theme vs. Gradient Backgrounds

The `MaterialTheme.colorScheme.background` color provides the base. Both screens **also** paint a gradient over it, from a helper in `Theme.kt`:

```kotlin
@Composable
fun coffeeGradient(darkTheme: Boolean = isSystemInDarkTheme()): Brush = ...

Box(modifier = Modifier.fillMaxSize().background(coffeeGradient())) { ... }
```

This is separate from the color scheme: the scheme handles component colors (buttons, cards, text), while the gradient handles the screen backdrop, with light and dark variants. The list cards use `alpha = 0.9f` on their surface color to let the gradient show through slightly.

---

## 9. UI Layer — Screens and Compose Patterns

### 9.1 Where State Lives

The question to ask about any piece of state is: *what must it survive?*

| Holder | Recomposition | Rotation | Process death | Used for |
|---|---|---|---|---|
| `remember` | Yes | No | No | Throwaway UI details, e.g. whether a dropdown is open |
| `rememberSaveable` | Yes | Yes | Saved | Half-typed form input, open date and wheel pickers |
| ViewModel `StateFlow` | Yes | Yes | No | Insights selections |
| `SavedStateHandle` in the ViewModel | Yes | Yes | Saved | Selected tab, open sheet, selected record, delete confirmation |
| Room | Yes | Yes | Yes | The records themselves |

- **Recomposition** is Compose re-running a function. A plain local variable would be reset every time; `remember` keeps the value for as long as the composable stays in the composition.
- **Rotation** destroys and recreates the `Activity`, and the composition with it. A ViewModel survives because Android holds it outside the `Activity` instance. `rememberSaveable` survives by writing its value into the saved instance state `Bundle` and reading it back.
- **Process death** is Android reclaiming a backgrounded app's memory. The ViewModel goes with the process. The `Bundle` is held by the system, so it comes back.

`rememberSaveable` can only store what a `Bundle` can hold (primitives, strings, serializable objects). That is why the forms save `selectedBagId` and look the `CoffeeBag` up from the current list.

> **Keep the two halves together.** The form *fields* use `rememberSaveable` and the flag that says a form is open (`activeForm`) is in `SavedStateHandle`, so both survive the same things. When the flag was held only in memory, process death closed the sheet but kept the fields, and the abandoned draft reappeared the next time that form was opened, where "Update" would write it to the database. To test this, background the app and run `adb shell am kill <applicationId>`; rotation will not reveal it.

`by` is a Kotlin property delegate used throughout: it unwraps `MutableState<T>` or `State<T>`, so you write `ratio = it` instead of `ratio.value = it`.

### 9.2 `CoffeeUiState` as a State Machine

```kotlin
enum class CoffeeFormType {
    NONE, BREW, ROASTER, BAG, BREW_DETAIL, EDIT_BREW, EDIT_BAG, EDIT_ROASTER, BAG_DETAIL, ROASTER_DETAIL
}

data class CoffeeUiState(
    val selectedTab: CoffeeTab = CoffeeTab.BREWS,
    val activeForm: CoffeeFormType = CoffeeFormType.NONE,
    val selectedId: Long? = null,
    val confirmingDelete: Boolean = false
)
```

`activeForm` is a simple state machine, and the ViewModel owns the transitions: `showBrewDetail(brew)` opens a detail sheet, `editSelected()` swaps it for the matching edit form, `dismissSheet()` returns to `NONE`. When it is anything but `NONE`, the screen shows a `ModalBottomSheet` and a `when` expression picks its contents.

Keeping these four values in one object means they change together. Opening a sheet sets the form, sets the ID and clears any pending delete confirmation in a single update.

The state holds a record's **ID**, not the entity. The screen resolves it on each recomposition:

```kotlin
val selectedBrew = brews.find { it.id == uiState.selectedId }
```

A stored copy of the entity would go stale after an edit. An ID always draws the current database row, and if the row is gone the `?.let` simply draws nothing. One `selectedId` serves all three record types because `activeForm` says which it is.

### 9.3 ModalBottomSheet

```kotlin
val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

if (activeForm != CoffeeFormType.NONE) {
    ModalBottomSheet(
        onDismissRequest = viewModel::dismissSheet,
        sheetState = sheetState
    ) {
        key(uiState.selectedId) {
            when (activeForm) {
                CoffeeFormType.BREW -> CoffeeBrewForm(...)
                ...
            }
        }
    }
}
```

- `rememberModalBottomSheetState(skipPartiallyExpanded = true)` opens the sheet fully expanded rather than stopping half way.
- `onDismissRequest` fires when the user swipes the sheet down or taps outside it. It asks the ViewModel to reset the state, which removes the sheet from the composition.
- The sheet is conditionally *included* in the composition. When `activeForm` returns to `NONE`, Compose removes it from the tree; it is not just hidden.
- `key(selectedId)` makes the contents for one record a different identity from the contents for another, so a form's saved input cannot be restored into the wrong record.

The delete `AlertDialog` follows the same pattern, shown while `uiState.confirmingDelete` is true.

### 9.4 collectAsState — Subscribing to StateFlow

```kotlin
val brews by viewModel.allBrews.collectAsState()
```

`collectAsState()` is a Compose extension that:
1. Subscribes to the `StateFlow` from the ViewModel
2. Returns the current value as Compose `State<T>`
3. Automatically unsubscribes when the composable leaves the composition
4. Triggers recomposition every time the flow emits a new value

`by` again delegates the property, so `brews` is `List<CoffeeBrew>` not `State<List<CoffeeBrew>>`.

### 9.5 In-Memory Relationship Resolution

The app does not use Room's `@Relation` feature. Instead, all three lists (`brews`, `bags`, `roasters`) are loaded independently, and the UI resolves relationships in-memory:

```kotlin
items(brews) { brew ->
    val bag = bags.find { it.id == brew.bagId }
    val roaster = roasters.find { it.id == bag?.roasterId }
    BrewItem(brew = brew, bag = bag, roaster = roaster, ...)
}
```

The new-brew form uses the same approach for "ideas from last brew": `CoffeeScreen` passes the full `brews` list in, and the form picks the most recent brew of the selected bag inside `remember(brew, selectedBag, previousBrews)`. The keys make the lookup re-run when the bag selection changes, and only then. If that brew recorded ideas, they are shown in a card under the bag dropdown.

This works fine for small datasets. The three `StateFlow`s are independent, so a roaster update will cause `roasters` to emit a new list, which causes recomposition of the brew list items even though brews didn't change.

### 9.6 LazyColumn

```kotlin
LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    items(brews, key = { it.id }) { brew -> BrewItem(...) }
}
```

`LazyColumn` is the Compose equivalent of `RecyclerView`. It only renders items that are currently visible, making it efficient for long lists. `items(list)` is a DSL function that maps each list element to a composable item. The `key` parameter gives each item a stable identity, so Compose can tell which items moved or changed and recompose only those.

### 9.7 Forms: Controlled Inputs

Forms use the "controlled input" pattern: each field's value is a state variable, and `onValueChange` updates it:

```kotlin
var ratio by rememberSaveable { mutableStateOf(brew?.ratio ?: "1:15") }

OutlinedTextField(
    value = ratio,
    onValueChange = { ratio = it },
    label = { Text("Ratio (1:X)") }
)
```

The field's displayed value is always derived from state, never from the TextField's internal state. This makes it easy to pre-populate fields for editing (pass in the existing entity) and to validate or transform input before saving. `rememberSaveable` rather than `remember` is what lets half-typed input survive rotation ([9.1](#91-where-state-lives)).

The forms do not know about the ViewModel. They receive data as parameters and report the result through `onSave`. This is **state hoisting** at the form level: the draft stays inside the form, because nothing else needs it, while the decision about what saving *does* is lifted to the caller.

### 9.8 ExposedDropdownMenuBox

The "Select Coffee Bag" dropdown uses Material3's exposed dropdown:

```kotlin
ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = !expanded }) {
    OutlinedTextField(
        value = selectedBag?.let { ... } ?: "Select Coffee Bag",   // "Roaster - Bag name"
        readOnly = true,
        modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth()
    )
    ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
        bags.forEach { bag ->
            DropdownMenuItem(text = { ... }, onClick = { selectedBagId = bag.id; expanded = false })
        }
    }
}
```

`menuAnchor(MenuAnchorType.PrimaryNotEditable)` is required — it tells the dropdown menu where to anchor itself (to the TextField). `readOnly = true` prevents the system keyboard from appearing; selection only happens via the dropdown.

### 9.9 Reusable Components

The `ui/components/` package provides `DropdownField<T>`, a generic wrapper around the exposed dropdown above for fields with a fixed set of choices. The brew form uses it for Brew Method (the `BrewMethod` enum's labels) and Rating (1–5, or None). It is *stateless* about the selection — the caller owns `selected` and receives `onSelected` — and only keeps its own open/closed flag. This is **state hoisting**.

`WheelNumberPicker` is a scrolling number wheel, which Compose does not ship. It is a `LazyColumn` with `rememberSnapFlingBehavior`, so a fling always settles with one number centred; `derivedStateOf` works out which item is nearest the centre, and `snapshotFlow` reports it to the caller. `WheelPickerField` wraps it as a form input: a read-only field that opens the wheel in a dialog and reports the value only on OK. The brew form uses it for Water Temp (150–212 °F) and Grind Size (1–30). Its open flag and pending number use `rememberSaveable`, so an open dialog is not lost to rotation.

It also provides two low-level composables used throughout detail views:

- `DetailSection(title, onEdit?, content)` — a labeled group with an optional edit icon
- `DetailRow(label, value, onEdit?)` — a single key/value pair row

These follow the **slot API pattern**: the `content` lambda accepts a `@Composable` block, letting callers inject arbitrary child composables.

### 9.10 The Insights Screen

`InsightsScreen` is read-only and follows a stricter version of the same MVVM flow: all the arithmetic lives outside Compose.

```
Repository Flows (brews, bags, roasters) + selected bag + selected roaster
        │  combine
        ▼
buildBrewInsights(...)   ← pure function in data/BrewInsights.kt, unit-tested on the JVM
        │
        ▼
StateFlow<BrewInsights?>  →  InsightsScreen draws it
```

- **One state object.** The ViewModel exposes the chart data as a single `BrewInsights` rather than several flows, so the screen always draws a consistent snapshot. It is `null` until the first read arrives, which lets the screen tell "loading" from "no data".
- **Selections in the ViewModel.** The chosen bag and roaster, and `detailBagId` (which bag's detail sheet is open), are `MutableStateFlow`s. They survive rotation, but not process death.
- **Pure aggregation.** `buildBrewInsights` takes lists and returns a data class. It needs no Android classes, so `BrewInsightsTest` covers it without an emulator.
- **`RatingLineChart`** is drawn on a `Canvas`: a fixed 1–5 y-axis (so charts for different bags are comparable), a real time x-axis, 2dp line, and markers on a ring of the card colour. `pointerInput` + `detectTapGestures` selects the nearest point, and a `semantics` description gives screen readers a text summary.
- **`RatingBarList`** deliberately does *not* use `Canvas`. Bars are `Box`es sized with `fillMaxWidth(fraction)`, so every label and value is real text that scales with font size and is read by TalkBack. Each row shows the brew count beside the average, because an average of one brew should not look as trustworthy as an average of twenty. Passing `onItemClick` makes rows tappable (with a chevron); "Top-rated bags" uses this to open `BagDetail` in a bottom sheet, read-only, by omitting its edit and delete callbacks. A bag needs `MIN_BAG_BREWS` (5) rated brews to be ranked there; until one does, the card says so.
- **`BrewConfigList`** shows the three best-rated recipes (water temperature, grind size, ratio) for a chosen roaster. It is a ranked list, not a chart, because the recipe itself is what you read. `topBrewConfigs` groups rated brews by that triple and ranks by average, then by how often the recipe was brewed. A recipe needs `MIN_CONFIG_BREWS` (3) rated brews to qualify, and its average covers all of them.
- **Chart colour** comes from `chartMarkColor()`, not the theme's browns: those are too grey and, in dark mode, fall below the 3:1 contrast needed for graphics.

### 9.11 Suggested Starting Recipe

When a new brew is being added for a bag with no brews yet, the form shows a recipe drawn from other bags. The logic is `suggestBrewParameters` in `data/BrewInsights.kt`, a pure function like `buildBrewInsights`, so `BrewInsightsTest` covers it on the JVM.

**Which brews count.** A brew must belong to another bag and have a rating, a method, and at least one of water temperature, grind size, or ratio. Brews that share all four of method, temperature, grind, and ratio form one recipe.

**Fallback tiers.** The first tier with a qualifying recipe wins:

1. Same roaster and same origin
2. Same origin, any roaster
3. Same roaster, any origin

Origins are compared ignoring case and surrounding spaces. A bag without an origin goes straight to the third tier. If no tier qualifies, no card is shown.

**Ranking.** A recipe qualifies if its plain average is at least `MIN_SUGGESTION_AVERAGE` (3.5). Qualifying recipes are ranked by a weighted score:

```
score = (sum of ratings + 2 × prior) / (number of ratings + 2)
```

The prior is the mean of all eligible ratings, capped at `SUGGESTION_PRIOR_MEAN` (3.0). It acts like two imaginary extra brews, which pull a small sample toward the middle. With a prior of 3.0, a single 5 scores 3.67, while five 4s score 3.71 and rank higher. The cap keeps the prior below the qualifying average, so brewing a good recipe again never lowers its score. Ties go to the higher count, then the higher average, then the most recent brew.

This differs from "Best recipes by roaster" ([9.10](#910-the-insights-screen)), which requires `MIN_CONFIG_BREWS` rated brews and ranks by plain average. A suggestion has no minimum count, because with a fresh bag some evidence is more useful than none; the card states how many brews it rests on.

**In the form.** `CoffeeBrewForm` computes the suggestion inside `remember`, keyed on its inputs. It is advice, not a default: the fields change only when **Apply** is tapped, and temperature and grind are clamped to the ranges of the pickers. The button reads **Applied** while the fields match.

---

## 10. Dependency Injection (Hilt)

**Dependency injection** means a class receives the objects it needs instead of creating or looking them up itself. `CoffeeViewModel` asks for a `CoffeeRepository` in its constructor and does not care how one is made. That is why the app can hand it a Room-backed DAO and a test can hand it a fake, with no change to the class.

Hilt writes the wiring at compile time, so a missing dependency is a build error rather than a runtime crash. The chain:

1. `@HiltAndroidApp` on `BrewBuddyApplication` creates the app-wide container.
2. `di/DatabaseModule.kt` supplies what Hilt cannot construct by itself. Room generates the database and DAO implementations, so there is no constructor to annotate:
   ```kotlin
   @Module
   @InstallIn(SingletonComponent::class)
   object DatabaseModule {

       @Provides
       @Singleton
       fun provideDatabase(@ApplicationContext context: Context): AppDatabase =
           AppDatabase.getDatabase(context)

       @Provides
       fun provideCoffeeDao(database: AppDatabase): CoffeeDao = database.coffeeDao()
   }
   ```
3. `CoffeeRepository` has an `@Inject constructor`, so Hilt can build it from the DAO with no module entry.
4. `@HiltViewModel` ViewModels receive the repository.
5. `@AndroidEntryPoint` on `MainActivity` lets composables under it call `hiltViewModel()`.

```
AppDatabase  →  CoffeeDao  →  CoffeeRepository  →  ViewModel  →  Screen
   (module)       (module)         (@Inject)       (@HiltViewModel)  (hiltViewModel())
```

`@Singleton` means one database for the life of the process. `provideCoffeeDao` and the repository are unscoped, which is fine because neither holds state. No composable refers to `BrewBuddyApplication`, so screens are no longer tied to how their dependencies are built.

---

## 11. Data Flow: End to End

Here is the complete journey of a "user taps Save Brew" action:

```
EVENT GOING UP
1. User fills out CoffeeBrewForm and taps "Save Brew"
        │
2. Button onClick calls onSave(CoffeeBrew(...))
        │
3. onSave is viewModel::addBrew, passed in from CoffeeScreen
        │
4. CoffeeViewModel.addBrew:
     a. dismissSheet()  → uiState.activeForm = NONE → the sheet leaves the composition
     b. viewModelScope.launch { repository.addBrew(brew) }
        │
5. CoffeeRepository calls coffeeDao.insertBrew(brew)
        │
6. Room executes INSERT on a background thread

STATE COMING DOWN
7. Room's Flow for getAllBrews() emits a new List<CoffeeBrew>
        │
8. It arrives through repository.allBrews at the ViewModel's allBrews StateFlow
        │
9. collectAsState() in CoffeeScreen receives the new value
        │
10. Compose recomposes, and the LazyColumn shows the new brew at the top
```

No manual refresh, no callbacks carrying results back: the Flow/StateFlow pipeline propagates the change. Note that the screen never adds the brew to its own list. It waits for the database to report it, so what is shown is what was stored. The Insights screen reads the same flows through the same repository, so its figures include the new brew too.

---

## 12. Best Practices Audit and Improvement Suggestions

The following items range from quick wins to more significant refactors. They are grouped by priority.

---

### 12.1 High Priority

**A. Keep providing real migrations**

The database uses explicit `Migration` objects and no destructive fallback. Keep it that way: every `version` bump needs a matching migration, even a no-op one, or the app will crash on launch for existing installs.

```kotlin
private val MIGRATION_5_6 = object : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE coffee_brews ADD COLUMN nextBrewIdeas TEXT")
    }
}
Room.databaseBuilder(...)
    .addMigrations(MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6)
    .build()
```

---

### 12.2 Medium Priority

**B. Extract a Repository layer — done.** `data/CoffeeRepository.kt` is now the only route from the ViewModels to the DAO, which gives both ViewModels one data API and a single place for any future caching or sync ([5.5](#55-coffeerepository)).

**C. Replace manual `ViewModelFactory` with Hilt — done.** The factories and the `Application` cast are gone: ViewModels are `@HiltViewModel`, screens call `hiltViewModel()`, and `di/DatabaseModule.kt` describes the two objects Room builds ([10](#10-dependency-injection-hilt)).

**D. Move UI state into the ViewModel — done.** The tab, sheet, selection and delete confirmation are a `CoffeeUiState` in `CoffeeViewModel`, and the Insights bag sheet is in `InsightsViewModel`; form input uses `rememberSaveable`. New ViewModel unit tests cover this behaviour ([9.1](#91-where-state-lives)).

---

### 12.3 Lower Priority / Polish

**E. Enable `isMinifyEnabled = true` for release builds and configure ProGuard**

Code shrinking and obfuscation are disabled. For any app distributed outside personal use, enable them and test the release build.

**F. Export Room schema**

Change `exportSchema = false` to `exportSchema = true` and commit the generated JSON files to version control. These files act as a diff-able audit trail of every schema change and are required for Room's built-in migration testing utilities.

**G. Add `contentDescription` strings to resource file**

`Icon` composables that have a `contentDescription` use hardcoded English strings. Moving them to `strings.xml` would allow them, and what screen readers announce, to be localized.

**H. `BagDetail` is missing a brews count / brew history link**

The `BAG_DETAIL` bottom sheet shows bag metadata but provides no way to see which brews used that bag. A natural improvement would be a "Brews using this bag" section showing filtered brew items.

**I. Gaps in testing**

JVM unit tests now cover the Insights aggregation (`BrewInsightsTest`) and both ViewModels (`CoffeeViewModelTest`, `InsightsViewModelTest`). The ViewModel tests rest on two helpers:

- `FakeCoffeeDao` keeps each table in a `MutableStateFlow`, so a real `CoffeeRepository` runs on top of it without Room.
- `MainDispatcherRule` replaces `Dispatchers.Main`, which does not exist on the JVM, with an unconfined test dispatcher so launched coroutines run immediately.

Still missing:
- Room DAO and migration tests using `Room.inMemoryDatabaseBuilder` / `MigrationTestHelper` (run on device or emulator). The fake does not cascade deletes, so cascading is untested.
- Tests of `InsightsViewModel.insights` itself; only the bag detail state is covered there.
- Compose UI tests for critical flows using `ComposeTestRule`, including whether form input survives recreation.

---

*This document reflects the codebase as of December 2026. Update it when the schema version increments, new screens are added, or DI is refactored.*
