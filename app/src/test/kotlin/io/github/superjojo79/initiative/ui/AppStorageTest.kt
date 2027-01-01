package io.github.superjojo79.initiative.ui

import android.app.Application
import io.github.superjojo79.initiative.engine.campaign.CampaignIo
import io.github.superjojo79.initiative.engine.campaign.CampaignRules
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * Tests de la persistance locale du ViewModel : relecture, repli après chargement invalide,
 * compatibilité des sauvegardes existantes et remontée visible des erreurs d'E/S.
 *
 * Le stockage est remplacé par une implémentation mémoire : le ViewModel et la persistance sont
 * exercés sur la JVM sans Android, avec les mêmes clés et le même format que la production.
 */
class AppStorageTest {

    private class MemoryStore(initial: Map<String, String> = emptyMap()) : LocalStore {
        val data: MutableMap<String, String> = initial.toMutableMap()
        var failReads: Boolean = false
        var failWrites: Boolean = false

        val booleans: MutableMap<String, Boolean> = mutableMapOf()

        override fun get(key: String): String? {
            if (failReads) throw IllegalStateException("lecture impossible")
            return data[key]
        }

        override fun getBoolean(key: String): Boolean? {
            if (failReads) throw IllegalStateException("lecture impossible")
            return booleans[key]
        }

        override fun write(vararg entries: Pair<String, String?>): Boolean {
            if (failWrites) return false
            for ((key, value) in entries) {
                if (value == null) data.remove(key) else data[key] = value
            }
            return true
        }

        override fun writeBoolean(key: String, value: Boolean): Boolean {
            if (failWrites) return false
            booleans[key] = value
            return true
        }
    }

    private fun newViewModel(store: LocalStore): AppViewModel = AppViewModel(Application(), store)

    @Test
    fun `une sauvegarde valide existante est rechargee au demarrage`() {
        val saved = CampaignRules.newCampaign().copy(credits = 321, alloys = 12, cores = 3, missionIndex = 1)
        val store = MemoryStore(mapOf(AppViewModel.KEY_CAMPAIGN to CampaignIo.encode(saved)))

        val vm = newViewModel(store)

        assertTrue(vm.hasSave)
        assertEquals(saved, vm.campaign)
        assertNull(vm.storageError)
        assertEquals(1, vm.selectedMissionIndex)
    }

    @Test
    fun `une sauvegarde invalide declenche un repli visible et sur`() {
        // Archetype inconnu : rejeté par la validation renforcée de CampaignIo.
        val invalid = """
            {"version":1,"missionIndex":0,"roster":[{"id":0,"archetypeId":"inconnu","name":null,"xp":0,
            "talents":[],"equip":{}}],"squad":[0],"credits":0,"alloys":0,"cores":0,
            "completedMissions":[],"nextUnitId":1}
        """.trimIndent().replace("\n", "")
        val store = MemoryStore(mapOf(AppViewModel.KEY_CAMPAIGN to invalid))

        val vm = newViewModel(store)

        assertFalse(vm.hasSave)
        assertEquals(CampaignRules.newCampaign(), vm.campaign)
        assertEquals(AppViewModel.MSG_SAVE_INVALID, vm.storageError)
        assertEquals(AppScreen.Home, vm.screen)

        // La campagne de repli reste jouable en mémoire et peut être sauvegardée à son tour.
        vm.toggleSquad(0)
        assertEquals(listOf(1, 2), vm.campaign.squad)
        assertNull(vm.storageError)
        assertTrue(vm.hasSave)
        assertEquals(vm.campaign, CampaignIo.decode(store.data.getValue(AppViewModel.KEY_CAMPAIGN)))
    }

    @Test
    fun `un JSON corrompu est signale sans crash`() {
        val store = MemoryStore(mapOf(AppViewModel.KEY_CAMPAIGN to "{pas du json"))

        val vm = newViewModel(store)

        assertFalse(vm.hasSave)
        assertEquals(CampaignRules.newCampaign(), vm.campaign)
        assertEquals(AppViewModel.MSG_SAVE_INVALID, vm.storageError)
    }

    @Test
    fun `un echec de lecture est signale et retombe sur une campagne neuve`() {
        val store = MemoryStore().apply { failReads = true }

        val vm = newViewModel(store)

        assertFalse(vm.hasSave)
        assertEquals(CampaignRules.newCampaign(), vm.campaign)
        assertEquals(AppViewModel.MSG_LOAD_FAILED, vm.storageError)

        vm.dismissStorageError()
        assertNull(vm.storageError)
    }

    @Test
    fun `un echec d ecriture est signale et l etat memoire reste jouable`() {
        val store = MemoryStore().apply { failWrites = true }

        val vm = newViewModel(store)
        vm.toggleSquad(0)

        // La modification reste appliquée en mémoire, mais l'échec d'écriture est visible.
        assertEquals(listOf(1, 2), vm.campaign.squad)
        assertFalse(vm.hasSave)
        assertEquals(AppViewModel.MSG_SAVE_FAILED, vm.storageError)

        // Une écriture ultérieure réussie efface l'erreur et marque la sauvegarde.
        store.failWrites = false
        vm.toggleSquad(0)
        assertEquals(listOf(1, 2, 0), vm.campaign.squad)
        assertTrue(vm.hasSave)
        assertNull(vm.storageError)
        assertNotNull(store.data[AppViewModel.KEY_CAMPAIGN])
    }

