package com.example.engine

/**
 * Category of phonetic Bangla text correction.
 */
enum class BanglaCorrectionKind(val badgeBn: String, val badgeEn: String) {
    PHONETIC_CONVERSION("ফোনেটিক", "Phonetic"),
    SPELLING("বানান", "Spelling"),
    GRAMMAR("ব্যাকরণ", "Grammar"),
    PUNCTUATION("বিরামচিহ্ন", "Punctuation"),
}

/**
 * Single spelling, grammar, punctuation, or phonetic fix detected inside text.
 */
data class BanglaTextCorrection(
    val original: String,
    val replacement: String,
    val kind: BanglaCorrectionKind,
    val reason: String,
)

/**
 * Full proofreading analysis of user text (Bangla script, Banglish Roman, or mixed).
 */
data class BanglaProofreadResult(
    val originalText: String,
    val correctedText: String,
    val corrections: List<BanglaTextCorrection>,
    val hasChanges: Boolean,
)

/**
 * Lightweight live fix suggestion for the trailing 1-3 words before cursor in IME.
 */
data class BanglaLiveFix(
    val replaceCharCount: Int,
    val originalSnippet: String,
    val replacement: String,
    val kind: BanglaCorrectionKind,
    val reason: String,
)

/**
 * On-device Bangla Spelling, Grammar, and Phonetic Text Correction Engine for 52 Keyboard.
 *
 * Capabilities:
 * 1. Mixed Phonetic Roman -> Bangla conversion + proofreading.
 * 2. Standard Bangla orthography (বানান) & Unicode normalization fixes.
 * 3. Pronoun-verb person/honorific agreement (আমি যাই, তুমি আছো, আপনি আছেন, তুই করিস, সে করে, তিনি করেন).
 * 4. Pronoun case / bibhokti corrections (আমি কাছে -> আমার কাছে, তুমি সাথে -> তোমার সাথে).
 * 5. Past-negative grammar (করেছি না -> করিনি, হয়েছে না -> হয়নি, গেছি না -> যাইনি).
 * 6. Context-driven homophone & adverbial spelling fixes (ভাল আছি -> ভালো আছি, একটু পড়ে -> একটু পরে).
 * 7. Interrogative sentence punctuation (কেমন আছো। -> কেমন আছো?).
 */
object BanglaGrammarEngine {

    private enum class PersonSubject {
        FIRST,          // আমি, আমরা
        SECOND_FAM,     // তুমি, তোমরা
        SECOND_HON,     // আপনি, আপনারা
        SECOND_INT,     // তুই, তোরা
        THIRD_ORD,      // সে, তারা, ও, ওরা, এ, এরা
        THIRD_HON,      // তিনি, ওনি, উনি, স্যার, ম্যাম
    }

    private data class VerbConjugationRow(
        val first: String,
        val secondFam: String,
        val secondHon: String,
        val secondInt: String,
        val thirdOrd: String,
        val thirdHon: String,
    )

