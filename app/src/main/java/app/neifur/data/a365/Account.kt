package app.neifur.data.a365

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

sealed interface AccountState {
    /** Checking a saved session at start-up. */
    data object Unknown : AccountState
    data object SignedOut : AccountState
    data class SignedIn(val profile: Profile) : AccountState
}

/** The viewer's Anime 365 account, shared by every screen. */
class Account(
    private val api: Anime365,
    private val prefs: app.neifur.data.Prefs,
    private val scope: CoroutineScope,
    /** Runs before an account is shown as signed in (the app moves its per-account data over to it). */
    private val beforeSignIn: suspend (Profile) -> Unit = {},
) {
    private val _state = MutableStateFlow<AccountState>(AccountState.Unknown)
    val state: StateFlow<AccountState> = _state

    val profile: Profile? get() = (state.value as? AccountState.SignedIn)?.profile

    /** The site ended the session on its own: screens say so instead of a plain "sign in". Cleared on sign-in. */
    private val _expired = MutableStateFlow(false)
    val expired: StateFlow<Boolean> = _expired
    private val checking = AtomicBoolean(false)
    private val gen = AtomicLong(0L)
    val generation: Long get() = gen.get()
    private var refreshJob: Job? = null

    /** The start-up check couldn't reach the site (offline): the state shown is a guess until it answers. */
    private val _unconfirmed = MutableStateFlow(false)
    val awaitingConfirmation: StateFlow<Boolean> = _unconfirmed
    var unconfirmed: Boolean
        get() = _unconfirmed.value
        private set(value) { _unconfirmed.value = value }

    private suspend fun signIn(p: Profile) {
        val prev = (_state.value as? AccountState.SignedIn)?.profile?.id
        if (prev != p.id) gen.incrementAndGet()
        // Never swallow store-switch failures: publishing SignedIn(p) on another user's local store leaks data (SY-02).
        beforeSignIn(p)
        runCatching { prefs.saveProfile(p) }
        _expired.value = false
        _state.value = AccountState.SignedIn(p)
        unconfirmed = false
    }

    init {
        refresh()
        // A request found the session gone: confirm once (a single page can lie) and show the app as signed out.
        api.onSessionLost = {
            if (state.value is AccountState.SignedIn && checking.compareAndSet(false, true)) {
                val startGen = gen.get()
                val startId = profile?.id
                scope.launch {
                    try {
                        val p = runCatching { api.profile() }
                        if (p.isSuccess && p.getOrNull() == null && gen.get() == startGen && profile?.id == startId) {
                            api.logout()
                            gen.incrementAndGet()
                            _expired.value = true; unconfirmed = false; _state.value = AccountState.SignedOut
                            runCatching { prefs.saveProfile(null) }
                        }
                    } finally {
                        checking.set(false)
                    }
                }
            }
        }
    }

    /**
     * Re-checks the saved session. A network failure keeps the last known state instead of signing out; at start-up
     * it immediately shows the last known account when a local session exists until the site confirms it.
     */
    fun refresh(): Job {
        refreshJob?.cancel()
        val job = scope.launch {
            val saved = runCatching { prefs.savedProfile() }.getOrNull()
            if (_state.value == AccountState.Unknown) {
                if (saved != null && api.hasSession()) {
                    unconfirmed = true
                    _state.value = AccountState.SignedIn(saved)
                } else if (!api.hasSession()) {
                    unconfirmed = false
                    _state.value = AccountState.SignedOut
                }
            }
            runCatching { api.profile { id -> saved?.takeIf { it.id == id }?.avatarUrl } }
                .onSuccess {
                    if (it != null) {
                        runCatching { signIn(it) }.onFailure { err ->
                            if (err is CancellationException) throw err
                            app.neifur.core.DebugLog.e("Account", "signIn failed during refresh", err)
                            if (saved?.id != it.id) {
                                api.logout()
                                gen.incrementAndGet()
                                unconfirmed = false
                                _state.value = AccountState.SignedOut
                            }
                        }
                    } else {
                        val wasSignedIn = state.value is AccountState.SignedIn || saved != null
                        api.logout()
                        gen.incrementAndGet()
                        _expired.value = wasSignedIn
                        unconfirmed = false
                        _state.value = AccountState.SignedOut
                        runCatching { prefs.saveProfile(null) }
                    }
                }
                .onFailure {
                    if (it is CancellationException) throw it
                    if (_state.value == AccountState.Unknown) {
                        // Either way the site hasn't said yet: ask again once the network is back.
                        unconfirmed = true
                        _state.value = if (saved != null) AccountState.SignedIn(saved) else AccountState.SignedOut
                    }
                }
        }
        refreshJob = job
        return job
    }

    suspend fun login(email: String, password: String): Profile {
        refreshJob?.cancel()
        refreshJob = null
        return api.login(email, password).also { signIn(it) }
    }

    /** After signing in through the site page: take its cookies, exchange for an access_token and confirm who we are. */
    suspend fun adoptBrowserSession(cookieHeader: String): Profile? {
        refreshJob?.cancel()
        refreshJob = null
        api.adoptCookies(cookieHeader)
        runCatching { api.ensureAccessToken(forceRefresh = true) }
        val p = runCatching { api.profile() }.getOrNull()
        if (p != null) signIn(p) else api.logout()
        return p
    }

    /** Signs out of the app and of the in-app site page too, so the next site sign-in can be another account. */
    fun logout() {
        refreshJob?.cancel()
        refreshJob = null
        api.logout()
        gen.incrementAndGet()
        _expired.value = false
        unconfirmed = false
        _state.value = AccountState.SignedOut
        scope.launch {
            runCatching { prefs.saveProfile(null) }
            runCatching { android.webkit.CookieManager.getInstance().apply { removeAllCookies(null); flush() } }
        }
    }
}
