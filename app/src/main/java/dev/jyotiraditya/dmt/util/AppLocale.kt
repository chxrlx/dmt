package dev.jyotiraditya.dmt.util

import android.app.Activity
import android.app.LocaleManager
import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import java.util.Locale

private const val PREFS_NAME = "dmt_locale"
private const val KEY_LANGUAGE = "language"

/** Supported in-app display languages. */
enum class AppLanguage(val tag: String?, val nativeName: String?) {
    SYSTEM(tag = null, nativeName = null),
    ENGLISH(tag = "en", nativeName = "English"),
    SPANISH(tag = "es", nativeName = "Español"),
    ;

    companion object {
        /** Resolves [tag] (such as `es-MX` or `es_US`) by its primary language subtag. */
        fun fromTag(tag: String?): AppLanguage {
            val primary =
                tag?.trim()
                    ?.takeIf { it.isNotEmpty() }
                    ?.substringBefore('-')
                    ?.substringBefore('_')
                    ?.lowercase()
                    ?: return SYSTEM
            return entries.firstOrNull { it.tag == primary } ?: SYSTEM
        }
    }
}

/** Reads, persists, and applies per-app language preferences across Android 11+ devices. */
object AppLocale {

    fun current(context: Context): AppLanguage {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val locales = context.getSystemService(LocaleManager::class.java)?.applicationLocales
            if (locales == null || locales.isEmpty) return AppLanguage.SYSTEM
            return AppLanguage.fromTag(locales[0]?.toLanguageTag())
        }
        val tag =
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_LANGUAGE, null)
        return AppLanguage.fromTag(tag)
    }

    fun apply(context: Context, language: AppLanguage) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val manager = context.getSystemService(LocaleManager::class.java) ?: return
            manager.applicationLocales =
                language.tag?.let(LocaleList::forLanguageTags) ?: LocaleList.getEmptyLocaleList()
            return
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .apply {
                if (language.tag != null) {
                    putString(KEY_LANGUAGE, language.tag)
                } else {
                    remove(KEY_LANGUAGE)
                }
            }
            .apply()
        context.findActivity()?.recreate()
    }

    fun wrap(base: Context): Context {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) return base
        val tag =
            base.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_LANGUAGE, null)
                ?.takeIf { it.isNotBlank() }
                ?: return base
        val config = Configuration(base.resources.configuration).apply {
            setLocale(Locale.forLanguageTag(tag))
        }
        return base.createConfigurationContext(config)
    }

    private tailrec fun Context.findActivity(): Activity? = when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }
}
