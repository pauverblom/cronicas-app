# Crónicas de la Marca

A digital character sheet for *Crónicas de la Marca del Este* (2022 rulebook). Dice are rolled with real dice at the
table; the app keeps the sheet and fills in everything the rules derive.

## Features

- **Crónica (prototype):** the third door on the home screen, next to Jugador and DM. The maps of the Marca and of
  Vermigor with what each campaign did on their hexes: tap a hex to read or write a story, follow a campaign's route,
  search places and stories.
  There is one chronicle for everybody: anyone signed in to the app reads and changes it. It can be imported and exported as
  the JSON copy of Jorge's *Diario de la Marca*.
- **Characters:** home screen of portrait cards; step-by-step creation wizard with illustrated carousels from the rulebook (name and portrait, species, class with
  optional multiclass, 3d6 scores and primaries, HP, alignment and deity, starting gold); export and import a
  character (portrait included) as a `.cronicas.json` file.
- **Rules, auto-filled and editable:** the 13 classes and 8 species of the rulebook, the Armónico de Hueso from the
  module *Agitando Pozasdemugre* (B19), plus custom ones, give hit die,
  BA by level, XP thresholds, class and species abilities, species modifiers, movement and languages. Derived values
  can be fixed by hand; a pencil marks overridden values.
- **Resumen:** HP (±1), CA with breakdown, BA, hit die, movement, attacks per weapon (`BA +X · 1d8+FUE`, melee,
  thrown and ranged), saves and checks as `bonus · ND 12/18`, conditions and rule warnings (forbidden weapons or armour,
  alignment, load).
- **Equipo:** full weapon, ammunition, armour, shield, helmet and gear catalog with prices (optionally paid from your
  coins); containers with capacity; mounts and companions that carry load; load bands and their penalties.
- **Magia:** spell slots from the class tables plus bonus spells; known and prepared spells with "used" checkboxes and
  a rest button; catalog of the 371 rulebook spells for Clérigo, Druida, Ilusionista and Mago, CSV import and custom spells.
- **Two views:** the main screen asks whether to enter as a player (your characters, grouped by campaign) or as the
  game master (the campaigns you run).
- **Campaigns:** the game master creates a campaign with its name, icon, color or picture, and shares its code. A
  character can join one when it is created, when it is opened or from its menu, or go on without a campaign. The game
  master sees each player's sheet live and can change it. See [Campaigns](#campaigns).
- **The game master's control center:** a campaign opens with its PDF in the middle, in tabs that remember their page (two
  pages at once when they fit), the party always in view at the top (tap a character to whisper to them, or for the rest) and panels at the sides that open next to the PDF
  without covering it: monsters, index, notes, PDFs, images, mood and campaign. Two panels at a time on a
  computer, one on a tablet, from below when it is upright; on a phone the panel takes the place of the PDF.
- **Whispers:** the game master tells one character, or several separately, something the others don't see: a message, an
  item or a picture. The player only gets a small dot on the portrait of their sheet, holds to read, takes the item into
  their equipment and can answer in secret.
- **Monsters:** the game master picks monsters from the two rulebooks and the Visirtán supplement (191 creatures with their stats, text and, for most,
  a drawing) or writes them down by hand. Each one is a
  reference card: AC, HP, attacks with their damage and special abilities at a glance.
- **Index and notes of the game master:** mark a page of a PDF as a place, a character or a bookmark and jump back to it;
  private notes, typed or handwritten.
- **Mood wheel:** the *Ambiente* panel of a campaign has a wheel where the game master picks a mood: battle (flames and
  sparks), darkness (shadows closing in) or fey forest (mist and fireflies). The players' sheets change at once; when it
  is removed, each one gets its own theme back.
