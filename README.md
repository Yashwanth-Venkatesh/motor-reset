# MotorResetApp — Android Learning Guide

A step-by-step walkthrough of the app's architecture and data flow, written for developers learning modern Android development.

---

## What This App Does

> Multiple people share one app. When someone resets a motor, they tap a button — everyone else's phone instantly updates to show "Motor Reset Today" with the person's name and time. At midnight, it auto-clears.

That single sentence explains the entire architecture:
- "Multiple phones update instantly" → needs a **cloud database** (Firebase Realtime Database)
- "Person's name persisted" → needs **local storage** (Jetpack DataStore)
- "At midnight, auto-clear" → needs a **background scheduler** (AlarmManager + BroadcastReceiver)
- "Status updated notification" → needs **system notifications** (NotificationCompat + NotificationChannel)

---

## Table of Contents

1. [How Android Starts Your App](#1-how-android-starts-your-app)
2. [Architecture Pattern — MVVM](#2-architecture-pattern--mvvm)
3. [The ViewModel — The Brain](#3-the-viewmodel--the-brain)
4. [The Data Layer](#4-the-data-layer)
5. [Complete Data Flow Trace](#5-complete-data-flow-trace)
6. [The Midnight Reset — Two Safety Nets](#6-the-midnight-reset--two-safety-nets)
7. [The UI — Compose Reacts to State](#7-the-ui--compose-reacts-to-state)
8. [Reset Notification Feature](#8-reset-notification-feature)
9. [Full Mental Model Summary](#9-full-mental-model-summary)
10. [In-App Update Setup (Firebase Storage + Realtime DB)](#10-in-app-update-setup-firebase-storage--realtime-db)
11. [What to Study Next](#11-what-to-study-next)

---

## 1. How Android Starts Your App

When you tap the app icon, Android reads `AndroidManifest.xml` to find which Activity to launch, then calls `MainActivity`.

```
AndroidManifest.xml  ←  Android OS reads this to know which Activity to launch
        ↓
MainActivity.onCreate()  ←  First code that runs
        ↓
setContent { MotorResetAppTheme { MotorResetApp() } }  ←  Hands control to Compose
```

`MainActivity` has almost no logic. Its only job is to **start the Compose UI**. That's intentional — modern Android keeps Activities lean.

---

## 2. Architecture Pattern — MVVM

This app follows **MVVM** (Model-View-ViewModel). This pattern exists to solve one core problem:

> **Problem:** If you put network/database code inside your UI, your app breaks on screen rotation (Android destroys and recreates the Activity). You also can't test it.

```
┌─────────────────────────────────────────────┐
│  VIEW  (MainActivity + Compose functions)    │  ← Only draws UI, reacts to state
│  "What the user sees"                        │
└───────────────────┬─────────────────────────┘
                    │  observes StateFlow
┌───────────────────▼─────────────────────────┐
│  VIEWMODEL  (MainViewModel)                  │  ← Survives screen rotation
│  "What the current state is"                 │
└───────────┬──────────────┬──────────────────┘
            │              │
┌───────────▼──┐    ┌──────▼──────────────────┐
│ FirebaseRepo │    │ UserPreferences          │  ← Pure data, no Android UI
│ "Remote data"│    │ "Local data"             │
└──────────────┘    └─────────────────────────┘
```

**Key rule:** Data flows **up** (data layer → ViewModel → UI). Events flow **down** (UI button tap → ViewModel method → data layer).

---

## 3. The ViewModel — The Brain

**File:** `app/src/main/java/com/test/motorReset/MainViewModel.kt`

### Concept 1: `StateFlow` — The Notification System

```kotlin
private val _resetData = MutableStateFlow<ResetData?>(null)
val resetData: StateFlow<ResetData?> = _resetData.asStateFlow()
```

Think of `StateFlow` like a **bulletin board**:
- `MutableStateFlow` = the board you can **write on** (private, only ViewModel touches it)
- `StateFlow` = a **read-only window** into that board (public, UI reads from it)
- Whenever the value changes, anyone "watching" the board is **automatically notified**

Why two variables (`_resetData` and `resetData`)? This is **encapsulation** — the UI can read but never write directly. Only the ViewModel controls what goes on the board.

### Concept 2: The `init` Block — What Runs First

```kotlin
init {
    observeResetStatus()        // Start listening to Firebase immediately
    scheduleMidnightReset(...)  // Set up the midnight alarm
}
```

`init` runs the moment `MainViewModel` is created. This is where you kick off background work.

### Concept 3: `viewModelScope.launch` — Background Work

```kotlin
private fun observeResetStatus() {
    viewModelScope.launch {     // "do this in background"
        repository.observeResetData().collect { data ->
            _isLoading.value = false
            ...
        }
    }
}
```

Android's main thread draws the UI. You **cannot** do network calls on it (the app crashes). `viewModelScope.launch` runs the code in a background coroutine. The magic of `viewModelScope` — if the ViewModel is destroyed, this background work is **automatically cancelled**. No memory leaks.

### Concept 4: The `null` / `""` / name Three-State Pattern

```kotlin
val userName: StateFlow<String?> = userPreferences.userName
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
```

| Value | Meaning | UI Shows |
|-------|---------|----------|
| `null` | DataStore hasn't emitted yet — still loading | Spinner |
| `""` | DataStore loaded, no name saved | Name dialog |
| `"Alice"` | Name exists | Main screen |

The `null` initial value in `stateIn` tells the UI "I'm still loading, don't make decisions yet."

---

## 4. The Data Layer

### FirebaseRepository — Wrapping a Callback API into a Flow

**File:** `app/src/main/java/com/test/motorReset/data/FirebaseRepository.kt`

Firebase uses an **old-style callback API**:
```
Firebase says: "When data changes, I'll call your onDataChange() function"
```
Modern Kotlin uses **Flows** (a stream of values over time). `callbackFlow` is a **bridge** between these two worlds.

```
Firebase Callback World          Kotlin Flow World
─────────────────────           ──────────────────
                                callbackFlow {
addValueEventListener()   →       registers the listener

onDataChange() fires      →       trySend(data)   ← pushes data into the flow

Flow collector stops      →       awaitClose {
                                    removeEventListener()  ← cleanup!
                                  }
                                }
```

**Why `awaitClose` matters:** If you forget to remove the Firebase listener, it keeps running even after the screen closes — wasting battery and memory. `awaitClose` guarantees cleanup automatically.

### UserPreferences — Local Storage with DataStore

**File:** `app/src/main/java/com/test/motorReset/data/UserPreferences.kt`

DataStore is the modern replacement for `SharedPreferences`. Key concepts:

- `stringPreferencesKey("user_name")` — defines a **typed key** (like a typed dictionary key)
- `context.dataStore.data` is a `Flow` — it emits every time the stored value changes
- `.map { prefs -> prefs[USER_NAME_KEY] ?: "" }` — transforms raw preferences into just the string you care about
- `suspend fun saveUserName` — writing to disk must be async (hence `suspend`)

### ResetData — The Data Model

**File:** `app/src/main/java/com/test/motorReset/data/ResetData.kt`

```kotlin
data class ResetData(
    val resetBy: String = "",
    val resetAt: Long = 0L,      // milliseconds since epoch
    val resetDate: String = ""   // "YYYY-MM-DD" format
)
```

This mirrors the Firebase node structure exactly:
```json
{
  "resetBy": "Alice",
  "resetAt": 1711900000000,
  "resetDate": "2024-04-01"
}
```

The node is **deleted** (not zeroed) on reset — so `snapshot.exists() == false` means "not reset today."

---

## 5. Complete Data Flow Trace

Exactly what happens when a user opens the app for the first time:

```
1. Android launches MainActivity.onCreate()
   └─ setContent() → MotorResetApp composable starts

2. MotorResetApp calls: val viewModel = viewModel()
   └─ Android creates MainViewModel(application)
      └─ init block runs:
         ├─ observeResetStatus() → launches coroutine
         │   └─ repository.observeResetData()
         │       └─ callbackFlow registers Firebase ValueEventListener on "motor_reset"
         │           (now waiting for Firebase to respond)
         └─ scheduleMidnightReset() → sets AlarmManager for 00:00

3. UI collects state:
   val userName by viewModel.userName.collectAsState()   // currently = null (loading)
   val resetData by viewModel.resetData.collectAsState() // currently = null
   val isLoading by viewModel.isLoading.collectAsState() // currently = true

4. UI renders:
   isLoading=true OR userName=null  →  shows CircularProgressIndicator (spinner)

5. DataStore emits userName (fast, local disk read):
   UserPreferences.userName Flow emits ""
   └─ stateIn converts it to StateFlow and updates userName = ""
      └─ Compose recomposes:
         userName="" and isLoading=true → still shows spinner (Firebase not responded yet)

6. Firebase responds (network, ~500ms):
   onDataChange() fires
   └─ trySend(null)  (node doesn't exist = not reset today)
      └─ collect { data } in MainViewModel runs:
         ├─ _isLoading.value = false
         └─ _resetData.value = null

7. Now: isLoading=false, userName=""
   UI recomposes:
   └─ userName="" → shows NameInputDialog

8. User types "Alice" and taps Continue:
   NameInputDialog calls onNameSubmitted("Alice")
   └─ viewModel.saveUserName("Alice")
      └─ userPreferences.saveUserName("Alice")
         └─ DataStore writes "Alice" to disk
            └─ DataStore Flow emits "Alice"
               └─ userName StateFlow updates to "Alice"
                  └─ UI recomposes → dialog disappears, main screen shows

9. User taps "Mark as Reset":
   Button onClick → viewModel.markAsReset("Alice")
   └─ repository.markAsReset("Alice")
       └─ Firebase writes: { resetBy:"Alice", resetAt:timestamp, resetDate:"2025-04-01" }
          └─ Firebase triggers onDataChange() on ALL connected devices
             └─ trySend(ResetData("Alice", timestamp, "2025-04-01"))
                └─ collect { data } in observeResetStatus() — runs on EVERY device:
                   ├─ isFirstEmission=false, _resetData was null, data is non-null
                   │   → showResetNotification("Alice") fires on ALL devices
                   ├─ _isLoading.value = false
                   ├─ _resetData.value = ResetData(...)
                   └─ UI recomposes → StatusCard turns green ✅
                      Title: "Motor Reset"
                      Body:  "Alice completed the motor reset!!"
```

---

## 6. The Midnight Reset — Two Safety Nets

**File:** `app/src/main/java/com/test/motorReset/MidnightResetReceiver.kt`

Two mechanisms cover each other's failure modes:

| Mechanism | When It Runs | What Can Go Wrong |
|-----------|-------------|-------------------|
| `AlarmManager` → `MidnightResetReceiver` | App is closed, exact midnight | Device reboots, battery optimization kills it |
| `observeResetStatus()` date check | App opens, any Firebase update | Only runs when someone opens the app |

**`BroadcastReceiver` explained:**
- Android's messaging system for system-wide events
- When `AlarmManager` fires at midnight, it sends a broadcast
- `MidnightResetReceiver.onReceive()` wakes up to handle it
- Key constraint: `onReceive()` runs on the main thread very briefly — so async work needs its own coroutine scope (`SupervisorJob() + Dispatchers.IO`)

---

## 7. The UI — Compose Reacts to State

**File:** `app/src/main/java/com/test/motorReset/ui/StatusCard.kt`

**The Golden Rule of Compose:** A `@Composable` function is not a button or a widget — it's a **description** of what the UI should look like given the current data. When data changes, Compose calls the function again automatically (called **recomposition**).

```kotlin
// This is the entire logic of the card:
val isReset = resetData != null   // true or false

// That's it. All the UI flows from this one boolean.
if (isReset) → green card + ✅ + "Motor Reset Today" + name + time
else         → red card + ❌ + "Not Reset Yet"
```

`animateColorAsState` — when `isReset` flips from `false` to `true`, instead of snapping to green instantly, it **smoothly animates over 600ms**. You get animation for free just by describing the target color.

---

## 8. Reset Notification Feature

When any device marks the motor as reset, **all devices** with the app installed receive a system notification. The notification is driven by the Firebase update, not the button tap — so every phone gets it simultaneously.

**What the notification looks like:**
```
┌──────────────────────────────────┐
│ 🔔 Motor Reset                   │
│ Alice completed the motor reset!!│
└──────────────────────────────────┘
```

### Why Notifications Must Come From Firebase, Not the Button

The original approach called `showResetNotification()` inside `markAsReset()`. This only ran on the device that tapped the button. Other devices received the Firebase update through `observeResetStatus()` but never showed a notification.

The fix: move `showResetNotification()` into `observeResetStatus()` — the `collect` block that runs on **every device** whenever Firebase pushes a change.

```
BEFORE (broken)                    AFTER (correct)
───────────────                    ───────────────
markAsReset()                      markAsReset()
  └─ Firebase write                  └─ Firebase write only
  └─ showNotification()                          │
       ↑ only on Device A           Firebase pushes to ALL devices
                                               │
                                    observeResetStatus() collect {}
                                      └─ showNotification()
                                           ↑ runs on Device A, B, C...
```

### The `isFirstEmission` and `isLocalReset` Flags

Two flags control exactly which devices show a notification and when:

**`isFirstEmission`** — prevents a stale notification on app open. Firebase sends the current state on first connect, which would incorrectly trigger a notification if the motor was already reset hours ago.

**`isLocalReset`** — prevents the device that pressed the button from showing a notification. Firebase echoes the write back to the sender, so without this flag the tapping device would also notify itself.

```kotlin
private var isFirstEmission = true
private var isLocalReset = false

fun markAsReset(name: String) {
    viewModelScope.launch {
        isLocalReset = true          // flag this device as the one triggering the reset
        repository.markAsReset(name)
    }
}

// Inside observeResetStatus() collect block:
if (!isFirstEmission && data != null && _resetData.value == null && !isLocalReset) {
    showResetNotification(data.resetBy)
}
isLocalReset = false                 // reset after Firebase echo is handled
_resetData.value = data
isFirstEmission = false
```

| Condition | Meaning | Notify? |
|-----------|---------|---------|
| `isFirstEmission = true` | App just opened, loading current Firebase state | No |
| `data == null` | Motor cleared (midnight reset) | No |
| `_resetData.value != null` | Already non-null, not a new reset event | No |
| `isLocalReset = true` | This device pressed the button | No |
| All four false | Another device just reset — show notification | **Yes** |

### Files Changed

**`AndroidManifest.xml`** — Added `POST_NOTIFICATIONS` permission:
```xml
<uses-permission android:name="android.permission.POST_NOTIFICATIONS" />
```
Android 13+ (API 33+) requires this to be declared. On older versions it is granted automatically.

**`MainActivity.kt`** — Requests the runtime permission on first launch:
```kotlin
@SuppressLint("InvalidFragmentVersionForActivityResult")
private val requestNotificationPermission =
    registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

override fun onCreate(...) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        requestNotificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
    ...
}
```
`registerForActivityResult` is the modern replacement for the old `requestPermissions()` + `onRequestPermissionsResult()` pattern.

> **Note:** The `@SuppressLint("InvalidFragmentVersionForActivityResult")` annotation suppresses a lint false positive. The lint rule targets `FragmentActivity` users who need Fragment ≥ 1.3.0, but `ComponentActivity` (which `MainActivity` extends) has no such requirement. The annotation is safe to keep.

**`MainViewModel.kt`** — Key additions:

1. **Constants** in a `companion object`:
```kotlin
companion object {
    private const val CHANNEL_ID = "motor_reset_channel"
    private const val NOTIFICATION_ID = 1001
}
```

2. **`createNotificationChannel()`** — called in `init`. Android 8+ requires every notification to belong to a channel. Channels let users control notification behaviour per category in system settings:
```kotlin
private fun createNotificationChannel(context: Context) {
    val channel = NotificationChannel(
        CHANNEL_ID, "Motor Reset", NotificationManager.IMPORTANCE_DEFAULT
    ).apply { description = "Motor reset status updates" }
    context.getSystemService(NotificationManager::class.java)
        .createNotificationChannel(channel)
}
```

3. **`showResetNotification()`** — builds and posts the notification. Silently skips if permission was denied:
```kotlin
private fun showResetNotification(name: String) {
    val context = getApplication<Application>()
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        ActivityCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
        != PackageManager.PERMISSION_GRANTED
    ) return

    val notification = NotificationCompat.Builder(context, CHANNEL_ID)
        .setSmallIcon(android.R.drawable.ic_menu_rotate)
        .setContentTitle("Motor Reset")
        .setContentText("$name completed the motor reset!!")
        .setPriority(NotificationCompat.PRIORITY_DEFAULT)
        .setAutoCancel(true)
        .build()

    NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
}
```

4. **`observeResetStatus()`** — notification triggered here so all other devices receive it:
```kotlin
private fun observeResetStatus() {
    viewModelScope.launch {
        repository.observeResetData().collect { data ->
            _isLoading.value = false
            val today = repository.todayDate
            if (data != null && data.resetDate != today) {
                repository.clearReset()
                _resetData.value = null
            } else {
                if (!isFirstEmission && data != null && _resetData.value == null && !isLocalReset) {
                    showResetNotification(data.resetBy)
                }
                isLocalReset = false
                _resetData.value = data
            }
            isFirstEmission = false
        }
    }
}
```

### Key Concepts Introduced

| Concept | What It Is |
|---------|-----------|
| `NotificationChannel` | Required container for notifications on Android 8+. Created once at app start. |
| `NotificationCompat.Builder` | Builds the notification with title, body, icon, and behaviour flags. |
| `setAutoCancel(true)` | Dismisses the notification automatically when the user taps it. |
| `POST_NOTIFICATIONS` | Runtime permission required on Android 13+. Silently granted on older versions. |
| `registerForActivityResult` | Modern API for launching permission dialogs and receiving the result. |
| `isFirstEmission` flag | Guards against firing stale notifications when the app connects to Firebase on open. |
| `isLocalReset` flag | Suppresses notification on the device that pressed the button; other devices still notify. |

---

## 9. Full Mental Model Summary

```
USER TAPS "Mark as Reset"
         │
         ▼
MainActivity (UI)
  viewModel.markAsReset("Alice")       ← event goes DOWN
         │
         ▼
MainViewModel
  repository.markAsReset("Alice")      ← delegates to data layer only
         │
         ▼
FirebaseRepository
  resetRef.setValue({...})             ← writes to Firebase cloud
         │
         ▼  Firebase pushes update to ALL connected devices
         │
         ├──────────────────────────────────────┐
         ▼                                      ▼
  Device A (tapper)                      Device B, C, ... (others)
  observeResetStatus() collect{}         observeResetStatus() collect{}
  isFirstEmission=false                  isFirstEmission=false
  isLocalReset=true                      isLocalReset=false
  _resetData was null → non-null         _resetData was null → non-null
  → skip notification ❌                 → showResetNotification("Alice") ✅
  isLocalReset reset to false            _resetData.value = ResetData(...)
  _resetData.value = ResetData(...)             │
         │                                      ▼
         ▼                               UI recomposes → green card ✅
  UI recomposes → green card ✅          System tray: "Alice completed
  No notification                                    the motor reset!!"
```

**Event direction:** UI → ViewModel → Data (downward)
**Data direction:** Data → ViewModel → UI (upward)
**Notification:** only fires on devices where `isLocalReset=false` — i.e. every device except the one that pressed the button

---

## 10. In-App Update Setup (Firebase Storage + Realtime DB)

The app checks for updates on every launch and shows a popup if a newer version is available. Updates are hosted on Firebase Storage and triggered by a node in Firebase Realtime Database.

### Step 1 — Upload the APK to Google Drive

1. Upload the release APK to Google Drive
2. Right-click the file → **Share** → set access to **"Anyone with the link"**
3. Copy the share link — it looks like:
   `https://drive.google.com/file/d/FILE_ID/view?usp=sharing`
4. Extract the `FILE_ID` and convert it to a direct download URL:
   `https://drive.google.com/uc?export=download&id=FILE_ID`

> The share link does **not** work for downloads — you must use the `uc?export=download` format.

### Step 2 — Add the `app_update` node to Realtime Database

1. Open **Realtime Database** in the Firebase Console
2. Navigate to the root of the database
3. Add a new child node called `app_update` with these fields:

```json
{
  "app_update": {
    "latest_version_code": 2,
    "latest_version_name": "1.1",
    "download_url": "https://drive.google.com/uc?export=download&id=YOUR_FILE_ID",
    "release_notes": "What changed in this version"
  }
}
```

| Field | Type | Description |
|-------|------|-------------|
| `latest_version_code` | Number | Must be higher than the `versionCode` in `build.gradle.kts` to trigger the popup |
| `latest_version_name` | String | Shown in the dialog, e.g. `"1.1"` |
| `download_url` | String | Full Firebase Storage download URL with `?alt=media` |
| `release_notes` | String | Optional. Shown as body text in the update dialog |

### Step 4 — Bump the version in the app before building

In `app/build.gradle.kts`, increment `versionCode` before building the new APK:

```kotlin
defaultConfig {
    versionCode = 2          // increment this each release
    versionName = "1.1"      // human-readable label
}
```

> The popup appears when `latest_version_code` in Firebase **>** the `versionCode` of the installed app.

### Step 5 — Build and distribute the initial APK

```bash
./gradlew assembleRelease
```

The unsigned APK is at `app/build/outputs/apk/release/app-release-unsigned.apk`.
Sign it (or use a debug build for internal testing) and share it once manually for the first install.
All future updates will be delivered via the in-app popup.

### How the update flow works

```
App launches
    └─ MainViewModel.checkForUpdate()
        └─ FirebaseRepository.fetchUpdateInfo()  ← reads app_update node
            └─ if latest_version_code > installed versionCode
                └─ shows UpdateDialog popup

User taps "Update Now"
    └─ DownloadManager downloads APK from Firebase Storage
        └─ system notification shows download progress
            └─ on complete → Android package installer launches
                └─ user taps Install → app updates
```

---

## 11. What to Study Next

Study these topics in order — each one builds on the previous:

1. **Kotlin fundamentals** — `data class`, `sealed class`, `companion object`, lambdas, extension functions
2. **Coroutines** — `suspend`, `Flow`, `StateFlow`, `launch` vs `async`, structured concurrency
3. **Jetpack Compose** — recomposition, `remember`, `LaunchedEffect`, `Modifier` system
4. **ViewModel + StateFlow** — the pattern in this app is the industry standard
5. **Firebase Realtime Database** — the `callbackFlow` bridge pattern used here applies to any callback-based API

This app is an excellent learning project because it uses **all the modern Android patterns** in a small, focused codebase. Every class has one clear responsibility, making it easy to trace how a single user action travels through the entire system.
