package org.kuranmeal.app.utils

import org.kuranmeal.app.common.Constants
import java.util.Locale
import kotlin.math.abs

data class ParsedVerseRef(val sura: Int, val ayah: Int)

object VerseReferenceParser {

    private val REF_PAIR_REGEX = Regex("^\\s*(\\d{1,3})\\s*[:\\-.,;/\\\\\\s]+\\s*(\\d{1,3})\\s*$")
    private val SURA_ONLY_REGEX = Regex("^\\s*(\\d{1,3})\\s*$")
    private val ACIKKURAN_URL_REGEX = Regex("(?:https?://)?(?:www\\.)?acikkuran\\.com/(?:[a-z]{2}/)?([^/?#\\s]+)(?:/(\\d{1,3}))?", RegexOption.IGNORE_CASE)
    private val NAME_PAIR_REGEX = Regex("^\\s*(.+?)\\s+(\\d{1,3})\\s*[:\\-.,;/\\\\]+\\s*(\\d{1,3})\\s*$")
    private val NAME_AND_AYAH_REGEX = Regex("^\\s*(.+?)\\s+(\\d{1,3})\\s*(?:аят|аята|аяту|аяте|ayet|ayeti|ayah|verse|ayə|ayəsi)?\\s*$")
    private val AYAH_FIRST_NAME_REGEX = Regex("^\\s*(?:аят|аята|аяту|аяте|ayet|ayeti|ayah|verse|ayə|ayəsi)\\s*(\\d{1,3})\\s+(.+?)\\s*$")
    private val NUMBER_OR_LABEL_TOKEN_REGEX = Regex("[\\p{L}]+|\\d+")
    private val NUMBER_WORDS = mapOf(
        "zero" to 0, "oh" to 0, "one" to 1, "a" to 1, "two" to 2, "three" to 3, "four" to 4,
        "five" to 5, "six" to 6, "seven" to 7, "eight" to 8, "nine" to 9, "ten" to 10,
        "eleven" to 11, "twelve" to 12, "thirteen" to 13, "fourteen" to 14, "fifteen" to 15,
        "sixteen" to 16, "seventeen" to 17, "eighteen" to 18, "nineteen" to 19,
        "twenty" to 20, "thirty" to 30, "forty" to 40, "fifty" to 50, "sixty" to 60,
        "seventy" to 70, "eighty" to 80, "ninety" to 90, "hundred" to 100,
        "bir" to 1, "iki" to 2, "uc" to 3, "dort" to 4, "bes" to 5, "alti" to 6,
        "yedi" to 7, "sekiz" to 8, "dokuz" to 9, "on" to 10, "onbir" to 11, "oniki" to 12,
        "onuc" to 13, "ondort" to 14, "onbes" to 15, "onalti" to 16, "onyedi" to 17,
        "onsekiz" to 18, "ondokuz" to 19, "yirmi" to 20, "otuz" to 30, "kirk" to 40,
        "elli" to 50, "altmis" to 60, "yetmis" to 70, "seksen" to 80, "doksan" to 90,
        "yuz" to 100,
        "sifir" to 0, "bir" to 1, "iki" to 2, "uc" to 3, "dord" to 4, "bes" to 5,
        "alti" to 6, "yeddi" to 7, "sekkiz" to 8, "doqquz" to 9, "on" to 10,
        "onbir" to 11, "oniki" to 12, "onuc" to 13, "ondord" to 14, "onbes" to 15,
        "onalti" to 16, "onyeddi" to 17, "onsekkiz" to 18, "ondoqquz" to 19,
        "iyirmi" to 20, "otuz" to 30, "qirx" to 40, "elli" to 50, "altmis" to 60,
        "yetmis" to 70, "seksen" to 80, "doxsan" to 90, "yuz" to 100,
        "ноль" to 0, "один" to 1, "одна" to 1, "одно" to 1, "два" to 2, "две" to 2,
        "три" to 3, "четыре" to 4, "пять" to 5, "шесть" to 6, "семь" to 7, "восемь" to 8,
        "девять" to 9, "десять" to 10, "одиннадцать" to 11, "двенадцать" to 12,
        "тринадцать" to 13, "четырнадцать" to 14, "пятнадцать" to 15, "шестнадцать" to 16,
        "семнадцать" to 17, "восемнадцать" to 18, "девятнадцать" to 19,
        "двадцать" to 20, "тридцать" to 30, "сорок" to 40, "пятьдесят" to 50,
        "шестьдесят" to 60, "семьдесят" to 70, "восемьдесят" to 80, "девяносто" to 90,
        "сто" to 100
    )
    private val SURA_LABELS = setOf(
        "сура", "суры", "суру", "суре", "сурах", "сурам",
        "sure", "suresi", "sureler", "sureleri", "surah", "sura",
        "surə", "surəsi", "surələr", "surələri"
    )
    private val AYAH_LABELS = setOf(
        "аят", "аяты", "аятах", "аята", "аяту", "аяте", "аятам",
        "ayet", "ayeti", "ayetler", "ayetleri", "ayah", "ayahs", "verse", "verses",
        "aye", "ayesi", "ayeler", "ayeleri", "ayə", "ayəsi"
    )
    private val ORDINAL_DIGIT_SUFFIX = Regex("(\\d+)[\\s\\-]*(?:я|й|е|ой|ая|ый|ий|th|st|nd|rd|inci|ıncı|uncu|üncü|nci|ncı|ncu|ncü)\\b")
    private val FILLER_REGEX = Regex("\\b(?:сура|суры|суру|суре|аят|аята|аяту|аяте|sure|suresi|ayet|ayeti|surah|sura|ayah|verse|surə|surəsi|ayə|ayəsi|the|of)\\b")
    private val PREFIX_REGEX = Regex("^(?:аль|ал|эль|эл|аш|ар|ас|ан|ат|ад|аз|al|el|ash|ar|as|an|at|ad|az|ə[lşrsntdz])[\\s\\-]*")
    private val SUFFIX_REGEX = Regex("(?:lar|lər|dan|dən|tan|tən|nda|ndə|nı|ni|nu|nü|sı|si|su|sü|da|də|ta|tə|ya|yə|a|ə|ı|i|u|ü|у|ю|ы|и|е|ой|ом|а|я)$")

