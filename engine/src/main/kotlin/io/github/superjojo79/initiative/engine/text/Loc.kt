package io.github.superjojo79.initiative.engine.text

/** Langue d'affichage des textes de contenu. */
enum class Lang { FR, EN }

/** Texte localisé (français / anglais). */
data class Loc(val fr: String, val en: String) {
    fun texte(lang: Lang): String = when (lang) {
        Lang.FR -> fr
        Lang.EN -> en
    }
}
