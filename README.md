# DAYOS — Personal Life Management Ecosystem for Android

DAYOS is a local-first Android personal operating system built with **Kotlin**, **Jetpack Compose**, **Room**, **DataStore**, **WorkManager**, and an independent deterministic **Dynamic Scheduling Engine** (`:scheduling`).

## Architecture

- **`:scheduling`** *(pure Kotlin JVM module, UI-independent)*
  - `DynamicSchedulingEngine`: Weighted constraint-aware scheduling, unexpected commitment conflict detection & rescheduling, protected/locked/completed block preservation, task dependency ordering, early-completion reallocation, and free-time recommendations.
  - `PriorityScorer`: Multi-factor scoring across priority, exponential deadline urgency, goal importance, energy windows, and slot fit.
  - `GoalTimeAllocator`: Distributes weekly goal tracks (e.g., DSA 10h, Development 6h, CS Fundamentals 4h, Interview Prep 2h) across the week within realistic daily capacity.
  - `WorkloadBalancer` & `HabitAnalytics`: Deterministic local intelligence for overload warnings, deadline risks, goal pacing, focus score, streaks, and 14-day heatmaps.
- **`:app`** *(Android Jetpack Compose + Clean Architecture)*
  - **Central Daily Dashboard**: Answers Now, Up Next, Execution, and Priority Today.
  - **Unified Task Management**: Today / Upcoming / Inbox / Completed views, quick-add, deadlines, priorities, durations, and goal links.
  - **Goal Management**: Weekly tracks, progress bars, and one-tap schedule generation.
  - **Google Calendar Two-Way Sync**: OAuth 2.0 PKCE + `EncryptedSharedPreferences`, `syncToken` incremental pull, `dayos_managed` ownership protection, and offline queue push.
  - **Unified Notification Engine**: Room-backed notification registry, native `NotificationChannel`s, actionable `Mark Complete`, quiet hours, and `BOOT_COMPLETED` recovery.
  - **Smart File Organizer & Obsidian Integration**: Storage Access Framework (`OpenDocumentTree`), strictly COPY-only, SHA-256 duplicate detection, collision-safe filenames, optional YAML-frontmatter Markdown index notes with `[[wikilinks]]`, custom rules, and Undo.
  - **Personal Modules**: Knowledge Vault (Markdown + `[[backlinks]]`), Finance Tracker (local-only income/expenses/budgets), Fitness Tracker (sets/reps/weight, PRs, rest timer, habit/goal sync), and Puzzle Alarm (`AlarmManager.setAlarmClock`, Arithmetic/Pattern/Memory puzzles, wake-up habit logging).
  - **Backup & Export**: One-tap full JSON backup via SAF (`CreateDocument`).

## Building & Testing

```bash
# Run all unit tests (scheduling engine, workload balancer, habit analytics, file categorizer, puzzle generator)
./gradlew :scheduling:test :app:testDebugUnitTest

# Build debug APK
./gradlew :app:assembleDebug
```

### Google Calendar OAuth Setup
DAYOS never hardcodes OAuth secrets. To enable two-way Google Calendar sync:
1. Create an Android OAuth 2.0 Client ID in Google Cloud Console with redirect URI `com.dayos.app://oauth2redirect`.
2. Either enter it directly in **System → Google Calendar → Client ID** (stored in `EncryptedSharedPreferences`) or pass `-PDAYOS_GOOGLE_CLIENT_ID=<your-client-id>` at build time.