    // Colloquial / multilingual aliases (ru, az, en, tr) for all 114 surahs
    private val SURAH_ALIASES = mapOf(
        1 to listOf("фатиха", "фатиху", "открывающая", "fatihə", "fatihəni", "fatiha"),
        2 to listOf("бакара", "бокара", "бокару", "бакару", "карова", "корова", "корову", "курси", "bəqərə", "beqere", "baqarah", "bakarah"),
        3 to listOf("имран", "али имран", "аали имран", "семейство имрана", "ali imran", "al imran", "imran"),
        4 to listOf("ниса", "нису", "женщины", "nisə", "nisa"),
        5 to listOf("маида", "маиду", "трапеза", "maidə", "maidah"),
        6 to listOf("анам", "скот", "ənam", "anam"),
        7 to listOf("араф", "ограды", "преграды", "əraf", "araf"),
        8 to listOf("анфаль", "анфал", "трофеи", "ənfal", "anfal"),
        9 to listOf("тауба", "товба", "покаяние", "tövbə", "tawbah", "tawba"),
        10 to listOf("юнус", "yunus"),
        11 to listOf("худ", "hud"),
        12 to listOf("юсуф", "yusuf"),
        13 to listOf("раад", "гром", "rəd", "rad", "raad"),
        14 to listOf("ибрахим", "ибрагим", "ibrahim"),
        15 to listOf("хиджр", "hicr", "hijr"),
        16 to listOf("нахль", "пчелы", "nəhl", "nahl"),
        17 to listOf("исра", "ночной перенос", "isra"),
        18 to listOf("кахф", "пещера", "kəhf", "kahf"),
        19 to listOf("марьям", "мария", "məryəm", "maryam"),
        20 to listOf("таха", "та ха", "taha", "ta ha"),
        21 to listOf("анбия", "пророки", "ənbiya", "anbiya"),
        22 to listOf("хадж", "паломничество", "həcc", "hajj"),
        23 to listOf("муминун", "верующие", "muminun", "muminun"),
        24 to listOf("нур", "свет", "nur"),
        25 to listOf("фуркан", "различение", "furqan"),
        26 to listOf("шуара", "поэты", "şüəra", "shuara"),
        27 to listOf("намль", "муравьи", "nəml", "naml"),
        28 to listOf("касас", "рассказ", "qəsəs", "qasas"),
        29 to listOf("анкабут", "паук", "ənkəbut", "ankabut"),
        30 to listOf("рум", "римляне", "rum"),
        31 to listOf("лукман", "loğman", "luqman"),
        32 to listOf("саджда", "поклон", "səcdə", "sajdah"),
        33 to listOf("ахзаб", "союзники", "əhzab", "ahzab"),
        34 to listOf("саба", "səba", "saba"),
        35 to listOf("фатыр", "фатир", "творец", "fatir"),
        36 to listOf("ясин", "йа син", "йасин", "yasin", "ya sin"),
        37 to listOf("саффат", "выстроившиеся", "saffat"),
        38 to listOf("сад", "sad"),
        39 to listOf("зумар", "толпы", "zumər", "zumar"),
        40 to listOf("гафир", "мумин", "прощающий", "ğafir", "ghafir", "mumin"),
        41 to listOf("фуссилат", "разъяснены", "fussilət", "fussilat"),
        42 to listOf("шура", "совет", "şura", "shura"),
        43 to listOf("зухруф", "украшения", "zuxruf", "zukhruf"),
        44 to listOf("духан", "дым", "duxan", "dukhan"),
        45 to listOf("джасия", "коленопреклоненная", "casiyə", "jathiyah"),
        46 to listOf("ахкаф", "барханы", "əhqaf", "ahqaf"),
        47 to listOf("мухаммад", "мухаммед", "muhəmməd", "muhammad"),
        48 to listOf("фатх", "победа", "fəth", "fath"),
        49 to listOf("худжурат", "комнаты", "hucurat", "hujurat"),
        50 to listOf("каф", "qaf"),
        51 to listOf("зарият", "рассеивающие", "zariyat", "dhariyat"),
        52 to listOf("тур", "гора", "tur"),
        53 to listOf("наджм", "звезда", "nəcm", "najm"),
        54 to listOf("камар", "луна", "qəmər", "qamar"),
        55 to listOf("рахман", "милостивый", "rəhman", "rahman"),
        56 to listOf("вакиа", "вакия", "событие", "vaqiə", "waqiah"),
        57 to listOf("хадид", "железо", "hədid", "hadid"),
        58 to listOf("муджадила", "препирающаяся", "mucadilə", "mujadila"),
        59 to listOf("хашр", "сбор", "həşr", "hashr"),
        60 to listOf("мумтахана", "испытуемая", "mumtəhənə", "mumtahanah"),
        61 to listOf("сафф", "ряды", "səff", "saff"),
        62 to listOf("джумуа", "жума", "пятница", "cumə", "jumuah"),
        63 to listOf("мунафикун", "лицемеры", "munafiqun"),
        64 to listOf("тагабун", "взаимное обделение", "təğabun", "taghabun"),
        65 to listOf("талак", "развод", "talaq"),
        66 to listOf("тахрим", "запрещение", "təhrim", "tahrim"),
        67 to listOf("мульк", "власть", "mulk"),
        68 to listOf("калам", "перо", "qələm", "qalam"),
        69 to listOf("хакка", "неизбежное", "haqqə", "haqqah"),
        70 to listOf("мааридж", "ступени", "məaric", "maarij"),
        71 to listOf("нух", "nuh"),
        72 to listOf("джинн", "джинны", "cin", "jinn"),
        73 to listOf("муззаммиль", "закутавшийся", "muzzəmmil", "muzzammil"),
        74 to listOf("муддассир", "завернувшийся", "muddəssir", "muddaththir"),
        75 to listOf("кияма", "воскресение", "qiyamət", "qiyamah"),
        76 to listOf("инсан", "человек", "insan"),
        77 to listOf("мурсалат", "посылаемые", "mursəlat", "mursalat"),
        78 to listOf("наба", "весть", "nəbə", "naba"),
        79 to listOf("назиат", "вырывающие", "naziat"),
        80 to listOf("абаса", "нахмурился", "əbəsə", "abasa"),
        81 to listOf("таквир", "скручивание", "təkvir", "takwir"),
        82 to listOf("инфитар", "раскалывание", "infitar"),
        83 to listOf("мутаффифин", "обвешивающие", "mutəffifin", "mutaffifin"),
        84 to listOf("иншикак", "разверзнется", "inşiqaq", "inshiqaq"),
        85 to listOf("бурудж", "созвездия", "buruc", "buruj"),
        86 to listOf("тарик", "ночной путник", "tariq"),
        87 to listOf("ала", "высочайший", "əla", "ala"),
        88 to listOf("гашия", "покрывающее", "ğaşiyə", "ghashiyah"),
        89 to listOf("фаджр", "заря", "fəcr", "fajr"),
        90 to listOf("балад", "город", "bələd", "balad"),
        91 to listOf("шамс", "солнце", "şəms", "shams"),
        92 to listOf("лейл", "ночь", "leyl", "layl"),
        93 to listOf("духа", "утро", "duha"),
        94 to listOf("инширах", "шарх", "раскрытие", "inşirah", "şərh", "sharh"),
        95 to listOf("тин", "смоковница", "tin"),
        96 to listOf("алак", "сгусток", "ələq", "alaq"),
        97 to listOf("кадр", "предопределение", "могущество", "qədr", "qadr"),
        98 to listOf("баййина", "ясное знамение", "bəyyinə", "bayyinah"),
        99 to listOf("зальзала", "зилзала", "сотрясение", "zəlzələ", "zalzalah"),
        100 to listOf("адият", "скачущие", "adiyat"),
        101 to listOf("кариа", "великое бедствие", "qariə", "qariah"),
        102 to listOf("такасур", "страсть к приумножению", "təkasur", "takathur"),
        103 to listOf("аср", "время", "əsr", "asr"),
        104 to listOf("хумаза", "хулитель", "huməzə", "humazah"),
        105 to listOf("филь", "фил", "слон", "fil"),
        106 to listOf("курайш", "курайшиты", "qüreyş", "quraysh"),
        107 to listOf("маун", "мелочь", "maun"),
        108 to listOf("каусар", "кавсар", "изобилие", "kövsər", "kawthar"),
        109 to listOf("кафирун", "неверующие", "kafirun"),
        110 to listOf("наср", "помощь", "nəsr", "nasr"),
        111 to listOf("масад", "лахаб", "пальмовые волокна", "məsəd", "ləhəb", "masad"),
        112 to listOf("ихлас", "очищение веры", "ixlas", "ikhlas"),
        113 to listOf("фалак", "рассвет", "fələq", "falaq"),
        114 to listOf("нас", "люди", "nas")
    )