    // Curated verb agreement matrix: any form in a row maps to the person-appropriate form.
    private val verbMatrix: List<VerbConjugationRow> = listOf(
        // Copula / existential ("be" / "stay")
        VerbConjugationRow("আছি", "আছো", "আছেন", "আছিস", "আছে", "আছেন"),
        // Present continuous
        VerbConjugationRow("করছি", "করছো", "করছেন", "করছিস", "করছে", "করছেন"),
        VerbConjugationRow("যাচ্ছি", "যাচ্ছো", "যাচ্ছেন", "যাচ্ছিস", "যাচ্ছে", "যাচ্ছেন"),
        VerbConjugationRow("আসছি", "আসছো", "আসছেন", "আসছিস", "আসছে", "আসছেন"),
        VerbConjugationRow("খাচ্ছি", "খাচ্ছো", "খাচ্ছেন", "খাচ্ছিস", "খাচ্ছে", "খাচ্ছেন"),
        VerbConjugationRow("বলছি", "বলছো", "বলছেন", "বলছিস", "বলছে", "বলছেন"),
        VerbConjugationRow("দেখছি", "দেখছো", "দেখছেন", "দেখছিস", "দেখছে", "দেখছেন"),
        VerbConjugationRow("পড়ছি", "পড়ছো", "পড়ছেন", "পড়ছিস", "পড়ছে", "পড়ছেন"),
        VerbConjugationRow("লিখছি", "লিখছো", "লিখছেন", "লিখছিস", "লিখছে", "লিখছেন"),
        VerbConjugationRow("বুঝছি", "বুঝছো", "বুঝছেন", "বুঝছিস", "বুঝছে", "বুঝছেন"),
        VerbConjugationRow("ভাবছি", "ভাবছো", "ভাবছেন", "ভাবছিস", "ভাবছে", "ভাবছেন"),
        VerbConjugationRow("থাকছি", "থাকছো", "থাকছেন", "থাকছিস", "থাকছে", "থাকছেন"),
        VerbConjugationRow("শুনছি", "শুনছো", "শুনছেন", "শুনছিস", "শুনছে", "শুনছেন"),
        VerbConjugationRow("খুঁজছি", "খুঁজছো", "খুঁজছেন", "খুঁজছিস", "খুঁজছে", "খুঁজছেন"),
        VerbConjugationRow("জানছি", "জানছো", "জানছেন", "জানছিস", "জানছে", "জানছেন"),
        VerbConjugationRow("শিখছি", "শিখছো", "শিখছেন", "শিখছিস", "শিখছে", "শিখছেন"),
        VerbConjugationRow("পাঠাচ্ছি", "পাঠাচ্ছো", "পাঠাচ্ছেন", "পাঠাচ্ছিস", "পাঠাচ্ছে", "পাঠাচ্ছেন"),
        VerbConjugationRow("বানাচ্ছি", "বানাচ্ছো", "বানাচ্ছেন", "বানাচ্ছিস", "বানাচ্ছে", "বানাচ্ছেন"),
        VerbConjugationRow("চাচ্ছি", "চাচ্ছো", "চাচ্ছেন", "চাচ্ছিস", "চাচ্ছে", "চাচ্ছেন"),
        VerbConjugationRow("দিচ্ছি", "দিচ্ছো", "দিচ্ছেন", "দিচ্ছিস", "দিচ্ছে", "দিচ্ছেন"),
        VerbConjugationRow("নিচ্ছি", "নিচ্ছো", "নিচ্ছেন", "নিচ্ছিস", "নিচ্ছে", "নিচ্ছেন"),
        VerbConjugationRow("বসছি", "বসছো", "বসছেন", "বসছিস", "বসছে", "বসছেন"),
        VerbConjugationRow("ঘুমাচ্ছি", "ঘুমাচ্ছো", "ঘুমাচ্ছেন", "ঘুমাচ্ছিস", "ঘুমাচ্ছে", "ঘুমাচ্ছেন"),
        VerbConjugationRow("হাঁটছি", "হাঁটছো", "হাঁটছেন", "হাঁটছিস", "হাঁটছে", "হাঁটছেন"),
        VerbConjugationRow("চলছি", "চলছো", "চলছেন", "চলছিস", "চলছে", "চলছেন"),
        VerbConjugationRow("খেলছি", "খেলছো", "খেলছেন", "খেলছিস", "খেলছে", "খেলছেন"),
        // Simple present
        VerbConjugationRow("করি", "করো", "করেন", "করিস", "করে", "করেন"),
        VerbConjugationRow("যাই", "যাও", "যান", "যাস", "যায়", "যান"),
        VerbConjugationRow("আসি", "আসো", "আসেন", "আসিস", "আসে", "আসেন"),
        VerbConjugationRow("খাই", "খাও", "খান", "খাস", "খায়", "খান"),
        VerbConjugationRow("বলি", "বলো", "বলেন", "বলিস", "বলে", "বলেন"),
        VerbConjugationRow("পারি", "পারো", "পারেন", "পারিস", "পারে", "পারেন"),
        VerbConjugationRow("দেখি", "দেখো", "দেখেন", "দেখিস", "দেখে", "দেখেন"),
        VerbConjugationRow("জানি", "জানো", "জানেন", "জানিস", "জানে", "জানেন"),
        VerbConjugationRow("চাই", "চাও", "চান", "চাস", "চায়", "চান"),
        VerbConjugationRow("হই", "হও", "হন", "হস", "হয়", "হন"),
        VerbConjugationRow("দিই", "দাও", "দেন", "দিস", "দেয়", "দেন"),
        VerbConjugationRow("নিই", "নাও", "নেন", "নিস", "নেয়", "নেন"),
        VerbConjugationRow("থাকি", "থাকো", "থাকেন", "থাকিস", "থাকে", "থাকেন"),
        VerbConjugationRow("পড়ি", "পড়ো", "পড়েন", "পড়িস", "পড়ে", "পড়েন"),
        VerbConjugationRow("লিখি", "লিখো", "লিখেন", "লিখিস", "লিখে", "লিখেন"),
        VerbConjugationRow("ভালোবাসি", "ভালোবাসো", "ভালোবাসেন", "ভালোবাসিস", "ভালোবাসে", "ভালোবাসেন"),
        VerbConjugationRow("শুনি", "শোনো", "শোনেন", "শুনিস", "শোনে", "শোনেন"),
        VerbConjugationRow("শিখি", "শেখো", "শেখেন", "শিখিস", "শেখে", "শেখেন"),
        VerbConjugationRow("বুঝি", "বোঝো", "বোঝেন", "বুঝিস", "বোঝে", "বোঝেন"),
        VerbConjugationRow("খুঁজি", "খোঁজো", "খোঁজেন", "খুঁজিস", "খোঁজে", "খোঁজেন"),
        VerbConjugationRow("রাখি", "রাখো", "রাখেন", "রাখিস", "রাখে", "রাখেন"),
        VerbConjugationRow("আনি", "আনো", "আনেন", "আনিস", "আনে", "আনেন"),
        VerbConjugationRow("বসি", "বসো", "বসেন", "বসিস", "বসে", "বসেন"),
        VerbConjugationRow("উঠি", "ওঠো", "ওঠেন", "উঠিস", "ওঠে", "ওঠেন"),
        VerbConjugationRow("পাঠাই", "পাঠাও", "পাঠান", "পাঠাস", "পাঠায়", "পাঠান"),
        VerbConjugationRow("বানাই", "বানাও", "বানান", "বানাস", "বানায়", "বানান"),
        VerbConjugationRow("ঘুমাই", "ঘুমাও", "ঘুমান", "ঘুমাস", "ঘুমায়", "ঘুমান"),
        VerbConjugationRow("হাঁটি", "হাঁটো", "হাঁটেন", "হাঁটিস", "হাঁটে", "হাঁটেন"),
        VerbConjugationRow("খেলি", "খেলো", "খেলেন", "খেলিস", "খেলে", "খেলেন"),
        VerbConjugationRow("হাসি", "হাসো", "হাসেন", "হাসিস", "হাসে", "হাসেন"),
        VerbConjugationRow("পাই", "পাও", "পান", "পাস", "পায়", "পান"),
        // Future tense
        VerbConjugationRow("করবো", "করবা", "করবেন", "করবি", "করবে", "করবেন"),
        VerbConjugationRow("যাবো", "যাবা", "যাবেন", "যাবি", "যাবে", "যাবেন"),
        VerbConjugationRow("আসবো", "আসবা", "আসবেন", "আসবি", "আসবে", "আসবেন"),
        VerbConjugationRow("খাবো", "খাবা", "খাবেন", "খাবি", "খাবে", "খাবেন"),
        VerbConjugationRow("বলবো", "বলবা", "বলবেন", "বলবি", "বলবে", "বলবেন"),
        VerbConjugationRow("দেখবো", "দেখবা", "দেখবেন", "দেখবি", "দেখবে", "দেখবেন"),
        VerbConjugationRow("পারবো", "পারবা", "পারবেন", "পারবি", "পারবে", "পারবেন"),
        VerbConjugationRow("দিবো", "দিবা", "দিবেন", "দিবি", "দিবে", "দিবেন"),
        VerbConjugationRow("নিবো", "নিবা", "নিবেন", "নিবি", "নিবে", "নিবেন"),
        VerbConjugationRow("থাকবো", "থাকবা", "থাকবেন", "থাকবি", "থাকবে", "থাকবেন"),
        VerbConjugationRow("শুনবো", "শুনবা", "শুনবেন", "শুনবি", "শুনবে", "শুনবেন"),
        VerbConjugationRow("পড়বো", "পড়বা", "পড়বেন", "পড়বি", "পড়বে", "পড়বেন"),
        VerbConjugationRow("লিখবো", "লিখবা", "লিখবেন", "লিখবি", "লিখবে", "লিখবেন"),
        VerbConjugationRow("পাবো", "পাবা", "পাবেন", "পাবি", "পাবে", "পাবেন"),
        VerbConjugationRow("হবো", "হবা", "হবেন", "হবি", "হবে", "হবেন"),
        VerbConjugationRow("পাঠাবো", "পাঠাবা", "পাঠাবেন", "পাঠাবি", "পাঠাবে", "পাঠাবেন"),
        VerbConjugationRow("রাখবো", "রাখবা", "রাখবেন", "রাখবি", "রাখবে", "রাখবেন"),
        VerbConjugationRow("জানবো", "জানবা", "জানবেন", "জানবি", "জানবে", "জানবেন"),
        // Present perfect
        VerbConjugationRow("করেছি", "করেছো", "করেছেন", "করেছিস", "করেছে", "করেছেন"),
        VerbConjugationRow("গিয়েছি", "গিয়েছো", "গিয়েছেন", "গিয়েছিস", "গিয়েছে", "গিয়েছেন"),
        VerbConjugationRow("এসেছি", "এসেছো", "এসেছেন", "এসেছিস", "এসেছে", "এসেছেন"),
        VerbConjugationRow("খেয়েছি", "খেয়েছো", "খেয়েছেন", "খেয়েছিস", "খেয়েছে", "খেয়েছেন"),
        VerbConjugationRow("বলেছি", "বলেছো", "বলেছেন", "বলেছিস", "বলেছে", "বলেছেন"),
        VerbConjugationRow("দেখেছি", "দেখেছো", "দেখেছেন", "দেখেছিস", "দেখেছে", "দেখেছেন"),
        VerbConjugationRow("বুঝেছি", "বুঝেছো", "বুঝেছেন", "বুঝেছিস", "বুঝেছে", "বুঝেছেন"),
        VerbConjugationRow("পেয়েছি", "পেয়েছো", "পেয়েছেন", "পেয়েছিস", "পেয়েছে", "পেয়েছেন"),
        VerbConjugationRow("হয়েছি", "হয়েছো", "হয়েছেন", "হয়েছিস", "হয়েছে", "হয়েছেন"),
        VerbConjugationRow("পেরেছি", "পেরেছো", "পেরেছেন", "পেরেছিস", "পেরেছে", "পেরেছেন"),
        VerbConjugationRow("জেনেছি", "জেনেছো", "জেনেছেন", "জেনেছিস", "জেনেছে", "জেনেছেন"),
        VerbConjugationRow("শুনেছি", "শুনেছো", "শুনেছেন", "শুনেছিস", "শুনেছে", "শুনেছেন"),
        VerbConjugationRow("পড়েছি", "পড়েছো", "পড়েছেন", "পড়েছিস", "পড়েছে", "পড়েছেন"),
        VerbConjugationRow("লিখেছি", "লিখেছো", "লিখেছেন", "লিখেছিস", "লিখেছে", "লিখেছেন"),
        VerbConjugationRow("রেখেছি", "রেখেছো", "রেখেছেন", "রেখেছিস", "রেখেছে", "রেখেছেন"),
        VerbConjugationRow("পাঠিয়েছি", "পাঠিয়েছো", "পাঠিয়েছেন", "পাঠিয়েছিস", "পাঠিয়েছে", "পাঠিয়েছেন"),
        VerbConjugationRow("নিয়েছি", "নিয়েছো", "নিয়েছেন", "নিয়েছিস", "নিয়েছে", "নিয়েছেন"),
        VerbConjugationRow("দিয়েছি", "দিয়েছো", "দিয়েছেন", "দিয়েছিস", "দিয়েছে", "দিয়েছেন"),
        VerbConjugationRow("বসেছি", "বসেছো", "বসেছেন", "বসেছিস", "বসেছে", "বসেছেন"),
        VerbConjugationRow("ঘুমিয়েছি", "ঘুমিয়েছো", "ঘুমিয়েছেন", "ঘুমিয়েছিস", "ঘুমিয়েছে", "ঘুমিয়েছেন"),
        VerbConjugationRow("ভেবেছি", "ভেবেছো", "ভেবেছেন", "ভেবেছিস", "ভেবেছে", "ভেবেছেন"),
        VerbConjugationRow("চেয়েছি", "চেয়েছো", "চেয়েছেন", "চেয়েছিস", "চেয়েছে", "চেয়েছেন"),
        VerbConjugationRow("কিনেছি", "কিনেছো", "কিনেছেন", "কিনেছিস", "কিনেছে", "কিনেছেন"),
        // Simple past
        VerbConjugationRow("করলাম", "করলে", "করলেন", "করলি", "করলো", "করলেন"),
        VerbConjugationRow("গেলাম", "গেলে", "গেলেন", "গেলি", "গেলো", "গেলেন"),
        VerbConjugationRow("এলাম", "এলে", "এলেন", "এলি", "এলো", "এলেন"),
        VerbConjugationRow("খেলাম", "খেলে", "খেলেন", "খেলি", "খেলো", "খেলেন"),
        VerbConjugationRow("বললাম", "বললে", "বললেন", "বললি", "বললো", "বললেন"),
        VerbConjugationRow("দেখলাম", "দেখলে", "দেখলেন", "দেখলি", "দেখলো", "দেখলেন"),
        VerbConjugationRow("শুনলাম", "শুনলে", "শুনলেন", "শুনলি", "শুনলো", "শুনলেন"),
        VerbConjugationRow("পেলাম", "পেলে", "পেলেন", "পেলি", "পেলো", "পেলেন"),
        VerbConjugationRow("দিলাম", "দিলে", "দিলেন", "দিলি", "দিলো", "দিলেন"),
        VerbConjugationRow("নিলাম", "নিলে", "নিলেন", "নিলি", "নিলো", "নিলেন"),
        VerbConjugationRow("হলাম", "হলে", "হলেন", "হলি", "হলো", "হলেন"),
        VerbConjugationRow("থাকলাম", "থাকলে", "থাকলেন", "থাকলি", "থাকলো", "থাকলেন"),
        VerbConjugationRow("পড়লাম", "পড়লে", "পড়লেন", "পড়লি", "পড়লো", "পড়লেন"),
        VerbConjugationRow("লিখলাম", "লিখলে", "লিখলেন", "লিখলি", "লিখলো", "লিখলেন"),
        VerbConjugationRow("বসলাম", "বসলে", "বসলেন", "বসলি", "বসলো", "বসলেন"),
        VerbConjugationRow("রাখলাম", "রাখলে", "রাখলেন", "রাখলি", "রাখলো", "রাখলেন"),
        // Past continuous
        VerbConjugationRow("ছিলাম", "ছিলে", "ছিলেন", "ছিলি", "ছিল", "ছিলেন"),
        VerbConjugationRow("করছিলাম", "করছিলে", "করছিলেন", "করছিলি", "করছিল", "করছিলেন"),
        VerbConjugationRow("যাচ্ছিলাম", "যাচ্ছিলে", "যাচ্ছিলেন", "যাচ্ছিলি", "যাচ্ছিল", "যাচ্ছিলেন"),
        VerbConjugationRow("আসছিলাম", "আসছিলে", "আসছিলেন", "আসছিলি", "আসছিল", "আসছিলেন"),
        VerbConjugationRow("বলছিলাম", "বলছিলে", "বলছিলেন", "বলছিলি", "বলছিল", "বলছিলেন"),
        VerbConjugationRow("দেখছিলাম", "দেখছিলে", "দেখছিলেন", "দেখছিলি", "দেখছিল", "দেখছিলেন"),
        VerbConjugationRow("ভাবছিলাম", "ভাবছিলে", "ভাবছিলেন", "ভাবছিলি", "ভাবছিল", "ভাবছিলেন"),
        VerbConjugationRow("পড়ছিলাম", "পড়ছিলে", "পড়ছিলেন", "পড়ছিলি", "পড়ছিল", "পড়ছিলেন"),
        VerbConjugationRow("খুঁজছিলাম", "খুঁজছিলে", "খুঁজছিলেন", "খুঁজছিলি", "খুঁজছিল", "খুঁজছিলেন"),
    )