    @Test
    fun `resetCampaign persiste la nouvelle campagne`() {
        val store = MemoryStore(mapOf(AppViewModel.KEY_CAMPAIGN to CampaignIo.encode(
            CampaignRules.newCampaign().copy(credits = 999, missionIndex = 3),
        )))
        val vm = newViewModel(store)

        vm.resetCampaign()

        assertEquals(CampaignRules.newCampaign(), vm.campaign)
        assertTrue(vm.hasSave)
        assertNull(vm.storageError)
        assertEquals(CampaignRules.newCampaign(), CampaignIo.decode(store.data.getValue(AppViewModel.KEY_CAMPAIGN)))
    }

    /**
     * Faux [android.content.SharedPreferences] typé comme Android : relire une clé booléenne via
     * `getString` lève une `ClassCastException`, ce qui reproduit le comportement d'une installation
     * existante.
     */
    private class FakeSharedPreferences : android.content.SharedPreferences {
        val values: MutableMap<String, Any> = mutableMapOf()

        override fun getAll(): MutableMap<String, *> = values.toMutableMap()

        override fun getString(key: String, defValue: String?): String? {
            if (!values.containsKey(key)) return defValue
            return values[key] as String
        }

        override fun getStringSet(key: String, defValues: MutableSet<String>?): MutableSet<String>? {
            if (!values.containsKey(key)) return defValues
            @Suppress("UNCHECKED_CAST")
            return values[key] as MutableSet<String>
        }

        override fun getInt(key: String, defValue: Int): Int =
            if (!values.containsKey(key)) defValue else values[key] as Int

        override fun getLong(key: String, defValue: Long): Long =
            if (!values.containsKey(key)) defValue else values[key] as Long

        override fun getFloat(key: String, defValue: Float): Float =
            if (!values.containsKey(key)) defValue else values[key] as Float

        override fun getBoolean(key: String, defValue: Boolean): Boolean =
            if (!values.containsKey(key)) defValue else values[key] as Boolean

        override fun contains(key: String): Boolean = values.containsKey(key)

        override fun edit(): android.content.SharedPreferences.Editor = object : android.content.SharedPreferences.Editor {
            private val pending: MutableMap<String, Any?> = mutableMapOf()

            override fun putString(key: String, value: String?): android.content.SharedPreferences.Editor {
                pending[key] = value
                return this
            }

            override fun putStringSet(key: String, values: MutableSet<String>?): android.content.SharedPreferences.Editor {
                pending[key] = values
                return this
            }

            override fun putInt(key: String, value: Int): android.content.SharedPreferences.Editor {
                pending[key] = value
                return this
            }

            override fun putLong(key: String, value: Long): android.content.SharedPreferences.Editor {
                pending[key] = value
                return this
            }

            override fun putFloat(key: String, value: Float): android.content.SharedPreferences.Editor {
                pending[key] = value
                return this
            }

            override fun putBoolean(key: String, value: Boolean): android.content.SharedPreferences.Editor {
                pending[key] = value
                return this
            }

            override fun remove(key: String): android.content.SharedPreferences.Editor {
                pending[key] = null
                return this
            }

            override fun clear(): android.content.SharedPreferences.Editor {
                values.clear()
                return this
            }

            override fun commit(): Boolean {
                for ((key, value) in pending) {
                    if (value == null) values.remove(key) else values[key] = value
                }
                pending.clear()
                return true
            }

            override fun apply() {
                commit()
            }
        }

        override fun registerOnSharedPreferenceChangeListener(
            listener: android.content.SharedPreferences.OnSharedPreferenceChangeListener?,
        ) = Unit

        override fun unregisterOnSharedPreferenceChangeListener(
            listener: android.content.SharedPreferences.OnSharedPreferenceChangeListener?,
        ) = Unit
    }

    @Test
    fun `une installation v1 conserve tutorial_done booleen sans erreur de lecture`() {
        val prefs = FakeSharedPreferences()
        val saved = CampaignRules.newCampaign().copy(credits = 77, missionIndex = 2)
        // État laissé par l'ancienne version : sauvegarde JSON v1 + booléen tutorial_done.
        prefs.values[AppViewModel.KEY_CAMPAIGN] = CampaignIo.encode(saved)
        prefs.values[AppViewModel.KEY_TUTORIAL_DONE] = true
        val store = SharedPreferencesStore(prefs)

        // Le faux stockage a bien le comportement Android sur une lecture mal typée.
        val wrongType = runCatching { prefs.getString(AppViewModel.KEY_TUTORIAL_DONE, null) }.exceptionOrNull()
        assertTrue(wrongType is ClassCastException)

        val vm = newViewModel(store)

        assertNull(vm.storageError)
        assertTrue(vm.hasSave)
        assertTrue(vm.tutorialDone)
        assertEquals(saved, vm.campaign)
        // La relecture typée ne modifie pas la valeur booléenne historique.
        assertEquals(true, prefs.values[AppViewModel.KEY_TUTORIAL_DONE])

        // Les écritures suivantes restent typées : booléen pour tutorial_done, chaîne pour la campagne.
        store.writeBoolean(AppViewModel.KEY_TUTORIAL_DONE, true)
        assertTrue(prefs.values[AppViewModel.KEY_TUTORIAL_DONE] is Boolean)
        vm.toggleSquad(0)
        assertTrue(prefs.values[AppViewModel.KEY_CAMPAIGN] is String)
        assertNull(vm.storageError)
    }
}
