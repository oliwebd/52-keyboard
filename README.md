# 52 Keyboard

**52 Keyboard** (`com.oliwebd.keyboard52.xqtmzp`) is an Android Gboard-style bilingual Input Method (`InputMethodService`) and companion studio built with Kotlin, Jetpack Compose, and Material 3. It combines fast **Bangla (Phonetic)** and **English (QWERTY)** typing with on-device Bangla Academy spelling and grammar correction, continuous voice typing with low-voice boost, clipboard history, and a learning custom dictionary.

---

## Features

### Bangla Phonetic & Shorthand Engine
- Converts natural Romanized Bangla (including Bangladeshi shorthand and spelling variants) into Bangla script in real time: e.g., `ki obsta` → `কি অবস্থা`, `ki khbr` → `কি খবর`, `Ami vlo aci` → `আমি ভালো আছি।`.
- Multi-candidate transliteration with context-aware disambiguation and natural Bangla–English code-switching.
- Top-3 suggestion strip with raw English fallback chip, frequency-weighted prefix matching, consonant-skeleton shorthand matching, and contextual N-grams.
- Double-space to insert dari (`।`) in Bangla mode (configurable), plus dedicated Bangla phonetic hints on keys.

### Bangla Academy Spelling & Grammar Engine
- On-device proofreading and correction engine (`BanglaGrammarEngine`) supporting Bangla script, Romanized Banglish, and mixed text across four categories:
  - **Spelling (বানান)**: 1,618 curated rules covering Bangla Academy standard orthography, chatting & messaging typos, academic/research/thesis writing, BCS/exam common errors, foreign `স্ট`/`ষ্ট` loanword fixes, and reph-doubling removal.
  - **Grammar (ব্যাকরণ)**: Pronoun–verb person agreement (`আমি যাই`, `তুমি আছো`, `আপনি আছেন`), past-tense and past-negative forms (`করিনি` vs `করেছি না`), case/bibhokti (`আমার সাথে`, `আমার কাছে`), bahulya (redundant plural) cleanup, sadhu–cholito consistency, compound words, and `কি`/`কী` usage.
  - **Punctuation (বিরামচিহ্ন)**: Sentence-ending punctuation fixes including automatic `।` vs `?` detection for interrogative sentences.
  - **Phonetic (ফোনেটিক)**: Full-sentence Roman-to-Bangla conversion and proofreading.
- Surfaces both **1-tap live fixes** in the suggestion bar and a full **Grammar Assistant Panel** inside the keyboard.

### Continuous Voice Typing (`bn-BD` & `en-US`)
- Uses Android's built-in `SpeechRecognizer` (no external API key required) with continuous listening until you tap stop.
- Live partial results, final text commit, language switching between Bangla and English, and spoken Bangla punctuation (`দাঁড়ি` → `।`, `কমা` → `,`, `প্রশ্নবোধক` → `?`).
- **Low Voice Boost** (`SoftVoiceAudioSource`, enabled by default): Adaptive PCM gain processing that amplifies soft/quiet speech without over-amplifying silence or clipping loud peaks.

### Predictive Text & English Engine
- Top-3 prefix completions, Damerau–Levenshtein / **SymSpell** typo recovery, and N-gram next-word prediction for both Bangla and English.
- Curated auto-fix dictionary covering common English chatting typos/shorthand (`abt`, `bcoz`, `sry`, `thnks`, `wlcm`, `tmw`, `tonite`, `b4`, `l8r`, `gdmrng`, `gdnyt`), keyboard transpositions (`recieve`, `becuase`, `freind`, `pepole`, `wich`, `thier`), and academic writing misspellings (`analyis`, `hypotheis`, `methodolgy`, `refernce`, `conculsion`, `litrature`, `questionaire`, `bibliografy`, `theoritical`, `concensus`, `heirarchy`, `independant`, `occurence`).
- Auto-correct is **off by default** for both languages so typed words are never aggressively overwritten while suggestions remain visible; toggleable independently in Settings.