    // Acceptable standard literary/colloquial 3rd-person past spellings (e.g. "করল" alongside "করলো")
    private val thirdPersonPastVariantPairs: Map<String, String> = mapOf(
        "করল" to "করলো",
        "গেল" to "গেলো",
        "এল" to "এলো",
        "খেল" to "খেলো",
        "বলল" to "বললো",
        "দেখল" to "দেখলো",
        "শুনল" to "শুনলো",
        "পেল" to "পেলো",
        "দিল" to "দিলো",
        "নিল" to "নিলো",
        "হল" to "হলো",
        "থাকল" to "থাকলো",
        "পড়ল" to "পড়লো",
        "লিখল" to "লিখলো",
        "বসল" to "বসলো",
        "রাখল" to "রাখলো",
        "ছিলো" to "ছিল",
        "করছিলো" to "করছিল",
        "যাচ্ছিলো" to "যাচ্ছিল",
        "আসছিলো" to "আসছিল",
        "বলছিলো" to "বলছিল",
        "দেখছিলো" to "দেখছিল",
        "ভাবছিলো" to "ভাবছিল",
        "পড়ছিলো" to "পড়ছিল",
        "খুঁজছিলো" to "খুঁজছিল",
    )

    private val verbFormLookup: Map<String, Pair<VerbConjugationRow, PersonSubject>> by lazy {
        val map = HashMap<String, Pair<VerbConjugationRow, PersonSubject>>(verbMatrix.size * 7)
        for (row in verbMatrix) {
            map[row.first] = row to PersonSubject.FIRST
            map[row.secondFam] = row to PersonSubject.SECOND_FAM
            map[row.secondHon] = row to PersonSubject.SECOND_HON
            map[row.secondInt] = row to PersonSubject.SECOND_INT
            map[row.thirdOrd] = row to PersonSubject.THIRD_ORD
            map[row.thirdHon] = row to PersonSubject.THIRD_HON
        }
        for ((alt, canonicalThird) in thirdPersonPastVariantPairs) {
            verbMatrix.firstOrNull { it.thirdOrd == canonicalThird }?.let { row ->
                map[alt] = row to PersonSubject.THIRD_ORD
            }
        }
        map
    }

    // Subject triggers
    private val subjectByWord: Map<String, PersonSubject> = mapOf(
        "আমি" to PersonSubject.FIRST,
        "আমরা" to PersonSubject.FIRST,
        "তুমি" to PersonSubject.SECOND_FAM,
        "তোমরা" to PersonSubject.SECOND_FAM,
        "আপনি" to PersonSubject.SECOND_HON,
        "আপনারা" to PersonSubject.SECOND_HON,
        "তুই" to PersonSubject.SECOND_INT,
        "তোরা" to PersonSubject.SECOND_INT,
        "সে" to PersonSubject.THIRD_ORD,
        "তারা" to PersonSubject.THIRD_ORD,
        "ওরা" to PersonSubject.THIRD_ORD,
        "এরা" to PersonSubject.THIRD_ORD,
        "তিনি" to PersonSubject.THIRD_HON,
        "উনি" to PersonSubject.THIRD_HON,
        "ওনি" to PersonSubject.THIRD_HON,
        "স্যার" to PersonSubject.THIRD_HON,
        "ম্যাম" to PersonSubject.THIRD_HON,
    )

    // Standard Bangla spelling corrections merged with external bangla_spelling_rules.txt
    private val inlineSpellingCorrections: Map<String, String> = mapOf(
        "ভালু" to "ভালো",
        "ভালই" to "ভালোই",
        "ভালবাসা" to "ভালোবাসা",
        "ভালবাসি" to "ভালোবাসি",
        "ভালবাসো" to "ভালোবাসো",
        "ভালবেসে" to "ভালোবেসে",
        "কেমুন" to "কেমন",
        "কেমনে" to "কেমনে",
        "অবস্তা" to "অবস্থা",
        "অবস্থাা" to "অবস্থা",
        "খব্র" to "খবর",
        "মানুশ" to "মানুষ",
        "সটিক" to "সঠিক",
        "জন্ন" to "জন্য",
        "ধন্নবাদ" to "ধন্যবাদ",
        "দন্যবাদ" to "ধন্যবাদ",
        "ধন্যবাধ" to "ধন্যবাদ",
        "অবশ্যি" to "অবশ্যই",
        "অবশই" to "অবশ্যই",
        "অবসই" to "অবশ্যই",
        "অবশ্যেই" to "অবশ্যই",
        "পরিস্কার" to "পরিষ্কার",
        "পুরষ্কার" to "পুরস্কার",
        "আবিস্কার" to "আবিষ্কার",
        "নমষ্কার" to "নমস্কার",
        "বহিষ্কার" to "বহিষ্কার",
        "ব্রিস্টি" to "বৃষ্টি",
        "ব্রিষ্টি" to "বৃষ্টি",
        "দ্রিস্টি" to "দৃষ্টি",
        "দ্রিষ্টি" to "দৃষ্টি",
        "কস্ট" to "কষ্ট",
        "চেস্টা" to "চেষ্টা",
        "মিস্টি" to "মিষ্টি",
        "স্পস্ট" to "স্পষ্ট",
        "নস্ট" to "নষ্ট",
        "আশচর্য" to "আশ্চর্য",
        "আশ্চর্জ" to "আশ্চর্য",
        "সরকারী" to "সরকারি",
        "দরকারী" to "দরকারি",
        "জরুরী" to "জরুরি",
        "ইংরেজী" to "ইংরেজি",
        "বাঙ্গালী" to "বাঙালি",
        "বাঙ্গালি" to "বাঙালি",
        "বাঙালী" to "বাঙালি",
        "বাংলাদেশী" to "বাংলাদেশি",
        "শহীদ" to "শহিদ",
        "উচীত" to "উচিত",
        "অদ্ভূদ" to "অদ্ভুত",
        "অদ্ভুদ" to "অদ্ভুত",
        "অদ্ভূত" to "অদ্ভুত",
        "প্রতিযোগীতা" to "প্রতিযোগিতা",
        "সহযোগীতা" to "সহযোগিতা",
        "হঠাত" to "হঠাৎ",
        "অর্থাত" to "অর্থাৎ",
        "ভবিষ্যত" to "ভবিষ্যৎ",
        "বিদ্যুত" to "বিদ্যুৎ",
        "সাক্ষাত" to "সাক্ষাৎ",
        "পড়াশুনা" to "পড়াশোনা",
        "পড়াশুনো" to "পড়াশোনা",
        "আস্সালামু" to "আসসালামু",
        "আলাইখুম" to "আলাইকুম",
        "অলাইকুম" to "আলাইকুম",
        "ইনশাল্লাহ" to "ইনশাআল্লাহ",
        "আলহামদুলিল্লা" to "আলহামদুলিল্লাহ",
        "মাশাল্লাহ" to "মাশাআল্লাহ",
        "মাসাআল্লাহ" to "মাশাআল্লাহ",
        "জিনীস" to "জিনিস",
        "মুহুর্ত" to "মুহূর্ত",
        "মূহুর্ত" to "মুহূর্ত",
        "ভূল" to "ভুল",
        "স্কূল" to "স্কুল",
        "হয়েচে" to "হয়েছে",
        "হয়েসে" to "হয়েছে",
        "হইসে" to "হয়েছে",
        "করেচে" to "করেছে",
        "করেসে" to "করেছে",
        "গেসে" to "গেছে",
        "গেচে" to "গেছে",
        "এসেচে" to "এসেছে",
        "এসেসে" to "এসেছে",
        "যাচ্চি" to "যাচ্ছি",
        "জাস্সি" to "যাচ্ছি",
        "আস্সি" to "আসছি",
        "করতেসি" to "করছি",
        "বলতেসি" to "বলছি",
        "শুনতেসি" to "শুনছি",
        "পারতেসি" to "পারছি",
        "খুজছি" to "খুঁজছি",
        "খুজতেছি" to "খুঁজছি",
        "বুজচি" to "বুঝছি",
        "বুজছি" to "বুঝছি",
        "বুজসি" to "বুঝছি",
        "দাড়িয়ে" to "দাঁড়িয়ে",
        "দাড়ানো" to "দাঁড়ানো",
        "জিগ্গাসা" to "জিজ্ঞাসা",
        "জিজ্ঞাশা" to "জিজ্ঞাসা",
        "সাহাজ্য" to "সাহায্য",
        "দুখঃ" to "দুঃখ",
        "সন্ধেহ" to "সন্দেহ",
        "আশির্বাদ" to "আশীর্বাদ",
        "সম্মানিত" to "সম্মানিত",
        "পরিক্ষা" to "পরীক্ষা",
        "শিক্খা" to "শিক্ষা",
        "অপেক্খা" to "অপেক্ষা",
        "নিস্চয়" to "নিশ্চয়",
        "শমস্যা" to "সমস্যা",
        "সমস্সা" to "সমস্যা",
        "শমাধান" to "সমাধান",
        "ধিরে" to "ধীরে",
        "সান্তি" to "শান্তি",
        "বিস্বাস" to "বিশ্বাস",
        "বিশাস" to "বিশ্বাস",
        "সাত্থে" to "সাথে",
        "কাচে" to "কাছে",
        "কিন্ত" to "কিন্তু",
        "কিণ্তু" to "কিন্তু",
        "একটুখানি" to "একটুখানি",
        "একটুু" to "একটু",
        "সখাল" to "সকাল",
        "শকাল" to "সকাল",
        "রাত্রি" to "রাত্রি",
        "রাত্রী" to "রাত্রি",
        "শুকরিয়া" to "শুকরিয়া",
        "ধইন্যবাদ" to "ধন্যবাদ",
        "ভুঝছি" to "বুঝছি",
        "কোথাই" to "কোথায়",
        "কোথাএ" to "কোথায়",
        "তহন" to "তখন",
        "এখুন" to "এখন",
        "কখুন" to "কখন",
        "তখুন" to "তখন",
        "আমদ্র" to "আমাদের",
        "তোমদ্র" to "তোমাদের",
        "জানিনা" to "জানি না",
        "পারিনা" to "পারি না",
        "করিনা" to "করি না",
        "যাইনা" to "যাই না",
        "খাইনা" to "খাই না",
        "বুজিনা" to "বুঝি না",
        "বুঝিনা" to "বুঝি না",
        "আসিনা" to "আসি না",
        "ভালোনা" to "ভালো না",
    )

