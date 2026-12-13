package com.example.thegazette.ui.util

import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import android.content.res.Resources
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import com.example.thegazette.data.model.AppLanguage
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Поточна мова застосунку, доступна в будь-якому composable. */
val LocalAppLanguage = staticCompositionLocalOf { AppLanguage.EN }

/** ContextWrapper з ресурсами потрібної мови (зберігає Activity як базовий контекст). */
private class LocalizedContext(base: Context, private val localizedResources: Resources) : ContextWrapper(base) {
    override fun getResources(): Resources = localizedResources
}

/**
 * Перемикає мову ресурсів для всього вмісту без перезапуску Activity.
 * stringResource() усередині [content] повертатиме рядки з values/ або values-uk/.
 */
@Composable
fun ProvideAppLanguage(language: AppLanguage, content: @Composable () -> Unit) {
    val baseContext = LocalContext.current
    val baseConfiguration = LocalConfiguration.current
    val locale = remember(language) { Locale.forLanguageTag(language.code) }
    val configuration = remember(locale, baseConfiguration) {
        Configuration(baseConfiguration).apply { setLocale(locale) }
    }
    val localizedContext = remember(baseContext, configuration) {
        LocalizedContext(baseContext, baseContext.createConfigurationContext(configuration).resources)
    }
    CompositionLocalProvider(
        LocalContext provides localizedContext,
        LocalConfiguration provides configuration,
        LocalAppLanguage provides language
    ) {
        content()
    }
}

fun AppLanguage.toLocale(): Locale = Locale.forLanguageTag(code)

/** Назви країн, для яких системні назви надто довгі або відсутні. */
private val countryNameOverrides = mapOf(
    AppLanguage.EN to mapOf(
        "XK" to "Kosovo", "PS" to "Palestine", "CD" to "DR Congo", "CG" to "Congo",
        "EH" to "Western Sahara", "BA" to "Bosnia and Herzegovina", "CI" to "Ivory Coast",
        "US" to "United States", "GB" to "United Kingdom", "HK" to "Hong Kong", "MO" to "Macau"
    ),
    AppLanguage.UK to mapOf(
        "XK" to "Косово", "PS" to "Палестина", "CD" to "ДР Конго", "CG" to "Республіка Конго",
        "EH" to "Західна Сахара", "US" to "США", "GB" to "Велика Британія", "HK" to "Гонконг", "MO" to "Макао"
    )
)

/** Локалізована назва країни за ISO-кодом. */
fun countryName(code: String, language: AppLanguage): String {
    countryNameOverrides[language]?.get(code)?.let { return it }
    val name = runCatching {
        Locale.Builder().setRegion(code).build().getDisplayCountry(language.toLocale())
    }.getOrNull()
    return if (name.isNullOrBlank() || name == code) code else name
}

/** Форматування дат публікації. */
object DateFormats {

    /** «5 min ago» / «5 хв тому», для старших за добу — дата. */
    fun relative(publishedAt: Long, language: AppLanguage, now: Long = System.currentTimeMillis()): String {
        val minutes = ((now - publishedAt) / 60_000).coerceAtLeast(0)
        val uk = language == AppLanguage.UK
        return when {
            minutes < 1 -> if (uk) "Щойно" else "Just now"
            minutes < 60 -> if (uk) "$minutes хв тому" else "$minutes min ago"
            minutes < 24 * 60 -> (minutes / 60).let { h -> if (uk) "$h год тому" else "$h h ago" }
            else -> shortDate(publishedAt, language)
        }
    }

    /** «Oct 7, 2026» / «7 жовт. 2026». */
    fun shortDate(publishedAt: Long, language: AppLanguage): String {
        val pattern = if (language == AppLanguage.UK) "d MMM yyyy" else "MMM d, yyyy"
        return DateTimeFormatter.ofPattern(pattern, language.toLocale())
            .format(Instant.ofEpochMilli(publishedAt).atZone(ZoneId.systemDefault()))
    }

    /** «October 11, 2026 10:04» / «11 жовтня 2026, 10:04». */
    fun fullDate(publishedAt: Long, language: AppLanguage): String {
        val pattern = if (language == AppLanguage.UK) "d MMMM yyyy, HH:mm" else "MMMM d, yyyy HH:mm"
        return DateTimeFormatter.ofPattern(pattern, language.toLocale())
            .format(Instant.ofEpochMilli(publishedAt).atZone(ZoneId.systemDefault()))
    }
}
