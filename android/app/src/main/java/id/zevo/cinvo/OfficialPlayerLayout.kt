package id.zevo.cinvo

import org.json.JSONObject

internal object OfficialPlayerLayout {
    val readinessScript = """(() => {
        if(window.__cinvoWeTVQualityBlocked || window.__cinvoWeTVQualityStorageError) return false;
        const video=document.querySelector('video');
        const root=video?.closest('[data-cinvo-player=true]');
        if(!video || !root || !root.contains(video) || !document.documentElement.classList.contains('cinvo-focus')) return false;
        const pending=window.__cinvoEpisodePending;
        if(pending) {
            const fresh=pending.changed || pending.video!==video || (pending.source && video.currentSrc && pending.source!==video.currentSrc) || (pending.time>1 && video.currentTime+1<pending.time);
            if(!fresh) return false;
        }
        if(video.paused && !video.error && !video.ended && video.readyState>=2) { const play=video.play(); if(play && play.catch) play.catch(()=>{}); }
        const rect=root.getBoundingClientRect();
        const visible=getComputedStyle(root).visibility!=='hidden' && getComputedStyle(root).display!=='none';
        const ready=visible && rect.width>=innerWidth*.8 && rect.height>=innerHeight*.8 && video.videoWidth>0 && video.videoHeight>0 && video.readyState>=2 && !video.paused && !video.error && !video.ended;
        if(ready) window.__cinvoEpisodePending=null;
        return ready;
    })()""".trimIndent()
    val beginEpisodeScript = """(() => {
        if(window.__cinvoEpisodePending) return;
        const video=document.querySelector('video');
        if(video) window.__cinvoEpisodePending={video,source:video.currentSrc||'',time:video.currentTime||0,changed:false};
    })()""".trimIndent()
    fun script(provider: String): String? {
        val selector = when(provider) {
            "wetv" -> "#player-wrapper"
            "shortmax" -> "#player-video"
            "reelshort" -> "[class*=\"VideoPlayer_videoPlayer\"]"
            else -> return null
        }
        val promo = when(provider) {
            "wetv" -> ".wetv-m-banner,.sidebar__download,.download__wrapper,.download-tips,.footerForMobile,.wetv-shell-footer--mobile,footer,[data-role=wetv-player-barrage],.txp_barrage"
            "shortmax" -> ".download-bottom"
            "reelshort" -> "[class*=\"Nav_navContainer\"],nav[aria-label=\"Breadcrumb\"],footer[class*=\"Footer_footer\"],div.sticky.bottom-0:has(img[alt=\"reelshort-logo\"]):has(button),[class*=\"DownloadBanner\"],[class*=\"downloadBanner\"],[class*=\"appBanner\"]"
            else -> ""
        }
        val focusedHeader = if(provider=="wetv") "header[class*=wetv-shell-header],header[role=banner]{display:none!important;visibility:hidden!important}" else ""
        val css = "$focusedHeader html.cinvo-focus #player-video{height:var(--cinvo-player-height,100vh)!important;min-height:var(--cinvo-player-height,100vh)!important;max-height:none!important} html,body{background:#000!important} $promo{display:none!important} html.cinvo-focus [data-cinvo-player=true]{position:fixed!important;inset:0!important;width:100vw!important;height:var(--cinvo-player-height,100vh)!important;min-height:var(--cinvo-player-height,100vh)!important;max-height:none!important;margin:0!important;border-radius:0!important;z-index:9999!important;background:#000!important} html.cinvo-focus [data-cinvo-player=true] video{object-fit:contain!important} html.cinvo-focus [data-cinvo-player=true] #player-core,html.cinvo-focus [data-cinvo-player=true] .xgplayer,html.cinvo-focus [data-cinvo-player=true] [class*=VideoPlayer_videoPlayer]{width:100%!important;height:100%!important;min-height:100%!important;max-height:none!important}"
        val root = JSONObject.quote(selector)
        val style = JSONObject.quote(css)
        val parent = if(provider == "reelshort") "true" else "false"
        return """(() => {
            let style=document.getElementById('cinvo-official-layout');
            if(!style){style=document.createElement('style');style.id='cinvo-official-layout';(document.head||document.documentElement).appendChild(style);}
            style.textContent=$style;
            window.__cinvoFocusEnabled=window.__cinvoFocusEnabled!==false;
            window.__cinvoUpdateFocus=()=>{
                const video=document.querySelector('video');
                let root=document.querySelector($root);
                if($parent && root)root=root.parentElement;
                const active=!!(window.__cinvoFocusEnabled && root && video && root.contains(video) && video.videoWidth>0 && video.videoHeight>0 && !video.error && !video.ended);
                if(root)root.setAttribute('data-cinvo-player','true');
                document.documentElement.style.setProperty('--cinvo-player-height',Math.max(1,window.innerHeight)+'px');
                document.documentElement.classList.toggle('cinvo-focus',active);
            };
            window.__cinvoSetFocus=(enabled)=>{window.__cinvoFocusEnabled=enabled;window.__cinvoUpdateFocus();};
            if(!window.__cinvoFocusObserver){
                window.__cinvoFocusObserver=new MutationObserver(()=>window.__cinvoUpdateFocus?.());
                window.__cinvoFocusObserver.observe(document.documentElement,{childList:true,subtree:true});
                ['loadstart','emptied'].forEach(name=>document.addEventListener(name,event=>{if(event.target?.tagName==='VIDEO' && window.__cinvoEpisodePending) window.__cinvoEpisodePending.changed=true;},true));
                document.addEventListener('click',event=>{
                    const link=event.target?.closest?.('a[href]');
                    if(!link || link.origin!==location.origin || link.pathname===location.pathname) return;
                    const path=link.pathname;
                    if(!(/\/(?:episodes|episode)\//i.test(path) || /\/(?:play|fullplay)\/[^/]+\/[^/]+/i.test(path))) return;
                    if(!window.__cinvoEpisodePending) { const video=document.querySelector('video');if(video) window.__cinvoEpisodePending={video,source:video.currentSrc||'',time:video.currentTime||0,changed:false}; }
                },true);
                ['loadedmetadata','playing','error','ended'].forEach(name=>document.addEventListener(name,()=>window.__cinvoUpdateFocus?.(),true));
                window.setInterval(()=>window.__cinvoUpdateFocus?.(),2000);
            }
            window.__cinvoUpdateFocus();
        })();""".trimIndent()
    }
}