    private val spellingCorrections: Map<String, String> by lazy {
        val merged = HashMap<String, String>(512)
        merged.putAll(inlineSpellingCorrections)
        val stream = BanglaGrammarEngine::class.java.classLoader?.getResourceAsStream("bangla_spelling_rules.txt")
        if (stream != null) {
            stream.bufferedReader().useLines { lines ->
                for (raw in lines) {
                    val line = raw.trim()
                    if (line.isEmpty() || line.startsWith("#")) continue
                    val sep = line.indexOf('|')
                    if (sep <= 0) continue
                    val bad = line.substring(0, sep).trim()
                    val good = line.substring(sep + 1).trim()
                    if (bad.isNotEmpty() && good.isNotEmpty() && bad != good) {
                        merged[bad] = good
                    }
                }
            }
        }
        merged
    }

    // Nominative -> Genitive mapping before postpositions/possessed nouns
    private val genitivePronouns: Map<String, String> = mapOf(
        "আমি" to "আমার",
        "আমরা" to "আমাদের",
        "তুমি" to "তোমার",
        "তোমরা" to "তোমাদের",
        "আপনি" to "আপনার",
        "আপনারা" to "আপনাদের",
        "তুই" to "তোর",
        "তোরা" to "তোদের",
        "সে" to "তার",
        "তারা" to "তাদের",
        "ও" to "ওর",
        "ওরা" to "ওদের",
        "তিনি" to "তাঁর",
    )

    private val genitiveFollowers = setOf(
        "সাথে", "সঙ্গে", "কাছে", "জন্য", "জন্যে", "দরকার", "প্রয়োজন",
        "মনে", "পছন্দ", "নাম", "মতো", "বাসা", "বাড়ি", "অফিস", "মোবাইল", "ফোন",
        "ব্যাপারে", "বিষয়ে", "সম্পর্কে", "বিরুদ্ধে", "বদলে", "পরিবর্তে", "অপেক্ষায়",
    )

    // Past-perfect verb + "না" -> grammatical negative "-নি"
    private val pastNegativeReplacements: Map<String, String> = mapOf(
        "করেছি" to "করিনি",
        "করেছো" to "করোনি",
        "করেছেন" to "করেননি",
        "করেছে" to "করেনি",
        "হয়েছি" to "হইনি",
        "হয়েছো" to "হওনি",
        "হয়েছে" to "হয়নি",
        "হয়েছেন" to "হননি",
        "গিয়েছি" to "যাইনি",
        "গেছি" to "যাইনি",
        "গিয়েছো" to "যাওনি",
        "গেছো" to "যাওনি",
        "গিয়েছে" to "যায়নি",
        "গেছে" to "যায়নি",
        "গিয়েছেন" to "যাননি",
        "এসেছি" to "আসিনি",
        "আইছি" to "আসিনি",
        "এসেছো" to "আসোনি",
        "এসেছে" to "আসেনি",
        "এসেছেন" to "আসেননি",
        "বলেছি" to "বলিনি",
        "বলেছো" to "বলোনি",
        "বলেছে" to "বলেনি",
        "বলেছেন" to "বলেননি",
        "দেখেছি" to "দেখিনি",
        "দেখেছো" to "দেখোনি",
        "দেখেছে" to "দেখেনি",
        "দেখেছেন" to "দেখেননি",
        "খেয়েছি" to "খাইনি",
        "খাইছি" to "খাইনি",
        "খেয়েছো" to "খাওনি",
        "খেয়েছে" to "খায়নি",
        "খেয়েছেন" to "খাননি",
        "পেয়েছি" to "পাইনি",
        "পাইছি" to "পাইনি",
        "পেয়েছো" to "পাওনি",
        "পেয়েছে" to "পায়নি",
        "পেয়েছেন" to "পাননি",
        "দিয়েছি" to "দিইনি",
        "দিছি" to "দিইনি",
        "দিয়েছো" to "দাওনি",
        "দিয়েছে" to "দেয়নি",
        "দিয়েছেন" to "দেননি",
        "নিয়েছি" to "নিইনি",
        "নিছি" to "নিইনি",
        "নিয়েছো" to "নাওনি",
        "নিয়েছে" to "নেয়নি",
        "নিয়েছেন" to "নেননি",
        "পেরেছি" to "পারিনি",
        "পেরেছো" to "পারোনি",
        "পেরেছে" to "পারেনি",
        "পেরেছেন" to "পারেননি",
        "জেনেছি" to "জানিনি",
        "জেনেছো" to "জানোনি",
        "জেনেছে" to "জানেনি",
        "জেনেছেন" to "জানেননি",
        "শুনেছি" to "শুনিনি",
        "শুনেছো" to "শোনোনি",
        "শুনেছে" to "শুনেনি",
        "শুনেছেন" to "শোনেননি",
        "বুঝেছি" to "বুঝিনি",
        "বুঝেছো" to "বোঝোনি",
        "বুঝেছে" to "বুঝেনি",
        "বুঝেছেন" to "বোঝেননি",
        "পড়েছি" to "পড়িনি",
        "পড়েছো" to "পড়োনি",
        "পড়েছে" to "পড়েনি",
        "পড়েছেন" to "পড়েননি",
        "লিখেছি" to "লিখিনি",
        "লিখেছো" to "লিখোনি",
        "লিখেছে" to "লিখেনি",
        "লিখেছেন" to "লিখেননি",
        "রেখেছি" to "রাখিনি",
        "রেখেছো" to "রাখোনি",
        "রেখেছে" to "রাখেনি",
        "রেখেছেন" to "রাখেননি",
        "পাঠিয়েছি" to "পাঠাইনি",
        "পাঠিয়েছো" to "পাঠাওনি",
        "পাঠিয়েছে" to "পাঠায়নি",
        "পাঠিয়েছেন" to "পাঠাননি",
        "বসেছি" to "বসিনি",
        "বসেছো" to "বসোনি",
        "বসেছে" to "বসেনি",
        "ঘুমিয়েছি" to "ঘুমাইনি",
        "ঘুমিয়েছো" to "ঘুমাওনি",
        "ঘুমিয়েছে" to "ঘুমায়নি",
        "কিনেছি" to "কিনিনি",
        "কিনেছো" to "কিনোনি",
        "কিনেছে" to "কিনেনি",
        "ভেবেছি" to "ভাবিনি",
        "ভেবেছো" to "ভাবোনি",
        "ভেবেছে" to "ভাবেনি",
        "চেয়েছি" to "চাইনি",
        "চেয়েছো" to "চাওনি",
        "চেয়েছে" to "চায়নি",
        "হারিয়েছি" to "হারাইনি",
        "হারিয়েছে" to "হারায়নি",
        "খুঁজেছি" to "খুঁজিনি",
        "খুঁজেছো" to "খোঁজোনি",
        "খুঁজেছে" to "খোঁজেনি",
    )

    private val duplicateFunctionWords = setOf(
        "এবং", "কিন্তু", "কারণ", "তাই", "অথবা", "যদি", "তাহলে", "নাকি", "না",
    )

    private val interrogativeWords = setOf(
        "কেমন", "কোথায়", "কই", "কেন", "কখন", "কবে", "কত", "কিভাবে", "কীভাবে",
        "কাকে", "কোনটা", "কিসে", "নাকি", "কিনা",
    )

