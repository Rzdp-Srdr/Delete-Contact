# Auto Contact Cleaner

Auto Contact Cleaner is a privacy-strict Android utility that monitors your address book every 10 minutes in the background, shows exactly where each contact is saved (Google account, Device storage, SIM, or synced apps), lets you keep one primary contact while deleting all other duplicates, and repeatedly removes newly re-appearing duplicates without ever saving any contact data inside the app.

## User Review & Critical Decisions

> [!IMPORTANT]
> The following decisions incorporate your requested revisions and override earlier defaults.

- **10-Minute Repeated Background Checking**: Background scanning is configured for a **10-minute interval** (plus instant reaction when `ContactsContract` changes). Because Android enforces a 15-minute minimum on standard `PeriodicWorkRequest`, the app uses **self-rescheduling 10-minute `OneTimeWorkRequest` chains** combined with `ContentUriTrigger` and a **Battery Optimization Exemption ("Allow Background Use")** prompt so checks run reliably every 10 minutes and repeatedly clean any duplicates that reappear.
- **Zero Contact Storage Inside the App**: Per your requirement ("the contact will not save in the app"), **no contact names, phone numbers, emails, photos, or deleted contact backups are stored in the app's database**. Only anonymous aggregate statistics (total contacts, duplicates detected, duplicates removed, last scan time) and settings preferences are stored locally. *(Note: Because deleted contacts are not cached in the app, local one-tap restore from an in-app vault is omitted; Google Contacts users can still recover deleted Google contacts from Google Contacts Trash if needed.)*
- **Storage Location Visibility & "Keep One, Delete Others" Control**: Every contact and duplicate group displays **where it is saved** (e.g., `Google (email)`, `Device Storage`, `SIM Card`, or app sync account). Users can inspect duplicate groups, **choose which single contact to keep/save**, and mark all other duplicates in the group for deletion—while automatic background cleaning uses your preferred keep-priority rule (e.g., Prefer Google Account / Richest Contact) to keep one and delete the rest repeatedly.
- **Phone-Number-First Matching**: Duplicates are detected by **normalized phone number (even if display names differ)**, while protecting contacts that only share similar names but have different phone numbers.

## 1. Overview & Core Concept

- **What It Does**: Queries the Android Contacts Provider directly in memory, identifies duplicate entries across device storage, SIM, and synced accounts by normalized phone number, displays where each contact lives, merges any missing unique fields into the single chosen contact, deletes the duplicate entries, and repeats automatically every 10 minutes whenever duplicates re-form—without retaining any personal contact data inside the app.
- **Target Audience / Persona**: Users experiencing continuously re-duplicating contacts from sync loops, messaging apps, or multiple accounts who want aggressive, automated 10-minute cleanup with full visibility into storage sources and zero in-app contact data retention.
- **Key Value**: Hands-free, repeatable duplicate elimination on a 10-minute cycle with transparent account-source labels and strict zero-retention privacy.

## 2. User Experience & Visual Design

### Key User Flows
1. **Permissions & Background Access Setup**:
   - Requests **Contacts** (`READ_CONTACTS`, `WRITE_CONTACTS`) and **Notifications** (`POST_NOTIFICATIONS` on Android 13+) with clear local-only privacy explanations.
   - Provides a dedicated **"Allow Unrestricted Background Use"** action that opens Android's battery optimization exemption (`ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`) / App Battery Settings so the 10-minute background monitor can run continuously without being throttled by battery saver, while transparently noting OEM power-management behavior.
2. **Main Dashboard**:
   - **Live Background Status Hero**: Shows whether 10-minute background monitoring is Active, Battery Restricted, or Paused, plus the next scheduled check countdown and an animated scan progress ring during active scans.
   - **4-Metric Summary Grid**: Displays **Total Contacts**, **Duplicates Detected**, **Duplicates Removed**, and **Last Scanning Time**.
   - **Primary CTA**: Large **"Scan Now"** button triggers an immediate scan and clean pass.
   - **Storage Sources Overview**: Summarizes where contacts on the phone are currently saved (e.g., Google Account, Phone/Device, SIM, Other Synced Accounts) with counts per source.
3. **Duplicate Review & "Select All Except One to Save" Flow**:
   - Lists detected duplicate groups (or all contacts grouped by phone number) showing each entry's **display name, normalized phone number, and exact storage location badge** (e.g., `Google • raj...@gmail.com`, `Device`, `SIM`).
   - Within each group (and via a bulk **"Select All Except One"** helper), the user taps **one contact to Save/Keep** (highlighted in emerald green with a shield/check badge), and all remaining entries in that group are automatically marked **Delete** (highlighted in coral/red).
   - Tapping **"Clean Selected"** merges any unique phone numbers/emails into the single kept contact (if enabled) and deletes the marked duplicate entries immediately from the device Contacts Provider, without saving any copy inside the app.
