package org.kuranmeal.app.common

object Constants {
    const val ACTIVE_TR_FOR_READ = 4
    const val ALPHABETIC_ORDER = 3
    const val ASMAULHUSNA_VIEW_MODE = 6
    const val AYA_MAX = 286
    const val AYA_MIN = 1
    const val BASMALA_VIEW_MODE = 0
    const val BOOKMARK_VIEW_MODE = 3
    const val COMPARE_VIEW_MODE = 1
    const val DB_FILE_VERSION = 6
    const val INDEX_VIEW_MODE = 5
    const val MAX_TEXT_SIZE = 45
    const val MIN_TEXT_SIZE = 15
    const val NO_OF_FRAGMENTS_TO_FAST_NAVIGATION = 10
    const val NUMBER_ORDER = 1
    const val PAGES_FIRST = 1
    const val PAGES_LAST = 604
    const val READ_VIEW_MODE = 2
    const val REVELATION_ORDER = 2
    const val SEARCH_VIEW_MODE = 4
    const val SURAS_COUNT = 114
    const val SURA_FIRST = 1
    const val SURA_LAST = 114

    const val INFO_DB_NAME = "meal_info.db"
    const val BOOKMARK_DB_NAME = "bookmark.db"
    const val ARABIC_ORIGINAL_DB_NAME = "meal_000.db"
    const val TURKISH_TRANSLITERATION_DB_NAME = "meal_012.db"
    const val ENGLISH_WORDBYWORD_TRANSLATION_DB_NAME = "meal_040.db"
    const val TURKISH_WORDBYWORD_TRANSLATION_DB_NAME = "meal_120.db"

    const val TABLE_BOOKMARK = "bookmark"
    const val TABLE_VERSES = "verses"
    const val COL_SURA = "sura"
    const val COL_AYAH = "ayah"
    const val COL_TEXT = "text"
    const val COL_TEXT_TRANSLITERATION = "text_transliter"
    const val COL_TRANSLATOR_ID = "translator_id"
    const val COL_LANGUAGE = "language"

    const val TABLE_PROPERTIES = "prop"
    const val COL_TRANSLATOR = "translator"
    const val COL_DB_FILE_NAME = "db_file_name"
    const val COL_ID = "id"
    const val COL_IS_ACTIVE = "is_active"

    const val TABLE_INFO = "info"
    const val COL_ACTIVE_TRANSLATION_FOR_READ = "active_tr_for_read"
    const val COL_FIRST_DB_CHECK = "first_db_check"
    const val COL_READ_POINT_VERSE = "last_read_point_verse"
    const val COL_READ_POINT_SURA = "last_read_point_sura"
    const val COL_READ_POINT_VIEW_MODE = "last_read_point_view_mode"

    const val TABLE_ASMAULHUSNA = "esma"
    const val COL_NAME = "name"
    const val COL_DESCRIPTION = "description"

    const val TABLE_INDEX = "indx"
    const val COL_PHRASE = "phrase"
    const val COL_VERSES = "verses"
    const val COL_LEVEL = "level"

    enum class SearchTypes {
        EXACT_PHRASE,
        ANY_WORDS,
        ALL_WORDS
    }
}
