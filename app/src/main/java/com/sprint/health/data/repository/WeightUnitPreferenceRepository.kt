package com.sprint.health.data.repository

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Authoritative, persistent repository for the user's preferred body weight display unit.
 *
 * Stored locally in app-private SharedPreferences. Defaults to Kilograms (KG).
 * Toggling the display unit changes presentation across Health, Trends, and Weight Detail
 * without ever mutating or accumulating rounding errors in underlying canonical integer grams.
 */
interface WeightUnitPreferenceRepository {
    val weightUnit: StateFlow<WeightUnit>
    fun setWeightUnit(unit: WeightUnit)
}

class SharedPreferencesWeightUnitRepository(
    context: Context,
    userId: String? = null
) : WeightUnitPreferenceRepository {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(if (userId == null) PREFS_NAME else "${PREFS_NAME}_${com.sprint.health.data.local.SprintDatabase.hashAccountId(userId)}", Context.MODE_PRIVATE)

    private val _weightUnit = MutableStateFlow(loadUnit())
    override val weightUnit: StateFlow<WeightUnit> = _weightUnit.asStateFlow()

    private fun loadUnit(): WeightUnit {
        val stored = prefs.getString(KEY_WEIGHT_UNIT, WeightUnit.KG.name) ?: WeightUnit.KG.name
        return runCatching { WeightUnit.valueOf(stored) }.getOrDefault(WeightUnit.KG)
    }

    override fun setWeightUnit(unit: WeightUnit) {
        prefs.edit().putString(KEY_WEIGHT_UNIT, unit.name).apply()
        _weightUnit.value = unit
    }

    companion object {
        private const val PREFS_NAME = "sprint_user_preferences"
        private const val KEY_WEIGHT_UNIT = "key_weight_unit"
    }
}

