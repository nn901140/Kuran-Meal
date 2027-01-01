package org.kuranmeal.app.utils

import org.kuranmeal.app.common.Constants
import java.util.Locale
import kotlin.math.abs

data class ParsedVerseRef(val sura: Int, val ayah: Int)

object VerseReferenceParser {

    private val SURA_LABELS = setOf(
        "сура", "суры", "суру", "суре", "сурах", "сурам",
        "sure", "suren", "kapitel", "suresi", "sureler", "sureleri", "surah", "sura",
        "suresini", "suresinde", "suresinden", "sureye", "sureni", "surede", "sureden", "surenin"
    )
    private val AYAH_LABELS = setOf(
        "аят", "аяты", "аятах", "аята", "аяту", "аяте", "аятам",
        "ayet", "ayeti", "ayetler", "ayetleri", "ayah", "ayahs", "verse", "verses", "vers", "versen", "aya",
        "aye", "ayesi", "ayesini", "ayesinde", "ayeni", "ayede", "ayenin", "ayeler", "ayeleri", "ayeye"
    )
    private val EXTRA_FILLERS = setOf(
        "the", "of",
        "der", "die", "das", "des", "dem", "den", "im", "in", "von", "vom", "aus",
        "ac", "goster", "oxu", "kec", "get", "offne", "zeig", "zeige", "open", "открой"
    )
    private val AYAH_LABEL_PATTERN = AYAH_LABELS.sortedByDescending { it.length }.joinToString("|") { Regex.escape(it) }
    private val REF_PAIR_REGEX = Regex("^\\s*(\\d{1,3})\\s*[:\\-.,;/\\\\\\s]+\\s*(\\d{1,3})\\s*$")
    private val SURA_ONLY_REGEX = Regex("^\\s*(\\d{1,3})\\s*$")
    private val ACIKKURAN_URL_REGEX = Regex("(?:https?://)?(?:www\\.)?acikkuran\\.com/(?:[a-z]{2}/)?([^/?#\\s]+)(?:/[^/?#\\d\\s][^/?#\\s]*)?(?:[/#](\\d{1,3}))?", RegexOption.IGNORE_CASE)
    private val QURAN_COM_URL_REGEX = Regex("(?:https?://)?(?:www\\.)?quran\\.com/(?:[a-z]{2}/)?([^/?#:\\s]+)(?:(?:[:/#]|\\?(?:[^#\\s]*&)?startingVerse=)(\\d{1,3}))?", RegexOption.IGNORE_CASE)
    private val INLINE_COLON_PAIR_REGEX = Regex("(?:^|\\s)(\\d{1,3})\\s*[:/\\\\]\\s*(\\d{1,3})(?=\\s|$|[,;:.!?])")
    private val NEGATIVE_AYAH_AFTER_SEP_REGEX = Regex("(?:^|\\s)-\\s*\\d+|\\d+\\s*[:/\\\\-]\\s*-\\s*\\d+")
    private val NAME_PAIR_REGEX = Regex("^\\s*(.+?)\\s+(\\d{1,3})\\s*[:\\-.,;/\\\\\\s]+\\s*(\\d{1,3})\\s*$")
    private val NAME_AND_AYAH_REGEX = Regex("^\\s*(.+?)\\s+(\\d{1,3})\\s*(?:$AYAH_LABEL_PATTERN)?\\s*$")
    private val AYAH_FIRST_NAME_REGEX = Regex("^\\s*(?:$AYAH_LABEL_PATTERN)\\s*(\\d{1,3})\\s+(.+?)\\s*$")
    private val NUMBER_AYAH_LABEL_NAME_REGEX = Regex("^\\s*(\\d{1,3})\\s+(?:$AYAH_LABEL_PATTERN)\\s+(.+?)\\s*$")
    private val NUMBER_FIRST_NAME_REGEX = Regex("^\\s*(\\d{1,3})\\s+(.+?)\\s*$")
    private val NUMBER_OR_LABEL_TOKEN_REGEX = Regex("[\\p{L}]+|\\d+")
    private val NUMBER_WORDS = mapOf(
        "zero" to 0, "oh" to 0, "one" to 1, "two" to 2, "three" to 3, "four" to 4,
        "five" to 5, "six" to 6, "seven" to 7, "eight" to 8, "nine" to 9, "ten" to 10,
        "eleven" to 11, "twelve" to 12, "thirteen" to 13, "fourteen" to 14, "fifteen" to 15,
        "sixteen" to 16, "seventeen" to 17, "eighteen" to 18, "nineteen" to 19,
        "twenty" to 20, "thirty" to 30, "forty" to 40, "fifty" to 50, "sixty" to 60,
        "seventy" to 70, "eighty" to 80, "ninety" to 90, "hundred" to 100,
        "null" to 0, "eins" to 1, "ein" to 1, "eine" to 1, "einen" to 1,
        "zwei" to 2, "zwo" to 2, "drei" to 3, "vier" to 4,
        "funf" to 5, "sechs" to 6, "sieben" to 7, "acht" to 8, "neun" to 9,
        "zehn" to 10, "elf" to 11, "zwolf" to 12,
        "dreizehn" to 13, "vierzehn" to 14, "funfzehn" to 15,
        "sechzehn" to 16, "siebzehn" to 17, "achtzehn" to 18, "neunzehn" to 19,
        "zwanzig" to 20, "dreissig" to 30, "vierzig" to 40,
        "funfzig" to 50, "sechzig" to 60, "siebzig" to 70,
        "achtzig" to 80, "neunzig" to 90, "hundert" to 100, "einhundert" to 100, "zweihundert" to 200,
        "sifir" to 0, "bir" to 1, "iki" to 2, "uc" to 3, "dort" to 4, "dord" to 4, "bes" to 5,
        "alti" to 6, "yedi" to 7, "yeddi" to 7, "sekiz" to 8, "sekkiz" to 8, "dokuz" to 9, "doqquz" to 9,
        "on" to 10, "onbir" to 11, "oniki" to 12, "onuc" to 13, "ondort" to 14, "ondord" to 14,
        "onbes" to 15, "onalti" to 16, "onyedi" to 17, "onyeddi" to 17, "onsekiz" to 18, "onsekkiz" to 18,
        "ondokuz" to 19, "ondoqquz" to 19, "yirmi" to 20, "iyirmi" to 20, "otuz" to 30,
        "kirk" to 40, "qirx" to 40, "elli" to 50, "altmis" to 60, "yetmis" to 70,
        "seksen" to 80, "doksan" to 90, "doxsan" to 90, "yuz" to 100, "ikiyuz" to 200,
        "birinci" to 1, "ikinci" to 2, "ucuncu" to 3, "dorduncu" to 4, "besinci" to 5,
        "altinci" to 6, "yeddinci" to 7, "sekkizinci" to 8, "doqquzuncu" to 9, "onuncu" to 10,
        "iyirminci" to 20, "otuzuncu" to 30, "qirxinci" to 40, "ellinci" to 50,
        "altmisinci" to 60, "yetmisinci" to 70, "sekseninci" to 80, "doxsaninci" to 90, "yuzuncu" to 100,
        "ноль" to 0, "один" to 1, "одна" to 1, "одно" to 1, "два" to 2, "две" to 2,
        "три" to 3, "четыре" to 4, "пять" to 5, "шесть" to 6, "семь" to 7, "восемь" to 8,
        "девять" to 9, "десять" to 10, "одиннадцать" to 11, "двенадцать" to 12,
        "тринадцать" to 13, "четырнадцать" to 14, "пятнадцать" to 15, "шестнадцать" to 16,
        "семнадцать" to 17, "восемнадцать" to 18, "девятнадцать" to 19,
        "двадцать" to 20, "тридцать" to 30, "сорок" to 40, "пятьдесят" to 50,
        "шестьдесят" to 60, "семьдесят" to 70, "восемьдесят" to 80, "девяносто" to 90,
        "сто" to 100, "двести" to 200,
        "first" to 1, "second" to 2, "third" to 3, "fourth" to 4, "fifth" to 5,
        "sixth" to 6, "seventh" to 7, "eighth" to 8, "ninth" to 9, "tenth" to 10,
        "eleventh" to 11, "twelfth" to 12, "thirteenth" to 13, "fourteenth" to 14, "fifteenth" to 15,
        "sixteenth" to 16, "seventeenth" to 17, "eighteenth" to 18, "nineteenth" to 19,
        "twentieth" to 20, "thirtieth" to 30, "fortieth" to 40, "fiftieth" to 50,
        "sixtieth" to 60, "seventieth" to 70, "eightieth" to 80, "ninetieth" to 90, "hundredth" to 100,
        "yedinci" to 7, "sekizinci" to 8, "dokuzuncu" to 9, "yirminci" to 20,
        "kirkinci" to 40, "doksaninci" to 90, "ikiyuzuncu" to 200,
        "первый" to 1, "первая" to 1, "первое" to 1, "первого" to 1, "первому" to 1, "первую" to 1, "первом" to 1,
        "второй" to 2, "вторая" to 2, "второе" to 2, "второго" to 2, "второму" to 2, "вторую" to 2, "втором" to 2,
        "третий" to 3, "третья" to 3, "третье" to 3, "третьего" to 3, "третьему" to 3, "третью" to 3, "третьем" to 3,
        "четвертый" to 4, "четвертая" to 4, "четвертое" to 4, "четвертого" to 4, "четвертому" to 4, "четвертую" to 4, "четвертом" to 4,
        "пятый" to 5, "пятая" to 5, "пятое" to 5, "пятого" to 5, "пятому" to 5, "пятую" to 5, "пятом" to 5,
        "шестой" to 6, "шестая" to 6, "шестое" to 6, "шестого" to 6, "шестому" to 6, "шестую" to 6, "шестом" to 6,
        "седьмой" to 7, "седьмая" to 7, "седьмое" to 7, "седьмого" to 7, "седьмому" to 7, "седьмую" to 7, "седьмом" to 7,
        "восьмой" to 8, "восьмая" to 8, "восьмое" to 8, "восьмого" to 8, "восьмому" to 8, "восьмую" to 8, "восьмом" to 8,
        "девятый" to 9, "девятая" to 9, "девятое" to 9, "девятого" to 9, "девятому" to 9, "девятую" to 9, "девятом" to 9,
        "десятый" to 10, "десятая" to 10, "десятое" to 10, "десятого" to 10, "десятому" to 10, "десятую" to 10, "десятом" to 10,
        "одиннадцатый" to 11, "двенадцатый" to 12, "тринадцатый" to 13, "четырнадцатый" to 14, "пятнадцатый" to 15,
        "шестнадцатый" to 16, "семнадцатый" to 17, "восемнадцатый" to 18, "девятнадцатый" to 19,
        "двадцатый" to 20, "тридцатый" to 30, "сороковой" to 40, "пятидесятый" to 50,
        "шестидесятый" to 60, "семидесятый" to 70, "восьмидесятый" to 80, "девяностый" to 90,
        "сотый" to 100, "двухсотый" to 200,
        "erste" to 1, "erster" to 1, "ersten" to 1, "erstem" to 1, "erstes" to 1,
        "dritte" to 3, "dritter" to 3, "dritten" to 3, "drittem" to 3, "drittes" to 3,
        "siebte" to 7, "siebter" to 7, "siebten" to 7, "siebtem" to 7, "siebtes" to 7,
        "achte" to 8, "achter" to 8, "achten" to 8, "achtem" to 8, "achtes" to 8,
        "одиннадцатая" to 11, "одиннадцатое" to 11, "одиннадцатого" to 11, "одиннадцатой" to 11, "одиннадцатом" to 11, "одиннадцатую" to 11,
        "двенадцатая" to 12, "двенадцатое" to 12, "двенадцатого" to 12, "двенадцатой" to 12, "двенадцатом" to 12, "двенадцатую" to 12,
        "тринадцатая" to 13, "тринадцатое" to 13, "тринадцатого" to 13, "тринадцатой" to 13, "тринадцатом" to 13, "тринадцатую" to 13,
        "четырнадцатая" to 14, "четырнадцатое" to 14, "четырнадцатого" to 14, "четырнадцатой" to 14, "четырнадцатом" to 14, "четырнадцатую" to 14,
        "пятнадцатая" to 15, "пятнадцатое" to 15, "пятнадцатого" to 15, "пятнадцатой" to 15, "пятнадцатом" to 15, "пятнадцатую" to 15,
        "шестнадцатая" to 16, "шестнадцатое" to 16, "шестнадцатого" to 16, "шестнадцатой" to 16, "шестнадцатом" to 16, "шестнадцатую" to 16,
        "семнадцатая" to 17, "семнадцатое" to 17, "семнадцатого" to 17, "семнадцатой" to 17, "семнадцатом" to 17, "семнадцатую" to 17,
        "восемнадцатая" to 18, "восемнадцатое" to 18, "восемнадцатого" to 18, "восемнадцатой" to 18, "восемнадцатом" to 18, "восемнадцатую" to 18,
        "девятнадцатая" to 19, "девятнадцатое" to 19, "девятнадцатого" to 19, "девятнадцатой" to 19, "девятнадцатом" to 19, "девятнадцатую" to 19,
        "двадцатая" to 20, "двадцатое" to 20, "двадцатого" to 20, "двадцатой" to 20, "двадцатом" to 20, "двадцатую" to 20,
        "тридцатая" to 30, "тридцатое" to 30, "тридцатого" to 30, "тридцатой" to 30, "тридцатом" to 30, "тридцатую" to 30,
        "сороковая" to 40, "сороковое" to 40, "сорокового" to 40, "сороковой" to 40, "сороковом" to 40, "сороковую" to 40,
        "пятидесятая" to 50, "пятидесятое" to 50, "пятидесятого" to 50, "пятидесятой" to 50, "пятидесятом" to 50, "пятидесятую" to 50,
        "шестидесятая" to 60, "шестидесятое" to 60, "шестидесятого" to 60, "шестидесятой" to 60, "шестидесятом" to 60, "шестидесятую" to 60,
        "семидесятая" to 70, "семидесятое" to 70, "семидесятого" to 70, "семидесятой" to 70, "семидесятом" to 70, "семидесятую" to 70,
        "восьмидесятая" to 80, "восьмидесятое" to 80, "восьмидесятого" to 80, "восьмидесятой" to 80, "восьмидесятом" to 80, "восьмидесятую" to 80,
        "девяностая" to 90, "девяностое" to 90, "девяностого" to 90, "девяностой" to 90, "девяностом" to 90, "девяностую" to 90,
        "сотая" to 100, "сотое" to 100, "сотого" to 100, "сотой" to 100, "сотом" to 100, "сотую" to 100,
        "двухсотая" to 200, "двухсотое" to 200, "двухсотого" to 200, "двухсотой" to 200, "двухсотом" to 200, "двухсотую" to 200
    )
    private val ORDINAL_DIGIT_SUFFIX = Regex("(\\d+)(?:[\\s\\-]*(?:stem|stes|ster|sten|ste|ter|tem|tes|ten|te|inci|ıncı|uncu|üncü|nci|ncı|ncu|ncü|ci|cı|cu|cü|th|st|nd|rd|ого|ому|ую|ей|ое|ые|ие|ых|их|ом|го|му|ая|ый|ий|ой|я|й|е|м)(?![\\p{L}\\p{N}])|\\.(?=\\s|$))", RegexOption.IGNORE_CASE)
    private val FILLER_REGEX = Regex("(?<![\\p{L}\\p{N}])(?:" + (SURA_LABELS + AYAH_LABELS + EXTRA_FILLERS).sortedByDescending { it.length }.joinToString("|") { Regex.escape(it) } + ")(?![\\p{L}\\p{N}])")
    private val LEADING_COMMAND_REGEX = Regex("^(?:открой|покажи|прочитай|читай|open|show|read|zeige|zeig|offne|lies|ac|goster|oku|oxu|kec)(?![\\p{L}\\p{N}])\\s*")
    private val PREFIX_REGEX = Regex("^(?:аль|ал|эль|эл|аш|ар|ас|ан|ат|ад|аз|asch|ash|adh|al|el|ar|as|an|at|ad|az|e[lsrntdz])[\\s\\-]+")
    private val SUFFIX_REGEX = Regex("(?:lar|ler|dan|den|tan|ten|nda|nde|ni|nu|si|su|da|de|ta|te|ya|ye|a|e|i|u|у|ю|ы|и|е|ой|ом|а|я)$")

