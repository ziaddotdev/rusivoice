package com.ziadev.rusivoice.core

/**
 * Rewrites Egyptian colloquial Arabic into the form the on-device translation
 * model handles best: dialect words become their MSA equivalents, filler words
 * are dropped, and conjunctions attached to a word (و/ف) are kept while the
 * word itself is replaced.
 *
 * Generated from tools/dialect.json - keep the two in sync.
 */
object EgyptianNormalizer {

    private val PHRASES = listOf(
        "واقف بس لحظة معلش" to "انتظر لحظة من فضلك",
        "معلش يا باشا" to "أعتذر يا سيدي",
        "كل حاجة تمام" to "كل شيء جيد",
        "إيه الأخبار" to "ما الأخبار",
        "ثانية واحدة" to "لحظة واحدة",
        "استنى عليا" to "انتظرني",
        "مفيش مشكلة" to "لا مشكلة",
        "بلاش نتكلم" to "لا نتكلم",
        "واقف لحظة" to "انتظر لحظة",
        "علشان كده" to "لهذا السبب",
        "خمس دقايق" to "خمس دقائق",
        "على قد ما" to "بقدر ما",
        "على فكرة" to "بالمناسبة",
        "عشان كده" to "لهذا السبب",
        "مش مشكلة" to "لا مشكلة",
        "عامل إيه" to "كيف حالك",
        "أنا رايح" to "أنا ذاهب",
        "على طول" to "مباشرة",
        "لو سمحت" to "من فضلك",
        "مش عارف" to "لا أعرف",
        "مش قادر" to "لا أستطيع",
        "أنا جاي" to "أنا قادم",
        "دقيقتين" to "دقيقتين",
        "مش فاضي" to "مشغول",
        "كل شوية" to "كل حين",
        "يا ريت" to "أتمنى",
        "إيه ده" to "ما هذا",
        "مش صح" to "غير صحيح",
        "زي ما" to "كما",
        "بلاش" to "لا",
    )

    private val WORDS = mapOf(
        "دلوقتي" to "الآن",
        "دلوقت" to "الآن",
        "كده" to "هكذا",
        "عايز" to "أريد",
        "عاوز" to "أريد",
        "محتاج" to "أحتاج",
        "رايح" to "ذاهب",
        "جاي" to "قادم",
        "هروح" to "سأذهب",
        "هتأخر" to "سأتأخر",
        "هستنى" to "سأنتظر",
        "استنى" to "انتظر",
        "شوية" to "قليلا",
        "كتير" to "كثيرا",
        "أوي" to "جدا",
        "خالص" to "تماما",
        "برضه" to "أيضا",
        "كمان" to "أيضا",
        "بس" to "لكن",
        "لسه" to "ما زال",
        "يلا" to "هيا",
        "بجد" to "حقا",
        "طيب" to "حسنا",
        "ماشي" to "حسنا",
        "خلاص" to "انتهى",
        "فين" to "أين",
        "إيه" to "ماذا",
        "ايه" to "ماذا",
        "ازاي" to "كيف",
        "إزاي" to "كيف",
        "ليه" to "لماذا",
        "امتى" to "متى",
        "إمتى" to "متى",
        "مين" to "من",
        "اللي" to "الذي",
        "ده" to "هذا",
        "دي" to "هذه",
        "دول" to "هؤلاء",
        "حاجة" to "شيء",
        "عشان" to "لأن",
        "علشان" to "لأن",
        "بتاع" to "الخاص",
        "بتاعتي" to "الخاص بي",
        "بتاعك" to "الخاص بك",
        "معايا" to "معي",
        "معاك" to "معك",
        "ليا" to "لي",
        "ليك" to "لك",
        "فيه" to "هناك",
        "مفيش" to "لا يوجد",
        "مش" to "ليس",
        "تعبان" to "متعب",
        "زعلان" to "حزين",
        "فرحان" to "سعيد",
        "مبسوط" to "سعيد",
        "جاهز" to "مستعد",
        "بكرة" to "غدا",
        "امبارح" to "أمس",
        "النهاردة" to "اليوم",
        "معلش" to "لا بأس",
        "بقى" to "أصبح",
        "لسة" to "ما زال",
        "هو" to "هو",
        "احنا" to "نحن",
        "انت" to "أنت",
        "انتي" to "أنت",
        "انا" to "أنا",
        "هما" to "هم",
        "عايزة" to "أريد",
        "محتاجة" to "أحتاج",
        "ممكن" to "هل يمكن",
        "تاني" to "مرة أخرى",
        "بلاش" to "لا",
        "دقايق" to "دقائق",
        "دقيقة" to "دقيقة",
        "اللوكيشن" to "الموقع",
        "لوكيشن" to "موقع",
        "الموقع" to "الموقع",
        "فاضي" to "متاح",
        "خلي" to "اجعل",
        "خلينا" to "لنجعل",
        "هات" to "أعطني",
        "إديني" to "أعطني",
        "اديني" to "أعطني",
        "ورايا" to "خلفي",
        "قدامي" to "أمامي",
        "جنبي" to "بجانبي",
        "معنديش" to "ليس لدي",
        "مشغول" to "مشغول",
        "عندي" to "لدي",
        "عندك" to "لديك",
        "كفاية" to "كفى",
        "بص" to "انظر",
        "شوف" to "انظر",
        "اتفضل" to "تفضل",
        "تفضل" to "تفضل",
    )

    private val FILLERS = setOf("يعني", "بص", "امم", "أه", "آه", "يا عم", "بقى", "كده", "معلش")

    private val PREFIXES = charArrayOf('و', 'ف')
    private val PUNCTUATION = charArrayOf('،', ',', '.', '!', '?', '؟', ':', ';', '؛', '"', '\'', '(', ')', '\u0640')

    fun normalize(input: String): String {
        var text = input.trim()
        if (text.isEmpty()) return text

        text = text.replace('\u0640', ' ')
        text = text.replace(Regex("\\s+"), " ")

        PHRASES.forEach { (from, to) -> text = text.replace(from, to) }

        val kept = mutableListOf<String>()
        text.split(' ').forEach { raw ->
            val token = raw.trim()
            if (token.isEmpty()) return@forEach
            val bare = token.trim(*PUNCTUATION)
            if (bare.isEmpty()) return@forEach
            if (bare in FILLERS) return@forEach

            val direct = WORDS[bare]
            if (direct != null) {
                kept += token.replace(bare, direct)
                return@forEach
            }

            if (bare.length > 2 && bare[0] in PREFIXES) {
                val stem = bare.substring(1)
                val mapped = WORDS[stem]
                if (mapped != null) {
                    kept += token.replace(bare, bare[0] + mapped)
                    return@forEach
                }
            }
            kept += token
        }

        return kept.joinToString(" ").replace(Regex("\\s+"), " ").trim()
    }

}
