# XGram: notes for Claude

XGram (`com.fahadali.xgram`) is a Telegram X fork: Telegram X's Java/Kotlin app with XGram's own features (`com.fahadali.xgram.*`, and `// XGram:` comments in Telegram X files) and a Material 3 Expressive look ("Expressive mode").

## How work happens now

- No local build machine: never run Gradle here. **GitHub Actions builds** (`.github/workflows/`).
- Work on **`gaps`**. Push it with `git push origin gaps` (fast-forward only, never force).
- **Test build** (posts to the test channel; ask nobody first), one per finished feature:
  `gh workflow run xgram-nightly.yml --ref gaps -f flavor=arm64 -f build_type=release -f publish=false -f test_post=true -f app_version=N`
- **CI build** only when the owner says "post CI", and only for code a green test build has compiled: rewrite
  `.github/ci-notes.html` (fun, by hand, everything since the last CI), then `git push origin gaps:m3e gaps:main` and
  `gh workflow run xgram-nightly.yml --ref main -f flavor=both -f build_type=release -f publish=true -f app_version=N`.
  It goes to the CI channel only. Nothing posts on a schedule.
- **Stable release** (`xgram-release.yml`, Updates topic) after about 10 bug fixes and improvements and 1 new feature
  (features the owner asked for come on top), once all of it works. Keep this a habit: when a round is full, no new
  features until its Stable is out. Show the owner the notes and posts, and publish only after their yes.
- **Version:** `N` = 1838067 + `git rev-list --count 6b4cde5c2..HEAD`. The in-app updater only offers a higher N.
- **Weekly upstream check** (`xgram-upstream-check.yml`, Mondays): the bot lists what Telegram X, TDLib and the other
  forks have that XGram hasn't reviewed (markers in `.github/upstream-sync.txt`). On "sync upstream": take Telegram X
  commits one by one with `git cherry-pick -x` (never merge), adapt TDLib upgrades, check the build, move the markers.
- **Weekly look at other clients** (Mondays): go through all other Telegram clients for new features and improvements XGram
  could have too, and put the best ones on the owner's board. Building one needs the owner's yes.
- Submodules carry XGram changes as patches in `scripts/ci/patches/<submodule>/xgram.patch` (applied by CI). Changing code
  inside a submodule means regenerating its patch.

## Owner rules

- No `Co-Authored-By` or other Claude trailers in commits. No mentions of Claude in history.
- Never commit secrets: `app/google-services.json` is a placeholder on purpose; the real one, the signing key, the bot
  token and chat IDs are GitHub secrets. Never print them in logs.
- One feature at a time: finish, push, test build, then the next. Bugs go before new features.
- Fix things directly. Checking: one test build per finished feature is enough; the message box, keyboard, updater, sending
  and anything that deletes or moves user data get as much checking as they need.
- Big visual changes: draw the screen and look at it, then one picky review by a fresh agent before the build goes out.
  Other audits and agent teams only when asked.
- Motion can't be tested here: ask for a 5-10 second recording when an animation feels wrong, and step through its frames.
- Do what was asked; list other ideas at the end and leave them alone.
- Never drive the phone's screen (the owner's own phone). Never use Fable models.
- Expressive mode must be Material 3 Expressive everywhere; a Telegram X leftover in it is a bug. New main screens and pages
  look and move like the ones already there (no bars or transitions of their own).
- Every new setting and feature goes in both designs, Expressive (Compose) and classic, in the same commit.
- Tell the owner the exact path on screen. Say a build is there only once it is posted.
- Write user-facing text plainly (sentence case, no jargon). Commit messages say what changed for the user and why.

## Code map (starting points)

- XGram features: `app/src/main/java/com/fahadali/xgram/` (pages in Compose: `compose/pages/`, `compose/XgramPage.kt`; enum order is saved, add pages at the end).
- Telegram X core: `app/src/main/java/org/thunderdog/challegram/` (`telegram/Tdlib.java`, `TdlibUi.java`; `ui/` controllers; `data/TGMessage*.java`).
- TDLib API: `tdlib/src/main/java/org/drinkless/tdlib/TdApi.java` (prebuilt TDLib, pinned submodule).
- XGram settings: `com.fahadali.xgram.XgramSettings`.

## Where a new setting goes (owner rule, 2026-12-21)

Settings were reorganised so each page holds one kind of thing. Every new setting goes on the page below that matches what it changes, in BOTH designs (Expressive Compose page and classic page) and in the settings search index (`com/fahadali/xgram/search/XgramSearchIndex.kt`, `TgxSearchIndex.kt`). Never add a row to a page just because it's the one being edited, and never make a link row that bounces to another page.

- **Appearance**: how the app looks (themes, colors, font, icons, emoji set, message style, wallpaper, bubbles, time/seconds in bubbles, motion, haptics, menus). Large screens and foldables (two panes, navigation rail, fold) is its sub-page.
- **Chat list**: the list itself (view, stories row, premium statuses, archive and archive settings, long press / chat actions, navigation bar, side menu, header buttons, new chat button).
- **Chat folders**: anything about folders and folder tabs (tabs, Hide All chats, Start folder, badge counter, archive as folder).
- **Chats and messages**: behaviour inside a chat (message/chat menus, gestures, forwarding and deleting, groups and channels, profiles, Telegram AI). Sub-pages: **Message box and sending** (input buttons, enter to send, emoji suggestions, HD photos, undo send, anything about composing/sending), **Media, links and camera** (playback, voice/video messages, music and lyrics, links and browser, camera), **Stickers and emoji**, **Voice to text**, **XDrive** (Saved Messages as a drive).
- **Privacy and security**: Ghost mode (reading, typing, online, sending only), Saved history, Filters, Hidden chats, and **This device** (screenshots, saving, phone number, content capture, sensitive content).
- **Notifications and sounds**: notifications, Calls (incl. call prompts), Activity and reminders, Keyword alerts, Check In.
- **Data and storage**: storage, usage, data saver, connection (proxy and its rules, IPv6), automatic download (incl. download boost).
- **Language and translation**: languages and the one Translation page.
- **Advanced**: technical switches only (decoding, HLS, size unit, RTL, logs, backup and reset).

When unsure, pick the page a user would open first to look for it, and keep a page under about 25 rows by using a sub-page rather than another section.
