package io.github.superjojo79.initiative.ui

import android.content.SharedPreferences

/**
 * Stockage clé/valeur local minimal utilisé par la persistance de l'application.
 *
 * L'abstraction permet de tester le ViewModel et les sauvegardes sans Android ; l'implémentation
 * de production [SharedPreferencesStore] s'appuie sur les SharedPreferences privées de l'application.
 * Les accès sont typés (chaîne ou booléen) afin de rester compatibles avec les entrées déjà
 * écrites par les versions précédentes (`tutorial_done` est un booléen historique).
 */
interface LocalStore {

    /** Lit la chaîne associée à [key], ou `null` si elle est absente. Peut lever une exception d'E/S. */
    fun get(key: String): String?

    /**
     * Lit le booléen associé à [key], ou `null` s'il est absent. Renvoie `null` si la valeur
     * stockée n'est pas un booléen (donnée d'une autre nature, sans lever d'exception).
     */
    fun getBoolean(key: String): Boolean?

    /**
     * Applique [entries] en une seule transaction atomique : une valeur non nulle écrit la clé,
     * une valeur nulle la supprime. Renvoie `true` si la transaction a été validée sur le disque.
     */
    fun write(vararg entries: Pair<String, String?>): Boolean

    /** Écrit un booléen sous [key]. Renvoie `true` si l'écriture a été validée sur le disque. */
    fun writeBoolean(key: String, value: Boolean): Boolean
}

/**
 * Implémentation [LocalStore] adossée à des [SharedPreferences].
 *
 * Les écritures utilisent [SharedPreferences.Editor.commit] (et non `apply`) pour connaître le
 * résultat réel de l'écriture : un échec de stockage doit pouvoir être signalé à l'utilisateur.
 * Les sauvegardes sont de petite taille (quelques kilo-octets), la synchronisation reste négligeable.
 */
class SharedPreferencesStore(private val prefs: SharedPreferences) : LocalStore {

    override fun get(key: String): String? = prefs.getString(key, null)

    override fun getBoolean(key: String): Boolean? = try {
        if (prefs.contains(key)) prefs.getBoolean(key, false) else null
    } catch (e: ClassCastException) {
        // Donnée d'un autre type (incohérence externe) : traitée comme absente, sans crash.
        null
    }

    override fun write(vararg entries: Pair<String, String?>): Boolean = try {
        val editor = prefs.edit()
        for ((key, value) in entries) {
            if (value == null) editor.remove(key) else editor.putString(key, value)
        }
        editor.commit()
    } catch (e: Exception) {
        false
    }

    override fun writeBoolean(key: String, value: Boolean): Boolean = try {
        prefs.edit().putBoolean(key, value).commit()
    } catch (e: Exception) {
        false
    }
}
