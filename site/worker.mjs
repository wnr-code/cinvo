import page from "./page.mjs";
export default { async fetch(request) {
  const url = new URL(request.url);
  if (url.pathname !== "/") return new Response("Not Found", { status: 404 });
  if (!["GET", "HEAD"].includes(request.method)) return new Response("Method Not Allowed", {status: 405, headers: {Allow: "GET, HEAD"}});
  return new Response(request.method === "HEAD" ? null : page, {headers: {"Content-Type":"text/html; charset=utf-8", "Cache-Control":"public, max-age=60", "X-Content-Type-Options":"nosniff", "Referrer-Policy":"strict-origin-when-cross-origin"}});
} };
