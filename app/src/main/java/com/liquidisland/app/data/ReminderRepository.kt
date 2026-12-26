package com.liquidisland.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.liquidisland.app.util.SafeLog
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.UUID

private val Context.remindersDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "essential_reminders_prefs"
)

data class QuickReminder(
    val id: String = UUID.randomUUID().toString(),
    val text: String,
    val createdAtMs: Long = System.currentTimeMillis(),
    val sharedToEssential: Boolean = false
)

/**
 * Local DataStore persistence for Essential Space quick reminders.
 * Uses org.json so there is zero kapt/ksp build overhead and 100% crash-safe parsing.
 */
class ReminderRepository(private val context: Context) {

    private object Keys {
        val REMINDERS_JSON = stringPreferencesKey("reminders_json")
    }

    val remindersFlow: Flow<List<QuickReminder>> = context.remindersDataStore.data
        .catch { error ->
            if (error is IOException) {
                SafeLog.w(TAG, "Reminder read IO error", error)
            } else {
                SafeLog.e(TAG, "Reminder read error", error)
            }
            emit(emptyPreferences())
        }
        .map { prefs -> decode(prefs[Keys.REMINDERS_JSON]) }

    suspend fun addReminder(text: String, sharedToEssential: Boolean = false): QuickReminder? {
        val clean = text.trim()
        if (clean.isEmpty()) return null
        val reminder = QuickReminder(text = clean, sharedToEssential = sharedToEssential)
        try {
            context.remindersDataStore.edit { prefs ->
                val current = decode(prefs[Keys.REMINDERS_JSON]).toMutableList()
                current.add(0, reminder)
                prefs[Keys.REMINDERS_JSON] = encode(current.take(MAX_REMINDERS))
            }
        } catch (t: Throwable) {
            SafeLog.e(TAG, "Failed saving reminder", t)
        }
        return reminder
    }

    suspend fun markShared(id: String) {
        try {
            context.remindersDataStore.edit { prefs ->
                val updated = decode(prefs[Keys.REMINDERS_JSON]).map {
                    if (it.id == id) it.copy(sharedToEssential = true) else it
                }
                prefs[Keys.REMINDERS_JSON] = encode(updated)
            }
        } catch (t: Throwable) {
            SafeLog.w(TAG, "Failed marking reminder shared", t)
        }
    }

    suspend fun deleteReminder(id: String) {
        try {
            context.remindersDataStore.edit { prefs ->
                val updated = decode(prefs[Keys.REMINDERS_JSON]).filterNot { it.id == id }
                prefs[Keys.REMINDERS_JSON] = encode(updated)
            }
        } catch (t: Throwable) {
            SafeLog.w(TAG, "Failed deleting reminder", t)
        }
    }

    companion object {
        private const val TAG = "ReminderRepo"
        private const val MAX_REMINDERS = 30

        internal fun encode(items: List<QuickReminder>): String {
            val array = JSONArray()
            for (item in items) {
                val obj = JSONObject().apply {
                    put("id", item.id)
                    put("text", item.text)
                    put("createdAtMs", item.createdAtMs)
                    put("sharedToEssential", item.sharedToEssential)
                }
                array.put(obj)
            }
            return array.toString()
        }

        internal fun decode(raw: String?): List<QuickReminder> {
            if (raw.isNullOrBlank()) return emptyList()
            return try {
                val array = JSONArray(raw)
                buildList {
                    for (i in 0 until array.length()) {
                        val obj = array.optJSONObject(i) ?: continue
                        val text = obj.optString("text", "").trim()
                        if (text.isEmpty()) continue
                        add(
                            QuickReminder(
                                id = obj.optString("id", UUID.randomUUID().toString()),
                                text = text,
                                createdAtMs = obj.optLong("createdAtMs", 0L),
                                sharedToEssential = obj.optBoolean("sharedToEssential", false)
                            )
                        )
                    }
                }
            } catch (t: Throwable) {
                SafeLog.w(TAG, "Corrupt reminders JSON, returning empty list", t)
                emptyList()
            }
        }
    }
}
