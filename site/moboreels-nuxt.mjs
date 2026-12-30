// Minimal reader for MoboReels' Nuxt 2 payload:
//   window.__NUXT__=(function(a,b,...){...body...})("arg1","arg2",...)
// Only the parameter/argument mapping is resolved by tokenizing; no script is
// evaluated. Unresolvable structures are skipped, never guessed.
const MAX_HTML = 2_000_000;
const ANCHOR = 'window.__NUXT__=(function(';

export function unescapeNuxt(text) {
  return text.replace(/\\u([0-9a-fA-F]{4})/g, (_m, hex) => String.fromCharCode(parseInt(hex, 16)))
    .replace(/\\n/g, '\n').replace(/\\t/g, '\t').replace(/\\r/g, '\r');
}
// A comma-separated list of primitive literals. Returns null on anything else.
function tokenizeArgs(src, expected) {
  const args = []; let i = 0; const n = src.length;
  while (i < n) {
    while (i < n && ' \n\t\r'.includes(src[i])) i++;
    if (i >= n) break;
    const c = src[i];
    if (c === '"') {
      let j = i + 1, buf = '';
      while (j < n) {
        if (src[j] === '\\') {
          const e = src[j+1];
          if (e === 'u') { const hex = src.slice(j+2, j+6); if (!/^[0-9a-fA-F]{4}$/.test(hex)) return null; buf += String.fromCharCode(parseInt(hex, 16)); j += 6; }
          else if (e === 'n') { buf += '\n'; j += 2; }
          else if (e === 't') { buf += '\t'; j += 2; }
          else if (e === 'r') { buf += '\r'; j += 2; }
          else { buf += e; j += 2; }
        } else if (src[j] === '"') { j++; break; }
        else { buf += src[j]; j++; }
      }
      if (j > n || src[j-1] !== '"') return null;
      args.push(buf); i = j;
    } else if (src.startsWith('!0', i) || src.startsWith('true', i)) { args.push(true); i += src[i] === '!' ? 2 : 4; }
    else if (src.startsWith('!1', i) || src.startsWith('false', i)) { args.push(false); i += src[i] === '!' ? 2 : 5; }
    else if (src.startsWith('null', i)) { args.push(null); i += 4; }
    else if (src.startsWith('undefined', i)) { args.push(null); i += 9; }
    else if ((c >= '0' && c <= '9') || c === '-' || c === '+' || c === '.') {
      let j = i;
      while (j < n && ((src[j] >= '0' && src[j] <= '9') || '.eE+-'.includes(src[j]))) j++;
      const v = Number(src.slice(i, j));
      if (!Number.isFinite(v)) return null;
      args.push(v); i = j;
    } else if (src.startsWith('Array(', i)) {
      // Nuxt emits Array(N) for pre-sized arrays; carried as an opaque marker.
      let j = i + 6;
      while (j < n && src[j] >= '0' && src[j] <= '9') j++;
      if (j > i + 6 && src[j] === ')') { args.push({complex:true}); i = j + 1; }
      else return null;
    } else if (c === '[' || c === '{') {
      // A complex argument is carried as an opaque marker; its contents are never read.
      let depth = 0, j = i, instr = false;
      while (j < n) {
        const ch = src[j];
        if (instr) { if (ch === '\\') { j += 2; continue; } if (ch === '"') instr = false; }
        else { if (ch === '"') instr = true; else if (ch === '[' || ch === '{') depth++; else if (ch === ']' || ch === '}') { depth--; if (depth === 0) { j++; break; } } }
        j++;
      }
      if (depth !== 0) return null;
      args.push({complex:true}); i = j;
    } else return null;
    while (i < n && ' \n\t\r'.includes(src[i])) i++;
    if (i < n) { if (src[i] !== ',') return null; i++; }
  }
  return args.length === expected ? args : null;
}
export function parseNuxtPayload(html) {
  if (typeof html !== 'string' || html.length > MAX_HTML) return null;
  const start = html.indexOf(ANCHOR);
  if (start < 0) return null;
  const paramsEnd = html.indexOf('){', start + ANCHOR.length);
  if (paramsEnd < 0) return null;
  const params = html.slice(start + ANCHOR.length, paramsEnd).split(',').map(s => s.trim()).filter(Boolean);
  if (!params.length || params.length > 2000 || params.some(p => !/^[a-zA-Z_$][\w$]*$/.test(p))) return null;
  const scriptEnd = html.indexOf('</script', paramsEnd);
  if (scriptEnd < 0) return null;
  const seg = html.slice(start, scriptEnd).trim();
  if (!seg.endsWith('));')) return null;
  const inner = seg.slice(0, -2);
  // inner ends with the call's closing ')' before the stripped '));' remainder.
  if (!inner.endsWith(')')) return null;
  const argSource = inner.slice(0, -1);
  // The real call site is a '}(' whose argument list tokenizes exactly; a '}('
  // inside a string argument does not, so it is skipped.
  let pos = argSource.length, args = null, callAt = -1;
  while ((pos = argSource.lastIndexOf('}(', pos - 1)) >= 0 && callAt < 0 && args === null) {
    const candidate = tokenizeArgs(argSource.slice(pos + 2), params.length);
    if (candidate) { args = candidate; callAt = pos; }
    if (pos === 0) break;
  }
  if (!args) return null;
  const values = {};
  params.forEach((name, idx) => { values[name] = args[idx]; });
  const bodyStart = (paramsEnd - start) + 1;
  return { values, body: inner.slice(bodyStart, callAt + 1) };
}
const TOKEN = /^[a-zA-Z_$][\w$]*$|^"[^"]*"$|^!0$|^!1$|^true$|^false$|^-?\d+\.?\d*$/;
// Resolve one body-side value token: a literal, or a parameter reference.
export function payloadValue(values, token) {
  const t = (token ?? '').trim();
  if (!TOKEN.test(t)) return undefined;
  if (t.startsWith('"')) return unescapeNuxt(t.slice(1, -1));
  if (t === 'true' || t === '!0') return true;
  if (t === 'false' || t === '!1') return false;
  if (TOKEN.test(t) && /^[a-zA-Z_$]/.test(t)) return Object.hasOwn(values, t) ? values[t] : undefined;
  const v = Number(t);
  return Number.isFinite(v) ? v : t;
}
export function bodyToken(pattern, text) {
  const m = pattern.exec(text);
  return m ? m[1] : undefined;
}