    // Unique colloquial aliases, case forms, alternative translations, and common typos
    private val SURAH_ALIASES = mapOf(
        1 to listOf("фатиху", "fatihəni"),
        2 to listOf("бокара", "бокару", "бакару", "карова", "корову", "курси", "bakarah"),
        3 to listOf("имран", "аали имран", "al imran", "das haus imran"),
        4 to listOf("нису", "nisə"),
        5 to listOf("маиду"),
        7 to listOf("ограды"),
        8 to listOf("анфал"),
        9 to listOf("товба", "tawba"),
        13 to listOf("raad"),
        14 to listOf("ибрагим"),
        16 to listOf("die bienen"),
        19 to listOf("мария"),
        20 to listOf("таха"),
        22 to listOf("паломничество", "al-haddsch"),
        28 to listOf("die geschichten"),
        32 to listOf("поклон", "as-sadschda"),
        33 to listOf("союзники"),
        35 to listOf("фатир"),
        36 to listOf("йасин"),
        37 to listOf("выстроившиеся"),
        40 to listOf("мумин", "mumin"),
        41 to listOf("фуссилат"),
        42 to listOf("shura"),
        45 to listOf("коленопреклоненная", "al-dschathiya"),
        47 to listOf("мухаммед"),
        49 to listOf("al-hudschurat"),
        51 to listOf("рассеивающие"),
        53 to listOf("an-nadschm"),
        54 to listOf("луна"),
        56 to listOf("вакия"),
        58 to listOf("муджадила", "al-mudschadila"),
        61 to listOf("ряды"),
        62 to listOf("жума", "al-dschumua"),
        63 to listOf("münafiqin"),
        64 to listOf("взаимное обделение"),
        68 to listOf("калам", "перо"),
        70 to listOf("al-maaridsch"),
        72 to listOf("al-dschinn"),
        77 to listOf("мурсалат"),
        84 to listOf("inşiqaq"),
        85 to listOf("al-burudsch", "die sternbilder"),
        87 to listOf("ала", "высочайший"),
        88 to listOf("al-ghaschiya", "die überwältigende"),
        89 to listOf("al-fadschr"),
        92 to listOf("лейл"),
        93 to listOf("der helle morgen"),
        94 to listOf("инширах", "inşirah", "şərh", "das weiten"),
        95 to listOf("die feigen"),
        96 to listOf("алак"),
        97 to listOf("могущество"),
        99 to listOf("зальзала", "зилзала", "сотрясение", "die erschütterung"),
        101 to listOf("die polternde"),
        103 to listOf("время"),
        105 to listOf("фил"),
        107 to listOf("мелочь"),
        108 to listOf("кавсар", "al-kauthar"),
        111 to listOf("лахаб", "ləhəb"),
        112 to listOf("ихлас", "очищение веры", "ixlas", "die reinheit des glaubens"),
        113 to listOf("фалак", "das morgengrauen")
    )