### Custom Dictionary & Auto-Learning
- **Custom Shortcuts & Phrases**: Create, edit, search, categorize (`Bangla`, `Greeting`, `English`, `Work`), and delete quick-expansion shortcuts.
- **Auto-Learned Words & Phrases**:
  - Automatically saves frequently typed words and preferred phonetic word picks (`bn:<roman>` → chosen Bangla word) into Room's `personal_words` table.
  - Automatically promotes multi-word phrases into the custom dictionary after **2 observations** (triggered on **Enter** as well as sentence-ending punctuation `.` / `।` / `?` / `!`, so messaging apps with dedicated Send buttons still learn phrases).
  - The **Auto-learned** tab in Custom Dictionary displays a live count badge and lists both auto-learned words/phonetic choices and auto-learned phrases with search filtering, usage counts, and individual delete buttons.

### Clipboard History
- Built-in clipboard manager inside the keyboard toolbar with enable/disable toggle, pin/unpin, batch pin/delete, refresh, and one-tap paste that returns to the letters layer.

### Companion Studio App
- **Playground**: Live in-app typing area with guided 2-step system keyboard setup (Enable & Select) and sample shortcut chips to test instant conversion.
- **Dictionary**: Searchable custom phrases and unified **Auto-learned** manager.
- **Phonetic**: Built-in Bangla phonetic typing guide.
- **Settings**: Theme selector (**System**, **Light**, **Dark**, **AMOLED**), auto-correct toggles, Bangla spelling & grammar check toggle, number row, Bangla key hints, key popup, haptic & sound feedback, double-space dari, clipboard toggle, and Low Voice Boost toggle.

---

## Bundled Linguistic Data

All dictionaries, N-grams, and spelling rules are bundled offline in `app/src/main/resources/`:

| File | Active Entries | Purpose |
| :--- | ---: | :--- |
| `bangla_vocab.txt` | 5,941 | Bangla lexicon, frequencies, chatting & academic phonetic mappings |
| `english_vocab.txt` | 5,806 | English vocabulary including academic writing terms & frequency weights |
| `bangla_spelling_rules.txt` | 1,618 | Bangla Academy, chatting, academic, BCS & loanword correction rules |
| `bangla_ngrams.txt` | 532 | Bangla contextual chatting & academic next-word N-grams |
| `english_ngrams.txt` | 313 | English contextual next-word N-grams |

---

## Project Structure

```text
.
├── apk/
│   └── 52Keyboard-debug.apk          # Tracked prebuilt debug APK
├── app/
│   ├── build.gradle.kts              # Module build config (compileSdk/targetSdk 36, minSdk 24)
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml
│       │   ├── java/com/example/
│       │   │   ├── BornoKeyApplication.kt
│       │   │   ├── MainActivity.kt
│       │   │   ├── data/
│       │   │   │   ├── clipboard/    # ClipboardHistoryRepository
│       │   │   │   ├── db/           # Room database, DAOs & entities (clips, phrases, personal words)
│       │   │   │   ├── prefs/        # DataStore KeyboardPreferencesRepository
│       │   │   │   └── repository/   # PersonalDictionaryRepository, PhraseRepository
│       │   │   ├── engine/           # Bangla/English phonetic, grammar, SymSpell & context engines
│       │   │   ├── ime/              # InputMethodService, Compose keyboard UI, Grammar panel, Voice
│       │   │   └── ui/
│       │   │       ├── BornoViewModel.kt
│       │   │       ├── screens/      # Playground, Dictionary, PhoneticGuide, Settings
│       │   │       └── theme/        # Material 3 color schemes, typography & theme
│       │   ├── res/                  # Strings, launcher icons, XML IME descriptor & backup rules
│       │   └── resources/            # Offline vocab, N-gram & Bangla spelling rule files
│       └── test/java/com/example/    # Unit & benchmark test suites
├── gradle/libs.versions.toml         # Version catalog
├── build_apk.sh                      # Runs tests, builds debug APK & updates apk/52Keyboard-debug.apk
├── metadata.json                     # Platform metadata
└── settings.gradle.kts               # rootProject.name = "52 Keyboard"
```

