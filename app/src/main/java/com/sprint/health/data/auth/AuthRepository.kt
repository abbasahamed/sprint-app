package com.sprint.health.data.auth

import com.sprint.health.data.account.AccountProfileRepository
import com.sprint.health.data.account.mergeProfile
import com.sprint.health.data.account.AccountScopeCoordinator
import com.sprint.health.data.account.AccountLease
import com.sprint.health.data.privacy.DeletionStage
import com.sprint.health.data.privacy.DeletionJournal
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class AuthRepository(
    val service: SupabaseAuthService,
    val sessionStore: SessionStore,
    val accountScopeCoordinator: AccountScopeCoordinator,
    private val scope: CoroutineScope = CoroutineScope(Dispatchers.Default),
    private val accountDispatcher: kotlinx.coroutines.CoroutineDispatcher = Dispatchers.IO,
    private val now: () -> Long = System::currentTimeMillis
) {
    private val _authState = MutableStateFlow<AuthState>(AuthState.Initializing)
    val authState: StateFlow<AuthState> = _authState.asStateFlow()

    private val authMutex = Mutex()
    private val refreshMutex = Mutex()
    private val epoch = java.util.concurrent.atomic.AtomicLong()
    private fun publish(expected: Long, state: AuthState) = synchronized(epoch) { checkEpoch(expected); _authState.value = state }
    private fun persistSession(expected: Long, session: AuthSession) = synchronized(epoch) {
        checkEpoch(expected)
        sessionStore.saveSession(session)
    }
    private fun checkEpoch(expected: Long) {
        if (epoch.get() != expected) throw kotlinx.coroutines.CancellationException("Authentication changed")
    }
    private suspend fun activate(session: AuthSession, expectedEpoch: Long, remoteAvailable: Boolean = true): Boolean = kotlinx.coroutines.withContext(accountDispatcher) {
        checkEpoch(expectedEpoch)
        try {
            accountScopeCoordinator.switchToAccount(session.userId) { epoch.get() == expectedEpoch }
            checkEpoch(expectedEpoch)
            accountScopeCoordinator.currentScope()?.lease?.bindSession(session.userId, session.accessToken, expiresAt = session.expiresAtEpochSeconds, remoteAvailable = remoteAvailable)
            true
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            publish(expectedEpoch, AuthState.RecoverableError(
                AuthError.Unknown("Unable to open account data. Please retry."), AuthState.SignedOut))
            false
        }
    }


    @Volatile private var initializationJob: kotlinx.coroutines.Job
    private var recoveryExpiresAt = 0L

    init {
        accountScopeCoordinator.tokenRefresher = { lease ->
            refreshActiveSession(force = true, expectedLease = lease).map { it.accessToken }
        }
        initializationJob = scope.launch {
            initialize()
        }
    }

    internal suspend fun awaitInitialization() = initializationJob.join()

    private fun activeSession(): AuthSession? = when (val state = _authState.value) {
        is AuthState.Ready -> state.session
        is AuthState.OnboardingRequired -> state.session
        else -> null
    }

    fun activeSessionSnapshot(): AuthSession? = synchronized(epoch) { activeSession() }

    private fun remoteAvailable() = when (val state = _authState.value) {
        is AuthState.Ready -> state.remoteAvailable
        is AuthState.OnboardingRequired -> state.remoteAvailable
        else -> false
    }

    private fun expired(session: AuthSession) = session.expiresAtEpochSeconds <= now() / 1000

    private fun publishAccount(expected: Long, session: AuthSession, profile: UserProfile, online: Boolean) =
        publish(expected, if (profile.onboardingCompleted) AuthState.Ready(session, profile, online)
            else AuthState.OnboardingRequired(session, profile, online))

    private fun storageError(expected: Long) = publish(expected, AuthState.RecoverableError(AuthError.StorageUnavailable()))

    private fun clearActiveSession(expected: Long) = synchronized(epoch) {
        checkEpoch(expected)
        val next = epoch.incrementAndGet()
        accountScopeCoordinator.signOut()
        recoveryExpiresAt = 0
        try {
            try { sessionStore.clearSession() } finally { sessionStore.authFlows.save(null) }
            publish(next, AuthState.SignedOut)
        } catch (error: SessionStorageException) {
            storageError(next)
            throw error
        }
    }

    suspend fun refreshActiveSession(force: Boolean = false, expectedLease: AccountLease? = null): Result<AuthSession> {
        val requestedEpoch = epoch.get()
        val requestedSession = activeSession()
        return storageResult {
            refreshMutex.withLock {
                val (session, lease) = synchronized(epoch) {
                    if (epoch.get() != requestedEpoch) return@withLock Result.failure(IllegalStateException("Account changed during refresh"))
                    val session = activeSession() ?: return@withLock Result.failure(IllegalStateException("No active account"))
                    if (accountScopeCoordinator.deletionJournal?.stage(session.userId) != null)
                        return@withLock Result.failure(AuthError.DeletionPending())
                    val currentLease = accountScopeCoordinator.currentScope()?.lease
                    if (accountScopeCoordinator.activeUserId.value != session.userId ||
                        (expectedLease != null && currentLease !== expectedLease))
                        return@withLock Result.failure(IllegalStateException("Account scope unavailable"))
                    if ((!force || session != requestedSession) && !expired(session) && remoteAvailable())
                        return@withLock Result.success(session)
                    session to currentLease
                }
                val result = service.refreshToken(session.refreshToken)
                synchronized(epoch) {
                    if (epoch.get() != requestedEpoch) return@withLock Result.failure(IllegalStateException("Account changed during refresh"))
                    if (accountScopeCoordinator.deletionJournal?.stage(session.userId) != null)
                        return@withLock Result.failure(AuthError.DeletionPending())
                    if (activeSession() != session || accountScopeCoordinator.activeUserId.value != session.userId ||
                        accountScopeCoordinator.currentScope()?.lease !== lease)
                        return@withLock Result.failure(IllegalStateException("Account scope changed during refresh"))
                    val refreshed = result.getOrNull()
                    if (result.exceptionOrNull() is AuthError.RefreshRejected ||
                        (refreshed != null && refreshed.userId != session.userId)) {
                        clearActiveSession(requestedEpoch)
                        return@withLock Result.failure(AuthError.RefreshRejected())
                    }
                    val profile = when (val current = _authState.value) {
                        is AuthState.Ready -> current.profile
                        is AuthState.OnboardingRequired -> current.profile
                        else -> error("Account unavailable")
                    }
                    if (refreshed == null || expired(refreshed)) {
                        lease?.bindSession(session.userId, session.accessToken, expiresAt = session.expiresAtEpochSeconds, remoteAvailable = false)
                        publishAccount(requestedEpoch, session, profile, false)
                        return@withLock Result.failure(result.exceptionOrNull() ?: AuthError.NetworkUnavailable())
                    }
                    try {
                        persistSession(requestedEpoch, refreshed)
                    } catch (error: SessionStorageException) {
                        lease?.bindSession(session.userId, session.accessToken, expiresAt = session.expiresAtEpochSeconds, remoteAvailable = false)
                        publishAccount(requestedEpoch, session, profile, false)
                        throw error
                    }
                    lease?.bindSession(refreshed.userId, refreshed.accessToken, expiresAt = refreshed.expiresAtEpochSeconds)
                    publishAccount(requestedEpoch, refreshed, profile, true)
                    Result.success(refreshed)
                }
            }
        }
    }

    suspend fun initialize() = authMutex.withLock {
        val operationEpoch = epoch.get()
        val journal = accountScopeCoordinator.deletionJournal
        kotlinx.coroutines.withContext(accountDispatcher) {
            accountScopeCoordinator.pruneExports()
            journal?.resumeConfirmed(sessionStore)
        }
        checkEpoch(operationEpoch)
        if (!service.isConfigured) {
            accountScopeCoordinator.signOut()
            publish(operationEpoch, AuthState.ConfigurationRequired)
            return@withLock
        }

        val session = try {
            sessionStore.getSession()
        } catch (_: SessionStorageException) {
            accountScopeCoordinator.signOut()
            storageError(operationEpoch)
            return@withLock
        }
        if (session == null) {
            accountScopeCoordinator.signOut()
            publish(operationEpoch, AuthState.SignedOut)
            return@withLock
        }

        if (journal?.stage(session.userId) != null) {
            accountScopeCoordinator.signOut()
            val stage = journal.stage(session.userId)
            if (stage == DeletionStage.REMOTE_PENDING || stage == DeletionStage.REMOTE_UNKNOWN) {
                try {
                    val authorized = if (expired(session)) service.refreshToken(session.refreshToken).getOrNull() else session
                    checkEpoch(operationEpoch)
                    if (authorized != null && authorized.userId == session.userId && !expired(authorized)) {
                        synchronized(epoch) {
                            checkEpoch(operationEpoch)
                            if (authorized != session) persistSession(operationEpoch, authorized)
                        }
                        kotlinx.coroutines.currentCoroutineContext().ensureActive()
                        DeletionJournal.lifecycleMutex.withLock {
                            if (journal.stage(session.userId) in setOf(DeletionStage.REMOTE_PENDING, DeletionStage.REMOTE_UNKNOWN)) {
                                checkEpoch(operationEpoch)
                                kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable + accountDispatcher) {
                                    journal.set(session.userId, DeletionStage.REMOTE_UNKNOWN)
                                    accountScopeCoordinator.retryRemoteDeletion(authorized.accessToken).getOrThrow()
                                    journal.set(session.userId, DeletionStage.REMOTE_CONFIRMED)
                                    journal.finishUser(session.userId, sessionStore)
                                }
                            }
                        }
                    }
                } catch (cancelled: kotlinx.coroutines.CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    // A failed retry does not confirm deletion.
                }
            }
            publish(operationEpoch, if (journal.stage(session.userId) == DeletionStage.COMPLETE) AuthState.SignedOut
                else AuthState.RecoverableError(AuthError.DeletionPending()))
            return@withLock
        }

        var restored = session
        var online = !expired(session)
        if (!online) {
            val result = service.refreshToken(session.refreshToken)
            checkEpoch(operationEpoch)
            val refreshed = result.getOrNull()
            if (result.exceptionOrNull() is AuthError.RefreshRejected ||
                (refreshed != null && refreshed.userId != session.userId)) {
                try { clearActiveSession(operationEpoch) } catch (_: SessionStorageException) { }
                return@withLock
            }
            if (refreshed != null && !expired(refreshed)) {
                try {
                    persistSession(operationEpoch, refreshed)
                    restored = refreshed
                    online = true
                } catch (_: SessionStorageException) {
                    // Preserve the last durable identity with local authorization only.
                }
            }
        }
        if (!activate(restored, operationEpoch, online)) return@withLock
        val profileRepo = accountScopeCoordinator.activeProfileRepository
        val cached = profileRepo?.getProfile()
        val remote = if (online && !expired(restored)) service.fetchProfile(restored.userId, restored.accessToken).getOrNull()?.takeIf { it.id == restored.userId } else null
        checkEpoch(operationEpoch)
        val effective = if (remote != null && profileRepo != null) {
            profileRepo.reconcileRemoteProfile(remote).getOrNull() ?: cached ?: remote
        } else {
            cached ?: remote ?: UserProfile(restored.userId, displayName = splitEmail(restored.email))
        }
        publishAccount(operationEpoch, restored, effective, online && !expired(restored))
        accountScopeCoordinator.scheduleSyncRecovery(restored.userId)
        if (online && !expired(restored) && profileRepo?.getPendingProfileMutation() != null) {
            deliverPendingProfile(operationEpoch, restored, profileRepo)
        }
    }

    private inline fun <T> storageResult(block: () -> Result<T>): Result<T> =
        try { block() } catch (_: SessionStorageException) { Result.failure(AuthError.StorageUnavailable()) }

    private fun persistNewSession(expected: Long, session: AuthSession): Boolean = synchronized(epoch) {
        if (accountScopeCoordinator.deletionJournal?.stage(session.userId) != null) {
            publish(expected, AuthState.RecoverableError(AuthError.Unknown("Account deletion is pending or complete.")))
            return@synchronized false
        }
        try {
            persistSession(expected, session)
            true
        } catch (_: SessionStorageException) {
            accountScopeCoordinator.signOut()
            storageError(expected)
            false
        }
    }

    private fun beginCredentialSignIn(): Long = synchronized(epoch) {
        val next = epoch.incrementAndGet()
        accountScopeCoordinator.signOut()
        try {
            // Clear the old durable identity before any replacement can fail.
            sessionStore.clearSession()
            sessionStore.authFlows.save(null)
        } catch (error: SessionStorageException) {
            storageError(next)
            throw error
        }
        next
    }

    suspend fun register(email: String, password: String): Result<AuthRegistrationResult> = storageResult {
        authMutex.withLock {
            val operationEpoch = epoch.get()
            val emailTrimmed = email.trim()
            if (!isValidEmail(emailTrimmed)) {
                val err = AuthError.InvalidCredentials("Please enter a valid email address.")
                publish(operationEpoch, AuthState.RecoverableError(err, fallbackState = AuthState.SignedOut))
                return Result.failure(err)
            }
            if (password.length < 8) {
                val err = AuthError.WeakPassword()
                publish(operationEpoch, AuthState.RecoverableError(err, fallbackState = AuthState.SignedOut))
                return Result.failure(err)
            }

            if (sessionStore.getSession() != null || accountScopeCoordinator.activeUserId.value != null)
                return@withLock Result.failure(callbackRejected())
            val flow = synchronized(epoch) {
                checkEpoch(operationEpoch)
                check(sessionStore.getSession() == null && accountScopeCoordinator.activeUserId.value == null) { "Sign out before registering" }
                PendingAuthFlow.create(AuthFlowKind.SIGNUP, emailTrimmed, null, now()).also { sessionStore.authFlows.save(it) }
            }
            publish(operationEpoch, AuthState.Authenticating)
            val result = service.registerPkce(emailTrimmed, password, flow)
            kotlinx.coroutines.currentCoroutineContext().ensureActive()

            result.fold(
                onSuccess = { regResult ->
                    checkEpoch(operationEpoch)
                    if (regResult.isVerificationRequired || regResult.session == null) {
                        publish(operationEpoch, AuthState.VerificationRequired(emailTrimmed))
                    } else {
                        synchronized(epoch) { checkEpoch(operationEpoch); sessionStore.authFlows.save(null) }
                        val session = regResult.session
                        if (!persistNewSession(operationEpoch, session)) return@withLock Result.failure(AuthError.StorageUnavailable())
                        if (!activate(session, operationEpoch)) return@withLock Result.failure(IllegalStateException("Account initialization failed"))
                        val profile = UserProfile(session.userId, displayName = splitEmail(session.email))
                        publish(operationEpoch, AuthState.OnboardingRequired(session, profile))
                        accountScopeCoordinator.scheduleSyncRecovery(session.userId)
                    }
                    Result.success(regResult)
                },
                onFailure = { error ->
                    synchronized(epoch) { checkEpoch(operationEpoch); sessionStore.authFlows.save(null) }
                    val authError = error as? AuthError ?: AuthError.Unknown(error.message ?: "Registration failed.")
                    publish(operationEpoch, AuthState.RecoverableError(authError, fallbackState = AuthState.SignedOut))
                    Result.failure(authError)
                }
            )
        }
    }

    suspend fun login(email: String, password: String): Result<AuthSession> = storageResult {
        authMutex.withLock {
            val operationEpoch = beginCredentialSignIn()
            val emailTrimmed = email.trim()
            if (!isValidEmail(emailTrimmed)) {
                val err = AuthError.InvalidCredentials("Please enter a valid email address.")
                publish(operationEpoch, AuthState.RecoverableError(err, fallbackState = AuthState.SignedOut))
                return Result.failure(err)
            }

            publish(operationEpoch, AuthState.Authenticating)
            val result = service.login(emailTrimmed, password)
            kotlinx.coroutines.currentCoroutineContext().ensureActive()

            result.fold(
                onSuccess = { session ->
                    checkEpoch(operationEpoch)
                    if (!persistNewSession(operationEpoch, session)) return@withLock Result.failure(AuthError.StorageUnavailable())
                    if (!activate(session, operationEpoch)) return@withLock Result.failure(IllegalStateException("Account initialization failed"))

                    val profile = resolveAndPublishSessionProfile(operationEpoch, session)
                    Result.success(session)
                },
                onFailure = { error ->
                    val authError = error as? AuthError ?: AuthError.Unknown(error.message ?: "Sign-in failed.")
                    publish(operationEpoch, AuthState.RecoverableError(authError, fallbackState = AuthState.SignedOut))
                    Result.failure(authError)
                }
            )
        }
    }

    suspend fun loginWithGoogle(idToken: String, nonce: String? = null): Result<AuthSession> = storageResult {
        authMutex.withLock {
            val operationEpoch = beginCredentialSignIn()
            publish(operationEpoch, AuthState.Authenticating)
            val result = service.loginWithGoogleIdToken(idToken, nonce)
            kotlinx.coroutines.currentCoroutineContext().ensureActive()

            result.fold(
                onSuccess = { session ->
                    checkEpoch(operationEpoch)
                    if (!persistNewSession(operationEpoch, session)) return@withLock Result.failure(AuthError.StorageUnavailable())
                    if (!activate(session, operationEpoch)) return@withLock Result.failure(IllegalStateException("Account initialization failed"))

                    val profile = resolveAndPublishSessionProfile(operationEpoch, session)
                    Result.success(session)
                },
                onFailure = { error ->
                    val authError = error as? AuthError ?: AuthError.Unknown(error.message ?: "Google sign-in failed.")
                    publish(operationEpoch, AuthState.RecoverableError(authError, fallbackState = AuthState.SignedOut))
                    Result.failure(authError)
                }
            )
        }
    }

    private fun callbackRejected() = IllegalStateException("This sign-in link is unavailable. Request a new email on this device.")

    suspend fun sendPasswordReset(email: String): Result<Unit> = storageResult {
        initializationJob.join()
        authMutex.withLock {
            val trimmed = email.trim()
            if (!isValidEmail(trimmed)) return@withLock Result.failure(AuthError.InvalidCredentials("Please enter a valid email address."))
            val operationEpoch = epoch.get()
            val flow = synchronized(epoch) {
                checkEpoch(operationEpoch)
                val owner = sessionStore.getSession()
                if (owner != null && !owner.email.equals(trimmed, true)) return@withLock Result.failure(callbackRejected())
                PendingAuthFlow.create(AuthFlowKind.RECOVERY, trimmed, owner?.userId, now()).also { sessionStore.authFlows.save(it) }
            }
            val result = service.recoverPkce(trimmed, flow)
            checkEpoch(operationEpoch)
            if (result.isFailure) synchronized(epoch) {
                checkEpoch(operationEpoch)
                sessionStore.authFlows.save(null)
            }
            result
        }
    }

    suspend fun resendConfirmationEmail(email: String): Result<Unit> = storageResult {
        authMutex.withLock {
            val flow = sessionStore.authFlows.read()
            if (flow == null || flow.kind != AuthFlowKind.SIGNUP ||
                !flow.email.equals(email.trim(), true) || !flow.isValid(now()))
                return@withLock Result.failure(callbackRejected())
            service.resendPkce(flow.email, flow)
        }
    }

    /** Only a claimed, unexpired local PKCE flow may establish credentials. No bearer-token callback API. */
    suspend fun handleAuthCallback(rawUri: String): Result<AuthSession> = storageResult {
        val callback = AuthDeepLinkParser.parse(rawUri) as? AuthCallback.PkceCode ?: return Result.failure(callbackRejected())
        initializationJob.join()
        authMutex.withLock {
            val (flow, operationEpoch) = synchronized(epoch) {
                val pending = sessionStore.authFlows.read() ?: return@withLock Result.failure(callbackRejected())
                val owner = sessionStore.getSession()?.userId
                val scopeOwner = accountScopeCoordinator.activeUserId.value
                if (pending.id != callback.flowId || owner != pending.ownerId ||
                    (scopeOwner != null && scopeOwner != pending.ownerId) ||
                    (pending.kind == AuthFlowKind.SIGNUP && (owner != null || accountScopeCoordinator.activeUserId.value != null)))
                    return@withLock Result.failure(callbackRejected())
                val claimed = sessionStore.authFlows.claim(callback.flowId, now()) ?: return@withLock Result.failure(callbackRejected())
                val nextEpoch = epoch.incrementAndGet()
                // Recovery credentials never coexist with a persisted normal session or protected scope.
                if (claimed.kind == AuthFlowKind.RECOVERY) {
                    accountScopeCoordinator.signOut()
                    _authState.value = AuthState.SignedOut
                    sessionStore.clearSession()
                }
                claimed to nextEpoch
            }
            val session = service.exchangeCode(callback.code, flow.verifier).getOrElse { return@withLock Result.failure(callbackRejected()) }
            kotlinx.coroutines.currentCoroutineContext().ensureActive()
            checkEpoch(operationEpoch)
            if (!flow.email.equals(session.email, true) || session.userId.isBlank() || session.accessToken.isBlank() ||
                session.refreshToken.isBlank() || session.isExpired || (flow.ownerId != null && session.userId != flow.ownerId))
                return@withLock Result.failure(callbackRejected())
            if (flow.kind == AuthFlowKind.RECOVERY) {
                synchronized(epoch) {
                    checkEpoch(operationEpoch)
                    recoveryExpiresAt = minOf(now() + 15 * 60_000L, session.expiresAtEpochSeconds * 1000)
                    _authState.value = AuthState.PasswordRecovery(email = session.email, accessToken = session.accessToken)
                }
            } else {
                if (!persistNewSession(operationEpoch, session)) return@withLock Result.failure(AuthError.StorageUnavailable())
                if (!activate(session, operationEpoch)) return@withLock Result.failure(callbackRejected())
                val profileRepo = accountScopeCoordinator.activeProfileRepository
                val remote = service.fetchProfile(session.userId, session.accessToken).also { checkEpoch(operationEpoch) }.getOrNull()?.takeIf { it.id == session.userId }
                val cached = profileRepo?.getProfile()
                checkEpoch(operationEpoch)
                val profile = if (remote != null && profileRepo != null) {
                    profileRepo.reconcileRemoteProfile(remote).getOrNull() ?: cached ?: remote
                } else {
                    cached ?: remote ?: UserProfile(session.userId, displayName = splitEmail(session.email))
                }
                publish(operationEpoch, if (profile.onboardingCompleted) AuthState.Ready(session, profile) else AuthState.OnboardingRequired(session, profile))
                accountScopeCoordinator.scheduleSyncRecovery(session.userId)
                if (profileRepo?.getPendingProfileMutation() != null) {
                    deliverPendingProfile(operationEpoch, session, profileRepo)
                }
            }
            Result.success(session)
        }
    }

    suspend fun resetPassword(newPassword: String, accessToken: String): Result<Unit> = storageResult {
        authMutex.withLock {
            if (newPassword.length < 8) return@withLock Result.failure(AuthError.WeakPassword())
            val operationEpoch = epoch.get()
            val recovery = _authState.value as? AuthState.PasswordRecovery
            if (recovery?.accessToken != accessToken || now() >= recoveryExpiresAt) return@withLock Result.failure(callbackRejected())
            val result = service.resetPassword(newPassword, accessToken)
            synchronized(epoch) {
                checkEpoch(operationEpoch)
                if (result.isSuccess) {
                    epoch.incrementAndGet()
                    accountScopeCoordinator.signOut()
                    sessionStore.clearSession()
                    sessionStore.authFlows.save(null)
                    recoveryExpiresAt = 0
                    _authState.value = AuthState.SignedOut
                }
            }
            result
        }
    }

    suspend fun completeOnboarding(
        profile: UserProfile,
        initialWeightGrams: Int? = null,
        stepGoal: Long = 10_000L,
        hydrationGoalMl: Int = 2_500
    ): Result<UserProfile> = authMutex.withLock {
        val operationEpoch = epoch.get()
        val stepGoals = accountScopeCoordinator.activeStepGoalRepository
        val hydration = accountScopeCoordinator.activeHydrationRepository
        val weight = accountScopeCoordinator.activeBodyWeightRepository
        val profileRepo = accountScopeCoordinator.activeProfileRepository
        val current = _authState.value
        if (current !is AuthState.OnboardingRequired) {
            return Result.failure(IllegalStateException("Not in OnboardingRequired state."))
        }

        // Verify account identity matches
        if (current.session.userId != profile.id) {
            return Result.failure(IllegalStateException("Profile user ID does not match active session."))
        }

        val updated = profile.copy(onboardingCompleted = true)

        if (accountScopeCoordinator.activeUserId.value != profile.id || profileRepo == null) {
            return Result.failure(IllegalStateException("Account scope unavailable"))
        }
        // 1. Save durably as a pending profile mutation in account-scoped storage
        val pending = profileRepo.savePendingProfile(updated).getOrElse { error ->
            return Result.failure(error)
        }
        profileRepo.clearDraft()

        // 2. Persist step goal in account-scoped database
        stepGoals?.setGoal(
            targetSteps = stepGoal,
            effectiveDate = java.time.LocalDate.now()
        )

        checkEpoch(operationEpoch)
        // 3. Persist hydration goal in account-scoped database
        hydration?.setHydrationGoal(
            targetMl = hydrationGoalMl,
            effectiveDate = java.time.LocalDate.now()
        )

        checkEpoch(operationEpoch)
        // 4. Persist initial body weight idempotently (if specified)
        if (initialWeightGrams != null) {
            weight?.addRecord(
                weightGrams = initialWeightGrams,
                measuredAt = java.time.Instant.now(),
                note = "Initial onboarding measurement",
                id = "initial_onboarding_weight_${current.session.userId}"
            )
        }

        checkEpoch(operationEpoch)
        // 5. Publish local state immediately and attempt remote delivery (pending mutation remains durable on failure)
        publishLocalState(operationEpoch, current.session, pending.profile)
        deliverPendingProfile(operationEpoch, current.session, profileRepo)
        if (profileRepo.getPendingProfileMutation() != null) {
            accountScopeCoordinator.scheduleProfileSync(profile.id)
        }
        val latest = profileRepo.getProfile() ?: pending.profile
        Result.success(latest)
    }

    suspend fun updateProfile(profile: UserProfile, baseline: UserProfile? = null): Result<UserProfile> = authMutex.withLock {
        val operationEpoch = epoch.get()
        val profileRepo = accountScopeCoordinator.activeProfileRepository
        val current = _authState.value
        val session = when (current) {
            is AuthState.Ready -> current.session
            is AuthState.OnboardingRequired -> current.session
            else -> return Result.failure(IllegalStateException("Cannot update profile when unauthenticated."))
        }

        if (session.userId != profile.id) {
            return Result.failure(IllegalStateException("Profile user ID does not match active session."))
        }

        if (accountScopeCoordinator.activeUserId.value != profile.id || profileRepo == null) {
            return Result.failure(IllegalStateException("Account scope unavailable"))
        }
        if (baseline != null && baseline.id != profile.id)
            return Result.failure(IllegalStateException("Profile edit baseline owner mismatch"))
        val updated = if (baseline == null) profile else
            mergeProfile(baseline, profile, profileRepo.getProfile() ?: baseline)
        // Save durably as a pending profile mutation
        val pending = profileRepo.savePendingProfile(updated).getOrElse { error ->
            return Result.failure(error)
        }

        publishLocalState(operationEpoch, session, pending.profile)
        deliverPendingProfile(operationEpoch, session, profileRepo)
        if (profileRepo.getPendingProfileMutation() != null) {
            accountScopeCoordinator.scheduleProfileSync(profile.id)
        }

        Result.success(profileRepo.getProfile() ?: pending.profile)
    }

    suspend fun flushPendingProfile(): Result<UserProfile?> =
        flushPendingProfileFor(accountScopeCoordinator.currentScope()?.lease)

    /** Workers pass their captured lease, so a queued retry cannot follow an account switch. */
    suspend fun flushPendingProfile(lease: AccountLease): Result<UserProfile?> = flushPendingProfileFor(lease)

    private suspend fun flushPendingProfileFor(lease: AccountLease?): Result<UserProfile?> {
        val operationEpoch = epoch.get()
        return authMutex.withLock {
            if (operationEpoch != epoch.get() || (lease != null && accountScopeCoordinator.currentScope()?.lease !== lease))
                return@withLock Result.failure(IllegalStateException("Profile account changed"))
            val profileRepo = accountScopeCoordinator.activeProfileRepository
                ?: return@withLock Result.success(null)
            val current = _authState.value
            val session = when (current) {
                is AuthState.Ready -> current.session
                is AuthState.OnboardingRequired -> current.session
                else -> return@withLock Result.success(null)
            }
            deliverPendingProfile(operationEpoch, session, profileRepo)
        }
    }

    private suspend fun resolveAndPublishSessionProfile(operationEpoch: Long, session: AuthSession): UserProfile {
        val profileRepo = accountScopeCoordinator.activeProfileRepository
        val cachedProfile = profileRepo?.getProfile()
        val remoteProfile = service.fetchProfile(session.userId, session.accessToken).also { checkEpoch(operationEpoch) }.getOrNull()?.takeIf { it.id == session.userId }
        val profile = if (remoteProfile != null && profileRepo != null) {
            profileRepo.reconcileRemoteProfile(remoteProfile).getOrNull() ?: cachedProfile ?: remoteProfile
        } else {
            cachedProfile ?: remoteProfile ?: UserProfile(session.userId, displayName = splitEmail(session.email))
        }
        publish(operationEpoch, if (profile.onboardingCompleted) AuthState.Ready(session, profile) else AuthState.OnboardingRequired(session, profile))
        accountScopeCoordinator.scheduleSyncRecovery(session.userId)
        if (profileRepo?.getPendingProfileMutation() != null) {
            deliverPendingProfile(operationEpoch, session, profileRepo)
        }
        return profileRepo?.getProfile() ?: profile
    }

    private fun publishLocalState(expected: Long, original: AuthSession, profile: UserProfile) {
        synchronized(epoch) {
            checkEpoch(expected)
            val current = activeSession()?.takeIf { it.userId == original.userId } ?: return
            publishAccount(expected, current, profile, remoteAvailable() && !expired(current))
        }
    }

    private suspend fun deliverPendingProfile(
        expected: Long,
        original: AuthSession,
        profileRepo: AccountProfileRepository
    ): Result<UserProfile?> {
        checkEpoch(expected)
        if (accountScopeCoordinator.deletionJournal?.stage(original.userId) != null) {
            return Result.failure(AuthError.DeletionPending())
        }
        val pending = profileRepo.getPendingProfileMutation() ?: return Result.success(profileRepo.getProfile())
        if (pending.profile.id != original.userId) {
            return Result.failure(IllegalStateException("Pending profile owner mismatch"))
        }
        val account = accountScopeCoordinator.currentScope()
        val state = account?.database?.syncStateDao()
        val deadline = state?.getState(PROFILE_BACKOFF)?.value?.toLongOrNull() ?: 0L
        checkEpoch(expected)
        if (deadline > now()) return Result.failure(AuthError.RateLimited())
        suspend fun failed(error: Throwable): Result<UserProfile?> {
            checkEpoch(expected)
            if (error is kotlinx.coroutines.CancellationException) throw error
            if (error is AuthError.RateLimited && state != null) {
                account.lease.requireActive(original.userId)
                val received = now()
                val seconds = error.retryAfterSeconds ?: com.sprint.health.data.sync.SyncRepository.DEFAULT_RATE_LIMIT_SECONDS
                val resumeAt = com.sprint.health.data.sync.retryAfterDeadline(received, seconds)
                account.lease.run {
                    state.setState(com.sprint.health.data.local.entity.SyncStateEntity(PROFILE_BACKOFF, resumeAt.toString(), received))
                }
            }
            return Result.failure(error)
        }
        val authorized = refreshActiveSession(expectedLease = account?.lease).getOrElse { return failed(it) }
        checkEpoch(expected)
        if (authorized.userId != original.userId || accountScopeCoordinator.deletionJournal?.stage(original.userId) != null) {
            return Result.failure(AuthError.RefreshRejected())
        }
        val lease = accountScopeCoordinator.currentScope()?.lease
        lease?.requireActive(original.userId)
        lease?.requireRemoteToken(authorized.accessToken)
        if (pending.requiresVerifiedBaseline) {
            val remote = service.fetchProfile(original.userId, authorized.accessToken).getOrElse { return failed(it) }
            checkEpoch(expected)
            if (remote?.id != original.userId || accountScopeCoordinator.deletionJournal?.stage(original.userId) != null)
                return Result.failure(AuthError.Unknown("Profile baseline unavailable. Local changes are kept."))
            val reconciled = profileRepo.reconcileRemoteProfile(remote).getOrElse { return Result.failure(it) }
            if (profileRepo.getPendingProfileMutation() != null)
                return Result.failure(AuthError.Unknown("Profile baseline unavailable. Local changes are kept."))
            publishLocalState(expected, original, reconciled)
            return Result.success(reconciled)
        }
        val outcome = service.updateProfileWithVersion(
            profile = pending.profile,
            expectedVersion = pending.baseRecordVersion,
            accessToken = authorized.accessToken
        ).getOrElse { return failed(it) }
        checkEpoch(expected)
        if (activeSession()?.userId != original.userId || accountScopeCoordinator.deletionJournal?.stage(original.userId) != null) {
            return Result.failure(AuthError.RefreshRejected())
        }
        return when (outcome) {
            is ProfileUpdateOutcome.Acknowledged -> {
                if (outcome.profile.recordVersion < pending.baseRecordVersion ||
                    !matchesProfileFields(pending.profile, outcome.profile))
                    return Result.failure(AuthError.Unknown("Profile acknowledgment mismatch."))
                val acknowledged = profileRepo.acknowledgePendingProfile(pending.sequence, outcome.profile)
                    .getOrElse { return Result.failure(it) }
                publishLocalState(expected, original, acknowledged)
                Result.success(acknowledged)
            }
            is ProfileUpdateOutcome.Conflict -> {
                if (outcome.remoteProfile.id != original.userId)
                    return Result.failure(AuthError.Unknown("Profile conflict owner mismatch."))
                val rebased = profileRepo.rebasePendingProfile(outcome.remoteProfile)
                    .getOrElse { return Result.failure(it) }
                if (rebased != null) {
                    publishLocalState(expected, original, rebased)
                }
                Result.failure(AuthError.Unknown("Profile conflict detected at server version ${outcome.remoteProfile.recordVersion}"))
            }
        }
    }

    /** Close Activity-owned credential flows without signing out an established application account. */
    fun invalidateInFlightAuthentication(keepApplicationAccount: Boolean = false) = synchronized(epoch) {
        if (keepApplicationAccount) {
            val state = _authState.value
            val unpublishedScope = state == AuthState.SignedOut && accountScopeCoordinator.currentScope() != null
            if (state != AuthState.Authenticating && state !is AuthState.VerificationRequired &&
                state !is AuthState.PasswordRecovery && !unpublishedScope) return@synchronized
        }
        epoch.incrementAndGet()
        accountScopeCoordinator.signOut()
        recoveryExpiresAt = 0
        _authState.value = AuthState.SignedOut
        // A session may already be durable if the Activity closed between activation and publication.
        if (keepApplicationAccount && runCatching { sessionStore.getSession() }.getOrNull() != null) {
            _authState.value = AuthState.Initializing
            initializationJob = scope.launch { initialize() }
        }
    }

    suspend fun signOut() {
        val token = synchronized(epoch) {
            val token = activeSession()?.takeIf { !expired(it) && remoteAvailable() }?.accessToken
            try { clearActiveSession(epoch.get()) } catch (_: SessionStorageException) { return }
            token
        }
        if (token != null) service.signOut(token)
    }

    suspend fun deleteAccountData(userId: String, accessToken: String, remote: suspend (String) -> Unit, local: suspend () -> Unit): Result<Unit> = authMutex.withLock {
        DeletionJournal.lifecycleMutex.withLock deletion@{
            val journal = accountScopeCoordinator.deletionJournal
            try {
                if (journal?.stage(userId) == DeletionStage.COMPLETE) return@deletion Result.success(Unit)
                val account = accountScopeCoordinator.requireScope(userId)
                val session = activeSession() ?: error("Account unavailable")
                check(session.userId == userId && session.accessToken == accessToken)
                val authorized = refreshActiveSession().getOrThrow()
                account.lease.requireRemoteToken(authorized.accessToken)
                journal?.set(userId, DeletionStage.REMOTE_PENDING)
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                account.lease.requireRemoteToken(authorized.accessToken)
                journal?.set(userId, DeletionStage.REMOTE_UNKNOWN)
                kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
                    remote(authorized.accessToken)
                    val persisted = runCatching { journal?.set(userId, DeletionStage.REMOTE_CONFIRMED) }
                    synchronized(epoch) {
                        account.lease.requireActive(userId)
                        epoch.incrementAndGet()
                        recoveryExpiresAt = 0
                        accountScopeCoordinator.signOut()
                        _authState.value = AuthState.RecoverableError(AuthError.DeletionPending())
                    }
                    account.lease.closed.await()
                    persisted.getOrThrow()
                    if (journal == null) {
                        sessionStore.authFlows.save(null)
                        sessionStore.clearSession()
                    }
                    journal?.set(userId, DeletionStage.LOCAL_PENDING)
                    local()
                    journal?.finishUser(userId, sessionStore)
                    _authState.value = AuthState.SignedOut
                }
                Result.success(Unit)
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                // Ambiguous remote outcomes remain retryable and cannot restore an account on startup.
                Result.failure(error)
            }
        }
    }

    fun clearError() {
        val current = _authState.value
        if (current is AuthState.RecoverableError) {
            _authState.value = current.fallbackState
        }
    }

    private fun isValidEmail(email: String): Boolean {
        return email.isNotBlank() && email.contains("@") && email.contains(".") && !email.contains(" ")
    }

    private fun splitEmail(email: String): String {
        return email.substringBefore("@").replace(".", " ").capitalizeWords()
    }

    private fun String.capitalizeWords(): String =
        split(" ").joinToString(" ") { it.replaceFirstChar { char -> char.uppercase() } }
}

private const val PROFILE_BACKOFF = "background_profile_backoff_until"
