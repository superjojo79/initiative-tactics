package io.github.superjojo79.initiative.ui

import android.content.SharedPreferences

/**
 * Stockage clé/valeur local minimal utilisé par la persistance de l'application.
 *
 * L'abstraction permet de tester le ViewModel et les sauvegardes sans Android ; l'implémentation
 * de production [SharedPreferencesStore] s'appuie sur les SharedPreferences privées de l'application.
 */
interface LocalStore {

    /** Lit la valeur associée à [key], ou `null` si elle est absente. Peut lever une exception d'E/S. */
    fun get(key: String): String?

    /**
     * Applique [entries] en une seule transaction atomique : une valeur non nulle écrit la clé,
     * une valeur nulle la supprime. Renvoie `true` si la transaction a été validée sur le disque.
     */
    fun write(vararg entries: Pair<String, String?>): Boolean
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

    override fun write(vararg entries: Pair<String, String?>): Boolean = try {
        val editor = prefs.edit()
        for ((key, value) in entries) {
            if (value == null) editor.remove(key) else editor.putString(key, value)
        }
        editor.commit()
    } catch (e: Exception) {
        false
    }
}
