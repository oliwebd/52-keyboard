# 52 Keyboard — Bangla Phonetic & English Gboard-Style Keyboard

52 Keyboard is an Android Jetpack Compose Input Method (`InputMethodService`) and companion studio featuring:

- **Bangla Phonetic & Shorthand Engine**: Type natural English letters (`ki obsta`, `ki khbr`, `Ami vlo aci`) for instant Bangla conversion (`কি অবস্থা`, `কি খবর`, `আমি ভালো আছি।`).
- **Bangla Spelling & Grammar Correction**: Real-time and full-text Bangla orthography fixes (বানান শুদ্ধি), pronoun-verb person agreement (`আমি যাই`, `তুমি আছো`, `আপনি আছেন`), case/bibhokti fixes (`আমার সাথে`, `আমার কাছে`), past-negative (`করিনি` vs `করেছি না`), and Roman-to-Bangla sentence proofreading.
- **Free Voice Typing (`bn-BD` & `en-US`)**: Built-in zero-cost speech-to-text with spoken Bangla punctuation (`দাঁড়ি` → `।`, `কমা` → `,`, `প্রশ্নবোধক` → `?`).
- **Top-3 Predictive Text & Auto-Correct**: Frequency-weighted Prefix Trie, SymSpell typo correction, consonant-skeleton shorthand matching, and contextual N-grams for both Bangla and English.
- **Gboard-Style UI & Clipboard**: Light, Dark, and AMOLED themes, clipboard history with pin/delete, custom user dictionary, and a live in-app typing playground.

---

## Prebuilt APK Included in Repo

Because `app/build/` is excluded by `.gitignore`, a fresh installable APK is tracked at:

- `apk/52Keyboard-debug.apk`

---

## Build APK from Source

```bash
chmod +x build_apk.sh
./build_apk.sh
```

This runs unit tests, restores `debug.keystore` from `debug.keystore.base64`, builds `app/build/outputs/apk/debug/app-debug.apk`, and updates `apk/52Keyboard-debug.apk`.
