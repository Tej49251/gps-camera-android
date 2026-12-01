package com.gpscamera.data.preferences

import com.gpscamera.core.common.FlashMode
import com.gpscamera.feature.settings.SettingsUiState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class StoredPreferences(
    val settings: SettingsUiState = SettingsUiState(),
    val flashMode: FlashMode = FlashMode.Auto
)

interface PreferencesStore {
    val preferences: Flow<StoredPreferences>
    suspend fun updateSettings(transform: (SettingsUiState) -> SettingsUiState)
    suspend fun setFlashMode(flashMode: FlashMode)
    suspend fun resetToDefaults()
}

class InMemoryPreferencesStore(
    initial: StoredPreferences = StoredPreferences()
) : PreferencesStore {
    private val state = MutableStateFlow(initial)
    override val preferences: Flow<StoredPreferences> = state.asStateFlow()

    override suspend fun updateSettings(transform: (SettingsUiState) -> SettingsUiState) {
        state.update { current -> current.copy(settings = transform(current.settings)) }
    }

    override suspend fun setFlashMode(flashMode: FlashMode) {
        state.update { current -> current.copy(flashMode = flashMode) }
    }

    override suspend fun resetToDefaults() {
        state.value = StoredPreferences()
    }
}
