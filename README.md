# BornoKey — Bangla Phonetic & English Gboard-Style Keyboard

BornoKey is an Android Jetpack Compose Input Method (`InputMethodService`) and companion studio featuring:

- **Bangla Phonetic & Shorthand Engine**: Type natural English letters (`ki obsta`, `ki khbr`, `Ami vlo aci`) for instant Bangla conversion (`কী অবস্থা`, `কি খবর`, `আমি ভালো আছি।`).
- **Top-3 Predictive Text & Auto-Correct**: Frequency-weighted Prefix Trie, Damerau-Levenshtein typo correction, consonant-skeleton shorthand matching, and contextual bigrams for both Bangla and English.
- **Custom User Dictionary & Auto-Learning**: Room-backed custom shortcuts and automatic promotion of frequently typed multi-word phrases.
- **Gboard-Style UI & Themes**: Light, Dark, and AMOLED themes, number row, key preview popups, emoji & quick Bangla reactions, and a live in-app typing playground.

---

## Push Source to GitHub & Get the APK

### Option 1: Directly in AI Studio
- **Push to GitHub**: Open the AI Studio **Settings / Export** menu and select **Push to GitHub**.
- **Download APK / AAB**: Open the AI Studio **Settings / Export** menu and choose **Generate APK/AAB** (or **Export as ZIP** for the full source code).

### Option 2: Build APK from Source Locally
```bash
chmod +x build_apk.sh
./build_apk.sh
```

This runs the unit tests, restores `debug.keystore` from `debug.keystore.base64`, and outputs the installable APK to:
`app/build/outputs/apk/debug/app-debug.apk`
