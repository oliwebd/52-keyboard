package com.example.engine

/**
 * Curated high-frequency Bangla conversational lexicon with shorthand/fuzzy phonetic variants
 * and bigram next-word predictions for low-key-press speedy Bangla typing.
 */
object BanglaLexicon {

    data class LexEntry(
        val bangla: String,
        val aliases: List<String>,
        val weight: Int = 10,
    )

    val entries: List<LexEntry> = listOf(
        LexEntry("আমি", listOf("ami", "am"), 100),
        LexEntry("কি", listOf("ki", "k"), 98),
        LexEntry("কী", listOf("ki", "kee", "kI"), 96),
        LexEntry("অবস্থা", listOf("obostha", "obsta", "obosta", "obstha", "abostha", "obosthaa"), 99),
        LexEntry("খবর", listOf("khobor", "khbr", "khbor", "khovor", "kbr"), 99),
        LexEntry("ভালো", listOf("valo", "vlo", "bhalo", "vl", "val", "bhal"), 100),
        LexEntry("ভাল", listOf("val", "valo", "bhal", "vlo"), 70),
        LexEntry("আছি", listOf("aci", "achi", "asi", "ac"), 99),
        LexEntry("আছো", listOf("aco", "acho", "aso"), 95),
        LexEntry("আছেন", listOf("acen", "achen", "asen", "acn"), 95),
        LexEntry("আছে", listOf("ace", "ache", "ase"), 97),
        LexEntry("কেমন", listOf("kemon", "kmn", "kmnn"), 98),
        LexEntry("তুমি", listOf("tumi", "tmi", "tm"), 98),
        LexEntry("আপনি", listOf("apni", "apn"), 96),
        LexEntry("সে", listOf("se", "she"), 90),
        LexEntry("তারা", listOf("tara"), 85),
        LexEntry("আমরা", listOf("amra", "amr"), 92),
        LexEntry("আমার", listOf("amar", "amr"), 96),
        LexEntry("তোমার", listOf("tomar", "tmr"), 95),
        LexEntry("আপনার", listOf("apnar", "apnr"), 92),
        LexEntry("আমাদের", listOf("amader", "amdr"), 90),
        LexEntry("তোমাদের", listOf("tomader", "tmdr"), 85),
        LexEntry("কেন", listOf("keno", "kno", "kn"), 94),
        LexEntry("কোথায়", listOf("kothay", "kothy", "kothai", "ktay"), 95),
        LexEntry("কই", listOf("koi"), 88),
        LexEntry("কখন", listOf("kokhon", "kkhn", "kakhon"), 90),
        LexEntry("কিভাবে", listOf("kivabe", "kibhabe", "kfv"), 90),
        LexEntry("এখন", listOf("ekhon", "ekn", "akhon", "akn"), 96),
        LexEntry("পরে", listOf("pore", "pre"), 92),
        LexEntry("আগে", listOf("age", "agey"), 90),
        LexEntry("আজ", listOf("aj", "aaj"), 92),
        LexEntry("আজকে", listOf("ajke", "ajk"), 94),
        LexEntry("কাল", listOf("kal", "kaal"), 88),
        LexEntry("কালকে", listOf("kalke", "kalk"), 90),
        LexEntry("খুব", listOf("khub", "kub", "khb"), 96),
        LexEntry("অনেক", listOf("onek", "onk"), 96),
        LexEntry("ধন্যবাদ", listOf("dhonnobad", "dhnyobad", "dhonnobad", "dnbd", "tnx"), 98),
        LexEntry("শুভ", listOf("shuvo", "suvo", "shvo"), 95),
        LexEntry("সকাল", listOf("sokal", "skal", "shokal"), 92),
        LexEntry("বিকাল", listOf("bikal", "bkl", "bikel"), 86),
        LexEntry("সন্ধ্যা", listOf("sondha", "shondha", "sndha"), 85),
        LexEntry("রাত", listOf("rat", "raat"), 90),
        LexEntry("রাত্রি", listOf("ratri", "rtri"), 88),
        LexEntry("করছো", listOf("korcho", "krco", "korso", "krso"), 94),
        LexEntry("করছি", listOf("korchi", "krci", "korsi", "krsi"), 94),
        LexEntry("করছেন", listOf("korchen", "krcen", "korsen"), 90),
        LexEntry("করব", listOf("korbo", "krbo"), 92),
        LexEntry("করে", listOf("kore", "kre"), 92),
        LexEntry("করা", listOf("kora", "kra"), 88),
        LexEntry("যাব", listOf("jabo", "jbo"), 90),
        LexEntry("যাচ্ছি", listOf("jacchi", "jachi", "jassi", "jcci"), 90),
        LexEntry("আসছি", listOf("aschi", "asci", "ashtesi"), 92),
        LexEntry("আসব", listOf("asbo"), 88),
        LexEntry("খাব", listOf("khabo", "khbo"), 88),
        LexEntry("খেয়েছি", listOf("kheyechi", "khaisi", "khyci"), 88),
        LexEntry("দেখা", listOf("dekha", "dkha"), 92),
        LexEntry("দেখো", listOf("dekho", "dkho"), 86),
        LexEntry("হবে", listOf("hobe", "hbe"), 96),
        LexEntry("হয়েছে", listOf("hoyeche", "hyeche", "hoise", "hyse", "hyce"), 95),
        LexEntry("হয়", listOf("hoy", "hoi"), 90),
        LexEntry("গেছে", listOf("geche", "gese", "gece", "gyche"), 92),
        LexEntry("নেই", listOf("nei", "ney"), 92),
        LexEntry("নাই", listOf("nai"), 94),
        LexEntry("না", listOf("na", "naa"), 98),
        LexEntry("হ্যাঁ", listOf("ha", "hya", "hyan", "haan", "haa"), 96),
        LexEntry("হুম", listOf("hmm", "hm", "hum"), 95),
        LexEntry("ঠিক", listOf("thik", "tik", "thk"), 94),
        LexEntry("বুঝলাম", listOf("bujhlam", "bujlam", "bjlm"), 92),
        LexEntry("বুঝি", listOf("bujhi", "buji"), 88),
        LexEntry("বুঝিনি", listOf("bujhini", "bujini"), 88),
        LexEntry("জানি", listOf("jani", "jni"), 92),
        LexEntry("জানিনা", listOf("janina", "jnina"), 92),
        LexEntry("পারব", listOf("parbo", "prbo"), 88),
        LexEntry("পারিনা", listOf("parina", "prina"), 88),
        LexEntry("পারি", listOf("pari", "pri"), 86),
        LexEntry("বলো", listOf("bolo", "blo"), 93),
        LexEntry("বলছি", listOf("bolchi", "blci", "bolsi"), 92),
        LexEntry("বলে", listOf("bole", "ble"), 90),
        LexEntry("কথা", listOf("kotha", "ktha"), 94),
        LexEntry("কাজ", listOf("kaj", "kj"), 93),
        LexEntry("সময়", listOf("somoy", "smy", "somoi", "shomoy"), 93),
        LexEntry("দরকার", listOf("dorkar", "drkr"), 93),
        LexEntry("চলো", listOf("cholo", "clo"), 91),
        LexEntry("বাসায়", listOf("basay", "bsay", "basai"), 92),
        LexEntry("বাড়ি", listOf("bari", "bri"), 91),
        LexEntry("বন্ধু", listOf("bondhu", "bndhu"), 94),
        LexEntry("সুন্দর", listOf("sundor", "shundor", "sndr"), 94),
        LexEntry("ভালোবাসি", listOf("valobashi", "bhalobashi", "vlobashi", "vlobasi"), 95),
        LexEntry("ভালোবাসা", listOf("valobasha", "bhalobasha", "vlobasa"), 90),
        LexEntry("টাকা", listOf("taka", "tka", "tk"), 92),
        LexEntry("মানুষ", listOf("manush", "manus", "mnush"), 90),
        LexEntry("সবাই", listOf("sobai", "shobai", "sbai"), 93),
        LexEntry("সব", listOf("sob", "shob"), 92),
        LexEntry("কিছু", listOf("kichu", "kicu", "kisu"), 93),
        LexEntry("কিন্তু", listOf("kintu", "kntu"), 94),
        LexEntry("কারণ", listOf("karon", "krn"), 92),
        LexEntry("যদি", listOf("jodi", "jdi"), 92),
        LexEntry("তবে", listOf("tobe", "tbe"), 88),
        LexEntry("তাহলে", listOf("tahole", "thle"), 92),
        LexEntry("তাই", listOf("tai"), 92),
        LexEntry("আর", listOf("ar", "aar"), 95),
        LexEntry("এবং", listOf("ebong", "ebng"), 90),
        LexEntry("সাথে", listOf("sathe", "shathe", "sthe"), 92),
        LexEntry("জন্য", listOf("jonno", "jnno", "jonyo"), 93),
        LexEntry("থেকে", listOf("theke", "thke"), 94),
        LexEntry("দিয়ে", listOf("diye", "dye"), 92),
        LexEntry("নিয়ে", listOf("niye", "nye"), 92),
        LexEntry("হয়ে", listOf("hoye", "hye"), 92),
        LexEntry("ব্যাপার", listOf("bepar", "byapar", "bpr"), 88),
        LexEntry("সমস্যা", listOf("somossa", "somoshya", "smssa"), 90),
        LexEntry("বাংলা", listOf("bangla", "bngla"), 96),
        LexEntry("বাংলাদেশ", listOf("bangladesh", "bd"), 95),
        LexEntry("ঢাকা", listOf("dhaka"), 92),
        LexEntry("চট্টগ্রাম", listOf("chittagong", "chattogram", "ctg"), 85),
        LexEntry("সিলেট", listOf("sylhet"), 84),
        LexEntry("অফিস", listOf("office", "ofc", "ofis"), 88),
        LexEntry("ফোন", listOf("phone", "phn", "fon"), 90),
        LexEntry("মেসেজ", listOf("message", "msg", "mesej"), 89),
        LexEntry("ছবি", listOf("chobi", "cobi", "pic"), 90),
        LexEntry("দিন", listOf("din"), 90),
        LexEntry("লাগছে", listOf("lagche", "lagse", "lgce"), 90),
        LexEntry("থেকো", listOf("theko", "thko"), 88),
        LexEntry("মনে", listOf("mone", "mne"), 90),
        LexEntry("পড়াশোনা", listOf("porashona", "porsona", "porasona"), 87),
        LexEntry("অপেক্ষা", listOf("opekkha", "opekha"), 86),
        LexEntry("স্বাগতম", listOf("sagotom", "swagotom", "wlcm"), 88),
        LexEntry("দুঃখিত", listOf("dukkhito", "dukhito"), 86),
        LexEntry("সরি", listOf("sorry", "sry"), 90),
        LexEntry("আসসালামু", listOf("assalamu", "salam", "slm"), 92),
        LexEntry("আলাইকুম", listOf("alaikum", "alaykum"), 92),
        LexEntry("ওয়ালাইকুম", listOf("walaikum"), 88),
        LexEntry("আলহামদুলিল্লাহ", listOf("alhamdulillah"), 92),
        LexEntry("ইনশাআল্লাহ", listOf("inshallah", "inshaallah"), 92),
        LexEntry("মাশাআল্লাহ", listOf("mashallah", "mashaallah"), 90),
        LexEntry("জন্মদিন", listOf("jonmodin"), 88),
        LexEntry("ঈদ", listOf("eid", "id"), 88),
        LexEntry("মোবারক", listOf("mobarok", "mubarak"), 88),
        LexEntry("ভালো", listOf("valo"), 90),
        LexEntry("এটা", listOf("eta", "eita"), 92),
        LexEntry("ওটা", listOf("ota", "oita"), 88),
        LexEntry("কোনো", listOf("kono"), 90),
        LexEntry("কিছুই", listOf("kichui", "kicui"), 86),
        LexEntry("সবকিছু", listOf("sobkichu", "shobkichu"), 88),
        LexEntry("একটু", listOf("ektu", "ktu"), 92),
        LexEntry("একটা", listOf("ekta", "kta"), 92),
        LexEntry("দুইটা", listOf("duita"), 85),
        LexEntry("বেশি", listOf("beshi", "besi", "bsi"), 91),
        LexEntry("কম", listOf("kom"), 89),
        LexEntry("নতুন", listOf("notun", "ntun"), 90),
        LexEntry("পুরানো", listOf("purano", "purono"), 85),
        LexEntry("সহজ", listOf("sohoj", "shoj"), 88),
        LexEntry("কঠিন", listOf("kothin", "kthin"), 86),
        LexEntry("দ্রুত", listOf("druto"), 86),
        LexEntry("আনন্দ", listOf("anondo"), 85),
        LexEntry("খুশি", listOf("khushi", "khusi"), 92),
        LexEntry("মন", listOf("mon"), 90),
        LexEntry("হৃদয়", listOf("hridoy"), 84),
        LexEntry("স্বপ্ন", listOf("shopno", "swopno"), 86),
        LexEntry("জীবন", listOf("jibon"), 88),
        LexEntry("পৃথিবী", listOf("prithibi"), 84),
        LexEntry("আকাশ", listOf("akash"), 85),
        LexEntry("বৃষ্টি", listOf("brishti", "bristi"), 89),
        LexEntry("রোদ", listOf("rod"), 84),
        LexEntry("চা", listOf("cha", "chaa"), 90),
        LexEntry("ভাত", listOf("vat", "bhat"), 89),
        LexEntry("পানি", listOf("pani", "pni"), 90),
        LexEntry("জল", listOf("jol"), 86),
    )

