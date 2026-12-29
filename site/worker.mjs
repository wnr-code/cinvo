import page from "./page.mjs";
const items = [
  {id:1,title:"After the Rain",country:"Korea",genre:"Romansa",description:"Dua orang asing bertemu ketika kota mulai tenang. Ini hanya contoh katalog fiktif."},
  {id:2,title:"Moonlit Promise",country:"China",genre:"Fantasi",description:"Sebuah janji lama menemukan jalannya kembali. Ini hanya contoh katalog fiktif."},
  {id:3,title:"Tokyo in Spring",country:"Jepang",genre:"Romansa",description:"Cerita kesempatan kedua di kota yang tak pernah diam. Ini hanya contoh katalog fiktif."},
  {id:4,title:"The Last Letter",country:"Thailand",genre:"Misteri",description:"Satu surat mengubah segalanya. Ini hanya contoh katalog fiktif."},
  {id:5,title:"Beyond Tomorrow",country:"Korea",genre:"Drama",description:"Perjalanan kecil menuju hari yang baru. Ini hanya contoh katalog fiktif."}
];
export default { async fetch(request) {
  const url = new URL(request.url);
  if (!["GET", "HEAD"].includes(request.method)) return new Response("Method Not Allowed", {status:405,headers:{Allow:"GET, HEAD"}});
  const headers={"X-Content-Type-Options":"nosniff", "Referrer-Policy":"strict-origin-when-cross-origin"};
  if (url.pathname === "/api/v1/catalog") return new Response(request.method === "HEAD" ? null : JSON.stringify({demo:true, items}), {headers:{...headers,"Content-Type":"application/json; charset=utf-8","Cache-Control":"public, max-age=300"}});
  if (url.pathname !== "/") return new Response("Not Found", {status:404,headers});
  return new Response(request.method === "HEAD" ? null : page, {headers:{...headers,"Content-Type":"text/html; charset=utf-8","Cache-Control":"public, max-age=60"}});
} };