- **Google account:** sign in with Google and your characters and campaigns are on every device you use, live.
  Works offline, and merges the changes of both devices when back online. See [Accounts and sync](#accounts-and-sync).
- **Backups:** the app keeps copies of your characters on the device while you play, and you can go back to any of them.
- **Note folders:** the folder button in *Notas* creates one; drag notes in and out (long press on touch screens), or use
  the note's menu. Deleting a folder keeps its notes.
- **Made for big windows too:** from 1000 dp wide, large cards, a three-column sheet, and all species, classes and
  catalogue items in view at once (`ui/common/Amplia.kt`).
- **Handwritten notes:** the pencil button in *Notas* opens a page to write and draw on with pen, pencil, highlighter
  and eraser, undo, zoom and several papers. The pen is smoothed into Bézier curves; the pencil is a real brush: hundreds
  of irregular, nearly transparent dabs that leave graphite in the grain of the paper, so pressing or going over a line
  darkens it (`ui/tinta/Grafito.kt`). Both follow the pressure of a stylus; once one is used, fingers pan. Sizes go from 0.5 to 500 (half a page), and
  the quick colors can be changed, added and removed. A save button shows whether what you wrote is already saved.
- **Pages:** handwritten notes are made of pages. Pull past the end of the last one to add another; the page counter opens
  a grid to reorder, duplicate, add and delete them. The sticky note tool leaves a mark that opens a text when tapped.
- **PDFs for the game master:** each campaign can have several PDFs (*DM → campaign → PDF*). Their pages are pages like
  those of the notes: write on them, leave sticky notes, insert blank pages, reorder. Only the game master sees them, on every device with the same account.
- **Photos in notes:** the image button in *Notas* makes a note out of a photo. Inside a handwritten page, the photo tool
  adds photos and moves, rotates and resizes them (with one or two fingers, or by their handles). Ink always goes on top.
- **Images from the game master:** prepared beforehand, where only the game master sees them, or sent at once. Each one pops up full screen for the players who have the app
  open and is saved in the character's notes, where it can be drawn on.
- **Themes:** Pergamino oscuro, Pergamino claro, Material You or *Personalizado*, with system, light or dark mode.
  Material You and Personalizado set three colors: the accent (titles, active tab, main button), the metal of the
  frames and the background, each with a color picker for Personalizado. Each character can override the app's
  theme with any of these or *Desde retrato* (three colors taken from the portrait); the home screen shows each
  character's card in its own theme. The character's theme is part of the sheet, so it syncs and exports with it.

## Origin of this source code

The original source code was not available. This project was **reconstructed by decompiling `app-debug.apk`**
(versionName `0.1.0`, original package `com.example.cronicasmarca`, now `io.github.pauverblom.cronicas`; the app id is
`com.pauverblom.cronicasmarca`, see [App id](#app-id)):

1. The APK was decompiled with [jadx](https://github.com/skylot/jadx). Resources and assets
   (`ic_launcher.xml`, `reglas.json`) were copied as-is.
2. The decompiled Java/bytecode was rewritten by hand into idiomatic Kotlin + Jetpack Compose. That
   covered the Room entities and DAOs, repository, rules, undo system, ViewModel and every screen.
   Ambiguous branches and default arguments were checked against the raw Dalvik bytecode.
3. Library versions were taken from the `META-INF/*.version` files and the Kotlin metadata inside the APK.
4. All sources were type-checked with the Kotlin 2.1.0 compiler (with the Compose and serialization plugins)
   against the exact library classes bundled in the APK.

The Room schema matches the original (DB `cronicas_marca.db`, version 3, same table SQL and
identity hash).

The result is **functionally equivalent but not byte-identical** to the original. Comments, local variable
names and some layout details were lost in compilation and have been reconstructed or renamed.

## Building

Requirements: Android Studio (Ladybug or newer) / JDK 17+, Android SDK 35.

```bash
./gradlew assembleDebug      # APK in app/build/outputs/apk/debug/
./gradlew installDebug       # install on a connected device
```

Or open the folder in Android Studio and press *Run*.

Stack: Kotlin 2.1.0, AGP 8.7.3, Gradle 8.11.1, Jetpack Compose (BOM 2024.12.01, Material 3), Navigation Compose,
Room 2.6.1 (KSP), DataStore, kotlinx-serialization 1.7.3, Coil 3, MaterialKolor, Android Image Cropper. `minSdk` 26, `targetSdk` 35.

### App id

The app id is `com.pauverblom.cronicasmarca`. The Kotlin package stays `io.github.pauverblom.cronicas`.

It has changed twice, and each time the new app installs *next to* the old one instead of over it, with its own data:

- `com.example.cronicasmarca` (the original APK) → `io.github.pauverblom.cronicas`.
- `io.github.pauverblom.cronicas` (up to v0.5.5) → `com.pauverblom.cronicasmarca`. From January 2027, Android
  only installs apps from developers registered in [Android developer verification](https://developer.android.com/developer-verification).
  The free (limited distribution) account only registers app ids Android has never seen, and the old one had already
  been installed.

To move to the new app, export each character from the old app and import it in the new one. Then uninstall the old app. In Obtainium, remove the old
entry and add the repository again.

## Installing with Obtainium

1. Install [Obtainium](https://github.com/ImranR98/Obtainium).
2. *Add App* → paste `https://github.com/pauverblom/cronicas-app` → *Add*.
3. Install. Obtainium will notify you when a new release is published.

## Updating from inside the app

Without Obtainium, install the APK from the [latest release](https://github.com/pauverblom/cronicas-app/releases/latest)
once. From then on the app updates itself (`data/Actualizador.kt`). When it opens, at most every 6 hours, it asks
GitHub for the latest release. If its tag is newer than the installed version, the home screen shows a banner, and
*Ajustes → Actualizaciones* lets you check by hand. *Actualizar* downloads the release's APK into an Android install
session. Android asks to confirm and, the first time, to let Crónicas install apps. On Android 12+, once an update has
been installed this way, later ones may not need confirming. The update only installs over an APK signed with the same
release key. Debug builds (`.debug`) don't check.

Every 8 hours, even with the app closed, a background job (`data/AvisoActualizaciones.kt`, WorkManager) checks too
and posts a notification for each new release, once per version. On Android 13+ the app asks once for permission to
show notifications; if it's denied, only the in-app banner remains.

The web version has no releases: every push to `main` redeploys it. `web.yml` compiles the commit into the build and
writes it to `version.json`. The open app checks that file when it starts, every 30 minutes and when it comes back to
the foreground. If the commit differs, the home screen shows *Versión nueva disponible*, and *Actualizar* re-fetches
the code and reloads.

## Publishing a release

Releases are built and signed by GitHub Actions (`.github/workflows/release.yml`). To publish one:

```bash
git checkout main && git pull
# first add the version's entry at the top of app/.../data/Novedades.kt (the in-app changelog)
git tag v0.2.0          # vMAJOR.MINOR.PATCH, minor and patch < 100
git push origin v0.2.0
```

The workflow builds `cronicas-marca-v0.2.0.apk`, signs it with the release key and attaches it to a GitHub Release.
`versionName` comes from the tag (`0.2.0`), and `versionCode` is `MAJOR*10000 + MINOR*100 + PATCH`. Tags must
therefore always increase. Android refuses to install an update with a lower `versionCode`.

The signing key lives only in the repository secrets (`KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, and
`KEY_PASSWORD` if the key has its own password) and in
the maintainer's offline backup. **If it is lost, existing installs can't be updated.** Everyone would have to
uninstall (losing their data) and reinstall.

To (re)set the secrets without copy-pasting, use the [GitHub CLI](https://cli.github.com/) (works in Termux:
`pkg install gh`):

```bash
gh auth login
base64 -w0 cronicas-release.jks | gh secret set KEYSTORE_BASE64 -R pauverblom/cronicas-app
gh secret set KEYSTORE_PASSWORD -R pauverblom/cronicas-app   # prompts for the value
gh secret set KEY_ALIAS -R pauverblom/cronicas-app --body cronicas
```

If a release fails at *Verify signing key*, its log prints the decoded keystore's size and sha256. Compare them with
`wc -c cronicas-release.jks` and `sha256sum cronicas-release.jks`.

Pull requests and pushes to `main` run `.github/workflows/ci.yml`, which runs the rules unit tests and builds the debug APK.

## Web version (iPhone, desktop)

The same app runs in the browser at **https://pauverblom.github.io/cronicas-app/**, built with Compose
Multiplatform for Kotlin/Wasm. It needs a recent browser (Safari 18.2+ on iOS, Chrome/Edge 119+, Firefox 120+).
On an iPhone, open it in Safari and use *Share → Add to Home Screen*, then always open it from that icon: Safari
deletes the data of websites you haven't visited for 7 days, but not of apps added to the Home Screen.

It shares the code of the Android app: the `web/` module compiles the rules, the data model and every screen straight
from `app/src/main/java` (the list is in `web/build.gradle.kts`). Only the Android-specific pieces have web
replacements in `web/src/wasmJsMain`, with the same names and API: storage (`data/Almacen.kt` and
`data/Repository.kt` keep each character as its export snapshot in the browser's `localStorage`), files, portraits,
fonts and Firebase (`resources/nube.js`, using the Firebase JS SDK on the same Firestore documents). So a web
character can be exported to an Android device and vice versa, and an account has the same characters on both.

Differences from Android:

- Each browser keeps a copy of the account's characters. Clearing site data deletes that copy and signs out.
- Portraits are center-cropped automatically (there is no crop screen); camera and gallery are the browser's image picker.
- The browser's back button doesn't move between screens; use the app's own back arrows.
- The *Material You* theme isn't available (it needs Android 12's wallpaper colors).

```bash
./gradlew :web:wasmJsBrowserDevelopmentRun    # dev server with the app
./gradlew :web:wasmJsBrowserDistribution      # static site in web/build/dist/wasmJs/productionExecutable/
```

The `Web` workflow (`.github/workflows/web.yml`) publishes the site to GitHub Pages on every push to `main`.
Setup, once: *Settings → Pages → Build and deployment → Source: **GitHub Actions***.

## Accounts and sync

The app asks to sign in with Google the first time (`ui/cuenta/`); after that it also works offline. Builds without a
Firebase config have no accounts, and everything stays on the device.

Each character is one Firestore document, `personajes/{code}`: the same snapshot as the export
(`PersonajeExportado`) as a JSON string, the user it belongs to (`dueno`) and its campaign (`campana`). The portrait is a
separate document, `personajes/{code}/retrato/actual`, uploaded only when it changes. The 12-character random code is
internal: nobody has to type it. Only the owner and the game master of its campaign can open a character;
[`firestore.rules`](firestore.rules) enforces it.

`data/cuenta/Cuenta.kt` decides which characters are on the device: it downloads those of the account and uploads the
ones that aren't in it yet. `data/sync/SincronizadorFichas.kt`, shared by Android and the web, does the syncing. For each
character it remembers the last version that was the same here and in the cloud (the *base*), so it knows what each side has
changed since and merges both (`data/sync/Fusion.kt`) instead of replacing one sheet with the other:

- Fields and rows that only one side changed keep that change. Rows are matched by content and name, because their ids are
  local to each device. Something deleted on one side and changed on the other stays.
- If both sides changed the same field, the device that is merging wins, and the other version is kept as a backup copy. A
  note written on both sides becomes two notes.
- Uploads are Firestore transactions: what was done offline is merged with what the cloud has by then. They need a
  connection, so a sheet that differs from its base is retried, also after restarting the app.

Comparisons use a normalized form of the sheet (`data/sync/Canonica.kt`) that ignores local ids. Versions up to 1.2.5 still
replace the whole sheet when they upload; the newer devices keep a backup copy when that happens.

`data/Copias.kt` keeps backup copies of the user's own characters on the device (*Ajustes → Copias de seguridad*, or the menu
of a sheet): at most one an hour while it changes, and before a change from outside, a recovery or a deletion. It keeps the
last twelve and one a day for two weeks. They don't include the portrait, and signing out deletes them. Bases and copies are
files in `noBackupFilesDir/fichas` on Android and an IndexedDB database on the web, so the Room schema is unchanged.

Deleting a character deletes it from the account: its document stays as an empty mark (`borrado`), so that the other
devices delete it too, even if they were offline. Signing out first makes sure that everything is uploaded, and then
removes the characters from the device.

Before v0.8 there were no accounts: a character was synced by typing its code on another device, and its document has no
`dueno`. The first account that signs in with it takes it. If two people shared one, the second keeps a copy of their
own. Until then, v0.7 devices can keep using it.

Images in notes are named by the SHA-256 of their content. The sheet only carries those names; each image is its own
document, `personajes/{code}/imagenes/{hash}` (`data/sync/SincronizadorImagenes.kt`). Handwriting travels inside the
sheet, compactly encoded (`data/Tinta.kt`), with a limit per character so that the sheet fits in one document.
`Nota.imagenes` also says where each image goes on the page (`data/ImagenesNota.kt`). Versions before 0.9 ignore that part
and stack the images at the top, but they keep it when they save the note.

### PDFs and the pages of the notes

A handwritten note is still saved as one long strip; `data/Cuaderno.kt` cuts it into pages when it opens and joins them when
it is saved. Page heights and sticky notes go after the strokes: versions up to 1.1.1 ignore them, and drop them if they edit
the note.

The PDFs of a campaign belong to the account of whoever added them, under `cuentas/{uid}`: `documentos/{key}` has the
index of each document (`doc-…`) and what is written on each page (`hoja-…`), `pdf/{sha256}` the file, split in 900 KB
parts because the free plan has no file storage, and `imagenes/{sha256}` the photos placed on its pages. The last change
to a page wins. The free plan stores 1 GiB for everybody, so an account can upload up to 250 MB of PDFs and 100 MB in each; bigger ones
stay on the device, and the app says so. The rest of what the game master prepares (monsters, scene, battle map, index, notes
and images not sent yet) goes there too, one `documentos/dm-{campaign}-{id}` for each thing (`data/documento/MesaDm.kt`), so
the players can't read it; versions before 1.2 ignore those keys. The open tabs and panels stay on each device. The battle map and the copies of a monster in the scene, each with its own HP, are
hidden for now (`CON_MAPA_DE_BATALLA`, `CON_EJEMPLARES`), and what was there is kept. The code is in `data/documento/`. Android draws the pages with `PdfRenderer`, the web
with [pdf.js](https://mozilla.github.io/pdf.js/) (Apache 2.0).

### Campaigns

A campaign is `campanas/{code}`: name, icon, color, picture, mood (`ambiente`, optional) and the user who created it
(`master`). Its characters are
`campanas/{code}/personajes/{character code}` and its images `campanas/{code}/imagenes/{id}`. Only the account that
created the campaign can change it, delete it, send images or list its characters; anyone with the code can join it and
see its images.

A character knows its campaign by `Personaje.mesa`, which travels in the sheet. The game master's devices keep a synced
copy of each character: that is how they show and edit the sheet, with the same last-change-wins rule. Those copies never appear in the player view, and the game master
doesn't see the *Notas* tab (the notes are in the synced sheet, though: this is courtesy, not security).

Images are shrunk to fit in one document (about 690 KB). There are no push notifications: images arrive while the app is
open, or the next time it is opened. The code is in `data/campana/Campanas.kt`.

Whispers are `personajes/{character code}/susurros/{id}`, one document each (`data/campana/Susurros.kt`): text, item (an
`Objeto` as JSON) or picture, and when it was read (`leido`) and the item taken (`cogido`). One sent to several characters is
several unrelated documents. Only the owner of the sheet and the game master of the campaign it is in can read them, and only those of that
campaign: in another one they are not shown, and its game master can't open them. An item is taken in a transaction that writes
which device took it (`cogidoPor`), so it enters the equipment once. They are not in the synced sheet nor in exports, and versions before
them ignore them.

In v0.7 campaigns were *mesas* (`mesas/{code}`). The game master's device publishes its old tables as campaigns with
the same code the first time v0.8 runs, so players stay in them, but a v0.7 device doesn't receive images sent to a
campaign.

The mood is only painted over the sheet (`data/campana/Ambiente.kt`, `ui/campana/Ambientacion.kt`): it is never saved in
the character. The game master sees the sheets as usual.

Accounts and campaigns need the current [`firestore.rules`](firestore.rules): publish them **before** releasing v0.8, and again
before v1.0 (the mood is a new field) and before the version with the Crónica (`relatos`, `cronica/mapa`) and before the one with PDFs (`cuentas`) and before the one with whispers (`susurros`).
v0.7 devices keep working with them. With the Firebase CLI signed in (`npx firebase-tools login`), `npx firebase-tools deploy --only firestore:rules` publishes them.
To test the rules, download the Firestore emulator (`firebase
setup:emulators:firestore`), run it on port 8080 (with `-Duser.language=en`: in Spanish some denials come back as errors) and then:

```bash
node scripts/probar_reglas.mjs
```

### Setting up Firebase (once)

1. Create a project at [console.firebase.google.com](https://console.firebase.google.com). The free Spark plan is
   enough (Analytics isn't needed). Don't set up Cloud Storage: it needs the paid plan, and the app doesn't use it.
2. *Project Overview → Add app → Android*, package name `com.pauverblom.cronicasmarca`, with the SHA-1 of
   the release key (`apksigner verify --print-certs` shows it for any released APK). Skip the SDK steps (the project
   already has them).
3. *Security → Authentication → Get started → Sign-in method*: enable **Google**, and **Anonymous** while there are v0.7
   devices. Then download `google-services.json` from *Project settings → General → Your apps*: it has to be from after
   enabling Google.
4. *Databases & Storage → Firestore → Create database*: **Standard** edition, database ID **`(default)`** (the apps use
   the default database), any location (e.g. `europe-southwest1`, Madrid), **production mode**. Then on its *Rules*
   tab paste [`firestore.rules`](firestore.rules) and *Publish*.
5. Store the config as a repository secret (it is not committed):

   ```bash
   gh secret set GOOGLE_SERVICES_JSON -R pauverblom/cronicas-app < google-services.json
   ```

6. For the web version: *Project Overview → Add app → Web* (no Firebase Hosting), copy the `firebaseConfig = { ... }`
   it shows (later: *Project settings → General → Your apps*), and store it as the `FIREBASE_WEB_CONFIG` secret, either
   on GitHub (*Settings → Secrets and variables → Actions → New repository secret*) or from a file (the JSON or the
   JS snippet both work; `gh secret set` without `<` keeps only the first pasted line):

   ```bash
   gh secret set FIREBASE_WEB_CONFIG -R pauverblom/cronicas-app < firebase-web-config.txt
   ```

   Then add `pauverblom.github.io` under *Security → Authentication → Settings → Authorized domains*.

The release workflow writes the secret to `app/src/release/google-services.json`. Builds without it (debug builds,
pull requests, forks) compile normally, without accounts. To try them in a local debug build, also register the app
`com.pauverblom.cronicasmarca.debug` in Firebase, with the SHA-1 of your debug key, and put its `google-services.json`
in `app/src/debug/`.

## Project layout

```
app/src/main/java/io/github/pauverblom/cronicas/
├── CronicasApp.kt          Application: DB, repository and settings; seeds the spell catalog on first launch
├── MainActivity.kt
├── data/                   Room entities and DAOs, repository, settings (DataStore), export/import (Backup.kt)
│   ├── cronica/            Hex numbering, places and the stories of each campaign
│   ├── cuenta/             Google account and which characters belong to it
│   ├── sync/               Firebase sync of characters between devices
│   └── campana/            Campaigns: their characters, the images sent to them and whispers
├── rules/                  Rules engine: Hoja.kt computes the whole derived sheet; Reglas.kt has progression,
│   │                       saves, load, spell slots and coins
│   └── data/               Rulebook data: classes, species, alignments, item catalog
└── ui/
    ├── home/               Character gallery
    ├── wizard/             Creation wizard
    ├── cronica/            Map of the Marca and its stories
    ├── hoja/               Sheet tabs: Resumen, Personaje, Equipo, Magia, Notas
    ├── ajustes/            Theme, mode and account
    ├── cuenta/             Sign-in screen
    ├── foto/               Portrait picking, cropping and color extraction
    ├── common/             Shared components
    └── theme/              Color schemes and typography
```

`app/src/main/assets/conjuros.json` is generated from the rulebook PDF with `scripts/extract_spells.py`
(needs poppler's `pdftotext`):

```bash
python3 scripts/extract_spells.py LORE/Cronicasdelamarca.pdf app/src/main/assets/conjuros.json
```

`app/src/main/assets/monstruos.json` and the `monstruo_*.webp` drawings come from the bestiaries of the rulebook and the red
box, with `scripts/extract_monstruos.py` (needs pymupdf, Pillow and poppler's `pdfimages`):

```bash
python3 scripts/extract_monstruos.py LORE/Cronicasdelamarca.pdf LORE/caja_roja.pdf app/src/main/assets/monstruos.json app/src/main/assets/ilustraciones
```

The 43 creatures of Visirtán (supplement G5, not in the repo) come from `scripts/extract_visirtan.py`, which writes them to a file of
their own; they were then merged into `monstruos.json` in alphabetical order:

```bash
python3 scripts/extract_visirtan.py g5-visirtan.pdf monstruos_visirtan.json app/src/main/assets/ilustraciones
```

The class, species and equipment illustrations in `app/src/main/assets/ilustraciones/` come from the rulebook and from
the red box (*Aventuras en la Marca del Este*, `LORE/caja_roja.pdf`). Each catalog item gets its own picture, cut out of
the equipment plates along its own strokes. Anything the books don't draw shows a red **MISSING PICTURE** card
with the file name it expects (e.g. `objeto_estoque.webp`); drop a `.webp` with that name in the folder to fill it:

```bash
python3 scripts/extract_ilustraciones.py LORE/Cronicasdelamarca.pdf LORE/caja_roja.pdf app/src/main/assets/ilustraciones
```

The tiles of the Crónica map in `app/src/main/assets/mapa/` are made with `scripts/generar_mapa.py` from the original
world map (`PlanoHexagonos_25_88x60_221129.tif`, 10394 x 7087 px, not in the repo). What each hexagon holds
(`data/cronica/Leyenda.kt`) was read once from that image with the icon legend of the *Anexos del Mapamundi*; the
realms follow the red borders of the map, and `escudo_*.webp` are the coats of arms of the same PDF.

The map of Vermigor (`vn*.webp`) comes without a grid: `scripts/generar_vermigor.py` draws one, placed (and the map gently
stretched) so that every town and castle sits in the middle of its hexagon. Its hexagons are numbered from column 500 on
(`Mapa` in `data/cronica/Hex.kt`), so a stored position also says which map it is on and versions up to 1.1.0 skip them.

`web/` is the browser build of the same code (see [Web version](#web-version-iphone-desktop)).

Rules tests live in `app/src/test` (`./gradlew testDebugUnitTest`).

## Known issues

- The database uses `fallbackToDestructiveMigration()`. Changing an entity and bumping the version **wipes all data**.
  Write a real `Migration` before changing the schema (version 4 deliberately discarded the old companion-app data).
- Class ability descriptions are short summaries, not the rulebook text. Edit them on the sheet if you need more.

## Contributing

Work on a branch and open a pull request. Don't commit APKs, keystores or `local.properties`.