    // Distinct Banglish cues distinguishing Roman Bangla from English sentences
    private val banglishSignalTokens = setOf(
        "ami", "aami", "tumi", "tmi", "tumy", "apni", "apn", "tui", "amra", "tomra", "apnara",
        "amar", "amr", "tomar", "tmr", "apnar", "apnr", "amader", "tomader", "apnader", "tar", "tader",
        "valo", "vlo", "bhalo", "kmn", "kemon", "obsta", "ovsta", "obostha", "obstha", "obosta",
        "khbr", "khobor", "kbr", "kobor", "kothay", "kothy", "kthy", "kothai", "koi", "koy",
        "keno", "kno", "ekhn", "ekhon", "ekn", "akhon", "ajke", "ajk", "kalke", "kalk", "gotokal", "agamikal",
        "aci", "asi", "achi", "ashi", "aco", "aso", "acho", "asho", "ase", "ace", "ache", "ashe",
        "acen", "achen", "asen", "kori", "koro", "koren", "koresi", "korechi", "korchi", "korci", "korsi",
        "korteso", "kortesi", "kortecho", "kortechi", "korbo", "korba", "korben", "korlam", "korle", "korlen",
        "jacchi", "jassi", "jachi", "jcci", "jabo", "jaba", "jaben", "jao", "jai", "jay", "gesi", "geci", "geso", "gese",
        "astesi", "ashtesi", "aschi", "assi", "asbo", "asba", "asben", "esechi", "eseci", "aslam", "asle",
        "bujci", "bujhchi", "bujhsi", "bujtesi", "bujhtesi", "bujhi", "bujho", "parbo", "parba", "parben",
        "parsi", "parci", "parchi", "parini", "korini", "khaini", "jainai", "jaini", "asini", "hoyni", "hoini",
        "dhnyobad", "dhonnobad", "dnbd", "slm", "salam", "assalamu", "alaikum", "walaykum", "walaikum",
        "alhamdulillah", "inshallah", "inshaallah", "mashallah", "mashaallah", "subhanallah", "jazakallah",
        "onek", "onk", "khub", "khb", "kichu", "kisu", "kicu", "kase", "kache", "kace",
        "sathe", "sate", "shathe", "sthe", "jonno", "jnno", "jonyo", "jonne", "tomake", "amake", "tmk", "amk",
        "ki", "ke", "na", "nai", "nei", "ha", "hya", "hmm", "accha", "acha", "thik", "tik", "thk",
        "basha", "basay", "bashay", "bsay", "bari", "barite", "ofis", "ofise", "ghor", "ghore",
        "khaiso", "khaisi", "khaicho", "khaichi", "khabo", "khaba", "khabar", "bhat", "vat", "pani", "cha",
        "ghum", "ghuma", "ghumabo", "ghumassi", "klanto", "kosto", "khusi", "khushi", "bhalobashi", "valobashi",
        "vlobashi", "vlobasi", "bhaiya", "vaiya", "vaia", "vai", "bhai", "apu", "ammu", "abbu", "baba", "ma",
        "dost", "dosto", "bondhu", "bndhu", "shuvo", "suvo", "sokal", "skal", "dupur", "bikel", "sondha", "rat", "ratri",
        "bristi", "bristy", "gorom", "thanda", "shorir", "matha", "byatha", "betha", "oshudh", "daktar",
        "taka", "tk", "poisa", "poysha", "somossa", "smssa", "somosya", "dorkar", "drkr", "proyojon",
        "somoy", "smy", "shomoy", "kotha", "ktha", "kaj", "kaaj", "porikkha", "clss", "rasta", "jam",
        "deri", "taratari", "sabdhan", "sabdhane", "kheyal", "rekho", "theko", "thako", "thakbo", "niyo",
        "dio", "dao", "nao", "dibo", "nibo", "disi", "nisi", "paisi", "peyechi", "hoyeche", "hoise", "hyeche",
        "lagse", "lagche", "lagteche", "mon", "mukh", "chokh", "hat", "chobi", "gaan", "golpo", "boi",
        "sundor", "sndr", "shundor", "darun", "chomotkar", "osadharon", "sotti", "shotti", "ekdom", "akdom",
        "motamuti", "shobai", "sobai", "sbai", "sobsomoy", "shobsomoy", "abar", "pore", "age", "akhono", "ekhono",
        "kintu", "kntu", "karon", "krn", "tahole", "thle", "taile", "jodi", "tobe", "ar", "ebong", "othoba",
        "naki", "kina", "eita", "oita", "sheta", "eta", "ota", "seta", "ei", "oi", "sei", "amar",
        "kivabe", "kibhabe", "kokhon", "kobe", "koto", "kake", "kar", "kader", "tumi",
        "bujhla", "bujhlen", "dekhsi", "dekchi", "dekhbo", "dekhba", "bolsi", "bolci", "bolbo", "bolba",
        "shunsi", "shunchi", "shunbo", "ashbo", "khujsi", "khujchi", "pathaisi", "pathabo", "pathao",
    )

    private val englishFunctionCues = setOf(
        "the", "is", "are", "was", "were", "have", "has", "had", "will", "would", "can", "could",
        "should", "this", "that", "these", "those", "with", "from", "about", "because", "please",
        "thank", "hello", "how", "what", "when", "where", "which", "your", "their", "our",
    )

    /**
     * Full-text proofreading:
     * - Automatically converts Roman phonetic Bangla spans when [convertPhoneticRoman] is true
     *   and the span is detected as Banglish (never corrupts pure English prose).
     * - Applies Unicode Bangla normalization, orthography spelling fixes, pronoun-verb agreement,
     *   pronoun case/bibhokti fixes, past-negative `-নি`, homophone context fixes, and punctuation.
     */
    fun proofread(
        inputText: String,
        convertPhoneticRoman: Boolean = true,
    ): BanglaProofreadResult {
        if (inputText.isBlank()) {
            return BanglaProofreadResult(
                originalText = inputText,
                correctedText = inputText,
                corrections = emptyList(),
                hasChanges = false,
            )
        }

        val corrections = mutableListOf<BanglaTextCorrection>()
        val hasTrailingSpace = inputText.lastOrNull()?.isWhitespace() == true

        // Step 1: Convert Roman phonetic Bangla spans if requested
        var workingText = normalizeUnicodeBangla(inputText)
        if (convertPhoneticRoman) {
            workingText = convertBanglishSpans(workingText, corrections)
        }

        // Step 2: Tokenize Bangla/Mixed sentences into mutable word tokens preserving punctuation
        val rawTokens = workingText.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.toMutableList()
        if (rawTokens.isEmpty()) {
            return BanglaProofreadResult(inputText, inputText, emptyList(), false)
        }

        val words = Array(rawTokens.size) { "" }
        val leadingPuncts = Array(rawTokens.size) { "" }
        val trailingPuncts = Array(rawTokens.size) { "" }

        for (i in rawTokens.indices) {
            val (lead, core, trail) = splitPunctuation(rawTokens[i])
            leadingPuncts[i] = lead
            words[i] = core
            trailingPuncts[i] = trail
        }

        // Step 3: Word-level spelling fixes + fuzzy Bangla script typo correction
        for (i in words.indices) {
            val w = words[i]
            if (w.isEmpty() || !containsBanglaScript(w)) continue
            val fixed = correctSingleWordSpelling(w)
            if (fixed != null && fixed != w) {
                corrections.add(
                    BanglaTextCorrection(
                        original = w,
                        replacement = fixed,
                        kind = BanglaCorrectionKind.SPELLING,
                        reason = "সঠিক বানান: $fixed",
                    )
                )
                words[i] = fixed
            }
        }

        // Step 4: Two-word multi-word spelling/compound merges & homophone/case/grammar rules
        var activeSubject: PersonSubject? = null
        var clauseStartIdx = 0
        val toRemove = HashSet<Int>()

        for (i in words.indices) {
            if (i in toRemove) continue
            val w = words[i]
            if (w.isEmpty()) continue

            val prevIdx = (i - 1 downTo 0).firstOrNull { it !in toRemove && words[it].isNotEmpty() }
            val prevWord = prevIdx?.let { words[it] }
            val prevTrail = prevIdx?.let { trailingPuncts[it] } ?: ""

            // Reset clause subject at sentence boundaries or coordinating conjunctions
            if (prevTrail.any { it == '।' || it == '.' || it == '?' || it == '!' || it == ',' } ||
                w in setOf("এবং", "কিন্তু", "তাই", "কারণ", "অথবা", "তবে")
            ) {
                activeSubject = null
                clauseStartIdx = i
            }

            // 4a. Duplicate conjunction removal ("এবং এবং" -> "এবং")
            if (prevIdx != null && prevWord == w && w in duplicateFunctionWords && prevTrail.isEmpty()) {
                toRemove.add(i)
                corrections.add(
                    BanglaTextCorrection(
                        original = "$prevWord $w",
                        replacement = w,
                        kind = BanglaCorrectionKind.GRAMMAR,
                        reason = "অতিরিক্ত পুনরাবৃত্ত শব্দ অপসারণ",
                    )
                )
                continue
            }

            // 4b. Multi-word compound & split fixes
            if (prevIdx != null && prevTrail.isEmpty()) {
                val merged = checkMultiWordFix(prevWord!!, w)
                if (merged != null) {
                    val (newPrev, newCur, reason, kind) = merged
                    corrections.add(
                        BanglaTextCorrection(
                            original = "$prevWord $w",
                            replacement = if (newCur.isEmpty()) newPrev else "$newPrev $newCur",
                            kind = kind,
                            reason = reason,
                        )
                    )
                    words[prevIdx] = newPrev
                    if (newCur.isEmpty()) {
                        if (trailingPuncts[i].isNotEmpty()) {
                            trailingPuncts[prevIdx] = trailingPuncts[i]
                        }
                        toRemove.add(i)
                        continue
                    } else {
                        words[i] = newCur
                    }
                }
            }

            val curWord = words[i]

            // 4c. Genitive case (বিভক্তি) check when nominative pronoun precedes postposition/possessed noun
            if (prevIdx != null && prevTrail.isEmpty() && curWord in genitiveFollowers) {
                val prevClean = words[prevIdx]
                val genitive = genitivePronouns[prevClean]
                if (genitive != null) {
                    // Careful: "সে কাছে থাকে" vs "সে আমার কাছে" -> if "আমি কাছে বই আছে" / "আমি সাথে যাবো"
                    // Only fix when unambiguous ("আমি কাছে", "আমি সাথে", "তুমি সাথে", "আপনি সাথে", "তুমি জন্য", "আমি জন্য", "আমি দরকার", "আমি নাম", "তুমি নাম", "আপনি নাম")
                    val allowGenitive = !(curWord == "মনে" && prevClean !in setOf("আমি", "তুমি", "আপনি", "আমরা"))
                    if (allowGenitive) {
                        corrections.add(
                            BanglaTextCorrection(
                                original = "$prevClean $curWord",
                                replacement = "$genitive $curWord",
                                kind = BanglaCorrectionKind.GRAMMAR,
                                reason = "সম্বন্ধ পদ (বিভক্তি): $genitive $curWord",
                            )
                        )
                        words[prevIdx] = genitive
                        // Subject may no longer be nominative for subsequent verbs
                        if (activeSubject == subjectByWord[prevClean]) {
                            activeSubject = null
                        }
                    }
                }
            }

            // 4d. Past-perfect + "না" -> grammatical negative "-নি" ("করেছি না" -> "করিনি")
            if (prevIdx != null && prevTrail.isEmpty() && curWord == "না") {
                val prevVerb = words[prevIdx]
                val negForm = pastNegativeReplacements[prevVerb]
                if (negForm != null) {
                    corrections.add(
                        BanglaTextCorrection(
                            original = "$prevVerb না",
                            replacement = negForm,
                            kind = BanglaCorrectionKind.GRAMMAR,
                            reason = "অতীত নেতিবাচক ক্রিয়া: $negForm",
                        )
                    )
                    words[prevIdx] = negForm
                    if (trailingPuncts[i].isNotEmpty()) {
                        trailingPuncts[prevIdx] = trailingPuncts[i]
                    }
                    toRemove.add(i)
                    continue
                }
            }

            // 4e. Track explicit clause subject
            val detectedSubj = subjectByWord[curWord]
            if (detectedSubj != null) {
                activeSubject = detectedSubj
            }

            // 4f. Context homophone & "ভাল -> ভালো" fixes
            if (prevIdx != null) {
                val pWord = words[prevIdx]
                // Predicate / adverbial "ভাল" -> "ভালো"
                if (pWord == "ভাল" && curWord in setOf("আছি", "আছো", "আছে", "আছেন", "আছিস", "লাগছে", "লাগে", "থেকো", "থাকো", "হয়েছে")) {
                    corrections.add(
                        BanglaTextCorrection(
                            original = "ভাল",
                            replacement = "ভালো",
                            kind = BanglaCorrectionKind.SPELLING,
                            reason = "প্রমিত বানান: ভালো",
                        )
                    )
                    words[prevIdx] = "ভালো"
                } else if (curWord == "ভাল" && prevWord in setOf("খুব", "অনেক", "বেশ", "একদম", "আমি", "সব")) {
                    corrections.add(
                        BanglaTextCorrection(
                            original = "ভাল",
                            replacement = "ভালো",
                            kind = BanglaCorrectionKind.SPELLING,
                            reason = "প্রমিত বানান: ভালো",
                        )
                    )
                    words[i] = "ভালো"
                }

                val nextWord = (i + 1 until words.size).firstOrNull { it !in toRemove && words[it].isNotEmpty() }?.let { words[it] }
                val contextualHomophone = resolveContextualHomophone(words[prevIdx], words[i], nextWord, activeSubject)
                if (contextualHomophone != null && contextualHomophone != words[i]) {
                    corrections.add(
                        BanglaTextCorrection(
                            original = words[i],
                            replacement = contextualHomophone,
                            kind = BanglaCorrectionKind.SPELLING,
                            reason = "প্রসঙ্গ অনুযায়ী সঠিক শব্দ: $contextualHomophone",
                        )
                    )
                    words[i] = contextualHomophone
                }
            }

            // 4g. Person-Verb Agreement (পুরুষ ও ক্রিয়া সঙ্গতি)
            val updatedWord = words[i]
            val subj = activeSubject
            if (subj != null) {
                val agreedVerb = agreeVerbWithSubject(subj, updatedWord, words.slice(clauseStartIdx..i))
                if (agreedVerb != null && agreedVerb != updatedWord) {
                    corrections.add(
                        BanglaTextCorrection(
                            original = updatedWord,
                            replacement = agreedVerb,
                            kind = BanglaCorrectionKind.GRAMMAR,
                            reason = "পুরুষ ও ক্রিয়া সঙ্গতি: $agreedVerb",
                        )
                    )
                    words[i] = agreedVerb
                }
            }

            // 4h. Question punctuation fix: interrogative clause ending with '।' -> '?'
            if (trailingPuncts[i] == "।") {
                val clauseWords = (clauseStartIdx..i).filter { it !in toRemove }.map { words[it] }
                val hasQuestionCue = clauseWords.any { it in interrogativeWords } ||
                    (clauseWords.size >= 2 && clauseWords.last() in setOf("কি", "কী")) ||
                    (clauseWords.size in 2..4 && clauseWords.first() in setOf("কি", "কী")) ||
                    ("কি" in clauseWords && "অবস্থা" in clauseWords) ||
                    ("কি" in clauseWords && "খবর" in clauseWords)
                if (hasQuestionCue) {
                    corrections.add(
                        BanglaTextCorrection(
                            original = "${words[i]}।",
                            replacement = "${words[i]}?",
                            kind = BanglaCorrectionKind.PUNCTUATION,
                            reason = "প্রশ্নবোধক বাক্যে (?) ব্যবহার",
                        )
                    )
                    trailingPuncts[i] = "?"
                }
            }
        }

        val rebuilt = buildString {
            var first = true
            for (i in words.indices) {
                if (i in toRemove) continue
                val tokenText = "${leadingPuncts[i]}${words[i]}${trailingPuncts[i]}"
                if (tokenText.isEmpty()) continue
                if (!first) append(' ')
                append(tokenText)
                first = false
            }
            if (hasTrailingSpace && isNotEmpty()) append(' ')
        }

        val finalChanged = rebuilt != inputText && corrections.isNotEmpty()
        return BanglaProofreadResult(
            originalText = inputText,
            correctedText = if (finalChanged) rebuilt else inputText,
            corrections = corrections.distinctBy { "${it.original}->${it.replacement}" },
            hasChanges = finalChanged,
        )
    }