    private data class CandidateEntry(val normalized: String, val folded: String)

    private class SurahCandidateIndex(
        val bySura: Array<List<CandidateEntry>>,
        val arabicNormalized: Array<String>
    )

    @Volatile
    private var cachedIndexKey: Int = 0
    @Volatile
    private var cachedIndex: SurahCandidateIndex? = null

    fun parseForGoto(
        raw: String,
        suraNamesTr: Array<String>,
        allSuraMeanings: List<Array<String>>,
        suraNamesArabic: Array<String>,
        allSuraNames: List<Array<String>> = emptyList()
    ): ParsedVerseRef? {
        val text = raw.trim()
        if (text.isEmpty()) return null

        // 0. acikkuran.com & quran.com URL formats
        for (urlRegex in listOf(ACIKKURAN_URL_REGEX, QURAN_COM_URL_REGEX)) {
            urlRegex.find(text)?.let { m ->
                val seg1 = m.groupValues[1]
                val ayah = m.groupValues[2].toIntOrNull() ?: 1
                val sura = seg1.toIntOrNull()?.takeIf { it in 1..Constants.SURAS_COUNT }
                    ?: findSuraFuzzy(seg1.replace('-', ' '), suraNamesTr, allSuraMeanings, suraNamesArabic, allSuraNames)
                return sura?.let { validRef(it, ayah) }
            }
        }

        if (NEGATIVE_AYAH_AFTER_SEP_REGEX.containsMatchIn(text)) return null

        val cleanedText = ORDINAL_DIGIT_SUFFIX.replace(text, "$1")
        val normalized = normalizeBasic(cleanedText).replace(LEADING_COMMAND_REGEX, "").trim()

        // 0.5 Explicit inline "sura:ayah" inside a phrase (e.g. "2:255 сура бакара", "2:255,")
        INLINE_COLON_PAIR_REGEX.find(cleanedText)?.let { m ->
            val sura = m.groupValues[1].toIntOrNull()
            val ayah = m.groupValues[2].toIntOrNull()
            if (sura != null && ayah != null) {
                return validRef(sura, ayah)
            }
        }

        val lower = replaceNumberWords(normalized)

        // 1. Direct numeric formats: "2:255", "2.3", "2,8", "2/8", "2"
        parseDirectNumeric(lower)?.let { return it }

        // 2. Labelled orders: "сура 6 аят 5", "аят 5 сура 6", "6 сура", "2-я сура 255"
        parseLabelledNumberOrder(lower)?.let { return it }

        // 3. Name + "2:255" or "2 255" (e.g. "бакара 2:255", "Аль-Бакара 2 255")
        NAME_PAIR_REGEX.matchEntire(lower)?.let { m ->
            val sura = m.groupValues[2].toIntOrNull()
            val ayah = m.groupValues[3].toIntOrNull()
            if (sura != null && ayah != null && sura in 1..Constants.SURAS_COUNT) {
                return validRef(sura, ayah)
            }
        }

        // 4. "аят 5 сура бакара" / "255 vers al-baqara" / "корова 255 аят" / "ясин 10" / "bəqərə 255"
        AYAH_FIRST_NAME_REGEX.matchEntire(lower)?.let { m ->
            val ayah = m.groupValues[1].toIntOrNull()
            val namePart = m.groupValues[2].trim()
            if (namePart.isNotEmpty() && ayah != null) {
                val sura = findSuraFuzzy(namePart, suraNamesTr, allSuraMeanings, suraNamesArabic, allSuraNames)
                if (sura != null) {
                    return validRef(sura, ayah)
                }
            }
        }
        NUMBER_AYAH_LABEL_NAME_REGEX.matchEntire(lower)?.let { m ->
            val ayah = m.groupValues[1].toIntOrNull()
            val namePart = m.groupValues[2].trim()
            if (namePart.isNotEmpty() && ayah != null) {
                val sura = findSuraFuzzy(namePart, suraNamesTr, allSuraMeanings, suraNamesArabic, allSuraNames)
                if (sura != null) {
                    return validRef(sura, ayah)
                }
            }
        }
        NAME_AND_AYAH_REGEX.matchEntire(lower)?.let { m ->
            val namePart = m.groupValues[1].trim()
            val ayah = m.groupValues[2].toIntOrNull()
            if (namePart.isNotEmpty() && ayah != null) {
                val sura = findSuraFuzzy(namePart, suraNamesTr, allSuraMeanings, suraNamesArabic, allSuraNames)
                if (sura != null) {
                    return validRef(sura, ayah)
                }
            }
        }
        NUMBER_FIRST_NAME_REGEX.matchEntire(lower)?.let { m ->
            val ayah = m.groupValues[1].toIntOrNull()
            val namePart = m.groupValues[2].trim()
            if (namePart.isNotEmpty() && ayah != null) {
                val sura = findSuraFuzzy(namePart, suraNamesTr, allSuraMeanings, suraNamesArabic, allSuraNames)
                if (sura != null) {
                    return validRef(sura, ayah)
                }
            }
        }

        // 5. Name only (with typo tolerance / aliases / case endings across all 5 languages)
        val sura = findSuraFuzzy(lower, suraNamesTr, allSuraMeanings, suraNamesArabic, allSuraNames)
        return sura?.let { ParsedVerseRef(it, 1) }
    }

