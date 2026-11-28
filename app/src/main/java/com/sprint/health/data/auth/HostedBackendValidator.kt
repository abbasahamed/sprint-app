package com.sprint.health.data.auth

import com.sprint.buildpolicy.BackendPolicy

internal object HostedBackendValidator {
    fun validate(mode: String, approvedOrigin: String, url: String, key: String): SupabaseConfig {
        if (mode == "unconfigured" && approvedOrigin.isEmpty() && url.isEmpty() && key.isEmpty()) return SupabaseConfig.Unconfigured
        BackendPolicy.requireHosted(mode, approvedOrigin, url, key)
        return SupabaseConfig(url, key)
    }
}
