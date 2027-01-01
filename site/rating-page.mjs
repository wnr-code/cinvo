const labels={easy:'Mudah digunakan',design:'Tampilan menarik',selection:'Banyak pilihan cerita',smooth:'Pemutaran lancar',slow:'Aplikasi lambat',playback:'Video sulit diputar',subtitle:'Subtitle atau terjemahan bermasalah',missing:'Konten yang dicari tidak tersedia'};
const marker='<!-- CINVO_RATING -->';
export function ratingPage(html,summary) {
 if(!summary || !Number.isSafeInteger(summary.count) || summary.count<1 || summary.count>1000000000 || typeof summary.average!=='number' || !Number.isFinite(summary.average) || summary.average<1 || summary.average>5)return html.replace(marker,'');
 const choices=Array.isArray(summary.choices)?summary.choices.filter(x=>labels[x.choice] && Number.isSafeInteger(x.count) && x.count>0 && x.count<=summary.count):[];
 const list=choices.map(x=>`<li>${labels[x.choice]}: ${x.count}</li>`).join('');
 const data={'@context':'https://schema.org','@type':'SoftwareApplication',name:'CINVO',operatingSystem:'Android 7.0+',applicationCategory:'EntertainmentApplication',offers:{'@type':'Offer',price:0,priceCurrency:'IDR'},aggregateRating:{'@type':'AggregateRating',ratingValue:summary.average,bestRating:5,worstRating:1,ratingCount:summary.count}};
 const section=`<section class="section" id="rating"><div class="container"><div class="section-kicker">PENGALAMAN PENGGUNA</div><h2 class="section-title">Rating CINVO</h2><p>${summary.average} dari 5 · ${summary.count} penilaian</p>${list?`<ul>${list}</ul>`:''}<p class="section-description">Penilaian diberikan dan diubah melalui aplikasi CINVO.</p></div></section><script type="application/ld+json">${JSON.stringify(data)}</script>`;
 return html.replace(marker,section);
}
