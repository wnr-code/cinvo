package id.zevo.cinvo

internal object WeTVQuality {
    fun preference(value: String): String = if(value in setOf("144","270","480","720")) value else "480"

    private fun definition(value: String): String = when(preference(value)) { "144" -> "ld"; "270" -> "sd"; "720" -> "shd"; else -> "hd" }

    fun documentScript(value: String): String {
        val definition=definition(value)
        return """(() => {
            if(window.top!==window || location.origin!=='https://wetv.vip') return;
            try { localStorage.setItem('txp-history-definition','$definition'); } catch (_) { window.__cinvoWeTVQualityStorageError=true; }
            window.__cinvoWeTVQualityBlocked=false;
            const inspect=event=>{
                const video=event.target;
                if(!video || video.tagName!=='VIDEO') return;
                const width=video.videoWidth||0,height=video.videoHeight||0;
                if(width>0 && height>0) window.__cinvoWeTVQualityBlocked=Math.min(width,height)>720;
                if((window.__cinvoWeTVQualityBlocked || window.__cinvoWeTVQualityStorageError) && !video.paused) video.pause();
            };
            ['loadedmetadata','resize','playing'].forEach(name=>document.addEventListener(name,inspect,true));
        })();""".trimIndent()
    }

    fun applyPreferenceScript(value: String): String {
        val definition=definition(value)
        return """(() => { try { localStorage.setItem('txp-history-definition','$definition');return true; } catch (_) { return false; } })()"""
    }
}
