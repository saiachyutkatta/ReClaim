# ReClaim — Campus Lost & Found

**Tagline:** Lost Something? Find It Again

**Package / Application ID:** `com.reclaim.app`
**Repository description:** ReClaim – A real-time Android Lost & Found application powered by Firebase and Cloudinary.

> **Configuration note:** This repository contains no private credentials. Every developer must configure their own Firebase project and Cloudinary account (see [Configuration](#configuration)). Never commit `reclaim-secrets.properties`, `app/google-services.json`, keystores, or any service-account JSON.

## Project overview

ReClaim is a native Android application that helps campus communities report, discover and reconnect lost and found belongings. Users register, post lost/found reports (optionally with a photo), browse and search community reports, see potential matches, and chat privately with the report owner. Local activity history is kept on-device with SQLite.

## Problem statement

On a campus, a lost wallet, ID card or set of keys is usually announced in a group chat, pinned notice, or word of mouth — and then buried within hours. There is no single searchable place to:

- report a lost item so others can watch for it,
- report a found item so its owner can claim it,
- connect a possible finder and owner privately, without exposing personal contact details.

ReClaim provides that single place: structured lost/found reports, search, potential-match suggestions, and participant-only private chat.

## Main features

Implemented in code (Firebase-backed features require your own Firebase/Cloudinary configuration to run against a live backend):

- **Authentication** — email/password registration and login (`auth/AuthManager`, `LoginActivity`, `RegisterActivity`), sign-out, basic profile (display alias, bio, profile image URL).
- **Lost & found reports** — create lost/found reports with title, category, description, location, date and an optional photo (`report/ReportFormActivity`, `ReportRepository`); report detail view; my-reports list.
- **Photo capture & upload** — in-app CameraX capture (`camera/CameraActivity`, `ImageProcessor`) or gallery image, uploaded to Cloudinary with an *unsigned* preset (`cloud/CloudinaryManager`). No Cloudinary API secret is ever in the app.
- **Explore & search** — home feed and explore/search screens with in-memory filtering over reports.
- **Matching** — `util/MatchingEngine` surfaces *potential* matches between lost and found reports. Matches are suggestions only, not a guarantee of recovery.
- **Private chat** — chat-request flow, conversation inbox, participant-only messaging (`chat/ChatRepository`, `ChatActivity`, `ChatInboxActivity`), blocking and abuse-report support in the database rules.
- **Activity history** — user-scoped local history stored in SQLite (`data/ActivityDbHelper`, `data/ActivityRepository`).
- **Info screens** — Help, Privacy and About (`HelpActivity`, `PrivacyActivity`, `AboutActivity`).

Not implemented: push notifications, admin functionality, account/data deletion flows.

## Technologies used

| Area | Technology |
| --- | --- |
| Language / UI | Java (JDK 17), native Android Views + XML layouts, Material Components, ConstraintLayout, RecyclerView, SwipeRefreshLayout |
| Build | Gradle (`gradle-wrapper` 9.6.0), Android Gradle Plugin 9.4.1, AndroidX |
| SDK | `minSdk 23`, `targetSdk 37`, `compileSdk 37` |
| Backend | Firebase Authentication, Firebase Realtime Database (`firebase-bom 33.7.0`) |
| Image storage | Cloudinary (unsigned upload preset over HTTPS multipart, OkHttp), Glide for loading |
| Camera | CameraX 1.4.2 |
| Local storage | SQLite (activity history) |
| Database-rules tests | Node.js, Jest, `@firebase/rules-unit-testing`, `firebase-tools` (see `tests/`, `package.json`) |

Cost policy: target ₹0 ongoing backend cost using genuinely free tiers (e.g. Firebase Spark). Never enable billing or paid plans without explicit approval, and never describe free tiers as unlimited.

## Application architecture

Single-module (`:app`) native Android app, package `com.reclaim.app`:

```
app/src/main/java/com/reclaim/app/
├── SplashActivity / MainActivity / ReportDetailActivity / Help / Privacy / About
├── auth/        AuthManager, LoginActivity, RegisterActivity
├── report/      ReportFormActivity, ReportRepository
├── camera/      CameraActivity (CameraX), ImageProcessor
├── chat/        ChatRepository, ChatActivity, ChatInboxActivity, adapters, models
├── cloud/       FirebaseManager, CloudinaryManager
├── data/        ActivityDbHelper (SQLite), ActivityRepository
├── model/       ItemReport, ActivityEntry
├── ui/          HomeFragment, ExploreFragment, MyReportsFragment, ActivityFragment, ProfileFragment
├── adapter/     ReportAdapter
└── util/        MatchingEngine, Categories, image loading, styling, animation helpers
res/             XML layouts, drawables, mipmaps, values, menus, anim, color, xml/file_paths
```

Data flows from repositories (`ReportRepository`, `ChatRepository`, `CloudinaryManager`, `FirebaseManager`) to Firebase Realtime Database / Cloudinary; UI activities and fragments render the results. There is no custom backend server.

## Firebase integration

- Firebase Authentication (email/password) and Firebase Realtime Database are declared via the Firebase BoM in `app/build.gradle`.
- The `com.google.gms.google-services` plugin is applied **only when `app/google-services.json` exists**, so a fresh checkout without credentials still builds.
- `firebase.json` points the Firebase CLI at `database.rules.json`; the database emulator is configured on port 9000 for rules testing.
- Publish the rules with the Firebase CLI, e.g. `firebase deploy --only database`.

### Database structure overview

Top-level nodes in `database.rules.json` (default deny at the root: `.read` / `.write` are `false`):

| Node | Purpose |
| --- | --- |
| `users/{uid}` | Public profile: display alias, bio, profile image URL, created-at, account status. Owner read/write only, field validation included. |
| `privateProfiles/{uid}` | Private profile data (e.g. email). Owner only. |
| `reports/{reportId}` | Lost/found reports. Authenticated read; create/edit restricted to the owner, with validation (type `LOST`/`FOUND`, minimum title/description lengths, immutable owner/id/timestamps, HTTPS image URLs). |
| `userReports/{uid}/{reportId}` | Per-user index of report ids. |
| `chatRequests/{id}` + `userChatRequests/...` | Chat requests between requester and report owner; only the owner can accept, status transitions are validated. |
| `conversations/{id}` + `userConversations/...` | Participant-only conversations and messages; messages are validated (sender must be a participant, non-empty, length-capped), conversations cannot be silently overwritten or reopened once closed. |
| `blocks/{uid}/{blockedUid}` | Per-user block list; blocked users cannot message. |
| `abuseReports/{id}` | Abuse reports; not readable/modifiable by ordinary users. |

## Cloudinary integration

Report and profile photos are uploaded directly from the Android app to Cloudinary over HTTPS multipart using an **unsigned upload preset** (`cloud/CloudinaryManager`). Because the preset is unsigned, no Cloudinary API secret is embedded in the app or the repository. The cloud name and preset name are supplied locally via `reclaim-secrets.properties` (see below) and injected as `BuildConfig` fields by `app/build.gradle`.

## Security implementation

- Authentication required: root database rules deny all access; every node grants access only to authenticated users, and usually only to the owning user or conversation participants.
- Input validation in database rules (string lengths, allowed enum values, immutable fields, HTTPS-only image URLs, message size limits).
- No secrets in the repository: `reclaim-secrets.properties`, `app/google-services.json`, `local.properties`, keystores (`*.jks`, `*.keystore`) and service-account JSON files are git-ignored. See `.gitignore`.
- The only configuration template committed is `reclaim-secrets.example.properties`, with empty values.
- Rules are covered by emulator tests in `tests/rules.test.js` (Jest + `@firebase/rules-unit-testing`).
- Outstanding (see roadmap): account/data-deletion flows, abuse-prevention/rate limiting, and a hosted privacy policy for store release.

## Configuration

> You must configure your **own** Firebase and Cloudinary credentials. Nothing in this repo works against a live backend out of the box, and that is intentional.

1. **Firebase**
   1. Create a Firebase project and enable **Email/Password** under Authentication.
   2. Create a Realtime Database.
   3. Register the Android app with package name `com.reclaim.app` and download `google-services.json` to `app/google-services.json` (git-ignored; never commit it).
   4. Publish `database.rules.json` (`firebase deploy --only database`, or paste it into the Console). Do not weaken the rules to make the app "work".
2. **Cloudinary**
   1. Create a Cloudinary account.
   2. Create an upload preset with **Signing mode = Unsigned**.
   3. Note your cloud name and preset name.
3. **Local secrets**
   1. Copy `reclaim-secrets.example.properties` to `reclaim-secrets.properties` in the project root.
   2. Fill in `FIREBASE_DATABASE_URL`, `CLOUDINARY_CLOUD_NAME`, and `CLOUDINARY_UPLOAD_PRESET`.
   3. `reclaim-secrets.properties` is git-ignored — never share or commit it. Environment variables with the same names also work as a fallback.
4. **Android SDK** — ensure `local.properties` (auto-generated by Android Studio, git-ignored) or `ANDROID_HOME` points at your SDK.

## Installation & build

Prerequisites: JDK 17, Android SDK (platform 37), and — for rules tests — Node.js.

```bash
# from the project root
cp reclaim-secrets.example.properties reclaim-secrets.properties   # then fill in your values
# place your own google-services.json at app/google-services.json
./gradlew clean assembleDebug
```

Debug APK: `app/build/outputs/apk/debug/app-debug.apk` (build output; never committed).

On Windows, use `gradlew.bat` instead of `./gradlew`.

### Tests

```bash
# Database security rules (requires the Firebase emulator on port 9000)
npm install
npx firebase emulators:start --only database   # in one terminal
npm test                                        # in another terminal
```

## Screenshots

Screenshots are not yet committed. Place them in `docs/screenshots/` and link them here, for example:

<!-- ![Home feed](docs/screenshots/home.png) -->
<!-- ![Report detail](docs/screenshots/report-detail.png) -->
<!-- ![Private chat](docs/screenshots/chat.png) -->

## Future improvements

- Configure and verify the production Firebase project and rules end-to-end.
- Notifications for matches and new chat messages.
- Account and user-data deletion, data-retention policy, hosted privacy policy.
- Report edit/delete and status lifecycle polish, richer matching.
- Abuse prevention / rate limiting for reports, uploads and chat.
- Signed release build (AAB), Play listing assets, and Play Store data-safety declarations — deferred until release is an explicit goal.
- Additional unit and instrumentation tests for repositories and UI flows.

## Contributing

This is currently a personal project developed by its owner.

1. Fork/clone the repository and create a branch: `git checkout -b feature/my-change`.
2. Configure your own Firebase/Cloudinary credentials locally (above). Never commit `reclaim-secrets.properties`, `google-services.json`, keystores, or any `.env` files.
3. Keep changes scoped; do not redesign the UI or upgrade dependencies unless the change requires it.
4. Build with `./gradlew clean assembleDebug` and run the database-rules tests (`npm test` against the emulator) before opening a pull request.
5. Describe the change and how you tested it in the pull request. Reviewers must confirm no secrets are present in the diff (`git diff --cached`).

## License

No license has been selected for this repository yet; all rights are reserved by the owner unless a `LICENSE` file is added.
