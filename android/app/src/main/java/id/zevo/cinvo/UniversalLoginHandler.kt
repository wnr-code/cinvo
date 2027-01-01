package id.zevo.cinvo

import android.webkit.WebView

/** Coordinates supported provider login flows; does not own provider credentials. */
internal class UniversalLoginHandler(private val wetv: WeTVLogin = WeTVLogin()) {
    private val flow = LoginFlow()

    fun state(view: WebView, done: (String) -> Unit) = wetv.state(view, done)
    fun awaitState(view: WebView, done: (String) -> Unit) = wetv.awaitState(view, done)

    fun begin(provider: String): Boolean {
        if (provider != "wetv") return false
        if (flow.isActive()) { wetv.cancel(); flow.cancel() }
        return flow.begin(provider)
    }
    fun open(view: WebView, done: (Boolean) -> Unit) {
        if (!flow.canOpen()) { done(false); return }
        wetv.open(view) { opened ->
            if (opened) flow.opened() else flow.failed()
            done(opened)
        }
    }
    /** True only for an active user-initiated login that the provider reports as signed in. */
    fun observe(provider: String, status: String): Boolean = flow.observe(provider, status)
    fun fail() = flow.failed()
    fun navigationBlocked(provider: String): Boolean {
        if (provider != "wetv" || !flow.isActive()) return false
        flow.failed()
        return true
    }
    fun cancel() { wetv.cancel(); flow.cancel() }
    fun persistCookies() = WeTVLogin.persistCookies()

    // No cross-provider cookie deletion or unsupported OAuth handoff is performed.
    fun logout(provider: String): LoginOperationResult = LoginOperationResult.Unsupported
    fun callback(provider: String): LoginOperationResult = LoginOperationResult.Unsupported
}

internal enum class LoginOperationResult { Unsupported }

/** Provider-scoped, secret-free state. A click on a login button is not a successful login. */
internal class LoginFlow {
    internal enum class Phase { IDLE, PREPARING, AWAITING_USER, COMPLETED, FAILED, CANCELLED }
    var phase: Phase = Phase.IDLE
        private set
    private var provider: String? = null

    fun begin(provider: String): Boolean {
        if (provider != "wetv" || phase == Phase.PREPARING || phase == Phase.AWAITING_USER) return false
        this.provider = provider
        phase = Phase.PREPARING
        return true
    }
    fun isActive(): Boolean = phase == Phase.PREPARING || phase == Phase.AWAITING_USER
    fun canOpen(): Boolean = phase == Phase.PREPARING && provider == "wetv"
    fun opened() { if (canOpen()) phase = Phase.AWAITING_USER }
    fun observe(provider: String, status: String): Boolean {
        if (this.provider != provider || phase != Phase.AWAITING_USER || status != "signed_in") return false
        phase = Phase.COMPLETED
        return true
    }
    fun failed() { if (phase == Phase.PREPARING || phase == Phase.AWAITING_USER) phase = Phase.FAILED }
    fun cancel() { if (phase == Phase.PREPARING || phase == Phase.AWAITING_USER) phase = Phase.CANCELLED }
}
