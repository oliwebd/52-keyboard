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
 * Lightweight live fix suggestion for the trailing clause before cursor in IME.
 */
data class BanglaLiveFix(
    val replaceCharCount: Int,
    val originalSnippet: String,
    val replacement: String,
    val kind: BanglaCorrectionKind,
    val reason: String,
)

/**
 * On-device Bangla Academy (বাংলা একাডেমি প্রমিত বানান ও ব্যাকরণ) Spelling, Grammar,
 * and Phonetic Text Correction Engine for 52 Keyboard.
 *
 * Capabilities:
 * 1. Mixed Phonetic Roman (Banglish) -> Bangla conversion + proofreading.
 * 2. Bangla Academy orthography (ই/ঈ, উ/ঊ, ণত্ব-ষত্ব, রেফ দ্বিত্ব বর্জন, য/ব-ফলা, ৎ, বিসর্গ, ং/ঙ).
 * 3. Sadhu-to-Cholito consistency (গুরুচণ্ডালী দোষ সংশোধন) via dictionary & algorithmic suffix rules.
 * 4. Double plural & tautology removal (বাহুল্যদোষ বর্জন: সকল ছাত্রগণ -> সকল ছাত্র).
 * 5. Classifier & case attachment (বই গুলো -> বইগুলো, আমি কে -> আমাকে) + Verb-না splitting (জানিনা -> জানি না).
 * 6. Clause-wide Pronoun-Verb & Compound Subject agreement (আমি ও তুমি যাচ্ছি, আপনি কেমন আছেন?).
 * 7. Nominative/Genitive/Dative case fixes (আমি সাথে -> আমার সাথে, আমি দাও -> আমাকে দাও).
 * 8. Past-negative `-নি` (করেছি না -> করিনি), `কি` বনাম `কী`, contextual homophones, and punctuation spacing.
 */
object BanglaGrammarEngine {

    private enum class PersonSubject {
        FIRST,          // আমি, আমরা, (আমি ও তুমি)
        SECOND_FAM,     // তুমি, তোমরা, (তুমি ও সে)
        SECOND_HON,     // আপনি, আপনারা, (আপনি ও তিনি)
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
        VerbConjugationRow("ফিরছি", "ফিরছো", "ফিরছেন", "ফিরছিস", "ফিরছে", "ফিরছেন"),
        VerbConjugationRow("হাসছি", "হাসছো", "হাসছেন", "হাসছিস", "হাসছে", "হাসছেন"),
        VerbConjugationRow("কাঁদছি", "কাঁদছো", "কাঁদছেন", "কাঁদছিস", "কাঁদছে", "কাঁদছেন"),
        VerbConjugationRow("উঠছি", "উঠছো", "উঠছেন", "উঠছিস", "উঠছে", "উঠছেন"),
        VerbConjugationRow("ডাকছি", "ডাকছো", "ডাকছেন", "ডাকছিস", "ডাকছে", "ডাকছেন"),
        VerbConjugationRow("জানাচ্ছি", "জানাচ্ছো", "জানাচ্ছেন", "জানাচ্ছিস", "জানাচ্ছে", "জানাচ্ছেন"),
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
        VerbConjugationRow("ফিরি", "ফেরো", "ফেরেন", "ফিরিস", "ফেরে", "ফেরেন"),
        VerbConjugationRow("ডাকি", "ডাকো", "ডাকেন", "ডাকিস", "ডাকে", "ডাকেন"),
        VerbConjugationRow("মানি", "মানো", "মানেন", "মানিস", "মানে", "মানেন"),
        VerbConjugationRow("জানাই", "জানাও", "জানান", "জানাস", "জানায়", "জানান"),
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
        VerbConjugationRow("বুঝবো", "বুঝবা", "বুঝবেন", "বুঝবি", "বুঝবে", "বুঝবেন"),
        VerbConjugationRow("শিখবো", "শিখবা", "শিখবেন", "শিখবি", "শিখবে", "শিখবেন"),
        VerbConjugationRow("ফিরবো", "ফিরবা", "ফিরবেন", "ফিরবি", "ফিরবে", "ফিরবেন"),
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
        VerbConjugationRow("ফিরেছি", "ফিরেছো", "ফিরেছেন", "ফিরেছিস", "ফিরেছে", "ফিরেছেন"),
        VerbConjugationRow("শিখেছি", "শিখেছো", "শিখেছেন", "শিখেছিস", "শিখেছে", "শিখেছেন"),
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
        VerbConjugationRow("ভাবলাম", "ভাবলে", "ভাবলেন", "ভাবলি", "ভাবলো", "ভাবলেন"),
        VerbConjugationRow("শিখলাম", "শিখলে", "শিখলেন", "শিখলি", "শিখলো", "শিখলেন"),
        VerbConjugationRow("ফিরলাম", "ফিরলে", "ফিরলেন", "ফিরলি", "ফিরলো", "ফিরলেন"),
        // Past continuous
        VerbConjugationRow("ছিলাম", "ছিলে", "ছিলেন", "ছিলি", "ছিল", "ছিলেন"),
        VerbConjugationRow("করছিলাম", "করছিলে", "করছিলেন", "করছিলি", "করছিল", "করছিলেন"),
        VerbConjugationRow("যাচ্ছিলাম", "যাচ্ছিলে", "যাচ্ছিলেন", "যাচ্ছিলি", "যাচ্ছিল", "যাচ্ছিলেন"),
        VerbConjugationRow("আসছিলাম", "আসছিলে", "আসছিলেন", "আসছিলি", "আসছিল", "আসছিলেন"),
        VerbConjugationRow("বলছিলাম", "বলছিলে", "বলছিলেন", "বলছিলি", "বলছিল", "বলছিলেন"),
        VerbConjugationRow("দেখছিলাম", "দেখছিলে", "দেখছিলেন", "দেখছিলি", "দেখছিল", "দেখছিলেন"),
        VerbConjugationRow("ভাবছিলাম", "ভাবছিলে", "ভাবছিলেন", "ভাবছিলি", "ভাবছিল", "ভাবছিলেন"),
        VerbConjugationRow("পড়ছিলাম", "পড়ছিলে", "পড়ছিলেন", "পড়ছিলি", "পড়ছিল", "পড়ছিলেন"),
        VerbConjugationRow("লিখছিলাম", "লিখছিলে", "লিখছিলেন", "লিখছিলি", "লিখছিল", "লিখছিলেন"),
        VerbConjugationRow("খুঁজছিলাম", "খুঁজছিলে", "খুঁজছিলেন", "খুঁজছিলি", "খুঁজছিল", "খুঁজছিলেন"),
        VerbConjugationRow("শুনছিলাম", "শুনছিলে", "শুনছিলেন", "শুনছিলি", "শুনছিল", "শুনছিলেন"),
        VerbConjugationRow("থাকছিলাম", "থাকছিলে", "থাকছিলেন", "থাকছিলি", "থাকছিল", "থাকছিলেন"),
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
        "ভাবল" to "ভাবলো",
        "শিখল" to "শিখলো",
        "ফিরল" to "ফিরলো",
        "ছিলো" to "ছিল",
        "করছিলো" to "করছিল",
        "যাচ্ছিলো" to "যাচ্ছিল",
        "আসছিলো" to "আসছিল",
        "বলছিলো" to "বলছিল",
        "দেখছিলো" to "দেখছিল",
        "ভাবছিলো" to "ভাবছিল",
        "পড়ছিলো" to "পড়ছিল",
        "লিখছিলো" to "লিখছিল",
        "খুঁজছিলো" to "খুঁজছিল",
        "শুনছিলো" to "শুনছিল",
        "থাকছিলো" to "থাকছিল",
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

