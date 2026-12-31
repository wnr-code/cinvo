package id.zevo.cinvo

import android.os.Handler
import android.os.Looper
import android.webkit.WebView

internal class WeTVLogin {
    private val handler=Handler(Looper.getMainLooper())
    private var generation=0
    fun cancel() { generation++;handler.removeCallbacksAndMessages(null) }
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
