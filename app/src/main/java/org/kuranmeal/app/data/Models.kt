package org.kuranmeal.app.data

data class AyahRow(
    val title: String = "",
    var text: String = "",
    val isArabic: Boolean = false,
    val suraNo: Int = 1,
    val verseNo: Int = 1,
    val isTransliteration: Boolean = false,
    val isEnglishWordByWord: Boolean = false,
    val isTurkishWordByWord: Boolean = false,
    val viewMode: Int = 1,
    val translatorId: Int = 0,
    val translator: String = "",
    val language: String = "",
    val searchWord: String = ""
)

data class BookmarkDO(
    val suraNo: Int = 1,
    val verseNo: Int = 1,
    val text: String = "",
    val translatorId: Int = 0,
    val translator: String = "",
    val language: String = ""
)

data class InfoDO(
    var lastReadPointVerse: Int = 1,
    var lastReadPointSura: Int = 1,
    var lastReadPointViewMode: Int = 1,
    var firstDbCheck: Int = 1,
    var activeTranslationForRead: Int = 4
)

data class PhraseDO(
    val id: Int = 0,
    val phrase: String = "",
    val description: String = "",
    val verses: String = "",
    val level: Int = 1
)

data class SuraRow(
    val suraNo: Int,
    val name: String,
    val meaning: String,
    val arabicName: String,
    val isMakki: Boolean,
    val numberOfVerse: Int,
    val pageNo: Int
)

data class TranslationDO(
    val id: Int,
    val translator: String,
    val dbFileName: String,
    var isActive: Boolean,
    val language: String
) {
    val translationTitle: String
        get() = "$language - $translator"
}

data class VerseDO(
    val suraNo: Int = 1,
    val verseNo: Int = 1,
    val title: String = "",
    val text: String = ""
)
