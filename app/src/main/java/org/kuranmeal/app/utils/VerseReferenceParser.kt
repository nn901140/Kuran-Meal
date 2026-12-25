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
    private val ACIKKURAN_URL_REGEX = Regex("(?:https?://)?(?:www\\.)?acikkuran\\.com/(?:[a-z]{2}/)?([^/?#\\s]+)(?:[/#](\\d{1,3}))?", RegexOption.IGNORE_CASE)
    private val QURAN_COM_URL_REGEX = Regex("(?:https?://)?(?:www\\.)?quran\\.com/(?:[a-z]{2}/)?([^/?#:\\s]+)(?:[:/#](\\d{1,3}))?", RegexOption.IGNORE_CASE)
    private val NAME_PAIR_REGEX = Regex("^\\s*(.+?)\\s+(\\d{1,3})\\s*[:\\-.,;/\\\\]+\\s*(\\d{1,3})\\s*$")
    private val NAME_AND_AYAH_REGEX = Regex("^\\s*(.+?)\\s+(\\d{1,3})\\s*(?:$AYAH_LABEL_PATTERN)?\\s*$")
    private val AYAH_FIRST_NAME_REGEX = Regex("^\\s*(?:$AYAH_LABEL_PATTERN)\\s*(\\d{1,3})\\s+(.+?)\\s*$")
    private val NUMBER_AYAH_LABEL_NAME_REGEX = Regex("^\\s*(\\d{1,3})\\s+(?:$AYAH_LABEL_PATTERN)\\s+(.+?)\\s*$")
    private val NUMBER_OR_LABEL_TOKEN_REGEX = Regex("[\\p{L}]+|\\d+")
    private val NUMBER_WORDS = mapOf(
        "zero" to 0, "oh" to 0, "one" to 1, "a" to 1, "two" to 2, "three" to 3, "four" to 4,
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
        "сто" to 100
    )
    private val ORDINAL_DIGIT_SUFFIX = Regex("(\\d+)(?:[\\s\\-]*(?:sten|ste|ten|te|inci|ıncı|uncu|üncü|nci|ncı|ncu|ncü|ci|cı|cu|cü|th|st|nd|rd|ая|ый|ий|ой|я|й|е)\\b|\\.(?=\\s|$))", RegexOption.IGNORE_CASE)
    private val FILLER_REGEX = Regex("\\b(?:" + (SURA_LABELS + AYAH_LABELS + EXTRA_FILLERS).sortedByDescending { it.length }.joinToString("|") { Regex.escape(it) } + ")\\b")
    private val PREFIX_REGEX = Regex("^(?:аль|ал|эль|эл|аш|ар|ас|ан|ат|ад|аз|asch|ash|adh|al|el|ar|as|an|at|ad|az|ə[lşrsntdz])[\\s\\-]+")
    private val SUFFIX_REGEX = Regex("(?:lar|lər|dan|dən|tan|tən|nda|ndə|nı|ni|nu|nü|sı|si|su|sü|da|də|ta|tə|ya|yə|a|ə|ı|i|u|ü|у|ю|ы|и|е|ой|ом|а|я)$")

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
                if (sura != null) {
                    return validRef(sura, ayah)
                }
            }
        }

        val cleanedText = ORDINAL_DIGIT_SUFFIX.replace(text, "$1")
        val lower = normalizeBasic(cleanedText)

        // 1. Direct numeric formats: "2:255", "2.3", "2,8", "2/8", "2"
        parseDirectNumeric(cleanedText)?.let { return it }

        // 2. Number words & labelled orders: "сура 6 аят 5", "аят 5 сура 6", "6 сура", "пять шесть"
        parseNumberWords(cleanedText)?.let { return it }
        parseLabelledNumberOrder(cleanedText)?.let { return it }

        // 3. Name + "2:255" (e.g. "бакара 2:255")
        NAME_PAIR_REGEX.matchEntire(cleanedText)?.let { m ->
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

        // 5. Name only (with typo tolerance / aliases / case endings across all 5 languages)
        val sura = findSuraFuzzy(lower, suraNamesTr, allSuraMeanings, suraNamesArabic, allSuraNames)
        return sura?.let { ParsedVerseRef(it, 1) }
    }

    private fun parseGermanCompoundNumber(token: String): Int? {
        NUMBER_WORDS[token]?.let { return it }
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

    private fun parseNumberWords(raw: String): ParsedVerseRef? {
        val tokens = NUMBER_OR_LABEL_TOKEN_REGEX.findAll(normalizeBasic(raw)).map { it.value }.toList()
        if (tokens.none { parseGermanCompoundNumber(it) != null }) return null
        val converted = mutableListOf<String>()
        var i = 0
        while (i < tokens.size) {
            val value = tokens[i].toIntOrNull()
            if (value != null) {
                converted.add(value.toString())
                i++
                continue
            }
            val first = parseGermanCompoundNumber(tokens[i])
            if (first == null) {
                converted.add(tokens[i++])
                continue
            }
            var number = first
            var consumed = 1
            // Compose common forms such as "twenty five", "двадцать пять", "yirmi beş",
            // "yüz əlli beş", "fünf und zwanzig", and "one hundred fourteen" without joining two standalone numbers.
            if (first == 100 || first == 200) {
                if (i + consumed < tokens.size) {
                    val next = parseGermanCompoundNumber(tokens[i + consumed])
                    if (next != null && next in 1..99) {
                        number += next
                        consumed++
                        if ((next == 10 || next in setOf(20, 30, 40, 50, 60, 70, 80, 90)) && i + consumed < tokens.size) {
                            val unit = parseGermanCompoundNumber(tokens[i + consumed])
                            if (unit != null && unit in 1..9) {
                                number += unit
                                consumed++
                            }
                        }
                    }
                }
            } else if (i + consumed < tokens.size && parseGermanCompoundNumber(tokens[i + consumed]) == 100) {
                number = (if (first == 1) 1 else first) * 100
                consumed++
                if (i + consumed < tokens.size) {
                    val next = parseGermanCompoundNumber(tokens[i + consumed])
                    if (next != null && next in 1..99) {
                        number += next
                        consumed++
                        if ((next == 10 || next in setOf(20, 30, 40, 50, 60, 70, 80, 90)) && i + consumed < tokens.size) {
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
                if (tens != null && tens in setOf(20, 30, 40, 50, 60, 70, 80, 90)) {
                    number = tens + first
                    consumed = 3
                }
            } else if ((first == 10 || first in setOf(20, 30, 40, 50, 60, 70, 80, 90)) && i + 1 < tokens.size) {
                val unit = NUMBER_WORDS[tokens[i + 1]]
                if (unit != null && unit in 1..9 && first != 10) {
                    number += unit
                    consumed++
                } else if (first == 10 && unit != null && unit in 1..9 && tokens[i] == "on") {
                    number += unit
                    consumed++
                }
            }
            converted.add(number.toString())
            i += consumed
        }

        val numbers = converted.mapNotNull { it.toIntOrNull() }
        val labels = converted.any { it in SURA_LABELS || it in AYAH_LABELS }
        if (!labels && numbers.size == 2) {
            val sura = numbers[0]
            val ayah = numbers[1]
            if (sura in 1..Constants.SURAS_COUNT) {
                return validRef(sura, ayah)
            }
        }
        return parseLabelledNumberOrder(converted.joinToString(" "))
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
            val labelledNumberIndex = candidates.firstOrNull { it > labelIndex }
                ?: candidates.firstOrNull { it < labelIndex }
                ?: return null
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

    private fun validRef(sura: Int, ayah: Int): ParsedVerseRef? {
        if (sura !in 1..Constants.SURAS_COUNT) return null
        val maxAyah = QuranInfo.getNumAyahs(sura)
        return if (ayah in 1..maxAyah) ParsedVerseRef(sura, ayah) else null
    }

    private fun parseDirectNumeric(text: String): ParsedVerseRef? {
        REF_PAIR_REGEX.matchEntire(text)?.let { m ->
            val sura = m.groupValues[1].toIntOrNull() ?: return null
            val ayah = m.groupValues[2].toIntOrNull() ?: return null
            if (sura in 1..Constants.SURAS_COUNT) {
                val maxAyah = QuranInfo.getNumAyahs(sura)
                if (ayah in 1..maxAyah) return ParsedVerseRef(sura, ayah)
            }
            return null
        }

        SURA_ONLY_REGEX.matchEntire(text)?.let { m ->
            val sura = m.groupValues[1].toIntOrNull() ?: return null
            if (sura in 1..Constants.SURAS_COUNT) {
                return ParsedVerseRef(sura, 1)
            }
            return null
        }
        return null
    }

    private fun normalizeBasic(value: String): String =
        value.lowercase(Locale.ROOT)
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
            .replace("İ", "i")
            .replace("'", "")
            .replace("’", "")
            .replace("-", " ")
            .replace(Regex("\\s+"), " ")
            .trim()

    private fun stripFillersAndPrefix(value: String): String =
        normalizeBasic(value)
            .replace(FILLER_REGEX, " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .replace(PREFIX_REGEX, "")
            .trim()

    private fun stripSuffixIfLong(value: String): String {
        if (value.length <= 4) return value
        val stripped = value.replace(SUFFIX_REGEX, "")
        return if (stripped.length >= 3) stripped else value
    }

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
        val key = (System.identityHashCode(suraNamesTr) * 31 +
            allSuraNames.size * 17 +
            allSuraMeanings.size * 13 +
            System.identityHashCode(suraNamesArabic))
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
