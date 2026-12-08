# BornoKey — Bangla Phonetic & English Gboard-Style Keyboard

BornoKey is an Android Jetpack Compose Input Method (`InputMethodService`) and companion studio featuring:

- **Bangla Phonetic & Shorthand Engine**: Type natural English letters (`ki obsta`, `ki khbr`, `Ami vlo aci`) for instant Bangla conversion (`কী অবস্থা`, `কি খবর`, `আমি ভালো আছি।`).
- **Top-3 Predictive Text & Auto-Correct**: Frequency-weighted Prefix Trie, Damerau-Levenshtein typo correction, consonant-skeleton shorthand matching, and contextual bigrams for both Bangla and English.
- **Custom User Dictionary & Auto-Learning**: Room-backed custom shortcuts and automatic promotion of frequently typed multi-word phrases.
- **Gboard-Style UI & Themes**: Light, Dark, and AMOLED themes, number row, key preview popups, emoji & quick Bangla reactions, and a live in-app typing playground.

---

## Prebuilt APK Included in Repo

Because `app/build/` is excluded by `.gitignore`, a fresh installable APK is tracked at:

- `apk/BornoKey-debug.apk`

When you push this project to GitHub via AI Studio's **Settings → Push to GitHub**, `apk/BornoKey-debug.apk` is included directly in the repository so you can download and install it on your Android device without a PC.

---

## Build APK from Source

```bash
chmod +x build_apk.sh
./build_apk.sh
```

This runs unit tests, restores `debug.keystore` from `debug.keystore.base64`, builds `app/build/outputs/apk/debug/app-debug.apk`, and updates `apk/BornoKey-debug.apk`.
