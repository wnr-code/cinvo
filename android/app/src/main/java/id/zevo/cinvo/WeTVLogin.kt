package id.zevo.cinvo

import android.os.Handler
import android.os.Looper
import android.webkit.WebView
import android.webkit.CookieManager
import java.util.concurrent.Executors

internal class WeTVLogin {
    companion object {
        private val cookieWriter=Executors.newSingleThreadExecutor()
        fun persistCookies() { cookieWriter.execute { CookieManager.getInstance().flush() } }
        val accountStateScript = """(() => {
            if(window.top!==window || location.origin!=='https://wetv.vip') return 'unknown';
            const profile=document.querySelector('header [dt-eid="profile_button"]');
            const params=profile?.getAttribute('dt-params')||'';
            const match=/(?:^|&)is_login=([01])(?:&|$)/.exec(params);
            return match ? (match[1]==='1' ? 'signed_in' : 'signed_out') : 'unknown';
        })()""".trimIndent()
    }
    fun state(view:WebView,done:(String)->Unit) {
        view.evaluateJavascript(accountStateScript) { value ->
            val state=value?.trim('"')
            done(if(state in setOf("signed_in","signed_out")) state!! else "unknown")
        }
    }
    private val handler=Handler(Looper.getMainLooper())
    private var generation=0
    fun cancel() { generation++;handler.removeCallbacksAndMessages(null) }
    fun awaitState(view:WebView, done:(String)->Unit) {
        cancel()
        val expected=generation
        var tries=0
        val poll=object:Runnable {
            override fun run() {
                if(generation!=expected) return
                state(view) { result ->
                    if(generation==expected) {
                        if(result!="unknown" || ++tries>=24) done(result)
                        else handler.postDelayed(this,500)
                    }
                }
            }
        }
        handler.post(poll)
    }
    fun open(view: WebView, done: (Boolean) -> Unit) {
        cancel()
        val expected=generation
        var tries=0
        val poll=object:Runnable {
            override fun run() {
                if(generation!=expected) return
                view.evaluateJavascript("""(() => { if(location.origin!=='https://wetv.vip') return false; const target=document.querySelector('header[class*=wetv-shell-header] span.login[role=button],header[role=banner] [dt-eid=profile_button][role=button]'); if(!target)return false;target.click();return true; })()""") { value ->
                    if(generation!=expected) return@evaluateJavascript
                    if(value=="true") done(true)
                    else if(++tries<24) handler.postDelayed(this,500)
                    else done(false)
                }
            }
        }
        handler.post(poll)
    }
}