    private fun parseGermanCompoundNumber(token: String): Int? {
        NUMBER_WORDS[token]?.let { return it }
        for (suffix in listOf("stes", "stem", "sten", "ster", "ste", "tes", "tem", "ten", "ter", "te")) {
            if (token.length > suffix.length + 2 && token.endsWith(suffix)) {
                val base = token.removeSuffix(suffix)
                val baseVal = parseGermanCompoundNumber(base)
                if (baseVal != null && baseVal >= 1) return baseVal
            }
        }
        var hundreds = 0
        var rest = token
        when {
            rest.startsWith("zweihundert") -> {
                hundreds = 200
                rest = rest.removePrefix("zweihundert")
            }
            rest.startsWith("einhundert") -> {
                hundreds = 100
                rest = rest.removePrefix("einhundert")
            }
            rest.startsWith("hundert") -> {
                hundreds = 100
                rest = rest.removePrefix("hundert")
            }
        }
        if (hundreds > 0 && rest.startsWith("und")) {
            rest = rest.removePrefix("und")
        }
        if (rest.isEmpty()) return if (hundreds > 0) hundreds else null
        NUMBER_WORDS[rest]?.let { value ->
            if (value in 1..99) return hundreds + value
        }
        val germanUnits = listOf(
            "ein" to 1, "eins" to 1, "zwei" to 2, "zwo" to 2, "drei" to 3, "vier" to 4,
            "funf" to 5, "sechs" to 6, "sieben" to 7, "acht" to 8, "neun" to 9
        )
        val germanTens = setOf(20, 30, 40, 50, 60, 70, 80, 90)
        for ((unitWord, unitVal) in germanUnits) {
            val prefix = "${unitWord}und"
            if (rest.startsWith(prefix)) {
                val tensVal = NUMBER_WORDS[rest.removePrefix(prefix)]
                if (tensVal != null && tensVal in germanTens) {
                    return hundreds + tensVal + unitVal
                }
            }
        }
        return null
    }

