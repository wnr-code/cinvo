package id.zevo.cinvo

internal object WeTVComments {
    val documentScript = """(() => {
        if(window.top!==window || location.origin!=='https://wetv.vip') return;
        try { localStorage.setItem('tvp-user-barrageswitch','2'); } catch (_) {}
    })();""".trimIndent()
}