---

## Tech Stack

- **Language & Build**: Kotlin `2.4.21`, AGP `9.1.1`, KSP `2.3.14`, Gradle Kotlin DSL
- **SDK Targets**: `minSdk 24` (Android 7.0), `compileSdk 36`, `targetSdk 36`, Java 11 bytecode
- **UI**: Jetpack Compose (BOM `2024.09.00`), Material 3, Material Icons Extended, Navigation Compose `2.8.9`, Activity Compose `1.10.1`
- **Persistence**: Room `2.7.0` (custom phrases, phrase observations, personal dictionary words, clipboard clips) & DataStore Preferences `1.1.7`
- **Concurrency & Lifecycle**: Kotlin Coroutines `1.10.2`, Lifecycle ViewModel & Runtime Compose `2.8.7`
- **Testing**: JUnit `4.13.2`, Robolectric `4.16.1`, Kotlinx Coroutines Test `1.10.2`, Compose UI Test

---

## Permissions

Declared in `app/src/main/AndroidManifest.xml`:

- `android.permission.VIBRATE` — Optional haptic feedback on keypress.
- `android.permission.RECORD_AUDIO` — Requested at runtime for Bangla & English voice typing.
- `android.permission.INTERNET` — Used by the platform `SpeechRecognizer` service when online recognition is selected.
- `android.permission.BIND_INPUT_METHOD` — System permission securing `BornoInputMethodService`.
- `<queries>` for `android.speech.RecognitionService` — Discovers installed speech recognition engines on Android 11+.

---

## Prebuilt APK & Installation

Because `app/build/` is excluded by `.gitignore`, a ready-to-install debug APK is tracked at:

```text
apk/52Keyboard-debug.apk
```

After installing the APK on an Android device:
1. Open **52 Keyboard**.
2. Tap **Open Settings** (Step 1) and enable **52 Keyboard** in *Manage Keyboards*.
3. Tap **Switch Keyboard** (Step 2) and select **52 Keyboard**.
4. Test typing in the **Playground** tab or any app.

---

## Build & Test from Source

### Build APK (runs unit tests automatically)
```bash
chmod +x build_apk.sh
./build_apk.sh
```

`build_apk.sh` performs the following steps:
1. Restores `debug.keystore` from `debug.keystore.base64` (or generates a fallback debug keystore if missing).
2. Runs the engine unit and benchmark test suites (`BanglaEngineTest`, `EnglishEngineTest`, `BanglaPhoneticBenchmarkTest`).
3. Builds `app/build/outputs/apk/debug/app-debug.apk` via `./gradlew assembleDebug`.
4. Copies the APK to `apk/52Keyboard-debug.apk`.

### Run Unit & Benchmark Tests Directly
```bash
./gradlew :app:testDebugUnitTest \
  --tests com.example.BanglaEngineTest \
  --tests com.example.EnglishEngineTest \
  --tests com.example.BanglaPhoneticBenchmarkTest
```

### Test Suites Included
- **`BanglaEngineTest`**: Phonetic transliteration, shorthand auto-correct, prefix predictions, custom phrases & auto-learning, clipboard history, voice typing & soft-voice PCM boost, and Bangla Academy spelling/grammar/punctuation rules.
- **`BanglaPhoneticBenchmarkTest`**: Multi-candidate ranking, 500 common Bangla words, 500 Bangladeshi phonetic variations, 200 Roman misspellings, 200 conversational phrases, 100 ambiguous context cases, 100 mixed Bangla–English sentences, personal learning, and latency/memory benchmarks.
- **`EnglishEngineTest`**: 115 SymSpell misspellings, 105 incomplete word completions, 105 next-word predictions, sentence-level context boundaries, non-aggressive auto-correct checks, personal dictionary learning, and performance benchmarks.
