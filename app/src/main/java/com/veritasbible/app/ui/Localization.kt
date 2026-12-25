package com.veritasbible.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import com.veritasbible.app.util.LanguageManager

/** 앱 언어 설정("SYSTEM"/"KO"/"EN"). MainActivity 가 ViewModel 값으로 채운다. */
val LocalAppLanguage = compositionLocalOf { "SYSTEM" }

/** 현재 앱 언어로 [key] 문구를 돌려준다. */
@Composable
@ReadOnlyComposable
fun tr(key: String): String = LanguageManager.getTranslation(key, LocalAppLanguage.current)

/** `%s`·`%d` 자리표시자가 있는 문구에 [args] 를 채워 돌려준다. */
@Composable
@ReadOnlyComposable
fun trf(key: String, vararg args: Any?): String =
    LanguageManager.format(key, LocalAppLanguage.current, *args)

/** 현재 앱 언어가 영어인지. "SYSTEM" 이면 기기 로캘을 따른다. */
@Composable
@ReadOnlyComposable
fun isEnglishUi(): Boolean = LanguageManager.isEnglish(LocalAppLanguage.current)
