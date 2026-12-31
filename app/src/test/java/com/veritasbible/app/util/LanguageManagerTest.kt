package com.veritasbible.app.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LanguageManagerTest {

    @Test
    fun englishAndKoreanDefineTheSameKeys() {
        val en = LanguageManager.keysFor("EN")
        val ko = LanguageManager.keysFor("KO")

        assertEquals("영어에만 있는 키", emptySet<String>(), en - ko)
        assertEquals("한국어에만 있는 키", emptySet<String>(), ko - en)
    }

    @Test
    fun explicitLanguage_picksThatLanguage() {
        assertEquals("Cancel", LanguageManager.getTranslation("common_cancel", "EN"))
        assertEquals("취소", LanguageManager.getTranslation("common_cancel", "KO"))
        assertTrue(LanguageManager.isEnglish("EN"))
        assertFalse(LanguageManager.isEnglish("KO"))
    }

    @Test
    fun unknownKey_fallsBackToTheKeyItself() {
        assertEquals("no_such_key", LanguageManager.getTranslation("no_such_key", "EN"))
    }

    @Test
    fun format_fillsPlaceholdersInBothLanguages() {
        assertEquals("Found in 12 verses", LanguageManager.format("search_total_results", "EN", 12))
        assertEquals("12절에 나와요", LanguageManager.format("search_total_results", "KO", 12))
        // 어순이 달라 위치 지정 인자를 쓰는 문구
        assertEquals("3 of 50 chapters read", LanguageManager.format("dash_goal_progress_desc", "EN", 50, 3))
        assertEquals("목표 50장 중 3장 읽음", LanguageManager.format("dash_goal_progress_desc", "KO", 50, 3))
    }

    @Test
    fun screenMessages_existInEnglish() {
        // 영어 모드에서 한국어가 그대로 나오던 화면의 문구들. 키가 빠지면 키 이름이 그대로 보인다.
        val keys = listOf(
            "search_guide_title", "notes_empty_title", "dash_week", "onb_start", "first_title",
            "settings_privacy_desc", "wipe_confirm_desc", "backup_export_desc", "gallery_lit",
            "notes_delete_confirm_desc", "vm_note_saved", "vm_all_data_wiped", "vm_restore_failed"
        )
        for (key in keys) {
            val en = LanguageManager.getTranslation(key, "EN")
            assertFalse("$key 영어 문구 없음", en == key)
            assertFalse("$key 영어 문구에 한글이 섞임", en.any { it in '가'..'힣' })
        }
    }
}