    val aliasIndex: Map<String, List<LexEntry>> by lazy {
        val map = HashMap<String, MutableList<LexEntry>>()
        for (entry in entries) {
            for (alias in entry.aliases) {
                map.getOrPut(alias.lowercase()) { mutableListOf() }.add(entry)
            }
        }
        map.mapValues { (_, list) -> list.sortedByDescending { it.weight } }
    }

    // Consonant skeleton index for vowel-dropped fuzzy matching (e.g. "khbr" -> "খবর")
    fun consonantSkeleton(roman: String): String {
        val sb = StringBuilder()
        for (c in roman.lowercase()) {
            if (c !in "aeiou") sb.append(c)
        }
        return sb.toString()
    }

    val skeletonIndex: Map<String, List<LexEntry>> by lazy {
        val map = HashMap<String, MutableList<LexEntry>>()
        for (entry in entries) {
            val primary = entry.aliases.firstOrNull() ?: continue
            val skel = consonantSkeleton(primary)
            if (skel.length >= 2) {
                map.getOrPut(skel) { mutableListOf() }.add(entry)
            }
        }
        map.mapValues { (_, list) -> list.distinctBy { it.bangla }.sortedByDescending { it.weight } }
    }

    val nextWordPredictions: Map<String, List<String>> = mapOf(
        "কি" to listOf("অবস্থা", "খবর", "করছো", "হয়েছে", "ব্যাপার"),
        "কী" to listOf("অবস্থা", "খবর", "করছো", "ব্যাপার", "ভাবে"),
        "আমি" to listOf("ভালো", "এখন", "বাসায়", "আছি", "করছি"),
        "ভালো" to listOf("আছি", "আছো", "লাগছে", "থেকো", "খুব"),
        "তুমি" to listOf("কেমন", "কোথায়", "কি", "ভালো", "কখন"),
        "আপনি" to listOf("কেমন", "কোথায়", "কি", "ভালো"),
        "কেমন" to listOf("আছো", "আছেন", "লাগছে", "হয়েছে"),
        "শুভ" to listOf("সকাল", "রাত্রি", "বিকাল", "সন্ধ্যা", "জন্মদিন"),
        "অনেক" to listOf("ধন্যবাদ", "ভালো", "সুন্দর", "কাজ"),
        "খুব" to listOf("ভালো", "সুন্দর", "খুশি", "দরকার"),
        "আসসালামু" to listOf("আলাইকুম"),
        "ওয়ালাইকুম" to listOf("আসসালাম"),
        "এখন" to listOf("কোথায়", "বাসায়", "কাজ", "করছি"),
        "কী অবস্থা" to listOf("?", "ভাই", "বন্ধু", "তোমার"),
        "আমি ভালো" to listOf("আছি", "আছি।", "নেই"),
    )

    // Contextual phrase overrides (prevBanglaWord + currentRomanToken -> exact Bangla)
    fun contextualOverride(prevBangla: String?, currentRomanLower: String): String? {
        if (prevBangla == null) return null
        val prev = prevBangla.trim()
        return when {
            (prev == "কি" || prev == "কী") && currentRomanLower in setOf("obostha", "obsta", "obosta", "obstha") -> "অবস্থা"
            (prev == "কি" || prev == "কী") && currentRomanLower in setOf("khobor", "khbr", "khbor") -> "খবর"
            prev == "আমি" && currentRomanLower in setOf("vlo", "valo", "bhalo") -> "ভালো"
            prev == "ভালো" && currentRomanLower in setOf("aci", "achi", "asi") -> "আছি"
            prev == "কেমন" && currentRomanLower in setOf("aco", "acho", "aso") -> "আছো"
            prev == "কেমন" && currentRomanLower in setOf("acen", "achen", "asen") -> "আছেন"
            else -> null
        }
    }
}
