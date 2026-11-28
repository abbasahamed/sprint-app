package com.sprint.health

import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewModelScope
import com.sprint.health.data.account.AccountScope
import com.sprint.health.data.account.AccountScopeCoordinator
import com.sprint.health.data.auth.AuthState
import com.sprint.health.feature.auth.AuthViewModel
import com.sprint.health.feature.today.TodayDataProvider
import java.util.UUID
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/** Configuration-local navigation. Selected record IDs never enter the Activity saved-state bundle. */
internal class ScreenNavigation(protectedReady: Boolean) {
    val key = UUID.randomUUID().toString()
    val stack = mutableStateOf(listOf(if (protectedReady) SprintRoute.Home.name else SprintRoute.Welcome.name))
    val selectedExerciseId = mutableStateOf<String?>(null)
    val selectedRoutineId = mutableStateOf<String?>(null)
    val selectedWorkoutId = mutableStateOf<String?>(null)
}

/** Android retains the holder through configuration changes and clears it on final destruction. */
internal class ProtectedScreenModels : ViewModel() {
    private var store = ViewModelStore()
    var account: AccountScope? = null
        private set
    private var guest = false
    private var navigation = ScreenNavigation(false)
    private var observation: Job? = null
    var provider: TodayDataProvider? = null
    val ownershipPrompt = mutableStateOf<ConnectedActivityModel?>(null)
    var pendingHealthPermission: ConnectedActivityModel? = null
    var pendingRecordingPermission: ConnectedActivityModel? = null
    var pendingHealthGeneration = -1L
    var pendingRecordingGeneration = -1L
    var pendingRecordingStopOnly = false

    fun observe(coordinator: AccountScopeCoordinator, auth: AuthViewModel) {
        if (observation != null) return
        observation = viewModelScope.launch {
            combine(coordinator.lifecycle, auth.isGuestMode, auth.authState) { _, _, _ -> Unit }
                .collect {
                    val state = auth.authState.value
                    val guestValid = auth.isGuestMode.value && coordinator.currentScope() == null &&
                        (state is AuthState.SignedOut || state is AuthState.ConfigurationRequired)
                    if ((account != null && coordinator.currentScope() !== account) || (guest && !guestValid)) {
                        select(null, false)
                    }
                }
        }
    }

    fun select(next: AccountScope?, isGuest: Boolean): ScreenNavigation {
        if (account !== next || guest != isGuest) {
            store.clear()
            store = ViewModelStore()
            provider = null
            ownershipPrompt.value = null
            pendingHealthPermission = null
            pendingRecordingPermission = null
            account = next
            guest = isGuest
            navigation = ScreenNavigation(next != null || isGuest)
        }
        return navigation
    }

    fun <T : ViewModel> model(clazz: Class<T>, factory: ViewModelProvider.Factory): T {
        check(guest || account != null)
        account?.lease?.requireActive()
        return ViewModelProvider(store, factory)[clazz]
    }

    override fun onCleared() = store.clear()
}
