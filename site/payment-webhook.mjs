import { processCoinPaid } from "./coin.mjs";

import { processDonationPaid } from "./donation.mjs";
const MAX_BYTES = 65536;
const response = (body, status) => new Response(body, {status, headers:{'Content-Type':'text/plain; charset=utf-8','Cache-Control':'no-store'}});
async function readLimited(request) {
  if (!request.body) return new Uint8Array();
  const reader = request.body.getReader(); let n = 0; const chunks = [];
  try {
    for (;;) {
      const {done, value} = await reader.read();
      if (done) break;
      n += value.byteLength;
      if (n > MAX_BYTES) { await reader.cancel(); return null; }
      chunks.push(value);
    }
  } finally { reader.releaseLock(); }
  const data = new Uint8Array(n); let pos = 0;
  for (const chunk of chunks) {data.set(chunk,pos); pos += chunk.byteLength;}
  return data;
}
export async function handlePaymentWebhook(request, env, now = Date.now()) {
  if (request.method !== 'POST') return response('Method Not Allowed',405);
  if (typeof env?.CGS_WH_SECRET !== 'string' || !env.CGS_WH_SECRET) return response('Not configured',503);
  const timestamp = request.headers.get('X-CGS-Timestamp') || '';
  const signature = request.headers.get('X-CGS-Signature') || '';
  const eventId = request.headers.get('X-CGS-Event-Id') || '';
  if (!/^[0-9]{10}$/.test(timestamp) || Math.abs(Math.floor(now / 1000) - Number(timestamp)) > 300 || !/^sha256=[a-f0-9]{64}$/i.test(signature)) return response('Unauthorized',401);
  const raw = await readLimited(request);
  if (raw === null) return response('Payload Too Large',413);
  const prefix = new TextEncoder().encode(timestamp + '.');
  const signed = new Uint8Array(prefix.length + raw.length); signed.set(prefix); signed.set(raw,prefix.length);
  const sig = Uint8Array.from(signature.slice(7).match(/.{2}/g), x => parseInt(x,16));
  // Rotation is staged: the active secret remains mandatory, while candidate
  // and temporarily retained previous secrets may authenticate during cutover.
  const secrets = [...new Set([env.CGS_WH_SECRET, env.CGS_WH_SECRET_NEXT, env.CGS_WH_SECRET_PREVIOUS].filter(value => typeof value === 'string' && value.length > 0))];
  let verified = false;
  for (const secret of secrets) {
    const key = await crypto.subtle.importKey('raw', new TextEncoder().encode(secret), {name:'HMAC',hash:'SHA-256'}, false, ['verify']);
    if (await crypto.subtle.verify('HMAC',key,sig,signed)) verified = true;
  }
  if (!verified) return response('Unauthorized',401);
  let event;
  try { event = JSON.parse(new TextDecoder('utf-8',{fatal:true}).decode(raw)); } catch { return response('Invalid JSON',400); }
  if (!event || typeof event !== 'object' || Array.isArray(event) || !eventId || event.id !== eventId) return response('Invalid event',400);
  if (event.event === 'webhook.test') {
    const challenge = event.data?.challenge;
    if (typeof challenge !== 'string' || !challenge) return response('Invalid challenge',400);
    return Response.json({event:'webhook.test',challenge},{headers:{'Cache-Control':'no-store'}});
  }
  if (event.event === 'payment.paid' && event.data?.status === 'PAID') {
    const coin = await processCoinPaid(event, env);
    const processed = coin === null ? await processDonationPaid(event, env) : coin;
    return processed ? response('OK',200) : response('Payment not reconciled',503);
  }
  return response('Unsupported event',400);
}