    private fun replaceNumberWords(normalized: String): String {
        val tokens = normalized.split(WHITESPACE_REGEX).filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return normalized
        val hundredWords = setOf("hundred", "hundert", "yuz")
        val joinWords = setOf("and", "und", "и", "ve")
        val tensSet = setOf(20, 30, 40, 50, 60, 70, 80, 90)
        val converted = mutableListOf<String>()
        var i = 0
        while (i < tokens.size) {
            val token = tokens[i]
            val digitVal = token.toIntOrNull()
            if (digitVal != null) {
                converted.add(token)
                i++
                continue
            }
            if (token == "a" && i + 1 < tokens.size && tokens[i + 1] == "hundred") {
                var number = 100
                var consumed = 2
                if (i + consumed < tokens.size && tokens[i + consumed] in joinWords) {
                    consumed++
                }
                if (i + consumed < tokens.size) {
                    val next = tokens[i + consumed].toIntOrNull() ?: parseGermanCompoundNumber(tokens[i + consumed])
                    if (next != null && next in 1..99) {
                        number += next
                        consumed++
                        if (next in tensSet && i + consumed < tokens.size) {
                            val unit = parseGermanCompoundNumber(tokens[i + consumed])
                            if (unit != null && unit in 1..9) {
                                number += unit
                                consumed++
                            }
                        }
                    }
                }
                converted.add(number.toString())
                i += consumed
                continue
            }
            val first = parseGermanCompoundNumber(token)
            if (first == null) {
                converted.add(tokens[i++])
                continue
            }
            var number = first
            var consumed = 1
            if (first == 100 || first == 200) {
                var afterJoin = consumed
                if (i + afterJoin < tokens.size && tokens[i + afterJoin] in joinWords) {
                    afterJoin++
                }
                if (i + afterJoin < tokens.size) {
                    val nextTok = tokens[i + afterJoin]
                    val next = nextTok.toIntOrNull() ?: parseGermanCompoundNumber(nextTok)
                    if (next != null && next in 1..99) {
                        number += next
                        consumed = afterJoin + 1
                        if (next in 1..9 && i + consumed + 1 < tokens.size && tokens[i + consumed] == "und") {
                            val tens = NUMBER_WORDS[tokens[i + consumed + 1]]
                            if (tens != null && tens in tensSet) {
                                number = first + tens + next
                                consumed += 2
                            }
                        } else if ((next in tensSet || (next == 10 && nextTok == "on")) && i + consumed < tokens.size) {
                            val unit = parseGermanCompoundNumber(tokens[i + consumed])
                            if (unit != null && unit in 1..9) {
                                number += unit
                                consumed++
                            }
                        }
                    }
                }
            } else if (first in 1..2 && i + 1 < tokens.size && tokens[i + 1] in hundredWords) {
                number = first * 100
                consumed = 2
                var afterJoin = consumed
                if (i + afterJoin < tokens.size && tokens[i + afterJoin] in joinWords) {
                    afterJoin++
                }
                if (i + afterJoin < tokens.size) {
                    val nextTok = tokens[i + afterJoin]
                    val next = nextTok.toIntOrNull() ?: parseGermanCompoundNumber(nextTok)
                    if (next != null && next in 1..99) {
                        number += next
                        consumed = afterJoin + 1
                        if (next in 1..9 && i + consumed + 1 < tokens.size && tokens[i + consumed] == "und") {
                            val tens = NUMBER_WORDS[tokens[i + consumed + 1]]
                            if (tens != null && tens in tensSet) {
                                number = first * 100 + tens + next
                                consumed += 2
                            }
                        } else if ((next in tensSet || (next == 10 && nextTok == "on")) && i + consumed < tokens.size) {
                            val unit = parseGermanCompoundNumber(tokens[i + consumed])
                            if (unit != null && unit in 1..9) {
                                number += unit
                                consumed++
                            }
                        }
                    }
                }
            } else if (first in 1..9 && i + 2 < tokens.size && tokens[i + 1] == "und") {
                val tens = NUMBER_WORDS[tokens[i + 2]]
                if (tens != null && tens in tensSet) {
                    number = tens + first
                    consumed = 3
                }
            } else if ((first in tensSet || (first == 10 && token == "on")) && i + 1 < tokens.size) {
                val unit = NUMBER_WORDS[tokens[i + 1]]
                if (unit != null && unit in 1..9) {
                    number += unit
                    consumed++
                }
            }
            converted.add(number.toString())
            i += consumed
        }
        return converted.joinToString(" ")
    }