4. **Settings Screen**:
   - Toggle **Automatic Cleaning** (enabled by default; deletes duplicates automatically during every background run).
   - Toggle **Background Monitoring** (10-minute continuous loop + contact-change listener).
   - Toggle **Scan Contacts Automatically** when the phone's contacts database changes.
   - **Scan Frequency** selector (default **Every 10 Minutes**, with 15 Min, 1 Hour, 6 Hours, Daily, or Manual Only).
   - **Preferred Storage to Keep** rule for automatic background runs (e.g., Prefer Google Account, Prefer Device Storage, or Keep Most Complete Contact).
   - **Notification Settings** (toggle `"Duplicate contacts detected and cleaned successfully."` summary notifications showing the exact count removed).
   - **Excluded Contacts** (stored strictly by opaque system `Contact ID` / lookup reference—never saving names or numbers in the app) and **Unrestricted Background Battery** status link.

### Visual Identity & Theme
- **Aesthetic Direction**: High-precision dark security utility — clean, authoritative, and uncluttered.
- **Color Palette & Mood**:
  - Deep obsidian and dark navy surfaces (`#050811` primary background, `#0B1220` elevated surface, `#111B2E` card surface, `#1A2740` crisp card borders).
  - Emerald green primary accents (`#10B981` active actions & "Keep / Safe" badges, `#34D399` live pulse indicators, `#064E3B` emerald tint fills).
  - Coral red delete indicators (`#EF4444` for entries marked "Delete") and amber status highlights (`#F59E0B` for battery optimization alerts).
- **Typography & Hierarchy**: Bundled Google Fonts (`Plus Jakarta Sans` for UI headings and labels, paired with `JetBrains Mono` for phone numbers, contact counts, and 10-minute schedule timestamps).
- **Component Styling & Layout**: Edge-to-edge Material 3 layout with `WindowInsets` support, 20.dp rounded cards, bottom `NavigationBar` (`Dashboard`, `Duplicates`, `Settings`) or `NavigationRail` on tablets, spring transitions, and minimum 48.dp touch targets.

## 3. Key Product Decisions & Trade-Offs

- **Decision 1 — 10-Minute Chained WorkManager + ContentUriTrigger**
  - *Chosen Approach*: Schedule a unique `OneTimeWorkRequest` with a 10-minute delay that re-enqueues the next 10-minute run upon completion, paired with a `ContentUriTrigger` watching `ContactsContract.Contacts.CONTENT_URI` and a battery-exemption prompt.
  - *Why*: Android's `PeriodicWorkRequest` enforces a hard 15-minute minimum interval, whereas chained `OneTimeWorkRequest` jobs honor the requested 10-minute cadence for continuous duplicate suppression.
  - *Trade-Off*: Android Doze or aggressive OEM task killers may still delay background jobs if battery optimization is not exempted by the user; the UI communicates this clearly and links directly to the battery setting.
- **Decision 2 — Stateless In-Memory Scanning (Zero Contact Data Saved in App)**
  - *Chosen Approach*: Do not create a Room table for contacts or deleted contact backups. Read directly from `ContentResolver`, process matching and merging strictly in volatile memory, write updates/deletions back to `ContactsContract`, and discard all contact strings immediately after the scan completes.
  - *Why*: Directly fulfills your strict privacy requirement ("the contact will not save in the app") and ensures re-created duplicates are never shielded from repeated future cleanup.
  - *Trade-Off*: Once deleted, the app itself does not keep an offline backup copy; only aggregate counts and timestamps are persisted in DataStore.
- **Decision 3 — Account Source Resolution & Single-Keep Selection**
  - *Chosen Approach*: Query `ContactsContract.RawContacts` to resolve `ACCOUNT_TYPE` and `ACCOUNT_NAME` into human-readable badges (`Google`, `Device`, `SIM`, `WhatsApp`, etc.), letting users pick one entry to keep and auto-marking all others in the group for deletion.
  - *Why*: Makes it immediately obvious where each duplicate originated so users never accidentally delete their primary cloud-synced contact while wiping out stray local or SIM copies.