    /**
     * Fast incremental fix check for the text immediately preceding the cursor during live typing.
     * Returns at most ONE crisp replacement targeting the last 1–3 words.
     */
    fun detectLatestFix(textBeforeCursor: String): BanglaLiveFix? {
        if (textBeforeCursor.isBlank()) return null
        val trimmedEndLen = textBeforeCursor.length
        // Extract trailing 1-3 words + any trailing whitespace
        val trailingWsLen = textBeforeCursor.length - textBeforeCursor.trimEnd().length
        val nonWs = textBeforeCursor.dropLast(trailingWsLen)
        if (nonWs.isEmpty()) return null

        // Collect up to 4 trailing space-separated tokens from nonWs
        val windowStart = findClauseOrWindowStart(nonWs, maxWords = 4)
        val snippet = nonWs.substring(windowStart)
        if (snippet.isBlank()) return null

        val proof = proofread(snippet, convertPhoneticRoman = false)
        if (!proof.hasChanges || proof.correctedText == snippet) return null

        val firstCorr = proof.corrections.firstOrNull() ?: return null
        val trailingWs = if (trailingWsLen > 0) textBeforeCursor.substring(trimmedEndLen - trailingWsLen) else ""
        return BanglaLiveFix(
            replaceCharCount = snippet.length + trailingWsLen,
            originalSnippet = snippet,
            replacement = proof.correctedText + trailingWs,
            kind = firstCorr.kind,
            reason = firstCorr.reason,
        )
    }

    /**
     * Live contextual grammar score adjustment for single-word candidate ranking inside [BanglaPhoneticEngine].
     */
    fun grammarVerbScoreAdjustment(clauseWords: List<String>, candidateBangla: String): Double {
        if (clauseWords.isEmpty()) return 0.0
        var activeSubj: PersonSubject? = null
        for (w in clauseWords) {
            subjectByWord[w]?.let { activeSubj = it }
        }
        val subj = activeSubj ?: return 0.0
        val entry = verbFormLookup[candidateBangla] ?: return 0.0
        val (_, formSubj) = entry
        val expectedForm = formForSubject(entry.first, subj)
        return when {
            candidateBangla == expectedForm -> 48.0
            formSubj != subj -> -28.0
            else -> 0.0
        }
    }

    /**
     * Detects 2-word corrective phrases while typing the second word (used by [BanglaContextModel]).
     */
    fun detectInteractivePhraseCorrection(
        prevCommittedWord: String?,
        prevRawToken: String?,
        currentCandidates: List<String>,
    ): String? {
        if (prevCommittedWord == null || currentCandidates.isEmpty()) return null
        val prevRaw = prevRawToken?.lowercase()
        val topCur = currentCandidates.firstOrNull() ?: return null

        // "কে অবস্থা" -> "কি অবস্থা"
        if (prevCommittedWord == "কে" && (prevRaw == "ke" || prevRaw == null) &&
            topCur in setOf("অবস্থা", "খবর", "করছো", "করতেছো", "ব্যাপার", "হয়েছে", "হলো")
        ) {
            return "কি $topCur"
        }

        // Check if prevCommittedWord + topCur triggers a clean grammar/bibhokti/past-negative fix
        val merged = checkMultiWordFix(prevCommittedWord, topCur)
        if (merged != null) {
            return if (merged.second.isEmpty()) merged.first else "${merged.first} ${merged.second}"
        }
        val genitive = if (topCur in genitiveFollowers) genitivePronouns[prevCommittedWord] else null
        if (genitive != null) {
            return "$genitive $topCur"
        }
        if (topCur == "না") {
            pastNegativeReplacements[prevCommittedWord]?.let { return it }
        }
        if (prevCommittedWord == "ভাল" && topCur in setOf("আছি", "আছো", "আছে", "আছেন", "লাগছে", "লাগে", "থেকো")) {
            return "ভালো $topCur"
        }
        // Subject + wrong verb person agreement on 2nd word
        val subj = subjectByWord[prevCommittedWord]
        if (subj != null) {
            val fixedVerb = agreeVerbWithSubject(subj, topCur, listOf(prevCommittedWord, topCur))
            if (fixedVerb != null && fixedVerb != topCur) {
                return "$prevCommittedWord $fixedVerb"
            }
        }
        return null
    }