    private fun parseLabelledNumberOrder(raw: String): ParsedVerseRef? {
        val tokens = NUMBER_OR_LABEL_TOKEN_REGEX.findAll(normalizeBasic(raw))
            .map { it.value }
            .toList()
        val suraLabelIndex = tokens.indexOfFirst { it in SURA_LABELS }
        val ayahLabelIndex = tokens.indexOfFirst { it in AYAH_LABELS }
        if (suraLabelIndex < 0 && ayahLabelIndex < 0) return null

        fun adjacentNumberIndices(labelIndex: Int): List<Int> = listOf(labelIndex - 1, labelIndex + 1)
            .filter { index -> index in tokens.indices && tokens[index].all { character -> character.isDigit() } }

        val suraIndex: Int
        val ayahIndex: Int
        if (suraLabelIndex >= 0 && ayahLabelIndex >= 0) {
            val pair = adjacentNumberIndices(suraLabelIndex)
                .flatMap { candidateSuraIndex ->
                    adjacentNumberIndices(ayahLabelIndex)
                        .filter { candidateAyahIndex -> candidateAyahIndex != candidateSuraIndex }
                        .map { candidateAyahIndex ->
                            Triple(
                                candidateSuraIndex,
                                candidateAyahIndex,
                                abs(candidateSuraIndex - suraLabelIndex) +
                                    abs(candidateAyahIndex - ayahLabelIndex)
                            )
                        }
                    }
                .minByOrNull { it.third }
                ?: return null
            suraIndex = pair.first
            ayahIndex = pair.second
        } else {
            val labelIndex = maxOf(suraLabelIndex, ayahLabelIndex)
            val candidates = adjacentNumberIndices(labelIndex)
            // Prefer the number following a label; if none follows, use the preceding number.
            // Exception: if suraLabel has both preceding (1..114) and following (> 114), prefer preceding (e.g. "2-я сура 255").
            val labelledNumberIndex = if (suraLabelIndex >= 0 && candidates.size >= 2) {
                val beforeIdx = candidates.firstOrNull { it < labelIndex }
                val afterIdx = candidates.firstOrNull { it > labelIndex }
                val beforeVal = beforeIdx?.let { tokens[it].toIntOrNull() }
                val afterVal = afterIdx?.let { tokens[it].toIntOrNull() }
                if (beforeVal != null && beforeVal in 1..Constants.SURAS_COUNT &&
                    afterVal != null && afterVal > Constants.SURAS_COUNT
                ) {
                    beforeIdx
                } else {
                    afterIdx ?: beforeIdx ?: return null
                }
            } else {
                candidates.firstOrNull { it > labelIndex }
                    ?: candidates.firstOrNull { it < labelIndex }
                    ?: return null
            }
            val otherNumberIndex = tokens.indices
                .filter { index ->
                    index != labelledNumberIndex &&
                        tokens[index].all { character -> character.isDigit() }
                }
                .minByOrNull { abs(it - labelIndex) }

            if (suraLabelIndex >= 0) {
                if (otherNumberIndex == null) {
                    val sura = tokens[labelledNumberIndex].toIntOrNull() ?: return null
                    return if (sura in 1..Constants.SURAS_COUNT) ParsedVerseRef(sura, 1) else null
                }
                suraIndex = labelledNumberIndex
                ayahIndex = otherNumberIndex
            } else {
                ayahIndex = labelledNumberIndex
                suraIndex = otherNumberIndex ?: return null
            }
        }

        val sura = tokens[suraIndex].toIntOrNull() ?: return null
        val ayah = tokens[ayahIndex].toIntOrNull() ?: return null
        return validRef(sura, ayah)
    }

