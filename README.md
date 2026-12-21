# Mise — recipe app (Android)

Kotlin + Jetpack Compose. Everything runs on the phone: no account, no AI service, no server.
The only network use is loading recipe pages you ask it to import.

## Features
**Getting recipes in**
- **Links** — paste a URL or Share a page to Mise. Reads schema.org recipe data, then microdata, recipe-plugin
  markup (WP Recipe Maker, Tasty, Mediavine) and "Ingredients/Instructions" lists, then plain page text.
- **Videos** (YouTube, TikTok, Instagram) — follows the recipe link in the description, or reads the description itself.
- **Scan pages** with the camera (several pages per recipe) or pick photos/screenshots — on-device ML Kit text recognition.
- **Handwritten cards** — fills in what it can read and shows the card above the form so you can type the rest; the card photo stays with the recipe.
- **PDFs** — reads the text layer (PdfBox); scanned PDFs go through on-device OCR.
- **Recipe files** shared from Mise, and typing a recipe in from scratch.
- Every import lands on an editable **review screen**; ingredient lines with no amount are highlighted.

**Using recipes**
- Clean recipe view, ratings, notes (kept separate from the recipe text), your own photos, cover photo.
- **Sections** in ingredients and steps ("For the sauce", "Frosting"). Imports keep a page's step groups and turn
  "For the sauce:" lines into sections.
- **Cooking log**: each "I made this" is dated with its stars; add a note about how it went (Notes & log tab).
- **Linked recipes**: an ingredient or step that names another of your recipes ("1 batch pizza dough") links to it.
- **Servings scaling** and **US ⇄ metric** conversion, including oven temperatures.
- **Substitutions** for common ingredients (tap an ingredient).
- **Nutrition** from the recipe when it's published, or estimated from the ingredients with a built-in USDA-based food table.
- **Search** across titles, tags and ingredients; filters for favorites, quick recipes, tags and collections.
- **Collections**; share a collection as a file that family can open in Mise.
- Share a recipe as text, a printable **PDF**, or a recipe file (schema.org JSON-LD).

**Planning and cooking**
- **Shopping list** — add a recipe (scaled), merges duplicates across recipes, groups by aisle, check off, share.
- **Meal plan** — weekly view, breakfast/lunch/dinner or a note, build the shopping list from the week.
- **What can I make?** — list your pantry, see recipes you can make now or are up to 3 items short of; "use soon" items first.
- **Cook mode** — one step at a time in big type, screen stays on, ingredients for the current step, timers found in
  the step text, steps read aloud, hands-free voice commands ("next", "back", "repeat", "start timer").

**Kitchen tools** (scale button on Recipes): a kitchen timer, a unit and oven-temperature converter, and
cups ⇄ grams for common ingredients.

**Light or dark theme**, or follow the phone (Settings › Appearance).

**Backup** — save everything to a file (e.g. on Google Drive) and restore it on another phone. Android's device backup also covers Mise.

## Running it
1. Install [Android Studio](https://developer.android.com/studio). It includes the Android SDK and the Java runtime Gradle needs.
2. **File → Open** this folder. Let Gradle sync finish; accept any prompt to install SDK Platform 35.
3. Pick an emulator or a phone with USB debugging on, then press **Run**.

Unit tests: right-click `app/src/test` → **Run 'Tests in app'**.

## Getting it onto another phone
**Build → Build App Bundle(s) / APK(s) → Build APK(s)**, then send `app/build/outputs/apk/debug/app-debug.apk`.
The other phone needs to allow installing apps from that source.

## Updating phones
Phones update Mise themselves from the `updates` release of the private GitHub repo
(`wysockiisaac-art/mise`), wherever they're online. To publish a new build, run this from the project folder
(it needs the GitHub CLI, `gh`, signed in):

```powershell
.\publish-github-update.ps1
```

It builds the debug APK and replaces the release's APK and `version.json`. When Mise opens on a phone, it offers
the new version. You can also check from **Settings → App updates**. Android asks you to confirm each install,
and the recipes are kept. `-NoBuild` uploads the last build again.

- Each phone needs a GitHub token to read the private repo: on github.com, **Settings → Developer settings →
  Fine-grained tokens**, repository access **Only select repositories → mise**, permission **Contents: Read-only**.
  Paste it in **Settings → App updates**. It stays on the phone and is left out of device backups.
- Updates only install if they're signed with the same key. Debug builds use `%USERPROFILE%\.android\debug.keystore`,
  so publish from this PC (not CI) and back that file up.
- Every build gets a higher version number automatically (seconds since 2025), so Android never refuses a build as a downgrade.
- Only debug builds have the updater (`app/src/debug/`). Release builds don't.

## Layout
```
app/src/main/java/app/mise/
  data/       Room entities and DAOs, repositories, settings, backup and recipe files
  domain/     units, timers, shopping list rules, pantry matching, substitutions, nutrition
  importer/   link, page, text, scan and PDF importers
  ui/         Compose screens: library, add/review, edit, recipe, cook, plan, shopping, pantry, settings
```