    fun parseForGoto(
        raw: String,
        suraNamesTr: Array<String>,
        allSuraMeanings: List<Array<String>>,
        suraNamesArabic: Array<String>
    ): ParsedVerseRef? {
        val text = raw.trim()
        if (text.isEmpty()) return null

        // 0. acikkuran.com URL format: "https://acikkuran.com/6/5" or "acikkuran.com/bakara/255"
        ACIKKURAN_URL_REGEX.find(text)?.let { m ->
            val seg1 = m.groupValues[1]
            val ayah = m.groupValues[2].toIntOrNull() ?: 1
            val sura = seg1.toIntOrNull()?.takeIf { it in 1..Constants.SURAS_COUNT }
                ?: findSuraFuzzy(seg1.replace('-', ' '), suraNamesTr, allSuraMeanings, suraNamesArabic)
            if (sura != null) {
                return ParsedVerseRef(sura, ayah.coerceIn(1, QuranInfo.getNumAyahs(sura)))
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
                return ParsedVerseRef(sura, ayah.coerceIn(1, QuranInfo.getNumAyahs(sura)))
            }
        }

        // 4. "аят 5 сура бакара" / "корова 255 аят" / "ясин 10" / "bəqərə 255"
        AYAH_FIRST_NAME_REGEX.matchEntire(lower)?.let { m ->
            val ayah = m.groupValues[1].toIntOrNull()
            val namePart = m.groupValues[2].trim()
            if (namePart.isNotEmpty() && ayah != null) {
                val sura = findSuraFuzzy(namePart, suraNamesTr, allSuraMeanings, suraNamesArabic)
                if (sura != null) {
                    return ParsedVerseRef(sura, ayah.coerceIn(1, QuranInfo.getNumAyahs(sura)))
                }
            }
        }
        NAME_AND_AYAH_REGEX.matchEntire(lower)?.let { m ->
            val namePart = m.groupValues[1].trim()
            val ayah = m.groupValues[2].toIntOrNull()
            if (namePart.isNotEmpty() && ayah != null) {
                val sura = findSuraFuzzy(namePart, suraNamesTr, allSuraMeanings, suraNamesArabic)
                if (sura != null) {
                    return ParsedVerseRef(sura, ayah.coerceIn(1, QuranInfo.getNumAyahs(sura)))
                }
            }
        }

        // 5. Name only (with typo tolerance / aliases / case endings across all 4 languages)
        val sura = findSuraFuzzy(lower, suraNamesTr, allSuraMeanings, suraNamesArabic)
        return sura?.let { ParsedVerseRef(it, 1) }
    }