    private fun validRef(sura: Int, ayah: Int): ParsedVerseRef {
        val clampedSura = sura.coerceIn(1, Constants.SURAS_COUNT)
        val maxAyah = QuranInfo.getNumAyahs(clampedSura)
        return ParsedVerseRef(clampedSura, ayah.coerceIn(1, maxAyah))
    }

    private fun parseDirectNumeric(text: String): ParsedVerseRef? {
        REF_PAIR_REGEX.matchEntire(text)?.let { m ->
            val sura = m.groupValues[1].toIntOrNull() ?: return null
            val ayah = m.groupValues[2].toIntOrNull() ?: return null
            return validRef(sura, ayah)
        }

        SURA_ONLY_REGEX.matchEntire(text)?.let { m ->
            val sura = m.groupValues[1].toIntOrNull() ?: return null
            return validRef(sura, 1)
        }
        return null
    }

    private fun normalizeBasic(value: String): String =
        value.replace("İ", "i")
            .replace("I\u0307", "i")
            .lowercase(Locale.ROOT)
            .replace("\u0307", "")
            .replace("ё", "е")
            .replace("ə", "e")
            .replace("ş", "s")
            .replace("ç", "c")
            .replace("ğ", "g")
            .replace("ö", "o")
            .replace("ü", "u")
            .replace("ä", "a")
            .replace("ß", "ss")
            .replace("â", "a")
            .replace("î", "i")
            .replace("û", "u")
            .replace("ı", "i")
            .replace("'", "")
            .replace("’", "")
            .replace(PUNCTUATION_REGEX, " ")
            .replace(WHITESPACE_REGEX, " ")
            .trim()

    private fun stripFillersAndPrefix(value: String): String =
        normalizeBasic(value)
            .replace(FILLER_REGEX, " ")
            .replace(WHITESPACE_REGEX, " ")
            .trim()
            .replace(PREFIX_REGEX, "")
            .trim()

    private fun stripSuffixIfLong(value: String): String {
        if (value.length <= 4) return value
        val stripped = value.replace(SUFFIX_REGEX, "")
        return if (stripped.length >= 3) stripped else value
    }

    private val WHITESPACE_REGEX = Regex("\\s+")
    private val PUNCTUATION_REGEX = Regex("[,.;:!?«»\"()—–\\-/\\\\،؛]+")
    private val ARABIC_DIACRITICS_REGEX = Regex("\\p{M}+")

    private fun normalizeArabic(value: String): String =
        value.replace(ARABIC_DIACRITICS_REGEX, "")
            .replace("سورة", "")
            .replace('أ', 'ا')
            .replace('إ', 'ا')
            .replace('آ', 'ا')
            .replace('ة', 'ه')
            .replace('ى', 'ي')
            .trim()

    private fun phoneticFold(value: String): String =
        value
            .replace("sch", "s")
            .replace("sh", "s")
            .replace("kh", "h")
            .replace("ch", "h")
            .replace("w", "v")
            .replace("о", "а")
            .replace("ы", "и")
            .replace("э", "е")
            .replace("у", "ю")
            .replace("й", "и")
            .replace("o", "a")
            .replace("e", "a")
            .replace("x", "h")
            .replace("q", "k")