    // Verbs restricted from appearing with a bare nominative "আমি" without objective বিভক্তি ("আমাকে")
    private val imperativeDirectedSecondPersonVerbs = setOf(
        "দাও", "দিন", "বলো", "বলুন", "দেখাও", "দেখান", "পাঠাও", "পাঠান", "জানাও", "জানান", "ডাকো", "ডাকুন",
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
        "তিরষ্কার" to "তিরস্কার",
        "বহিস্কার" to "বহিষ্কার",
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
        "একটুু" to "একটু",
        "সখাল" to "সকাল",
        "শকাল" to "সকাল",
        "রাত্রী" to "রাত্রি",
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
        val merged = HashMap<String, String>(1024)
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

    private val objectivePronouns: Map<String, String> = mapOf(
        "আমি" to "আমাকে",
        "আমরা" to "আমাদেরকে",
        "তুমি" to "তোমাকে",
        "তোমরা" to "তোমাদেরকে",
        "আপনি" to "আপনাকে",
        "আপনারা" to "আপনাদেরকে",
        "তুই" to "তোকে",
        "তোরা" to "তোদেরকে",
        "সে" to "তাকে",
        "তারা" to "তাদেরকে",
        "ও" to "ওকে",
        "ওরা" to "ওদেরকে",
        "তিনি" to "তাঁকে",
    )

    private val genitiveFollowers = setOf(
        "সাথে", "সঙ্গে", "কাছে", "জন্য", "জন্যে", "দরকার", "প্রয়োজন",
        "মনে", "পছন্দ", "নাম", "মতো", "বাসা", "বাড়ি", "অফিস", "মোবাইল", "ফোন",
        "ব্যাপারে", "বিষয়ে", "সম্পর্কে", "বিরুদ্ধে", "বদলে", "পরিবর্তে", "অপেক্ষায়",
        "সামনে", "পিছনে", "পেছনে", "পাশে", "ভেতরে", "ভিতরে", "বাইরে", "দ্বারা", "কর্তৃক",
        "কারণে", "ঠিকানা", "জন্মদিন", "অবস্থা",
    )

    // Past-perfect verb + "না" -> grammatical negative "-নি" ("করেছি না" -> "করিনি")
    private val pastNegativeReplacements: Map<String, String> = mapOf(
        "করেছি" to "করিনি", "করেছো" to "করোনি", "করেছেন" to "করেননি", "করেছে" to "করেনি",
        "হয়েছি" to "হইনি", "হয়েছো" to "হওনি", "হয়েছে" to "হয়নি", "হয়েছেন" to "হননি",
        "গিয়েছি" to "যাইনি", "গেছি" to "যাইনি", "গিয়েছো" to "যাওনি", "গেছো" to "যাওনি",
        "গিয়েছে" to "যায়নি", "গেছে" to "যায়নি", "গিয়েছেন" to "যাননি",
        "এসেছি" to "আসিনি", "আইছি" to "আসিনি", "এসেছো" to "আসোনি", "এসেছে" to "আসেনি", "এসেছেন" to "আসেননি",
        "বলেছি" to "বলিনি", "বলেছো" to "বলোনি", "বলেছে" to "বলেনি", "বলেছেন" to "বলেননি",
        "দেখেছি" to "দেখিনি", "দেখেছো" to "দেখোনি", "দেখেছে" to "দেখেনি", "দেখেছেন" to "দেখেননি",
        "খেয়েছি" to "খাইনি", "খাইছি" to "খাইনি", "খেয়েছো" to "খাওনি", "খেয়েছে" to "খায়নি", "খেয়েছেন" to "খাননি",
        "পেয়েছি" to "পাইনি", "পাইছি" to "পাইনি", "পেয়েছো" to "পাওনি", "পেয়েছে" to "পায়নি", "পেয়েছেন" to "পাননি",
        "দিয়েছি" to "দিইনি", "দিছি" to "দিইনি", "দিয়েছো" to "দাওনি", "দিয়েছে" to "দেয়নি", "দিয়েছেন" to "দেননি",
        "নিয়েছি" to "নিইনি", "নিছি" to "নিইনি", "নিয়েছো" to "নাওনি", "নিয়েছে" to "নেয়নি", "নিয়েছেন" to "নেননি",
        "পেরেছি" to "পারিনি", "পেরেছো" to "পারোনি", "পেরেছে" to "পারেনি", "পেরেছেন" to "পারেননি",
        "জেনেছি" to "জানিনি", "জেনেছো" to "জানোনি", "জেনেছে" to "জানেনি", "জেনেছেন" to "জানেননি",
        "শুনেছি" to "শুনিনি", "শুনেছো" to "শোনোনি", "শুনেছে" to "শুনেনি", "শুনেছেন" to "শোনেননি",
        "বুঝেছি" to "বুঝিনি", "বুঝেছো" to "বোঝোনি", "বুঝেছে" to "বুঝেনি", "বুঝেছেন" to "বোঝেননি",
        "পড়েছি" to "পড়িনি", "পড়েছো" to "পড়োনি", "পড়েছে" to "পড়েনি", "পড়েছেন" to "পড়েননি",
        "লিখেছি" to "লিখিনি", "লিখেছো" to "লিখোনি", "লিখেছে" to "লিখেনি", "লিখেছেন" to "লিখেননি",
        "রেখেছি" to "রাখিনি", "রেখেছো" to "রাখোনি", "রেখেছে" to "রাখেনি", "রেখেছেন" to "রাখেননি",
        "পাঠিয়েছি" to "পাঠাইনি", "পাঠিয়েছো" to "পাঠাওনি", "পাঠিয়েছে" to "পাঠায়নি", "পাঠিয়েছেন" to "পাঠাননি",
        "বসেছি" to "বসিনি", "বসেছো" to "বসোনি", "বসেছে" to "বসেনি", "বসেছেন" to "বসেননি",
        "উঠেছি" to "উঠিনি", "উঠেছো" to "ওঠোনি", "উঠেছে" to "ওঠেনি",
        "ঘুমিয়েছি" to "ঘুমাইনি", "ঘুমিয়েছো" to "ঘুমাওনি", "ঘুমিয়েছে" to "ঘুমায়নি",
        "কিনেছি" to "কিনিনি", "কিনেছো" to "কিনোনি", "কিনেছে" to "কিনেনি",
        "ভেবেছি" to "ভাবিনি", "ভেবেছো" to "ভাবোনি", "ভেবেছে" to "ভাবেনি",
        "চেয়েছি" to "চাইনি", "চেয়েছো" to "চাওনি", "চেয়েছে" to "চায়নি",
        "হারিয়েছি" to "হারাইনি", "হারিয়েছে" to "হারায়নি",
        "খুঁজেছি" to "খুঁজিনি", "খুঁজেছো" to "খোঁজোনি", "খুঁজেছে" to "খোঁজেনি",
        "জানিয়েছি" to "জানাইনি", "জানিয়েছো" to "জানাওনি", "জানিয়েছে" to "জানায়নি",
        "ডেকেছি" to "ডাকিনি", "ডেকেছো" to "ডাকোনি", "ডেকেছে" to "ডাকেনি",
        "শিখেছি" to "শিখিনি", "শিখেছো" to "শেখোনি", "শিখেছে" to "শেখেনি",
        "ফিরেছি" to "ফিরিনি", "ফিরেছো" to "ফেরোনি", "ফিরেছে" to "ফেরেনি",
    )

    // Determiners & plural-marked nouns for Bangla Academy বাহুল্যদোষ (double plural) prevention
    private val pluralDeterminers = setOf(
        "সকল", "সব", "সবগুলো", "সমস্ত", "অনেক", "অনেকগুলো", "বহু",
        "একাধিক", "অসংখ্য", "নানান", "বিভিন্ন", "কতিপয়", "যাবতীয়",
    )

    private val redundantPluralNounsMap: Map<String, String> = mapOf(
        "ছাত্ররা" to "ছাত্র",
        "ছাত্রেরা" to "ছাত্র",
        "ছাত্রীরা" to "ছাত্রী",
        "শিক্ষকরা" to "শিক্ষক",
        "শিক্ষকেরা" to "শিক্ষক",
        "মানুষেরা" to "মানুষ",
        "মানুষরা" to "মানুষ",
        "লোকেরা" to "লোক",
        "লোকজনরা" to "লোকজন",
        "ছেলেরা" to "ছেলে",
        "মেয়েরা" to "মেয়ে",
        "বন্ধুরা" to "বন্ধু",
        "শিশুরা" to "শিশু",
        "নারীরা" to "নারী",
        "ভাইয়েরা" to "ভাই",
        "বোনেরা" to "বোন",
        "নাগরিকরা" to "নাগরিক",
        "কর্মীরা" to "কর্মী",
        "পাখিরা" to "পাখি",
        "গাছেরা" to "গাছ",
        "তথ্যগুলো" to "তথ্য",
        "বইগুলো" to "বই",
        "কথাগুলো" to "কথা",
        "মানুষগুলো" to "মানুষ",
        "ছেলেমেয়েরা" to "ছেলেমেয়ে",
    )

    private val redundantPluralSuffixes = listOf("মণ্ডলী", "সমূহ", "গুলো", "গুলা", "বৃন্দ", "গণ")

    private val attachablePluralSuffixes = setOf("গুলো", "গুলা", "সমূহ", "গণ", "বৃন্দ")
    private val attachableClassifierWords = setOf("টা", "টি", "খানা", "খানি", "জন")
    private val numberWordsForClassifier = setOf(
        "এক", "দুই", "তিন", "চার", "পাঁচ", "ছয়", "সাত", "আট", "নয়", "দশ", "শত", "হাজার",
    )
    private val nounWordsForClassifier = setOf(
        "বই", "কাজ", "কথা", "সময়", "ফোন", "দিন", "রাত", "বছর", "মাস", "সপ্তাহ", "ঘণ্টা", "মিনিট",
        "বাড়ি", "গাড়ি", "ছেলে", "মেয়ে", "মানুষ", "লোক", "বন্ধু", "ভাই", "বোন", "সমস্যা",
        "প্রশ্ন", "উত্তর", "ছবি", "খবর", "নাম", "জায়গা", "বিষয়", "ব্যাপার", "কাগজ", "কলম",
    )

    private val noSplitNaWords = setOf(
        "কিনা", "হাসিনা", "মদিনা", "সকিনা", "জানা", "মানা", "আনা", "শোনা", "টানা", "হানা",
        "কানা", "ডানা", "ছানা", "বিনা", "সিনা", "রিনা", "মিনা", "টিনা", "নিনা", "হিনা",
        "ঘটনা", "ভাবনা", "কল্পনা", "প্রার্থনা", "ঘোষণা", "সান্ত্বনা", "বেদনা", "যন্ত্রণা", "চেতনা",
        "রচনা", "তুলনা", "আলোচনা", "সমালোচনা", "বিবেচনা", "প্রবঞ্চনা", "রঙ্গনা", "অঙ্গনা",
    )

    private val sadhuInfinitiveStems = setOf(
        "চল", "খেল", "হাঁট", "হাস", "কাঁদ", "ডাক", "মান", "ফির", "লিখ", "পড়", "দেখ", "শুন", "বল", "রাখ", "ভাব",
    )

    private val sadhuContinuousStems = setOf(
        "চল", "খেল", "হাঁট", "হাস", "কাঁদ", "ডাক", "ফির", "লিখ", "পড়", "দেখ", "শুন", "বল", "থাক", "বস", "খুঁজ", "ভাব",
    )

    private val sadhuAkarContinuousStems = setOf(
        "পাঠা", "বানা", "ঘুমা", "জানা", "বেড়া", "সাজা", "হারা", "চালা", "দেখা",
    )

    private val rephDoubleRegex = Regex("র্([\u0995-\u09B9\u09DC-\u09DF])\u09CD\\1")

    private val duplicateFunctionWords = setOf(
        "এবং", "কিন্তু", "কারণ", "তাই", "অথবা", "যদি", "তাহলে", "নাকি", "না",
    )

    private val interrogativeWords = setOf(
        "কেমন", "কোথায়", "কই", "কেন", "কখন", "কবে", "কত", "কিভাবে", "কীভাবে",
        "কাকে", "কোনটা", "কিসে", "কীসের", "নাকি", "কিনা",
    )

    private val openEndedWhFollowNouns = setOf(
        "অবস্থা", "খবর", "ব্যাপার", "সমস্যা", "কারণ", "কথা", "কাজ", "নাম", "দরকার", "প্রয়োজন", "ধরনের", "রকম",
    )

    private val openEndedWhFollowVerbs = setOf(
        "হয়েছে", "হলো", "হয়েছিল", "হবে", "করছো", "করছেন", "করছে", "করছিস", "করতেছো", "করতেছি",
        "করলে", "করলেন", "করলো", "করবে", "করবা", "করবেন", "বলছো", "বলছেন", "বললে", "বললেন",
        "ভাবছো", "ভাবছেন", "চাইছো", "চান", "লিখছো", "পড়ছো", "দেখছো", "জানতে",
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
        "naki", "kina", "eita", "oita", "sheta", "eta", "ota", "seta", "ei", "oi", "sei",
        "kivabe", "kibhabe", "kokhon", "kobe", "koto", "kake", "kar", "kader",
        "bujhla", "bujhlen", "dekhsi", "dekchi", "dekhbo", "dekhba", "bolsi", "bolci", "bolbo", "bolba",
        "shunsi", "shunchi", "shunbo", "ashbo", "khujsi", "khujchi", "pathaisi", "pathabo", "pathao",
        // Bangla Academy / standard discourse cues
        "sokol", "sob", "somosto", "manush", "manushra", "chhatro", "chhatrora", "shikkhok",
        "poriskar", "porishkar", "puroskar", "puroshkar", "sorkari", "joruri", "dorkari", "shohid",
        "bhobishyot", "vobishot", "bhobishot", "hothat", "orthat", "biddut", "sakkhat", "durniti",
        "ashirbad", "shikkha", "bidyaloy", "biswobidyaloy", "bangla", "bangali", "bangladesh",
        "tahar", "tahara", "tahake", "tader", "koritese", "koritechi", "koritesilam", "jaitesilam",
        "amaderke", "tomaderke", "boigulo", "boichitro", "soujonyo", "durghotona", "durobostha",
        // Academic, research, BCS & chatting Banglish cues
        "gobeshona", "bisleshon", "bishleshon", "mulyayon", "mulyaon", "porjalochona", "uposthapona",
        "porisongkhyan", "somikkha", "byakhya", "bakkha", "odhyoyon", "odhoyon", "bastobayon",
        "sohojogita", "protijogita", "upojogita", "oitihasik", "bhougolik", "rajnoitik", "orthonoitik",
        "samajik", "boigyanik", "antorjatik", "sangbidhanik", "pratisthanik", "byabosthapona",
        "proshasonik", "unnoyon", "ogrogoti", "prostabona", "uposonghar", "bhumika", "vumika",
        "tothosutro", "gronthoponji", "porishisto", "onucched", "probondho", "boishishto", "karjokrom",
        "karjokor", "poddhoti", "prokriya", "tatporjo", "guruttopurno", "sorbojonin", "tulanamulok",
        "dharabahikota", "songshlishto", "drishtanto", "drishtibhongi", "drishtikon", "srijonshil",
        "tekshoi", "shikkhabid", "shikkhakrom", "pathyokrom", "byaboharik", "niropekkhota",
        "jobabdihita", "jotharthota", "prasongik", "onibarjo", "protibondhokota", "simaboddhota",
        "proggapon", "bigyopti", "somaborton", "mandondo", "potobhumi", "poriprekkhit", "prekkhapot",
        "ullekhjoggo", "uporjukto", "nimnolikhito", "jothakrome", "otoeb", "sutrang", "shutorang",
        "sorbopori", "porisheshe", "santona", "shantona", "somichin", "mumurshu", "shashwoto",
        "nyunotom", "nunnotom", "ucchwas", "monishi", "protidondita", "buddhijibi", "karjaboli",
        "niyomaboli", "shortaboli", "bibhishika", "akankha", "duruho", "bipojjonok", "byakoron",
        "ongikar", "obhinondon", "ovinondon", "shuvechha", "shubhechha", "onekkhon", "jonmodin",
        "khaisi", "khaiso", "khaise", "ghumaise", "ghumaisi", "ghumaitesi", "jaitesi", "jastesi",
        "astesi", "hoitese", "kortesi", "kortese", "boltesi", "boltese", "dekhtesi", "dekhtese",
        "shuntesi", "shuntese", "portesi", "portese", "likhtesi", "likhtese", "bujhtesi", "bujtesi",
        "pathaisi", "pathaise", "banaisi", "banaise", "rakhsi", "rakhse", "jansi", "janse",
    )

    private val englishFunctionCues = setOf(
        "the", "is", "are", "was", "were", "have", "has", "had", "will", "would", "can", "could",
        "should", "this", "that", "these", "those", "with", "from", "about", "because", "please",
        "thank", "hello", "how", "what", "when", "where", "which", "your", "their", "our",
    )

    /**
     * Fast single-word Bangla Academy canonicalization hook used during phonetic transliteration.
     * Preserves common valid homophones; repairs known orthography mistakes and Reph double-consonants.
     */
    fun canonicalizeWordIfMisspelled(word: String): String? {
        if (word.isEmpty() || !containsBanglaScript(word)) return null
        val norm = normalizeUnicodeBangla(word)
        val rephFixed = fixRephDoubling(norm)
        if (rephFixed != norm) return rephFixed
        spellingCorrections[norm]?.let { fixed ->
            if (' ' !in fixed) return fixed
        }
        return null
    }

    /**
     * Lightweight check indicating whether text before cursor contains detectable spelling/grammar issues.
     */
    fun hasGrammarIssues(textBeforeCursor: String): Boolean {
        if (textBeforeCursor.isBlank()) return false
        return detectLatestFix(textBeforeCursor) != null ||
            proofread(textBeforeCursor.takeLast(240), convertPhoneticRoman = false).hasChanges
    }

    /**
     * Full-text proofreading:
     * - Automatically converts Roman phonetic Bangla spans when [convertPhoneticRoman] is true
     *   and the span is detected as Banglish (never corrupts pure English prose).
     * - Applies Unicode Bangla normalization, Bangla Academy spelling rules, Sadhu-to-Cholito
     *   consistency, double plural & tautology removal, pronoun-verb agreement, pronoun case/bibhokti,
     *   past-negative `-নি`, `কি`/`কী` distinction, contextual homophones, and punctuation spacing.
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

        // Step 1: Convert Roman phonetic Bangla spans & normalize Unicode + punctuation spacing
        var workingText = normalizeUnicodeBangla(inputText)
        if (convertPhoneticRoman) {
            workingText = convertBanglishSpans(workingText, corrections)
        }
        workingText = normalizeBanglaPunctuationSpacing(workingText, corrections)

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

        // Step 3: Word-level Bangla Academy spelling + Reph doubling + Sadhu verb conversion + fuzzy typo fixes
        for (i in words.indices) {
            val w = words[i]
            if (w.isEmpty() || !containsBanglaScript(w)) continue
            val spellResult = correctSingleWordSpellingWithReason(w)
            if (spellResult != null && spellResult.first != w) {
                val (fixed, reason) = spellResult
                corrections.add(
                    BanglaTextCorrection(
                        original = w,
                        replacement = fixed,
                        kind = BanglaCorrectionKind.SPELLING,
                        reason = reason,
                    )
                )
                if (' ' in fixed) {
                    val splitParts = fixed.split(' ')
                    words[i] = splitParts.first()
                    // Handle 2-word split (e.g. "জানিনা" -> "জানি না") cleanly by joining as replacement text token
                    if (splitParts.size == 2) {
                        words[i] = fixed
                    }
                } else {
                    words[i] = fixed
                }
            }
        }

        // Re-expand any 2-word split tokens (e.g. "জানি না" or "পারবো না") before contextual passes
        val expandedRaw = ArrayList<String>(words.size + 4)
        val expandedLead = ArrayList<String>(words.size + 4)
        val expandedTrail = ArrayList<String>(words.size + 4)
        for (i in words.indices) {
            val w = words[i]
            if (' ' in w) {
                val parts = w.split(' ').filter { it.isNotEmpty() }
                parts.forEachIndexed { idx, part ->
                    expandedRaw.add(part)
                    expandedLead.add(if (idx == 0) leadingPuncts[i] else "")
                    expandedTrail.add(if (idx == parts.lastIndex) trailingPuncts[i] else "")
                }
            } else {
                expandedRaw.add(w)
                expandedLead.add(leadingPuncts[i])
                expandedTrail.add(trailingPuncts[i])
            }
        }
        val mWords = expandedRaw.toTypedArray()
        val mLead = expandedLead.toTypedArray()
        val mTrail = expandedTrail.toTypedArray()

        // Step 4: Clause-level grammar, compound attachment, double-plural removal, case, verb agreement & punctuation
        var activeSubject: PersonSubject? = null
        var clauseStartIdx = 0
        val toRemove = HashSet<Int>()

        for (i in mWords.indices) {
            if (i in toRemove) continue
            val w = mWords[i]
            if (w.isEmpty()) continue

            val prevIdx = (i - 1 downTo 0).firstOrNull { it !in toRemove && mWords[it].isNotEmpty() }
            val prevWord = prevIdx?.let { mWords[it] }
            val prevTrail = prevIdx?.let { mTrail[it] } ?: ""

            // Reset clause subject at sentence boundaries or subordinating conjunctions
            if (prevTrail.any { it == '।' || it == '.' || it == '?' || it == '!' || it == ',' || it == ';' } ||
                w in setOf("কিন্তু", "তাই", "কারণ", "অথবা", "তবে", "নতুবা", "যদিও")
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

            // 4b. Double plural removal (বাহুল্যদোষ: "সকল ছাত্রগণ" -> "সকল ছাত্র", "সব মানুষেরা" -> "সব মানুষ")
            if (prevIdx != null && prevTrail.isEmpty() && prevWord in pluralDeterminers) {
                val strippedSingular = stripRedundantPluralSuffix(w)
                if (strippedSingular != null && strippedSingular != w) {
                    corrections.add(
                        BanglaTextCorrection(
                            original = "$prevWord $w",
                            replacement = "$prevWord $strippedSingular",
                            kind = BanglaCorrectionKind.GRAMMAR,
                            reason = "বাহুল্যদোষ বর্জন (দ্বৈত বহুবচন): $prevWord $strippedSingular",
                        )
                    )
                    mWords[i] = strippedSingular
                }
            }

            val wordAfterPlural = mWords[i]

            // 4c. Multi-word compound, classifier, case attachment, & redundancy fixes
            if (prevIdx != null && prevTrail.isEmpty()) {
                val merged = checkMultiWordFix(prevWord!!, wordAfterPlural, mWords.getOrNull(prevIdx - 1))
                if (merged != null) {
                    val (newPrev, newCur, reason, kind) = merged
                    corrections.add(
                        BanglaTextCorrection(
                            original = "$prevWord $wordAfterPlural",
                            replacement = if (newCur.isEmpty()) newPrev else "$newPrev $newCur",
                            kind = kind,
                            reason = reason,
                        )
                    )
                    mWords[prevIdx] = newPrev
                    if (newCur.isEmpty()) {
                        if (mTrail[i].isNotEmpty()) {
                            mTrail[prevIdx] = mTrail[i]
                        }
                        toRemove.add(i)
                        if (activeSubject == subjectByWord[prevWord] && newPrev !in subjectByWord) {
                            activeSubject = null
                        }
                        continue
                    } else {
                        mWords[i] = newCur
                    }
                }
            }

            val curWord = mWords[i]

            // 4d. Genitive case (বিভক্তি) check when nominative pronoun precedes postposition/possessed noun
            if (prevIdx != null && prevTrail.isEmpty() && curWord in genitiveFollowers) {
                val prevClean = mWords[prevIdx]
                val genitive = genitivePronouns[prevClean]
                if (genitive != null) {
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
                        mWords[prevIdx] = genitive
                        if (activeSubject == subjectByWord[prevClean]) {
                            activeSubject = null
                        }
                    }
                }
            }

            // 4e. Dative / Objective case before directed imperatives or transitive verbs
            // ("আমি দাও" -> "আমাকে দাও", "আমি তুমি ভালোবাসি" -> "আমি তোমাকে ভালোবাসি")
            if (prevIdx != null && prevTrail.isEmpty()) {
                val prevClean = mWords[prevIdx]
                if (prevClean == "আমি" && curWord in imperativeDirectedSecondPersonVerbs) {
                    corrections.add(
                        BanglaTextCorrection(
                            original = "আমি $curWord",
                            replacement = "আমাকে $curWord",
                            kind = BanglaCorrectionKind.GRAMMAR,
                            reason = "কর্ম ও সম্প্রদান কারক: আমাকে $curWord",
                        )
                    )
                    mWords[prevIdx] = "আমাকে"
                    activeSubject = null
                } else if (activeSubject != null && curWord in subjectByWord &&
                    prevClean !in setOf("ও", "এবং", "আর", "কিন্তু", "তবে", "যদি")
                ) {
                    // Second nominative pronoun in the same clause followed by a verb/action -> convert to objective "-কে"
                    val nextReal = (i + 1 until mWords.size).firstOrNull { it !in toRemove && mWords[it].isNotEmpty() }?.let { mWords[it] }
                    if (nextReal != null && (verbFormLookup.containsKey(nextReal) || nextReal in setOf("ভালোবাসি", "চিনি", "ডাকছি", "বলছি", "দেখছি", "খুঁজছি", "জানাই", "পাঠাচ্ছি"))) {
                        val objForm = objectivePronouns[curWord]
                        if (objForm != null && activeSubject != subjectByWord[curWord]) {
                            corrections.add(
                                BanglaTextCorrection(
                                    original = curWord,
                                    replacement = objForm,
                                    kind = BanglaCorrectionKind.GRAMMAR,
                                    reason = "কর্ম কারক (বিভক্তি): $objForm",
                                )
                            )
                            mWords[i] = objForm
                            continue
                        }
                    }
                }
            }

            // 4f. Past-perfect + "না" -> grammatical negative "-নি" ("করেছি না" -> "করিনি")
            if (prevIdx != null && prevTrail.isEmpty() && mWords[i] == "না") {
                val prevVerb = mWords[prevIdx]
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
                    mWords[prevIdx] = negForm
                    if (mTrail[i].isNotEmpty()) {
                        mTrail[prevIdx] = mTrail[i]
                    }
                    toRemove.add(i)
                    continue
                }
            }

            // 4g. Track explicit clause subject (including compound subjects like "আমি ও তুমি")
            val activeWordNow = mWords[i]
            val detectedSubj = subjectByWord[activeWordNow]
            if (detectedSubj != null) {
                val prevConj = prevWord
                val twoBackIdx = if (prevIdx != null) (prevIdx - 1 downTo 0).firstOrNull { it !in toRemove && mWords[it].isNotEmpty() } else null
                val twoBackWord = twoBackIdx?.let { mWords[it] }
                val firstSubj = if (prevConj in setOf("ও", "আর", "এবং") && twoBackWord != null) subjectByWord[twoBackWord] else null
                activeSubject = if (firstSubj != null) {
                    combineCompoundSubjects(firstSubj, detectedSubj)
                } else {
                    detectedSubj
                }
            } else if (activeWordNow in setOf("এবং") && activeSubject != null) {
                // Keep activeSubject across coordinating "এবং" unless a new subject overrides later
            }

            // 4h. Context homophone, "ভাল -> ভালো", & বাংলা একাডেমি "কি" বনাম "কী"
            val nextWord = (i + 1 until mWords.size).firstOrNull { it !in toRemove && mWords[it].isNotEmpty() }?.let { mWords[it] }
            if (prevIdx != null) {
                val pWord = mWords[prevIdx]
                if (pWord == "ভাল" && mWords[i] in setOf("আছি", "আছো", "আছে", "আছেন", "আছিস", "লাগছে", "লাগে", "থেকো", "থাকো", "হয়েছে")) {
                    corrections.add(
                        BanglaTextCorrection(
                            original = "ভাল",
                            replacement = "ভালো",
                            kind = BanglaCorrectionKind.SPELLING,
                            reason = "প্রমিত বানান: ভালো",
                        )
                    )
                    mWords[prevIdx] = "ভালো"
                } else if (mWords[i] == "ভাল" && pWord in setOf("খুব", "অনেক", "বেশ", "একদম", "আমি", "সব")) {
                    corrections.add(
                        BanglaTextCorrection(
                            original = "ভাল",
                            replacement = "ভালো",
                            kind = BanglaCorrectionKind.SPELLING,
                            reason = "প্রমিত বানান: ভালো",
                        )
                    )
                    mWords[i] = "ভালো"
                }

                val contextualHomophone = resolveContextualHomophone(
                    prevWord = mWords[prevIdx],
                    curWord = mWords[i],
                    nextWord = nextWord,
                    trailingPunct = mTrail[i],
                    subject = activeSubject,
                )
                if (contextualHomophone != null && contextualHomophone != mWords[i]) {
                    corrections.add(
                        BanglaTextCorrection(
                            original = mWords[i],
                            replacement = contextualHomophone,
                            kind = BanglaCorrectionKind.SPELLING,
                            reason = if (contextualHomophone == "কী") {
                                "বাংলা একাডেমি ব্যাকরণ: হ্যাঁ/না ব্যতীত প্রশ্নে 'কী'"
                            } else {
                                "প্রসঙ্গ অনুযায়ী সঠিক শব্দ: $contextualHomophone"
                            },
                        )
                    )
                    mWords[i] = contextualHomophone
                }
            } else {
                // Sentence-initial "কি" followed by open-ended WH noun/verb ("কি অবস্থা", "কি খবর", "কি হয়েছে") -> "কী"
                val initialHomophone = resolveContextualHomophone(
                    prevWord = "",
                    curWord = mWords[i],
                    nextWord = nextWord,
                    trailingPunct = mTrail[i],
                    subject = activeSubject,
                )
                if (initialHomophone != null && initialHomophone != mWords[i]) {
                    corrections.add(
                        BanglaTextCorrection(
                            original = mWords[i],
                            replacement = initialHomophone,
                            kind = BanglaCorrectionKind.GRAMMAR,
                            reason = "বাংলা একাডেমি ব্যাকরণ: হ্যাঁ/না ব্যতীত প্রশ্নে 'কী'",
                        )
                    )
                    mWords[i] = initialHomophone
                }
            }

            // 4i. Person-Verb Agreement (পুরুষ ও ক্রিয়া সঙ্গতি)
            val updatedWord = mWords[i]
            val subj = activeSubject
            if (subj != null) {
                val clauseSlice = (clauseStartIdx..i).filter { it !in toRemove }.map { mWords[it] }
                val agreedVerb = agreeVerbWithSubject(subj, updatedWord, clauseSlice)
                if (agreedVerb != null && agreedVerb != updatedWord) {
                    corrections.add(
                        BanglaTextCorrection(
                            original = updatedWord,
                            replacement = agreedVerb,
                            kind = BanglaCorrectionKind.GRAMMAR,
                            reason = "পুরুষ ও ক্রিয়া সঙ্গতি: $agreedVerb",
                        )
                    )
                    mWords[i] = agreedVerb
                }
            }

            // 4j. Question punctuation fix: interrogative clause ending with '।' -> '?'
            if (mTrail[i] == "।") {
                val clauseWords = (clauseStartIdx..i).filter { it !in toRemove }.map { mWords[it] }
                val hasQuestionCue = clauseWords.any { it in interrogativeWords } ||
                    (clauseWords.size >= 2 && clauseWords.last() in setOf("কি", "কী")) ||
                    (clauseWords.size in 2..5 && clauseWords.first() in setOf("কি", "কী")) ||
                    (clauseWords.size in 2..5 && clauseWords.getOrNull(1) in setOf("কি", "কী") && clauseWords.first() in subjectByWord) ||
                    ("কি" in clauseWords && "অবস্থা" in clauseWords) ||
                    ("কী" in clauseWords && "অবস্থা" in clauseWords) ||
                    ("কি" in clauseWords && "খবর" in clauseWords) ||
                    ("কী" in clauseWords && "খবর" in clauseWords)
                if (hasQuestionCue) {
                    corrections.add(
                        BanglaTextCorrection(
                            original = "${mWords[i]}।",
                            replacement = "${mWords[i]}?",
                            kind = BanglaCorrectionKind.PUNCTUATION,
                            reason = "প্রশ্নবোধক বাক্যে (?) ব্যবহার",
                        )
                    )
                    mTrail[i] = "?"
                }
            }
        }

        val rebuilt = buildString {
            var first = true
            for (i in mWords.indices) {
                if (i in toRemove) continue
                val tokenText = "${mLead[i]}${mWords[i]}${mTrail[i]}"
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
     * Fast incremental fix check for the active clause immediately preceding the cursor during live typing.
     * Scans back up to the nearest sentence boundary (up to 12 words) and computes a minimal replacement
     * spanning only the changed tail so multi-word subject-verb & double-plural fixes work accurately.
     */
    fun detectLatestFix(textBeforeCursor: String): BanglaLiveFix? {
        if (textBeforeCursor.isBlank()) return null
        val trailingWsLen = textBeforeCursor.length - textBeforeCursor.trimEnd().length
        val nonWs = textBeforeCursor.dropLast(trailingWsLen)
        if (nonWs.isEmpty()) return null

        val windowStart = findClauseOrWindowStart(nonWs, maxWords = 12)
        val clauseSnippet = nonWs.substring(windowStart).trimStart()
        if (clauseSnippet.isBlank()) return null

        // Convert Banglish only when no Bangla script is present yet in the clause (keeps English loanwords intact)
        val allowRoman = !containsBanglaScript(clauseSnippet)
        val proof = proofread(clauseSnippet, convertPhoneticRoman = allowRoman)
        if (!proof.hasChanges || proof.correctedText == clauseSnippet) return null

        // Shrink replacement to minimal common-word prefix diff so we replace as few characters as possible
        val origTokens = clauseSnippet.split(Regex("\\s+"))
        val newTokens = proof.correctedText.split(Regex("\\s+"))
        var commonPrefixTokens = 0
        val minTokens = minOf(origTokens.size, newTokens.size)
        while (commonPrefixTokens < minTokens - 1 &&
            origTokens[commonPrefixTokens] == newTokens[commonPrefixTokens]
        ) {
            commonPrefixTokens++
        }

        val skippedPrefixLen = if (commonPrefixTokens > 0) {
            // Find end index in clauseSnippet of the first commonPrefixTokens tokens + following whitespace
            var idx = 0
            var skipped = 0
            while (idx < clauseSnippet.length && skipped < commonPrefixTokens) {
                while (idx < clauseSnippet.length && !clauseSnippet[idx].isWhitespace()) idx++
                while (idx < clauseSnippet.length && clauseSnippet[idx].isWhitespace()) idx++
                skipped++
            }
            idx
        } else {
            0
        }

        val targetOriginal = clauseSnippet.substring(skippedPrefixLen)
        val targetReplacement = if (commonPrefixTokens > 0) {
            newTokens.drop(commonPrefixTokens).joinToString(" ")
        } else {
            proof.correctedText
        }

        if (targetOriginal.isEmpty() || targetOriginal == targetReplacement) return null

        val trailingWs = if (trailingWsLen > 0) textBeforeCursor.substring(textBeforeCursor.length - trailingWsLen) else ""
        val firstCorr = proof.corrections.lastOrNull() ?: proof.corrections.firstOrNull() ?: return null
        return BanglaLiveFix(
            replaceCharCount = targetOriginal.length + trailingWsLen,
            originalSnippet = targetOriginal,
            replacement = targetReplacement + trailingWs,
            kind = firstCorr.kind,
            reason = firstCorr.reason,
        )
    }

    /**
     * Live contextual grammar score adjustment for single-word candidate ranking inside [BanglaPhoneticEngine].
     */
    fun grammarVerbScoreAdjustment(clauseWords: List<String>, candidateBangla: String): Double {
        if (clauseWords.isEmpty()) return 0.0
        val subj = resolveClauseSubject(clauseWords) ?: return 0.0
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
     * Detects clause-level corrective phrases while typing the active word (used by [BanglaContextModel]).
     */
    fun detectInteractivePhraseCorrection(
        clauseWords: List<String>,
        prevRawToken: String?,
        currentCandidates: List<String>,
    ): String? {
        val prevCommittedWord = clauseWords.lastOrNull() ?: return null
        if (currentCandidates.isEmpty()) return null
        val prevRaw = prevRawToken?.lowercase()
        val topCur = currentCandidates.firstOrNull() ?: return null

        // "কে অবস্থা" -> "কি অবস্থা" (also "কী অবস্থা" offered cleanly)
        if (prevCommittedWord == "কে" && (prevRaw == "ke" || prevRaw == null) &&
            topCur in setOf("অবস্থা", "খবর", "করছো", "করতেছো", "ব্যাপার", "হয়েছে", "হলো")
        ) {
            return "কি $topCur"
        }

        // Check if prevCommittedWord + topCur triggers a clean grammar/bibhokti/past-negative/plural fix
        if (prevCommittedWord in pluralDeterminers) {
            val singular = stripRedundantPluralSuffix(topCur)
            if (singular != null && singular != topCur) {
                return "$prevCommittedWord $singular"
            }
        }
        val merged = checkMultiWordFix(prevCommittedWord, topCur, clauseWords.dropLast(1).lastOrNull())
        if (merged != null) {
            return if (merged.second.isEmpty()) merged.first else "${merged.first} ${merged.second}"
        }
        val genitive = if (topCur in genitiveFollowers) genitivePronouns[prevCommittedWord] else null
        if (genitive != null) {
            return "$genitive $topCur"
        }
        if (prevCommittedWord == "আমি" && topCur in imperativeDirectedSecondPersonVerbs) {
            return "আমাকে $topCur"
        }
        if (topCur == "না") {
            pastNegativeReplacements[prevCommittedWord]?.let { return it }
        }
        if (prevCommittedWord == "ভাল" && topCur in setOf("আছি", "আছো", "আছে", "আছেন", "লাগছে", "লাগে", "থেকো")) {
            return "ভালো $topCur"
        }

        // Clause-wide Subject + wrong verb person agreement on active word:
        // Only offer 1-word replace when `subject == prevCommittedWord` (so `replaceRecentWordCount = 1` stays exact!)
        // OR when `agreedVerb` differs cleanly on the immediate word:
        val subj = subjectByWord[prevCommittedWord]
        if (subj != null) {
            val fixedVerb = agreeVerbWithSubject(subj, topCur, clauseWords + topCur)
            if (fixedVerb != null && fixedVerb != topCur) {
                return "$prevCommittedWord $fixedVerb"
            }
        }
        return null
    }

    /**
     * Backward-compatible 2-word overload for callers passing only the immediate word.
     */
    fun detectInteractivePhraseCorrection(
        prevCommittedWord: String?,
        prevRawToken: String?,
        currentCandidates: List<String>,
    ): String? {
        val clause = if (prevCommittedWord != null) listOf(prevCommittedWord) else emptyList()
        return detectInteractivePhraseCorrection(clause, prevRawToken, currentCandidates)
    }

    /**
     * Normalizes malformed Bangla Unicode sequences (e.g. অ+া -> আ, double kars, decomposed য/ড/ঢ+nukta).
     */
    fun normalizeUnicodeBangla(text: String): String {
        if (text.none { it in '\u0980'..'\u09FF' }) return text
        return text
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
    }

    private fun fixRephDoubling(word: String): String =
        rephDoubleRegex.replace(word) { mr -> "র্${mr.groupValues[1]}" }

    private fun resolveClauseSubject(clauseWords: List<String>): PersonSubject? {
        var activeSubj: PersonSubject? = null
        for (idx in clauseWords.indices) {
            val w = clauseWords[idx]
            val s = subjectByWord[w]
            if (s != null) {
                val prev = clauseWords.getOrNull(idx - 1)
                val twoBack = clauseWords.getOrNull(idx - 2)
                val firstSubj = if (prev in setOf("ও", "আর", "এবং") && twoBack != null) subjectByWord[twoBack] else null
                activeSubj = if (firstSubj != null) combineCompoundSubjects(firstSubj, s) else s
            }
        }
        return activeSubj
    }

    private fun combineCompoundSubjects(first: PersonSubject, second: PersonSubject): PersonSubject {
        if (first == PersonSubject.FIRST || second == PersonSubject.FIRST) return PersonSubject.FIRST
        if (first == PersonSubject.SECOND_HON || second == PersonSubject.SECOND_HON) return PersonSubject.SECOND_HON
        if (first == PersonSubject.SECOND_FAM || second == PersonSubject.SECOND_FAM) return PersonSubject.SECOND_FAM
        if (first == PersonSubject.SECOND_INT || second == PersonSubject.SECOND_INT) return PersonSubject.SECOND_INT
        if (first == PersonSubject.THIRD_HON && second == PersonSubject.THIRD_HON) return PersonSubject.THIRD_HON
        return PersonSubject.THIRD_ORD
    }

    private val inflectedSpellingSuffixes = listOf(
        "গুলোতে", "গুলোর", "সমূহের", "ভাবে", "গুলো", "গুলা", "সমূহ", "মণ্ডলী",
        "দেরকে", "দের", "েরটা", "েরা", "রা", "ের", "তে", "কে", "টা", "টি", "য়ে", "য়", "র", "ে", "ই", "ও"
    )

    private fun correctSingleWordSpelling(word: String): String? =
        correctSingleWordSpellingWithReason(word)?.first

    private fun correctSingleWordSpellingWithReason(word: String): Pair<String, String>? {
        // 1. Reph double consonant reduction per Bangla Academy (সূর্য্য -> সূর্য, ধর্ম্ম -> ধর্ম)
        val rephFixed = fixRephDoubling(word)
        if (rephFixed != word) {
            val postLookup = spellingCorrections[rephFixed] ?: rephFixed
            return postLookup to "বাংলা একাডেমি (রেফ পরবর্তী দ্বিত্ব বর্জন): $postLookup"
        }

        // 2. Explicit Bangla Academy orthography & Sadhu->Cholito dictionary
        spellingCorrections[word]?.let { target ->
            val reason = when {
                target.endsWith(" না") && !word.endsWith(" না") -> "অব্যয় 'না' পৃথকীকরণ: $target"
                else -> "প্রমিত বানান: $target"
            }
            return target to reason
        }

        // 3. Algorithmic Sadhu verb -> Cholito verb conversion (গুরুচণ্ডালী দোষ)
        convertSadhuVerbToCholito(word)?.let { cholito ->
            return cholito to "গুরুচণ্ডালী বর্জন (সাধু → চলিত): $cholito"
        }

        // 4. Algorithmic present/future negative Verb+না separation ("থাকেনা" -> "থাকে না")
        splitAttachedVerbNegativeNa(word)?.let { split ->
            return split to "অব্যয় 'না' পৃথকীকরণ: $split"
        }

        if (word in redundantPluralNounsMap ||
            word in verbFormLookup ||
            word in subjectByWord ||
            thirdPersonPastVariantPairs.containsKey(word)
        ) {
            return null
        }

        // 5. Inflected word stem checks (always check misspelled stems BEFORE lexicon intact check)
        for (suffix in inflectedSpellingSuffixes) {
            if (word.length > suffix.length + 2 && word.endsWith(suffix)) {
                val stem = word.dropLast(suffix.length)
                val fixedStem = spellingCorrections[stem] ?: fixRephDoubling(stem).takeIf { it != stem }
                if (fixedStem != null && ' ' !in fixedStem &&
                    suffix in setOf("গুলোতে", "গুলোর", "ভাবে", "গুলো", "গুলা", "দের", "ের", "তে", "কে", "টা", "টি", "র")
                ) {
                    val combined = fixedStem + suffix
                    return combined to "প্রমিত বানান: $combined"
                }
                if (BanglaLexicon.entryByBangla.containsKey(stem)) {
                    return null
                }
            }
        }

        if (word.length < 3 || BanglaLexicon.entryByBangla.containsKey(word)) {
            return null
        }

        // 6. Conservative 1-edit Bangla script typo correction on longer words (>= 6 chars)
        // Allows phonetically equivalent first characters (শ/ষ/স, জ/য, অ/আ, ই/ঈ, উ/ঊ, ন/ণ, ব/ভ)
        if (word.length < 6) return null

        var bestMatch: String? = null
        var bestWeight = 0
        val wLen = word.length
        val wFirst = word.firstOrNull()
        for (entry in BanglaLexicon.entries) {
            val target = entry.bangla
            if (entry.weight < 84 || ' ' in target || target.length < 6) continue
            if (kotlin.math.abs(target.length - wLen) > 1) continue
            val tFirst = target.firstOrNull()
            if (tFirst != wFirst && !arePhoneticallySimilarInitials(wFirst, tFirst)) continue
            if (editDistance1(word, target)) {
                if (entry.weight > bestWeight) {
                    bestWeight = entry.weight
                    bestMatch = target
                }
            }
        }
        return bestMatch?.let { it to "সঠিক বানান: $it" }
    }

    private fun convertSadhuVerbToCholito(word: String): String? {
        val contEndings = listOf(
            "িতেছি" to "ছি",
            "িতেছো" to "ছো",
            "িতেছ" to "ছো",
            "িতেছে" to "ছে",
            "িতেছেন" to "ছেন",
            "িতেছিলাম" to "ছিলাম",
            "িতেছিলে" to "ছিলে",
            "িতেছিল" to "ছিল",
            "িতেছিলেন" to "ছিলেন",
        )
        for ((sadhu, cholito) in contEndings) {
            if (word.endsWith(sadhu)) {
                val stem = word.dropLast(sadhu.length)
                if (stem in sadhuContinuousStems) {
                    return stem + cholito
                }
                if (stem.endsWith("া")) {
                    val baseA = stem
                    val shortBase = stem.dropLast(1)
                    if (baseA in sadhuAkarContinuousStems || shortBase in sadhuAkarContinuousStems) {
                        return baseA + when (cholito) {
                            "ছি" -> "চ্ছি"
                            "ছো" -> "চ্ছো"
                            "ছে" -> "চ্ছে"
                            "ছেন" -> "চ্ছেন"
                            "ছিলাম" -> "চ্ছিলাম"
                            "ছিলে" -> "চ্ছিলে"
                            "ছিল" -> "চ্ছিল"
                            "ছিলেন" -> "চ্ছিলেন"
                            else -> cholito
                        }
                    }
                }
            }
        }

        val perfEndings = listOf(
            "িয়াছি" to "েছি",
            "িয়াছো" to "েছো",
            "িয়াছ" to "েছো",
            "িয়াছে" to "েছে",
            "িয়াছেন" to "েছেন",
        )
        for ((sadhu, cholito) in perfEndings) {
            if (word.endsWith(sadhu)) {
                val stem = word.dropLast(sadhu.length)
                if (stem in sadhuContinuousStems) {
                    return stem + cholito
                }
            }
        }

        if (word.endsWith("িতে")) {
            val stem = word.dropLast(3)
            if (stem in sadhuInfinitiveStems) {
                return stem + "তে"
            }
        }

        val pastEndings = listOf("িলাম" to "লাম", "িলেন" to "লেন")
        for ((sadhu, cholito) in pastEndings) {
            if (word.endsWith(sadhu)) {
                val stem = word.dropLast(sadhu.length)
                if (stem in sadhuInfinitiveStems) {
                    return stem + cholito
                }
            }
        }
        return null
    }

    private fun splitAttachedVerbNegativeNa(word: String): String? {
        if (!word.endsWith("না") || word.length < 4 || word in noSplitNaWords) return null
        val stemVerb = word.dropLast(2)
        if (verbFormLookup.containsKey(stemVerb)) {
            return "$stemVerb না"
        }
        return null
    }

    private fun stripRedundantPluralSuffix(word: String): String? {
        redundantPluralNounsMap[word]?.let { return it }
        for (suffix in redundantPluralSuffixes) {
            if (word.length > suffix.length + 1 && word.endsWith(suffix)) {
                return word.dropLast(suffix.length)
            }
        }
        return null
    }

    private fun checkMultiWordFix(
        prev: String,
        cur: String,
        prevPrev: String? = null,
    ): MultiWordFixResult? {
        // Explicit multi-word Bangla Academy compounds, Samasa & redundancies
        val explicit = when {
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
            prev == "জন্ম" && cur == "বার্ষিকী" ->
                MultiWordFixResult("জন্মবার্ষিকী", "", "একত্রে: জন্মবার্ষিকী", BanglaCorrectionKind.SPELLING)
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
            prev == "এক" && cur == "সঙ্গে" ->
                MultiWordFixResult("একসঙ্গে", "", "একত্রে: একসঙ্গে", BanglaCorrectionKind.SPELLING)
            prev == "পাশা" && cur == "পাশি" ->
                MultiWordFixResult("পাশাপাশি", "", "একত্রে: পাশাপাশি", BanglaCorrectionKind.SPELLING)
            prev == "তাড়া" && cur == "তাড়ি" ->
                MultiWordFixResult("তাড়াতাড়ি", "", "একত্রে: তাড়াতাড়ি", BanglaCorrectionKind.SPELLING)
            prev == "মোটা" && cur == "মুটি" ->
                MultiWordFixResult("মোটামুটি", "", "একত্রে: মোটামুটি", BanglaCorrectionKind.SPELLING)
            prev == "ভুল" && cur == "ভ্রান্তি" ->
                MultiWordFixResult("ভুলভ্রান্তি", "", "একত্রে: ভুলভ্রান্তি", BanglaCorrectionKind.SPELLING)
            prev == "লেখা" && cur == "পড়া" ->
                MultiWordFixResult("লেখাপড়া", "", "একত্রে: লেখাপড়া", BanglaCorrectionKind.SPELLING)
            prev == "পড়া" && cur == "শোনা" ->
                MultiWordFixResult("পড়াশোনা", "", "একত্রে: পড়াশোনা", BanglaCorrectionKind.SPELLING)
            prev == "কে" && cur == "মুন" ->
                MultiWordFixResult("কেমন", "", "সঠিক বানান: কেমন", BanglaCorrectionKind.SPELLING)
            (prev == "কি" || prev == "কী") && cur == "ভাবে" ->
                MultiWordFixResult("কীভাবে", "", "একত্রে: কীভাবে", BanglaCorrectionKind.SPELLING)
            // বাহুল্যদোষ / Tautology multi-word rules
            prev == "শুধু" && cur == "মাত্র" ->
                MultiWordFixResult("শুধুমাত্র", "", "একত্রে প্রমিত রূপ: শুধুমাত্র", BanglaCorrectionKind.GRAMMAR)
            prev == "কেবল" && cur == "মাত্র" ->
                MultiWordFixResult("কেবল", "", "বাহুল্যদোষ বর্জন: কেবল", BanglaCorrectionKind.GRAMMAR)
            prev == "সবচেয়ে" && cur in setOf("শ্রেষ্ঠ", "উত্তম", "বৃহত্তম", "ক্ষুদ্রতম", "সুন্দরতম") ->
                MultiWordFixResult(cur, "", "বাহুল্যদোষ বর্জন (তম-প্রত্যয়): $cur", BanglaCorrectionKind.GRAMMAR)
            prev == "খুব" && cur in setOf("অত্যন্ত", "বেজায়", "অতিশয়") ->
                MultiWordFixResult(cur, "", "বাহুল্যদোষ বর্জন: $cur", BanglaCorrectionKind.GRAMMAR)
            prev == "আকণ্ঠ" && cur == "পর্যন্ত" ->
                MultiWordFixResult("আকণ্ঠ", "", "বাহুল্যদোষ বর্জন: আকণ্ঠ", BanglaCorrectionKind.GRAMMAR)
            // Pronoun + detached বিভক্তি (-কে, -দের)
            cur == "কে" && prev in setOf("আমি", "তুমি", "আপনি", "তুই", "সে", "তিনি", "ও") && prev != "কে" -> {
                val obj = objectivePronouns[prev]
                if (obj != null) MultiWordFixResult(obj, "", "বিভক্তি সংযোগ: $obj", BanglaCorrectionKind.GRAMMAR) else null
            }
            cur == "দের" && prev in setOf("আমরা", "তোমরা", "আপনারা", "তারা", "ওরা") -> {
                val gen = genitivePronouns[prev]
                if (gen != null) MultiWordFixResult(gen, "", "বিভক্তি সংযোগ: $gen", BanglaCorrectionKind.GRAMMAR) else null
            }
            else -> null
        }
        if (explicit != null) return explicit

        // Detached Bangla plural suffixes ("বই গুলো" -> "বইগুলো", "ছাত্র গণ" -> "ছাত্রগণ", "তথ্য সমূহ" -> "তথ্যসমূহ")
        if (cur in attachablePluralSuffixes && containsBanglaScript(prev) &&
            prev !in setOf("এবং", "ও", "আর", "কি", "কী", "কত", "কোন", "কোনো", "এই", "ওই", "সেই") &&
            prevPrev !in pluralDeterminers
        ) {
            return MultiWordFixResult("$prev$cur", "", "প্রমিত প্রত্যয় সংযোগ: $prev$cur", BanglaCorrectionKind.SPELLING)
        }

        // Detached classifiers ("এক টা" -> "একটা", "পাঁচ জন" -> "পাঁচজন", "বই টা" -> "বইটা")
        if (cur in attachableClassifierWords && containsBanglaScript(prev)) {
            val shouldAttach = prev in numberWordsForClassifier ||
                (cur != "জন" && prev in nounWordsForClassifier)
            if (shouldAttach) {
                return MultiWordFixResult("$prev$cur", "", "নির্দেশক সংযোগ: $prev$cur", BanglaCorrectionKind.SPELLING)
            }
        }

        return null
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
        trailingPunct: String,
        subject: PersonSubject?,
    ): String? {
        return when (curWord) {
            "কি" -> {
                val isClauseEndQuestion = trailingPunct.startsWith("?") || trailingPunct.startsWith("।")
                when {
                    nextWord in openEndedWhFollowNouns || nextWord in openEndedWhFollowVerbs -> "কী"
                    isClauseEndQuestion && prevWord in setOf(
                        "নাম", "এটা", "ওটা", "সেটা", "এসব", "কাজ", "সমস্যা", "কারণ", "ব্যাপার", "উত্তর", "খবর", "দরকার", "চাই",
                    ) -> "কী"
                    else -> null
                }
            }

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
                nextWord in setOf("শিক্ষা", "আন্দোলন", "দিবস", "শহিদ", "শহীদ", "সাহিত্য")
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

        // Handle "আসি / আছি" carefully: if subject is আমি and movement/postposition is implied, don't force আছি without state cue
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

        // Preserve acceptable spelling variants when person already agrees (e.g. "সে করল" or "সে করলো")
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

    private fun normalizeBanglaPunctuationSpacing(
        text: String,
        corrections: MutableList<BanglaTextCorrection>,
    ): String {
        if (!containsBanglaScript(text)) return text
        var updated = text
        val spaceBeforePunct = Regex("([\\u0980-\\u09FF])\\s+([।,?!])")
        if (spaceBeforePunct.containsMatchIn(updated)) {
            val next = spaceBeforePunct.replace(updated, "$1$2")
            if (next != updated) {
                corrections.add(
                    BanglaTextCorrection(
                        original = "। / ? এর আগে বাড়তি স্পেস",
                        replacement = "যথাযথ বিরামচিহ্ন",
                        kind = BanglaCorrectionKind.PUNCTUATION,
                        reason = "বিরামচিহ্নের আগে বাড়তি স্পেস অপসারণ",
                    )
                )
                updated = next
            }
        }
        val gluedAfterPunct = Regex("([।?!,])([\\u0980-\\u09FF])")
        if (gluedAfterPunct.containsMatchIn(updated)) {
            val next = gluedAfterPunct.replace(updated, "$1 $2")
            if (next != updated) {
                corrections.add(
                    BanglaTextCorrection(
                        original = "বিরামচিহ্নের পরে স্পেস নেই",
                        replacement = "বিরামচিহ্নের পরে স্পেস",
                        kind = BanglaCorrectionKind.PUNCTUATION,
                        reason = "বিরামচিহ্নের পরে স্পেস যোগ",
                    )
                )
                updated = next
            }
        }
        return updated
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
            val isPhonotacticBanglish = !isValidEnglish && hasBanglishMorphologyCue(tok)

            when {
                isBanglaLex && !isValidEnglish -> strongBanglishHits++
                isPhonotacticBanglish -> strongBanglishHits++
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

    private fun hasBanglishMorphologyCue(tok: String): Boolean {
        if (tok.length < 4) return false
        val cues = listOf(
            "tesi", "teso", "tese", "tesen", "techi", "techo", "teche",
            "chilam", "chilo", "chilen", "silam", "silo", "silen",
            "gulo", "gula", "somuho", "gon", "brindo", "jonno",
            "shathe", "sathe", "kache", "kase", "thake", "korbo", "korba", "korben",
            "jabo", "jaba", "jaben", "asbo", "asba", "asben",
            "shkar", "skar", "shoy", "syo", "bhabe", "vabe", "kkha", "shto", "sto",
        )
        return cues.any { tok.contains(it) } ||
            tok.startsWith("bh") || tok.startsWith("kh") || tok.startsWith("gh") ||
            tok.startsWith("dh") || tok.startsWith("chh")
    }

    private fun arePhoneticallySimilarInitials(a: Char?, b: Char?): Boolean {
        if (a == null || b == null) return false
        val groups = listOf(
            setOf('শ', 'ষ', 'স'),
            setOf('জ', 'য'),
            setOf('ন', 'ণ'),
            setOf('ব', 'ভ'),
            setOf('অ', 'আ'),
            setOf('ই', 'ঈ'),
            setOf('উ', 'ঊ'),
            setOf('ত', 'থ', 'ট', 'ঠ'),
            setOf('দ', 'ধ', 'ড', 'ঢ'),
        )
        return groups.any { a in it && b in it }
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
            if (ch == '।' || ch == '?' || ch == '!' || ch == '\n') {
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