    /**
     * Normalizes malformed Bangla Unicode sequences (e.g. অ+া -> আ, double kars, decomposed য/ড/ঢ+nukta).
     */
    fun normalizeUnicodeBangla(text: String): String {
        if (text.none { it in '\u0980'..'\u09FF' }) return text
        var s = text
            .replace("\u09DF", "\u09AF\u09BC") // য় -> য + ় (standard NFC match)
            .replace("\u09DC", "\u09A1\u09BC") // ড় -> ড + ়
            .replace("\u09DD", "\u09A2\u09BC") // ঢ় -> ঢ + ়
            .replace("অা", "আ")
            .replace("এে", "এ")
            .replace("এৈ", "ঐ")
            .replace("ওৌ", "ঔ")
            .replace("াা", "া")
            .replace("িি", "ি")
            .replace("ীী", "ী")
            .replace("ুু", "ু")
            .replace("ূূ", "ূ")
            .replace("েে", "ে")
            .replace("োো", "ো")
            .replace("্্", "্")
        return s
    }

    private val inflectedSpellingSuffixes = listOf("গুলো", "গুলা", "দের", "ের", "তে", "কে", "টা", "টি", "য়ে", "য়", "র", "ে", "ই", "ও")

    private fun correctSingleWordSpelling(word: String): String? {
        spellingCorrections[word]?.let { return it }

        if (word.length < 3 || BanglaLexicon.entryByBangla.containsKey(word)) {
            return null
        }

        // Check inflected Bangla words:
        // - If stem is a valid lexicon word (e.g. "করা" + "র" = "করার"), keep intact.
        // - If stem is a known misspelling (e.g. "অবস্তা" + "র" = "অবস্তার"), fix stem + keep suffix.
        for (suffix in inflectedSpellingSuffixes) {
            if (word.length > suffix.length + 2 && word.endsWith(suffix)) {
                val stem = word.dropLast(suffix.length)
                if (BanglaLexicon.entryByBangla.containsKey(stem)) {
                    return null
                }
                val fixedStem = spellingCorrections[stem]
                if (fixedStem != null && ' ' !in fixedStem && suffix in listOf("গুলো", "দের", "ের", "তে", "কে", "টা", "টি", "র")) {
                    return fixedStem + suffix
                }
            }
        }

        // Conservative 1-edit Bangla script typo correction only on longer words (>= 6 chars)
        // to avoid corrupting valid short inflections (e.g. "করার" -> "কার").
        if (word.length < 6) return null

        var bestMatch: String? = null
        var bestWeight = 0
        val wLen = word.length
        for (entry in BanglaLexicon.entries) {
            val target = entry.bangla
            if (entry.weight < 80 || ' ' in target || target.length < 6) continue
            if (kotlin.math.abs(target.length - wLen) > 1) continue
            if (target.firstOrNull() != word.firstOrNull()) continue
            if (editDistance1(word, target)) {
                if (entry.weight > bestWeight) {
                    bestWeight = entry.weight
                    bestMatch = target
                }
            }
        }
        return bestMatch
    }

    private fun checkMultiWordFix(
        prev: String,
        cur: String,
    ): MultiWordFixResult? {
        return when {
            prev == "কে" && cur in setOf("অবস্থা", "খবর", "ব্যাপার", "হয়েছে", "হলো") ->
                MultiWordFixResult("কি", cur, "প্রশ্নবোধক রূপ: কি $cur", BanglaCorrectionKind.GRAMMAR)
            prev == "আস" && cur == "সালামু" ->
                MultiWordFixResult("আসসালামু", "", "সঠিক বানান: আসসালামু", BanglaCorrectionKind.SPELLING)
            (prev == "ইন" || prev == "ইন্") && cur == "শা" ->
                MultiWordFixResult("ইনশা", "", "সঠিক বানান: ইনশাআল্লাহ", BanglaCorrectionKind.SPELLING)
            prev == "ইনশা" && cur == "আল্লাহ" ->
                MultiWordFixResult("ইনশাআল্লাহ", "", "সঠিক বানান: ইনশাআল্লাহ", BanglaCorrectionKind.SPELLING)
            prev == "মাশা" && cur == "আল্লাহ" ->
                MultiWordFixResult("মাশাআল্লাহ", "", "সঠিক বানান: মাশাআল্লাহ", BanglaCorrectionKind.SPELLING)
            prev == "আল" && cur == "হামদুলিল্লাহ" ->
                MultiWordFixResult("আলহামদুলিল্লাহ", "", "সঠিক বানান: আলহামদুলিল্লাহ", BanglaCorrectionKind.SPELLING)
            prev == "আলহামদু" && cur == "লিল্লাহ" ->
                MultiWordFixResult("আলহামদুলিল্লাহ", "", "সঠিক বানান: আলহামদুলিল্লাহ", BanglaCorrectionKind.SPELLING)
            prev == "ধন্য" && cur == "বাদ" ->
                MultiWordFixResult("ধন্যবাদ", "", "সঠিক বানান: ধন্যবাদ", BanglaCorrectionKind.SPELLING)
            (prev == "ভালো" || prev == "ভাল") && cur == "বাসা" ->
                MultiWordFixResult("ভালোবাসা", "", "একত্রে: ভালোবাসা", BanglaCorrectionKind.SPELLING)
            (prev == "ভালো" || prev == "ভাল") && cur == "বাসি" ->
                MultiWordFixResult("ভালোবাসি", "", "একত্রে: ভালোবাসি", BanglaCorrectionKind.SPELLING)
            (prev == "ভালো" || prev == "ভাল") && cur == "বাসো" ->
                MultiWordFixResult("ভালোবাসো", "", "একত্রে: ভালোবাসো", BanglaCorrectionKind.SPELLING)
            (prev == "ভালো" || prev == "ভাল") && cur == "বাসে" ->
                MultiWordFixResult("ভালোবাসে", "", "একত্রে: ভালোবাসে", BanglaCorrectionKind.SPELLING)
            (prev == "ভালো" || prev == "ভাল") && cur == "বাসেন" ->
                MultiWordFixResult("ভালোবাসেন", "", "একত্রে: ভালোবাসেন", BanglaCorrectionKind.SPELLING)
            prev == "জন্ম" && cur == "দিন" ->
                MultiWordFixResult("জন্মদিন", "", "একত্রে: জন্মদিন", BanglaCorrectionKind.SPELLING)
            prev == "শুভ" && cur == "কামনা" ->
                MultiWordFixResult("শুভকামনা", "", "একত্রে: শুভকামনা", BanglaCorrectionKind.SPELLING)
            prev == "সব" && cur == "সময়" ->
                MultiWordFixResult("সবসময়", "", "একত্রে: সবসময়", BanglaCorrectionKind.SPELLING)
            prev == "যদি" && cur == "ও" ->
                MultiWordFixResult("যদিও", "", "একত্রে: যদিও", BanglaCorrectionKind.SPELLING)
            prev == "এ" && cur == "ছাড়া" ->
                MultiWordFixResult("এছাড়া", "", "একত্রে: এছাড়া", BanglaCorrectionKind.SPELLING)
            prev == "তা" && cur == "ছাড়া" ->
                MultiWordFixResult("তাছাড়া", "", "একত্রে: তাছাড়া", BanglaCorrectionKind.SPELLING)
            prev == "যে" && cur == "হেতু" ->
                MultiWordFixResult("যেহেতু", "", "একত্রে: যেহেতু", BanglaCorrectionKind.SPELLING)
            prev == "সে" && cur == "জন্য" ->
                MultiWordFixResult("সেজন্য", "", "একত্রে: সেজন্য", BanglaCorrectionKind.SPELLING)
            prev == "এই" && cur == "জন্য" ->
                MultiWordFixResult("এইজন্য", "", "একত্রে: এইজন্য", BanglaCorrectionKind.SPELLING)
            prev == "এক" && cur == "সাথে" ->
                MultiWordFixResult("একসাথে", "", "একত্রে: একসাথে", BanglaCorrectionKind.SPELLING)
            prev == "পাশা" && cur == "পাশি" ->
                MultiWordFixResult("পাশাপাশি", "", "একত্রে: পাশাপাশি", BanglaCorrectionKind.SPELLING)
            prev == "তাড়া" && cur == "তাড়ি" ->
                MultiWordFixResult("তাড়াতাড়ি", "", "একত্রে: তাড়াতাড়ি", BanglaCorrectionKind.SPELLING)
            prev == "মোটা" && cur == "মুটি" ->
                MultiWordFixResult("মোটামুটি", "", "একত্রে: মোটামুটি", BanglaCorrectionKind.SPELLING)
            prev == "কে" && cur == "মুন" ->
                MultiWordFixResult("কেমন", "", "সঠিক বানান: কেমন", BanglaCorrectionKind.SPELLING)
            (prev == "কি" || prev == "কী") && cur == "ভাবে" ->
                MultiWordFixResult("কীভাবে", "", "একত্রে: কীভাবে", BanglaCorrectionKind.SPELLING)
            else -> null
        }
    }

    private data class MultiWordFixResult(
        val first: String,
        val second: String,
        val reason: String,
        val kind: BanglaCorrectionKind,
    )

