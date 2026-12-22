package com.idlix.data

import android.content.SharedPreferences
import com.idlix.data.local.PlayerAppearanceStore
import com.idlix.data.model.PlayerAppearance
import com.idlix.data.model.SubtitleSize
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private class InMemorySharedPreferences : SharedPreferences {
    private val data = LinkedHashMap<String, Any?>()
    var commitCount = 0
        private set

    override fun getAll(): MutableMap<String, *> = HashMap(data)
    override fun getString(key: String?, defValue: String?): String? = data[key] as? String ?: defValue
    @Suppress("UNCHECKED_CAST")
    override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? =
        (data[key] as? Set<String>)?.toMutableSet() ?: defValues
    override fun getInt(key: String?, defValue: Int): Int = data[key] as? Int ?: defValue
    override fun getLong(key: String?, defValue: Long): Long = data[key] as? Long ?: defValue
    override fun getFloat(key: String?, defValue: Float): Float = data[key] as? Float ?: defValue
    override fun getBoolean(key: String?, defValue: Boolean): Boolean = data[key] as? Boolean ?: defValue
    override fun contains(key: String?): Boolean = data.containsKey(key)
    override fun edit(): SharedPreferences.Editor = Editor()
    override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}
    override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}

    private inner class Editor : SharedPreferences.Editor {
        private val pending = LinkedHashMap<String, Any?>()
        private var clearRequested = false

        override fun putString(key: String?, value: String?) = apply { if (key != null) pending[key] = value }
        override fun putStringSet(key: String?, values: MutableSet<String>?) = apply { if (key != null) pending[key] = values?.toSet() }
        override fun putInt(key: String?, value: Int) = apply { if (key != null) pending[key] = value }
        override fun putLong(key: String?, value: Long) = apply { if (key != null) pending[key] = value }
        override fun putFloat(key: String?, value: Float) = apply { if (key != null) pending[key] = value }
        override fun putBoolean(key: String?, value: Boolean) = apply { if (key != null) pending[key] = value }
        override fun remove(key: String?) = apply { if (key != null) pending[key] = null }
        override fun clear() = apply { clearRequested = true }

        override fun commit(): Boolean {
            commitCount++
            flush()
            return true
        }

        override fun apply() {
            flush()
        }

        private fun flush() {
            if (clearRequested) {
                data.clear()
                clearRequested = false
            }
            for ((k, v) in pending) {
                if (v == null) data.remove(k) else data[k] = v
            }
            pending.clear()
        }
    }
}

class PlayerAppearanceStoreTest {

    @After
    fun tearDown() {
        PlayerAppearanceStore.resetInMemoryForTest()
    }

    @Test
    fun updateCommitsImmediatelyAndSurvivesReload() {
        val prefs = InMemorySharedPreferences()
        PlayerAppearanceStore.initWithPreferencesForTest(prefs)

        PlayerAppearanceStore.update {
            it.copy(
                backgroundColor = 0xFF0B192C.toInt(),
                subtitleTextColor = 0xFFFFEB3B.toInt(),
                subtitleBoxColor = 0x80000000.toInt(),
                subtitleSize = SubtitleSize.EXTRA_LARGE,
                subtitlePosX = 0.62f,
                subtitlePosY = 0.05f // below EXTRA_LARGE minY (0.15f)
            )
        }

        assertTrue("Expected commit() to flush immediately to disk", prefs.commitCount >= 1)
        assertEquals(0.15f, PlayerAppearanceStore.appearance.value.subtitlePosY, 0.001f)

        // Simulate app restart by resetting in-memory state and reloading from same prefs
        PlayerAppearanceStore.resetInMemoryForTest()
        PlayerAppearanceStore.initWithPreferencesForTest(prefs)

        val reloaded = PlayerAppearanceStore.appearance.value
        assertEquals(0xFF0B192C.toInt(), reloaded.backgroundColor)
        assertEquals(0xFFFFEB3B.toInt(), reloaded.subtitleTextColor)
        assertEquals(0x80000000.toInt(), reloaded.subtitleBoxColor)
        assertEquals(SubtitleSize.EXTRA_LARGE, reloaded.subtitleSize)
        assertEquals(0.62f, reloaded.subtitlePosX, 0.001f)
        assertEquals(0.15f, reloaded.subtitlePosY, 0.001f)
    }

    @Test
    fun resetPositionAndResetAllPersistDefaults() {
        val prefs = InMemorySharedPreferences()
        PlayerAppearanceStore.initWithPreferencesForTest(prefs)

        PlayerAppearanceStore.update {
            it.copy(
                backgroundColor = 0xFF121212.toInt(),
                subtitlePosX = 0.25f,
                subtitlePosY = 0.30f,
                subtitleSize = SubtitleSize.LARGE
            )
        }

        PlayerAppearanceStore.resetPosition()
        assertEquals(PlayerAppearance.DEFAULT_POS_X, PlayerAppearanceStore.appearance.value.subtitlePosX, 0.001f)
        assertEquals(PlayerAppearance.DEFAULT_POS_Y, PlayerAppearanceStore.appearance.value.subtitlePosY, 0.001f)
        assertEquals(SubtitleSize.LARGE, PlayerAppearanceStore.appearance.value.subtitleSize)

        PlayerAppearanceStore.resetAll()
        PlayerAppearanceStore.resetInMemoryForTest()
        PlayerAppearanceStore.initWithPreferencesForTest(prefs)
        assertEquals(PlayerAppearance(), PlayerAppearanceStore.appearance.value)
    }
}