- **Decision 4 — Loop Prevention Without Skipping Re-Duplicates**
  - *Chosen Approach*: Use an in-process mutex plus a short 15-second post-cleanup cooldown timestamp so our own `ContentProviderOperation` deletions don't recursively trigger the `ContentObserver` on the exact same millisecond—while still allowing the next 10-minute scan (or any external contact insertion after the cooldown) to detect and delete newly formed duplicates repeatedly.
  - *Why*: Prevents infinite immediate self-triggering loops without blocking legitimate repeated cleanup when another app/sync re-creates duplicates.

## 4. Technical Architecture & Data Strategy

```
┌─────────────────────────────────────────────────────────────────────────────┐
│                           Jetpack Compose UI Layer                          │
│  ┌────────────────────┐  ┌─────────────────────────┐  ┌──────────────────┐  │
│  │  DashboardScreen   │  │ DuplicateInspectorScreen│  │  SettingsScreen  │  │
│  │ (Metrics, Sources, │  │ (Account Badges, Select │  │ (10m Cadence,    │  │
│  │  Scan Now, Status) │  │  All Except One -> Del) │  │  Battery, Alerts)│  │
│  └─────────┬──────────┘  └────────────┬────────────┘  └────────┬─────────┘  │
└────────────┼──────────────────────────┼────────────────────────┼────────────┘
             │                          │                        │
             ▼                          ▼                        ▼
┌─────────────────────────────────────────────────────────────────────────────┐
│                          ViewModel & State Layer                            │
│    MainViewModel (StateFlow<UiState>, Live Progress, Permission/Battery)    │
└────────────┬──────────────────────────┬────────────────────────┬────────────┘
             │                          │                        │
             ▼                          ▼                        ▼
┌──────────────────────────┐ ┌─────────────────────┐ ┌────────────────────────┐
│  DuplicateCleanerEngine  │ │  Preferences Store  │ │  Background Monitor    │
│  (In-Memory Only)        │ │  (DataStore Only)   │ │  - 10m Chained Worker  │
│  - ContactsProviderDao   │ │  - Total/Removed    │ │  - ContentUriTrigger   │
│  - AccountSourceMapper   │ │    Aggregate Counts │ │  - Debounced Observer  │
│  - PhoneNormalizer       │ │  - Last Scan Time   │ │  - CleaningNotifier    │
│  - KeepOneDeleteRest     │ │  - Toggles/Cadence  │ │    ("X duplicates      │
│  - ShortWriteCooldown    │ │  - Opaque Excl. IDs │ │     removed")          │
└────────────┬─────────────┘ └──────────┬──────────┘ └───────────┬────────────┘
             │                          │                        │
             ▼                          ▼                        ▼
┌─────────────────────────────────────────────────────────────────────────────┐
│                    Android System Layer (On-Device Only)                    │
│     ContactsContract Provider    │    DataStore Prefs   │    WorkManager    │
└─────────────────────────────────────────────────────────────────────────────┘
```

- **Data Model & State (Zero PII Persistence)**:
  - **In-Memory Models (Discarded After Scan/Display)**: `RawContactRecord` (raw ID, contact ID, display name, normalized & raw phone numbers, emails, account type/name, friendly storage label, photo presence), `DuplicateGroup` (shared normalized phone key, list of entries, selected `keepRawId`, auto-selected `deleteRawIds`), and `StorageSourceSummary` (source name + count).
  - **DataStore Preferences (Persisted Locally)**: `autoCleanEnabled`, `backgroundMonitoringEnabled`, `autoScanOnChangeEnabled`, `scanIntervalMinutes` (default `10`), `preferredKeepSource`, `notificationsEnabled`, `lastScanTimestamp`, `lastTotalContacts`, `lastDuplicatesDetected`, `totalDuplicatesRemoved`, `lastRunRemovedCount`, and opaque system `excludedContactIds` (numeric IDs only—no names or phone numbers stored).
- **Interactive Component & State Mapping**:
  - **Scan Now / Automatic 10m Worker** -> Reads `ContactsContract` into memory -> groups by normalized phone number -> if Auto-Clean is ON, picks the single kept contact (per user rule), merges unique fields if needed, deletes all other duplicates in batch -> updates aggregate DataStore counters -> posts notification `"Duplicate contacts detected and cleaned successfully. X duplicate entries removed."` if `X > 0`.
  - **Select All Except One / Choose Save One** -> Selecting a contact card as **Keep** in a duplicate group flips all sibling entries in that group to **Delete**; tapping **"Apply Changes / Delete Marked"** executes `ContentProviderOperation.newDelete` on the marked raw contacts and immediately refreshes the in-memory list.
  - **Allow Background Use Button** -> Checks `PowerManager.isIgnoringBatteryOptimizations` and launches `ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` (with fallback to `ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS`) so the 10-minute WorkManager loop runs uninterrupted.