    private fun resolveContextualHomophone(
        prevWord: String,
        curWord: String,
        nextWord: String?,
        subject: PersonSubject?,
    ): String? {
        return when (curWord) {
            "আসি" -> if (
                prevWord in setOf("ভালো", "ভাল", "খুব", "কেমন", "কই", "কোথায়", "আলহামদুলিল্লাহ") ||
                (subject == PersonSubject.FIRST && prevWord in setOf("বাসায়", "অফিসে", "এখন"))
            ) "আছি" else null

            "আসো" -> if (prevWord in setOf("কেমন", "কই", "কোথায়", "কত")) "আছো" else null

            "আছো" -> if (prevWord in setOf("কাছে", "এখানে", "ভিতরে", "তাড়াতাড়ি")) "আসো" else null

            "আসে" -> if (
                prevWord in setOf("সমস্যা", "টাকা", "সময়", "কাজ", "কিছু", "সব", "ঠিক", "খবর", "ব্যাপার", "ভালো", "খারাপ")
            ) "আছে" else null

            "আছে" -> if (prevWord in setOf("বৃষ্টি", "ট্রেন", "বাস", "ঘুম", "চলে", "ফিরে")) "আসে" else null

            "পড়ে" -> if (prevWord in setOf("একটু", "অনেক", "তার", "কিছুক্ষণ", "কয়েকদিন", "আগে", "সবার", "দুপুর", "বিকেল")) "পরে" else null

            "পরে" -> if (prevWord in setOf("বই", "পত্রিকা", "গল্প", "কবিতা", "নামাজ", "মনে")) "পড়ে" else null

            "বাসা" -> if (
                prevWord in setOf("বাংলা", "ইংরেজি", "মায়ের", "মাতৃ") ||
                nextWord in setOf("শিক্ষা", "আন্দোলন", "দিবস", "শহীদ", "সাহিত্য")
            ) "ভাষা" else null

            "মত" -> if (prevWord in setOf("আমার", "তোমার", "আপনার", "তার", "আগের", "মনের", "পাগলের")) "মতো" else null

            "লক্ষ" -> if (prevWord in setOf("আমার", "তোমার", "আমাদের", "জীবনের", "মূল", "প্রধান", "একমাত্র")) "লক্ষ্য" else null

            "লক্ষ্য" -> if (prevWord in setOf("এক", "দুই", "তিন", "চার", "পাঁচ", "দশ", "বিশ", "কয়েক", "হাজার")) "লক্ষ" else null

            "বিশ" -> if (prevWord in setOf("সাপের", "মনের", "তীব্র", "মারাত্মক")) "বিষ" else null

            "বিষ" -> if (nextWord in setOf("টাকা", "মিনিট", "বছর", "দিন", "জন", "টা", "হাজার")) "বিশ" else null

            "আসা" -> if (
                nextWord in setOf("করি", "করছি", "করতেছি", "রাখি", "রইলো") ||
                prevWord in setOf("একমাত্র", "শেষ", "ভরসা")
            ) "আশা" else null

            "কাচা" -> if (
                prevWord in setOf("খুব", "একদম", "পুরো", "সম্পূর্ণ") &&
                nextWord in setOf("আম", "সবজি", "মাছ", "রাস্তা", "রং", "ফল", "কাগজ") ||
                nextWord in setOf("আম", "লঙ্কা", "মরিচ", "টাকা", "রাস্তা", "ফল")
            ) "কাঁচা" else null

            "দীন" -> if (prevWord in setOf("সারা", "কয়েক", "প্রতি", "শুভ", "নতুন", "ভালো", "এক")) "দিন" else null

            "সাক্ষর" -> if (prevWord in setOf("আপনার", "তোমার", "আমার", "তার", "ডিজিটাল", "জাল", "একটি")) "স্বাক্ষর" else null

            "শিকার" -> if (prevWord in setOf("দোষ", "অপরাধ", "ভুল", "সত্য", "কথা")) "স্বীকার" else null

            "স্বীকার" -> if (prevWord in setOf("বাঘের", "হরিণ", "পাখি", "দুর্ঘটনার", "চক্রান্তের")) "শিকার" else null

            "নির", "নীর" -> if (prevWord in setOf("পাখির", "ছোট্ট", "সুখের", "ভালোবাসার")) "নীড়" else null

            "কুল" -> if (prevWord in setOf("নদীর", "সাগরের", "সমুদ্রের", "পুকুরের")) "কূল" else null

            "জাল" -> if (prevWord in setOf("আগুন", "চুলার", "রাতের", "মাথা", "কান")) "জ্বাল" else null

            "মণ" -> if (prevWord in setOf("আমার", "তোমার", "আপনার", "ভালো", "খারাপ", "খুশি")) "মন" else null

            else -> null
        }
    }

    private fun agreeVerbWithSubject(
        subject: PersonSubject,
        verb: String,
        clauseWords: List<String>,
    ): String? {
        val entry = verbFormLookup[verb] ?: return null
        val (row, formSubj) = entry

        // Handle "আসি / আছি" carefully: if subject is আমি and movement locative is used ("আমি আসি"), don't force "আছি" unless state/adjective cues exist
        if (row.first == "আসি" && subject == PersonSubject.FIRST) {
            val hasStateCue = clauseWords.any { it in setOf("ভালো", "ভাল", "কেমন", "খারাপ", "ব্যস্ত", "ঠিক") }
            if (!hasStateCue) return null
        }
        // Similarly "আপনি কেমন আসো" -> "আপনি কেমন আছেন"
        if (row.first == "আসি" && subject == PersonSubject.SECOND_HON &&
            clauseWords.any { it in setOf("কেমন", "কই", "কোথায়", "ভালো", "ভাল") }
        ) {
            return "আছেন"
        }

        // Preserve acceptable spelling variants when the person already agrees (e.g. "সে করল" or "সে করলো")
        if (formSubj == subject && verb in thirdPersonPastVariantPairs) {
            return verb
        }

        return formForSubject(row, subject)
    }

    private fun formForSubject(row: VerbConjugationRow, subject: PersonSubject): String = when (subject) {
        PersonSubject.FIRST -> row.first
        PersonSubject.SECOND_FAM -> row.secondFam
        PersonSubject.SECOND_HON -> row.secondHon
        PersonSubject.SECOND_INT -> row.secondInt
        PersonSubject.THIRD_ORD -> row.thirdOrd
        PersonSubject.THIRD_HON -> row.thirdHon
    }

    private fun convertBanglishSpans(
        text: String,
        corrections: MutableList<BanglaTextCorrection>,
    ): String {
        val regex = Regex("[A-Za-z0-9.,?!;:'\"()\\s]+")
        val hasExistingBangla = containsBanglaScript(text)
        val sb = StringBuilder(text.length)
        var lastEnd = 0

        for (match in regex.findAll(text)) {
            sb.append(text, lastEnd, match.range.first)
            val segment = match.value
            val alphaTokens = segment.trim()
                .split(Regex("\\s+"))
                .map { it.trim('.', ',', '?', '!', ';', ':', '"', '\'', '(', ')').lowercase() }
                .filter { tok -> tok.any { it in 'a'..'z' } }

            val shouldConvert = if (alphaTokens.isEmpty()) {
                false
            } else {
                looksLikeBanglishSpan(alphaTokens, hasExistingBangla)
            }

            if (shouldConvert) {
                val leadWs = segment.takeWhile { it.isWhitespace() }
                val trailWs = segment.takeLastWhile { it.isWhitespace() }
                val core = segment.trim()
                val decoded = BanglaPhoneticEngine.decodePhrase(core, preserveMixedEnglish = true).bestText
                if (decoded.isNotEmpty() && decoded != core) {
                    corrections.add(
                        BanglaTextCorrection(
                            original = core,
                            replacement = decoded,
                            kind = BanglaCorrectionKind.PHONETIC_CONVERSION,
                            reason = "ফোনেটিক থেকে বাংলা রূপান্তর",
                        )
                    )
                    sb.append(leadWs).append(decoded).append(trailWs)
                } else {
                    sb.append(segment)
                }
            } else {
                sb.append(segment)
            }
            lastEnd = match.range.last + 1
        }
        sb.append(text, lastEnd, text.length)
        return sb.toString()
    }

    private fun looksLikeBanglishSpan(alphaTokens: List<String>, contextHasBangla: Boolean): Boolean {
        var strongBanglishHits = 0
        var pureEnglishHits = 0

        for (tok in alphaTokens) {
            if (tok in banglishSignalTokens) {
                strongBanglishHits++
                continue
            }
            val isEnglishCue = tok in englishFunctionCues
            val isValidEnglish = isEnglishCue ||
                EnglishSuggestionEngine.suggest(tok, emptyList(), false).wordState == EnglishWordState.CORRECT_WORD
            val isBanglaLex = BanglaLexicon.aliasIndex[tok]?.any { ' ' !in it.bangla && it.weight >= 75 } == true

            when {
                isBanglaLex && !isValidEnglish -> strongBanglishHits++
                isValidEnglish -> pureEnglishHits++
            }
        }

        if (strongBanglishHits == 0) {
            return contextHasBangla && alphaTokens.any {
                BanglaLexicon.aliasIndex[it]?.any { e -> ' ' !in e.bangla && e.weight >= 85 } == true
            } && pureEnglishHits == 0
        }
        if (!contextHasBangla && pureEnglishHits > strongBanglishHits * 2) return false
        return true
    }

    private fun splitPunctuation(token: String): Triple<String, String, String> {
        var start = 0
        var end = token.length
        val punctChars = setOf('।', '.', ',', '?', '!', ';', ':', '"', '\'', '(', ')', '“', '”', '‘', '’')
        while (start < end && token[start] in punctChars) start++
        while (end > start && token[end - 1] in punctChars) end--
        return Triple(
            token.substring(0, start),
            token.substring(start, end),
            token.substring(end),
        )
    }

    private fun findClauseOrWindowStart(nonWs: String, maxWords: Int): Int {
        var idx = nonWs.length - 1
        var wordsSeen = 0
        while (idx >= 0) {
            val ch = nonWs[idx]
            if (ch == '।' || ch == '\n') {
                return idx + 1
            }
            if (ch.isWhitespace()) {
                wordsSeen++
                if (wordsSeen >= maxWords) return idx + 1
            }
            idx--
        }
        return 0
    }

    private fun editDistance1(a: String, b: String): Boolean {
        val la = a.length
        val lb = b.length
        if (kotlin.math.abs(la - lb) > 1) return false
        var i = 0
        var j = 0
        var diffs = 0
        while (i < la && j < lb) {
            if (a[i] == b[j]) {
                i++
                j++
            } else {
                diffs++
                if (diffs > 1) return false
                if (la > lb) i++
                else if (lb > la) j++
                else {
                    i++
                    j++
                }
            }
        }
        if (i < la || j < lb) diffs++
        return diffs == 1
    }

    private fun containsBanglaScript(text: String): Boolean =
        text.any { it in '\u0980'..'\u09FF' }
}