    private fun parseNumberWords(raw: String): ParsedVerseRef? {
        val tokens = NUMBER_OR_LABEL_TOKEN_REGEX.findAll(normalizeBasic(raw)).map { it.value }.toList()
        if (tokens.none { it in NUMBER_WORDS }) return null
        val converted = mutableListOf<String>()
        var i = 0
        while (i < tokens.size) {
            val value = tokens[i].toIntOrNull()
            if (value != null) {
                converted.add(value.toString())
                i++
                continue
            }
            val first = NUMBER_WORDS[tokens[i]]
            if (first == null) {
                converted.add(tokens[i++])
                continue
            }
            var number = first
            var consumed = 1
            // Compose common forms such as "twenty five", "двадцать пять", "yirmi beş"
            // and "one hundred fourteen" without joining two standalone numbers.
            if (i + consumed < tokens.size && NUMBER_WORDS[tokens[i + consumed]] == 100) {
                number = (if (first == 1) 1 else first) * 100
                consumed++
                if (i + consumed < tokens.size) {
                    val next = NUMBER_WORDS[tokens[i + consumed]]
                    if (next != null && next in 1..99) {
                        number += next
                        consumed++
                        if ((next == 10 || next in setOf(20, 30, 40, 50, 60, 70, 80, 90)) && i + consumed < tokens.size) {
                            val unit = NUMBER_WORDS[tokens[i + consumed]]
                            if (unit != null && unit in 1..9) {
                                number += unit
                                consumed++
                            }
                        }
                    }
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
                return ParsedVerseRef(sura, ayah.coerceIn(1, QuranInfo.getNumAyahs(sura)))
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
        if (sura !in 1..Constants.SURAS_COUNT) return null
        return ParsedVerseRef(sura, ayah.coerceIn(1, QuranInfo.getNumAyahs(sura)))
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

    private fun phoneticFold(value: String): String =
        value
            .replace("о", "а")
            .replace("ы", "и")
            .replace("э", "е")
            .replace("у", "ю")
            .replace("й", "и")
            .replace("o", "a")
            .replace("e", "a")
            .replace("x", "h")
            .replace("q", "k")

    private fun findSuraFuzzy(
        rawQuery: String,
        suraNamesTr: Array<String>,
        allSuraMeanings: List<Array<String>>,
        suraNamesArabic: Array<String>
    ): Int? {
        val qBase = stripFillersAndPrefix(rawQuery)
        if (qBase.length < 2) return null
        val qStem = stripSuffixIfLong(qBase)
        val queries = if (qStem != qBase) listOf(qBase, qStem) else listOf(qBase)
        val rawAr = rawQuery.trim()

        var bestSura: Int? = null
        var bestScore = Int.MAX_VALUE

        for (i in 0 until Constants.SURAS_COUNT) {
            val suraNo = i + 1
            val candidates = mutableListOf<String>()
            suraNamesTr.getOrNull(i)?.let { candidates.add(stripFillersAndPrefix(it)) }
            for (meaningsArray in allSuraMeanings) {
                meaningsArray.getOrNull(i)?.split(",", ";")?.forEach {
                    val c = stripFillersAndPrefix(it)
                    if (c.isNotEmpty()) candidates.add(c)
                }
            }
            SURAH_ALIASES[suraNo]?.forEach {
                val c = stripFillersAndPrefix(it)
                if (c.isNotEmpty()) candidates.add(c)
            }
            val ar = suraNamesArabic.getOrNull(i)?.trim().orEmpty()
            if (ar.isNotEmpty() && (rawAr == ar || ar.startsWith(rawAr) || ar.contains(rawAr))) {
                val score = if (rawAr == ar) 0 else if (ar.startsWith(rawAr)) 1 else 2
                if (score < bestScore) {
                    bestScore = score
                    bestSura = suraNo
                }
            }

            for (q in queries) {
                val qFold = phoneticFold(q)
                for (cand in candidates) {
                    if (cand.isEmpty()) continue
                    val score = when {
                        q == cand -> 0
                        cand.startsWith(q) -> 1
                        q.startsWith(cand) && cand.length >= 3 -> 2
                        cand.contains(q) && q.length >= 3 -> 3
                        else -> {
                            val candFold = phoneticFold(cand)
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