    private fun getOrBuildCandidateIndex(
        suraNamesTr: Array<String>,
        allSuraMeanings: List<Array<String>>,
        suraNamesArabic: Array<String>,
        allSuraNames: List<Array<String>>
    ): SurahCandidateIndex {
        var key = System.identityHashCode(suraNamesTr) * 31 +
            System.identityHashCode(suraNamesArabic)
        for (arr in allSuraNames) {
            key = key * 31 + System.identityHashCode(arr)
        }
        for (arr in allSuraMeanings) {
            key = key * 31 + System.identityHashCode(arr)
        }
        cachedIndex?.let { if (cachedIndexKey == key) return it }

        val bySura = Array(Constants.SURAS_COUNT) { i ->
            val suraNo = i + 1
            val unique = linkedSetOf<String>()
            suraNamesTr.getOrNull(i)?.let {
                val c = stripFillersAndPrefix(it)
                if (c.isNotEmpty()) unique.add(c)
            }
            for (namesArray in allSuraNames) {
                namesArray.getOrNull(i)?.let {
                    val c = stripFillersAndPrefix(it)
                    if (c.isNotEmpty()) unique.add(c)
                }
            }
            for (meaningsArray in allSuraMeanings) {
                meaningsArray.getOrNull(i)?.split(",", ";")?.forEach {
                    val c = stripFillersAndPrefix(it)
                    if (c.isNotEmpty()) unique.add(c)
                }
            }
            SURAH_ALIASES[suraNo]?.forEach {
                val c = stripFillersAndPrefix(it)
                if (c.isNotEmpty()) unique.add(c)
            }
            unique.map { CandidateEntry(it, phoneticFold(it)) }
        }
        val arabicNormalized = Array(Constants.SURAS_COUNT) { i ->
            normalizeArabic(suraNamesArabic.getOrNull(i).orEmpty())
        }
        return SurahCandidateIndex(bySura, arabicNormalized).also {
            cachedIndexKey = key
            cachedIndex = it
        }
    }

    private fun findSuraFuzzy(
        rawQuery: String,
        suraNamesTr: Array<String>,
        allSuraMeanings: List<Array<String>>,
        suraNamesArabic: Array<String>,
        allSuraNames: List<Array<String>> = emptyList()
    ): Int? {
        val qBase = stripFillersAndPrefix(rawQuery)
        if (qBase.length < 2) return null
        val qStem = stripSuffixIfLong(qBase)
        val queries = if (qStem != qBase) listOf(qBase, qStem) else listOf(qBase)
        val rawAr = normalizeArabic(rawQuery)
        val index = getOrBuildCandidateIndex(suraNamesTr, allSuraMeanings, suraNamesArabic, allSuraNames)

        var bestSura: Int? = null
        var bestScore = Int.MAX_VALUE

        for (i in 0 until Constants.SURAS_COUNT) {
            val suraNo = i + 1
            val ar = index.arabicNormalized[i]
            if (rawAr.isNotEmpty() && ar.isNotEmpty() && (rawAr == ar || ar.startsWith(rawAr) || ar.contains(rawAr))) {
                val score = if (rawAr == ar) 0 else if (ar.startsWith(rawAr)) 1 else 2
                if (score < bestScore) {
                    bestScore = score
                    bestSura = suraNo
                }
            }

            val candidates = index.bySura[i]
            for (q in queries) {
                val qFold = phoneticFold(q)
                for (entry in candidates) {
                    val cand = entry.normalized
                    val score = when {
                        q == cand -> 0
                        cand.startsWith(q) -> 1
                        q.startsWith(cand) && cand.length >= 3 -> 2
                        cand.contains(q) && q.length >= 3 -> 3
                        else -> {
                            val candFold = entry.folded
                            if (qFold == candFold) {
                                1
                            } else {
                                val maxLen = maxOf(q.length, cand.length)
                                val maxDist = when {
                                    maxLen <= 4 -> 1
                                    maxLen <= 7 -> 2
                                    else -> 3
                                }
                                val d1 = levenshtein(q, cand, maxDist)
                                val d2 = levenshtein(qFold, candFold, maxDist)
                                val d = minOf(d1, d2)
                                if (d <= maxDist) 10 + d else Int.MAX_VALUE
                            }
                        }
                    }
                    if (score < bestScore) {
                        bestScore = score
                        bestSura = suraNo
                    }
                }
            }
        }

        return bestSura
    }

    private fun levenshtein(a: String, b: String, maxDist: Int): Int {
        val m = a.length
        val n = b.length
        if (abs(m - n) > maxDist) return maxDist + 1
        var prev = IntArray(n + 1) { it }
        var curr = IntArray(n + 1)
        for (i in 1..m) {
            curr[0] = i
            var rowMin = curr[0]
            val ca = a[i - 1]
            for (j in 1..n) {
                val cost = if (ca == b[j - 1]) 0 else 1
                val v = minOf(prev[j] + 1, curr[j - 1] + 1, prev[j - 1] + cost)
                curr[j] = v
                if (v < rowMin) rowMin = v
            }
            if (rowMin > maxDist) return maxDist + 1
            val tmp = prev
            prev = curr
            curr = tmp
        }
        return prev[n]
    }
}
