import http from 'node:http'
import https from 'node:https'
import { mkdir, readFile, writeFile } from 'node:fs/promises'
import { homedir, tmpdir } from 'node:os'
import { dirname, join } from 'node:path'
import { LlmAdapter } from '@deepseek-ai/dsh-llm'

export const name = 'dsh-magpie-bridge'
export const inject = ['llm']

const PROVIDER_ID = 'magpie'
const DEFAULT_BASE_URL = 'http://127.0.0.1:3425/v1'
const DSH_UA = 'deepseek-harness/0.3.0 (+https://github.com/deepseek-ai/deepseek-harness)'
const DEFAULT_CW = 262144
const DEFAULT_MAX_OUT = 32768
const COMPACT_HEADROOM = 65536
const MAX_IMG_BYTES = 4 * 1024 * 1024

const EFFORTS = ['none', 'minimal', 'low', 'medium', 'high', 'xhigh', 'max', 'ultra']
const STRENGTHS = EFFORTS.slice(1)
const EFFORT_CHOICES = Object.fromEntries([
  ['none', 'None', '关闭思考，直接回答'],
  ['minimal', 'Minimal', '最少思考，最快'],
  ['low', 'Low', '轻量思考，适合简单问答'],
  ['medium', 'Medium', '均衡质量与速度'],
  ['high', 'High', '深度思考，适合复杂编码'],
  ['xhigh', 'Extra high', '超高思考强度'],
  ['max', 'Max', '最强思考'],
  ['ultra', 'Ultra', '极限思考（网关直通）'],
].map(([id, label, description]) => [id, { id, name: label, description }]))

const STOCK_PROVIDERS = new Set(['', 'deepseek', 'deepseek-account', 'llm-deepseek'])
const STOCK_MODELS = new Set(['', 'deepseek-flash', 'deepseek-v4-flash', 'deepseek-v4-pro', 'deepseek-chat', 'deepseek-reasoner'])
const STALE_SOCK = new Set(['ECONNRESET', 'EPIPE', 'ERR_SOCKET_CLOSED', 'ECONNABORTED'])
const SKIP_TEXT_TYPES = new Set(['reasoning', 'thinking', 'tool-call', 'tool_use', 'function_call'])
const EMPTY = []
const ABORT_EVENT = { type: 'finish', reason: { kind: 'aborted', failure: { code: 'ABORTED', message: 'Request aborted' } } }

const AGENT_OPTS = { keepAlive: true, keepAliveMsecs: 15_000, maxSockets: 8, maxFreeSockets: 4 }
const httpAgent = new http.Agent(AGENT_OPTS)
const httpsAgent = new https.Agent(AGENT_OPTS)

const obj = v => (v !== null && typeof v === 'object' && !Array.isArray(v) ? v : undefined)
const str = v => (typeof v === 'string' ? v : undefined)
const posInt = v => (typeof v === 'number' && Number.isFinite(v) && v > 0 ? Math.floor(v) : undefined)
const stripPrefix = m => { const s = String(m || ''); return s.startsWith(`${PROVIDER_ID}/`) ? s.slice(PROVIDER_ID.length + 1) : s }
const joinText = blocks => blocks.map(b => (typeof b === 'string' ? b : str(b?.text) || '')).filter(Boolean).join('\n')
const failEvent = (msg, status, retryAfterMs) => ({ type: 'finish', reason: { kind: 'error', failure: classifyFailure(msg, status, retryAfterMs) } })
const abortErr = signal => signal?.reason ?? Object.assign(new Error('Request aborted'), { name: 'AbortError' })

function defaultBudget(cw, out) {
  const limit = out ?? DEFAULT_MAX_OUT
  return cw ? Math.min(limit, Math.max(1, cw >> 2, (cw >> 1) - COMPACT_HEADROOM)) : limit
}

function displayNameFor(raw) {
  const id = str(raw?.id)?.trim() || ''
  const label = (str(raw?.display_name) || str(raw?.name) || '').trim()
  if (!label) return id
  const ml = (str(raw?.magpie_label) || '').trim()
  const dot = ml.lastIndexOf('\u00B7')
  const parsed = dot >= 0 ? ml.slice(dot + 1).trim() : ''
  const slash = id.indexOf('/')
  const prefix = slash > 0 ? id.slice(0, slash).trim() : ''
  const idGroup = prefix ? prefix[0].toUpperCase() + prefix.slice(1) : ''
  const group = id.startsWith('auto/') || id.startsWith('group/') ? idGroup : (parsed || idGroup)
  return !group || label.toLowerCase().startsWith(`${group.toLowerCase()}/`) ? label : `${group}/${label}`
}

function decodeModel(raw) {
  if (!obj(raw)) return null
  const id = str(raw.id)?.trim()
  if (!id) return null
  const cw = posInt(raw.context_window) ?? posInt(raw.context_length) ?? posInt(raw.max_input_tokens)
  const out = posInt(raw.max_output_tokens) ?? posInt(raw.max_tokens)
  const image = Array.isArray(raw.modalities?.input) && raw.modalities.input.some(x => String(x).toLowerCase() === 'image')
  const eps = Array.isArray(raw.native_endpoints) ? raw.native_endpoints : []
  const useResponses = !eps.some(e => typeof e === 'string' && e.includes('/chat/completions'))
    && eps.some(e => typeof e === 'string' && e.includes('/responses'))

  const rawLv = Array.isArray(raw.supported_reasoning_levels) && raw.supported_reasoning_levels.length
    ? raw.supported_reasoning_levels
    : (Array.isArray(raw.reasoning_levels) ? raw.reasoning_levels : null)
  let efforts
  if (rawLv) {
    const seen = new Set()
    for (const v of rawLv) {
      const lv = str(v && typeof v === 'object' ? (v.effort ?? v.id ?? v.level) : v)?.trim().toLowerCase()
      if (lv && EFFORT_CHOICES[lv]) seen.add(lv)
    }
    if (seen.size) efforts = EFFORTS.filter(e => seen.has(e))
  }
  const reasoning = raw.reasoning === true || Boolean(efforts?.length)
  const reasoningBlock = reasoning && efforts?.length
    ? {
        efforts: efforts.map(e => EFFORT_CHOICES[e]),
        defaultEffort: efforts.includes('medium') ? 'medium' : (efforts.includes('high') ? 'high' : efforts[efforts.length >> 1]),
      }
    : undefined

  const displayName = displayNameFor(raw)
  const info = {
    provider: PROVIDER_ID,
    id,
    name: displayName,
    inputModalities: image ? ['text', 'image'] : ['text'],
    context: { contextWindow: cw ?? DEFAULT_CW },
    defaultMaxTokens: defaultBudget(cw ?? DEFAULT_CW, out),
    ...(reasoningBlock ? { reasoning: reasoningBlock } : {}),
  }
  const fp = `${id}|${displayName}|${image ? 1 : 0}|${cw || 0}|${out || 0}|${efforts ? efforts.join(',') : ''}`
  return { id, displayName, image, useResponses, reasoning, efforts, reasoningBlock, info, fp }
}

function planEffort(requested, entry) {
  if (!entry?.reasoning || typeof requested !== 'string') return undefined
  const lv = requested.trim().toLowerCase()
  if (!lv) return undefined
  const norm = lv === 'off' ? 'none' : lv
  const ladder = entry.efforts
  if (!ladder?.length) return norm === 'none' ? undefined : (STRENGTHS.includes(norm) ? norm : undefined)
  if (norm === 'none') return ladder.includes('none') ? 'none' : undefined
  const idx = STRENGTHS.indexOf(norm)
  if (idx < 0) return undefined
  if (ladder.includes(norm)) return norm
  for (let i = idx + 1; i < STRENGTHS.length; i++) if (ladder.includes(STRENGTHS[i])) return STRENGTHS[i]
  for (let i = idx - 1; i >= 0; i--) if (ladder.includes(STRENGTHS[i])) return STRENGTHS[i]
  return undefined
}

function errText(err) {
  if (!err) return 'unknown error'
  const msg = err instanceof Error ? err.message : String(err)
  const code = err.code || err.cause?.code
  const cause = err.cause instanceof Error ? err.cause.message : (str(err.cause) || '')
  return [msg, code && !msg.includes(String(code)) && `(${code})`, cause && cause !== msg && `cause: ${cause}`]
    .filter(Boolean).join(' ')
}

function classifyFailure(message, status, retryAfterMs) {
  let code = 'MAGPIE_GENERATION_FAILED'
  if (status === 401 || status === 403) code = 'AUTH'
  else if (status === 429) code = 'RATE_LIMIT'
  else if (status === 408 || status === 504) code = 'TIMEOUT'
  else if (status >= 500) code = 'SERVER'
  else if (status !== undefined) code = `HTTP_${status}`
  else if (/context.{0,20}(length|window|limit)|maximum context/i.test(message)) code = 'CONTEXT_WINDOW_EXCEEDED'
  else if (/timed?\s*out|timeout|ETIMEDOUT/i.test(message)) code = 'TIMEOUT'
  else if (/ECONNREFUSED|ECONNRESET|EPIPE|EHOSTUNREACH|ENETUNREACH|socket|fetch|network|premature|terminated|truncated/i.test(message)) code = 'TRANSPORT'
  return { code, message, ...(status !== undefined ? { status } : {}), ...(retryAfterMs !== undefined ? { providerRetryAfterMs: retryAfterMs } : {}) }
}

function parseRetryAfter(headers) {
  const raw = headers?.['retry-after']
  if (!raw) return undefined
  const t = String(Array.isArray(raw) ? raw[0] : raw).trim()
  const sec = Number(t)
  if (Number.isFinite(sec) && sec > 0) return sec * 1000
  const ms = Date.parse(t) - Date.now()
  return Number.isFinite(ms) && ms > 0 ? ms : undefined
}

function openOnce({ parsed, method, headers, bodyBuf, signal, connectMs, responseMs, fresh }) {
  return new Promise((resolve, reject) => {
    if (signal?.aborted) return reject(abortErr(signal))
    const isHttps = parsed.protocol === 'https:'
    const rawHost = parsed.hostname
    const hostname = rawHost === 'localhost' ? '127.0.0.1' : (rawHost.startsWith('[') && rawHost.endsWith(']') ? rawHost.slice(1, -1) : rawHost)
    const port = parsed.port ? Number(parsed.port) : (isHttps ? 443 : 80)
    const reqHeaders = bodyBuf ? { ...headers, 'Content-Length': String(bodyBuf.byteLength) } : headers

    let done = false, cTimer = null, rTimer = null
    const clear = () => {
      if (cTimer) { clearTimeout(cTimer); cTimer = null }
      if (rTimer) { clearTimeout(rTimer); rTimer = null }
      signal?.removeEventListener?.('abort', onAbort)
    }
    const fail = err => {
      if (done) return
      done = true
      clear()
      try { req.destroy() } catch {}
      reject(err)
    }
    const onAbort = () => fail(abortErr(signal))
    signal?.addEventListener?.('abort', onAbort, { once: true })

    const req = (isHttps ? https : http).request(
      {
        protocol: parsed.protocol,
        hostname,
        port,
        path: parsed.pathname + parsed.search,
        method,
        headers: reqHeaders,
        agent: fresh ? false : (isHttps ? httpsAgent : httpAgent),
        ...(hostname === '127.0.0.1' ? { family: 4 } : {}),
      },
      res => {
        if (done) return
        done = true
        clear()
        resolve({ req, res })
      },
    )

    if (connectMs > 0) {
      cTimer = setTimeout(() => fail(Object.assign(new Error(`Connect timeout (${connectMs}ms) to ${hostname}:${port}`), { code: 'ETIMEDOUT' })), connectMs)
      cTimer.unref?.()
    }
    if (responseMs > 0) {
      rTimer = setTimeout(() => fail(Object.assign(new Error(`First-event timeout (${Math.round(responseMs / 1000)}s) waiting for Magpie gateway`), { code: 'ETIMEDOUT' })), responseMs)
      rTimer.unref?.()
    }

    req.on('socket', sock => {
      if (!sock._magpieTuned) {
        sock._magpieTuned = true
        try { sock.setNoDelay(true); sock.setKeepAlive(true, 15_000) } catch {}
      }
      if (!sock.connecting) { if (cTimer) { clearTimeout(cTimer); cTimer = null } }
      else sock.once('connect', () => { if (cTimer) { clearTimeout(cTimer); cTimer = null } })
    })
    req.on('error', err => { err._reused = Boolean(req.reusedSocket); fail(err) })
    req.end(bodyBuf)
  })
}

async function openDirectHttp({ parsed, url, method, headers, body, signal, connectMs = 25_000, responseMs = 300_000 }) {
  const target = parsed ?? new URL(url)
  const bodyBuf = body !== undefined ? Buffer.from(body, 'utf8') : undefined
  try {
    return await openOnce({ parsed: target, method, headers, bodyBuf, signal, connectMs, responseMs, fresh: false })
  } catch (err) {
    const stale = Boolean(err?._reused) || (method === 'GET' && (STALE_SOCK.has(err?.code) || /socket hang up/i.test(err?.message || '')))
    if (!signal?.aborted && stale) {
      return await openOnce({ parsed: target, method, headers, bodyBuf, signal, connectMs, responseMs, fresh: true })
    }
    throw err
  }
}

async function readText(res, maxBytes = 4 * 1024 * 1024) {
  const chunks = []
  let total = 0
  for await (const c of res) {
    const b = Buffer.isBuffer(c) ? c : Buffer.from(c)
    total += b.byteLength
    if (total <= maxBytes) chunks.push(b)
  }
  return chunks.length === 1 ? chunks[0].toString('utf8') : Buffer.concat(chunks).toString('utf8')
}

function nextSseBoundary(buf, from, hasCR) {
  if (!hasCR) {
    const nn = buf.indexOf('\n\n', from)
    return nn < 0 ? null : { at: nn, len: 2 }
  }
  for (let i = from; i < buf.length; i++) {
    const c = buf.charCodeAt(i)
    if (c === 10) {
      if (buf.charCodeAt(i + 1) === 10) return { at: i, len: 2 }
      if (buf.charCodeAt(i + 1) === 13 && buf.charCodeAt(i + 2) === 10) return { at: i, len: 3 }
    } else if (c === 13) {
      if (buf.charCodeAt(i + 1) === 10 && buf.charCodeAt(i + 2) === 13 && buf.charCodeAt(i + 3) === 10) return { at: i, len: 4 }
      if (buf.charCodeAt(i + 1) === 13) return { at: i, len: 2 }
      if (i === buf.length - 1) return null
    }
  }
  return null
}

function parseSseFrame(frame) {
  let event = '', data = '', ls = 0
  while (ls <= frame.length) {
    let le = frame.indexOf('\n', ls)
    if (le < 0) le = frame.length
    let line = frame.slice(ls, le)
    if (line.endsWith('\r')) line = line.slice(0, -1)
    ls = le + 1
    if (line.startsWith('data:')) {
      const v = line.charCodeAt(5) === 32 ? line.slice(6) : line.slice(5)
      data = data ? `${data}\n${v}` : v
    } else if (line.startsWith('event:')) {
      event = line.slice(6).trim()
    }
  }
  const trimmed = data.trim()
  return trimmed ? { event, data: trimmed } : null
}

async function* readSse(res, idleMs, signal) {
  const dec = new TextDecoder('utf-8')
  const sock = res.socket
  let buf = '', first = true, idleErr = null
  const onAbort = () => { try { res.destroy() } catch {} }
  const onIdle = () => {
    idleErr = Object.assign(new Error(`Magpie stream idle timeout (${Math.round(idleMs / 1000)}s)`), { code: 'ETIMEDOUT' })
    try { res.destroy(idleErr) } catch {}
  }
  signal?.addEventListener?.('abort', onAbort, { once: true })
  if (idleMs > 0 && sock) {
    sock.on('timeout', onIdle)
    sock.setTimeout(idleMs)
  }

  try {
    for await (const chunk of res) {
      if (signal?.aborted) throw abortErr(signal)
      if (!chunk?.length) continue
      buf += dec.decode(chunk, { stream: true })
      if (first) {
        first = false
        if (buf.charCodeAt(0) === 0xfeff) buf = buf.slice(1)
      }
      let pos = 0, end
      const hasCR = buf.includes('\r')
      while ((end = nextSseBoundary(buf, pos, hasCR)) !== null) {
        const parsed = parseSseFrame(buf.slice(pos, end.at))
        pos = end.at + end.len
        if (parsed) yield parsed
      }
      if (pos > 0) buf = buf.slice(pos)
    }
    if (idleErr) throw idleErr
    const tail = buf + dec.decode()
    if (tail.trim()) {
      const parsed = parseSseFrame(tail)
      if (parsed) yield parsed
    }
  } catch (err) {
    throw idleErr || err
  } finally {
    if (idleMs > 0 && sock) {
      sock.removeListener('timeout', onIdle)
      if (res.socket === sock) try { sock.setTimeout(0) } catch {}
    }
    signal?.removeEventListener?.('abort', onAbort)
  }
}

const imgPlaceholder = b => `[Image ${b?.attachment?.name || b?.attachment?.attachmentId || 'image'} offloaded]`
const imgTarget = img => ({
  width: Math.min(2048, posInt(img?.width) ?? 2048),
  height: Math.min(2048, posInt(img?.height) ?? 2048),
  maxBytes: MAX_IMG_BYTES,
  maxImageBytes: MAX_IMG_BYTES,
  imageTargetBytes: 1536 * 1024,
})

async function resolveImageUrl(b, attachments, signal) {
  if (!b || b.offloaded) return null
  if (typeof b.data === 'string' && b.data) return `data:${str(b.mediaType) || str(b.mimeType) || 'image/png'};base64,${b.data}`
  const ref = b.attachment
  if (!ref || !attachments) return null
  try {
    const got = typeof attachments.readImageRequest === 'function'
      ? await attachments.readImageRequest(ref, imgTarget(ref), signal)
      : (typeof attachments.readImage === 'function' ? await attachments.readImage(ref, signal) : null)
    if (got?.data) return `data:${got.mediaType || got.ref?.mediaType || ref.mediaType || 'image/png'};base64,${Buffer.from(got.data).toString('base64')}`
  } catch {}
  return null
}

async function resolveParts(blocks, supportsImage, attachments, signal, isResp) {
  const txtType = isResp ? 'input_text' : 'text'
  const out = []
  const pending = []
  for (const item of blocks) {
    if (typeof item === 'string') { if (item) out.push({ type: txtType, text: item }); continue }
    const b = obj(item)
    if (!b) continue
    const t = str(b.type) || ''
    if (t === 'text' && typeof b.text === 'string') out.push({ type: txtType, text: b.text })
    else if (t === 'image') {
      if (b.offloaded || !supportsImage) out.push({ type: txtType, text: imgPlaceholder(b) })
      else {
        const slot = out.length
        out.push(null)
        pending.push(resolveImageUrl(b, attachments, signal).then(url => {
          out[slot] = url
            ? (isResp ? { type: 'input_image', image_url: url } : { type: 'image_url', image_url: { url } })
            : { type: txtType, text: imgPlaceholder(b) }
        }))
      }
    } else if (!SKIP_TEXT_TYPES.has(t) && typeof b.text === 'string') {
      out.push({ type: txtType, text: b.text })
    }
  }
  if (pending.length) await Promise.all(pending)
  return out
}

async function buildBody(modelId, options, entry, attachments, useResp) {
  const opts = obj(options) ?? {}
  const supportsImage = entry?.image === true
  const out = []
  const instructions = []
  if (str(opts.system)) (useResp ? instructions.push(opts.system) : out.push({ role: 'system', content: opts.system }))

  for (const raw of Array.isArray(opts.messages) ? opts.messages : []) {
    const m = obj(raw)
    if (!m) continue
    const role = str(m.role) || 'user'
    const blocks = Array.isArray(m.content) ? m.content : (typeof m.content === 'string' && m.content !== '' ? [{ type: 'text', text: m.content }] : [])

    if (role === 'system' || role === 'developer') {
      const txt = joinText(blocks)
      if (txt) (useResp ? instructions.push(txt) : out.push({ role: 'system', content: txt }))
      continue
    }
    if (role === 'assistant') {
      const texts = [], calls = []
      for (const item of blocks) {
        if (typeof item === 'string') { if (item) texts.push(item); continue }
        const b = obj(item)
        if (!b) continue
        const t = str(b.type) || ''
        if (t === 'text' && typeof b.text === 'string') texts.push(b.text)
        else if (t === 'tool-call' || t === 'tool_use' || t === 'function_call') {
          const a = b.arguments ?? b.input ?? ''
          calls.push({ id: str(b.id) || `call_${calls.length}`, name: str(b.name) || '', args: typeof a === 'string' ? a : JSON.stringify(a) })
        } else if (t !== 'reasoning' && t !== 'thinking' && typeof b.text === 'string') texts.push(b.text)
      }
      if (useResp) {
        const textParts = texts.filter(Boolean).map(text => ({ type: 'output_text', text }))
        if (textParts.length) out.push({ role: 'assistant', content: textParts })
        for (const c of calls) out.push({ type: 'function_call', call_id: c.id, name: c.name, arguments: c.args })
      } else {
        const joined = texts.join('\n')
        out.push({
          role: 'assistant',
          content: joined === '' ? null : joined,
          ...(calls.length ? { tool_calls: calls.map(c => ({ id: c.id, type: 'function', function: { name: c.name, arguments: c.args } })) } : {}),
        })
      }
      continue
    }
    if (role === 'tool' && useResp) {
      out.push({ type: 'function_call_output', call_id: str(m.toolCallId) || '', output: joinText(blocks) })
      continue
    }
    const parts = await resolveParts(blocks, supportsImage, attachments, opts.signal, useResp)
    if (useResp) {
      out.push({ role: 'user', content: parts })
    } else {
      const content = parts.some(p => p.type === 'image_url') ? parts : parts.map(p => p.text).join('\n')
      out.push(role === 'tool' ? { role: 'tool', tool_call_id: str(m.toolCallId) || '', content } : { role: 'user', content })
    }
  }

  const tools = []
  if (Array.isArray(opts.tools)) {
    for (const raw of opts.tools) {
      const t = obj(raw)
      if (!t || !str(t.name)) continue
      const def = { name: t.name, description: str(t.description) || '', parameters: obj(t.parameters) ?? { type: 'object', properties: {} } }
      tools.push(useResp ? { type: 'function', ...def } : { type: 'function', function: def })
    }
  }
  const effort = planEffort(opts.reasoningEffort ?? obj(opts.reasoning)?.effort, entry)
  const maxOut = posInt(opts.maxTokens)

  if (useResp) {
    const body = { model: modelId, input: out, stream: true, store: false }
    if (instructions.length) body.instructions = instructions.join('\n\n')
    if (tools.length) body.tools = tools
    if (typeof opts.temperature === 'number' && Number.isFinite(opts.temperature)) body.temperature = opts.temperature
    if (maxOut) body.max_output_tokens = maxOut
    if (effort) body.reasoning = { effort, summary: 'auto' }
    return body
  }
  const body = { model: modelId, messages: out, stream: true, stream_options: { include_usage: true } }
  if (tools.length) { body.tools = tools; body.tool_choice = 'auto' }
  if (typeof opts.temperature === 'number' && Number.isFinite(opts.temperature)) body.temperature = opts.temperature
  if (typeof opts.topP === 'number' && Number.isFinite(opts.topP)) body.top_p = opts.topP
  if (maxOut) body.max_completion_tokens = maxOut
  const stops = Array.isArray(opts.stop) ? opts.stop.filter(s => typeof s === 'string' && s) : []
  if (stops.length) body.stop = stops
  if (effort) body.reasoning_effort = effort
  return body
}

function extractUsage(u, isResp) {
  if (!obj(u)) return undefined
  const inp = isResp ? (posInt(u.input_tokens) ?? 0) : (posInt(u.prompt_tokens) ?? posInt(u.input_tokens))
  const out = isResp ? (posInt(u.output_tokens) ?? 0) : (posInt(u.completion_tokens) ?? posInt(u.output_tokens))
  if (!isResp && inp === undefined && out === undefined) return undefined
  const cached = posInt((isResp ? u.input_tokens_details : u.prompt_tokens_details)?.cached_tokens)
  const reason = posInt((isResp ? u.output_tokens_details : u.completion_tokens_details)?.reasoning_tokens)
  return {
    inputTokens: inp === undefined ? 0 : (cached === undefined ? inp : Math.max(0, inp - cached)),
    outputTokens: out ?? 0,
    ...(cached !== undefined ? { cacheReadTokens: cached } : {}),
    ...(reason !== undefined ? { reasoningTokens: reason } : {}),
  }
}

class BlockWriter {
  nextIndex = 0
  open = new Map()
  pending = []
  usage = undefined
  finish = undefined

  drain() {
    if (!this.pending.length) return EMPTY
    const out = this.pending
    this.pending = []
    return out
  }

  begin(key, kind) {
    const cur = this.open.get(key)
    if (cur) { if (cur.kind === kind) return cur; this.close(key) }
    const index = this.nextIndex++
    const b = kind === 'tool-call' ? { kind, index, id: '', name: '', args: '', sent: false, named: false } : { kind, index, text: '' }
    this.open.set(key, b)
    this.pending.push({ type: 'block-start', index, blockType: kind })
    return b
  }

  text(d) { if (!d) return; const b = this.begin('text', 'text'); b.text += d; this.pending.push({ type: 'text-delta', index: b.index, text: d }) }
  reasoning(d) { if (!d) return; const b = this.begin('reasoning', 'reasoning'); b.text += d; this.pending.push({ type: 'reasoning-delta', index: b.index, text: d }) }

  tool(key, d) {
    const b = this.begin(key, 'tool-call')
    const args = d.argumentsDelta ?? ''
    if (d.id) b.id = d.id
    if (d.name) b.name = d.name
    b.args += args
    const emitName = Boolean(b.name) && !b.named
    if (!b.sent || emitName) {
      b.id ||= `call_${b.index}`
      b.sent = true
      if (emitName) b.named = true
      this.pending.push({ type: 'tool-call-delta', index: b.index, id: b.id, ...(emitName ? { name: b.name } : {}), argumentsDelta: args })
    } else if (args) {
      this.pending.push({ type: 'tool-call-delta', index: b.index, id: b.id, argumentsDelta: args })
    }
  }

  close(key) {
    const b = this.open.get(key)
    if (!b) return
    this.open.delete(key)
    this.pending.push({
      type: 'block-end',
      index: b.index,
      block: b.kind === 'tool-call' ? { type: 'tool-call', id: b.id || `call_${b.index}`, name: b.name, arguments: b.args } : { type: b.kind, text: b.text },
    })
  }

  finalize() {
    for (const k of [...this.open.keys()]) this.close(k)
    if (this.usage) this.pending.push({ type: 'usage', usage: this.usage })
    this.pending.push({ type: 'finish', reason: this.finish ?? { kind: 'stop' } })
    return this.drain()
  }
}

const syncPath = () => join(process.env.DSH_HOME || join(homedir() || tmpdir(), '.dsh'), 'storages', 'dsh-magpie-bridge', 'default-sync.json')
const tryUrl = u => { try { return new URL(u) } catch { return null } }

class MagpieBridgeAdapter extends LlmAdapter {
  constructor(ctx, cfg) {
    super()
    this.ctx = ctx
    this.cfg = cfg
    this.base = String(cfg.baseUrl || DEFAULT_BASE_URL).replace(/\/+$/, '')
    this.urls = { models: tryUrl(`${this.base}/models`), chat: tryUrl(`${this.base}/chat/completions`), resp: tryUrl(`${this.base}/responses`) }
    this.jsonHeaders = {
      Accept: 'application/json',
      'Content-Type': 'application/json',
      'User-Agent': DSH_UA,
      'X-Magpie-Client': 'dsh-go',
      ...(cfg.apiKey ? { Authorization: `Bearer ${cfg.apiKey}` } : {}),
    }
    this.sseHeaders = { ...this.jsonHeaders, Accept: 'text/event-stream, application/json' }
    this.entries = new Map()
    this.modelInfos = []
    this.lastSyncAt = 0
    this.lastError = ''
    this.lastFp = ''
    this.refreshing = null
    this.listeners = new Set()
    this.attachments = undefined
    this.defaultModelService = undefined
    this.syncState = null
  }

  get providers() { return [PROVIDER_ID] }
  providerInfo(provider) { return { id: provider, name: this.cfg.displayName || 'Magpie' } }
  providerRetryPolicy() { return { mode: 'normal', maxRetries: 6, backoff: { initialDelayMs: 1000, maxDelayMs: 30_000, jitterRatio: 0.2 } } }
  imageRequestPricing() { return undefined }
  imageRequestTarget(_p, _m, image) { return imgTarget(image) }
  subscribe(fn) { this.listeners.add(fn); return () => this.listeners.delete(fn) }
  notify() { const s = this.snapshot(); for (const fn of this.listeners) try { fn(s) } catch {} }

  preferredDefaultId() {
    if (this.entries.has('default')) return 'default'
    const baked = String(this.cfg.defaultModel || '').trim()
    return (baked && this.entries.has(baked)) ? baked : (this.modelInfos[0]?.id || baked || '')
  }

  snapshot() {
    const id = this.preferredDefaultId()
    const n = this.modelInfos.length
    return {
      connected: this.lastSyncAt > 0 && !this.lastError,
      baseUrl: this.base,
      modelCount: n,
      defaultModel: this.entries.get(id)?.displayName || id || '-',
      lastError: this.lastError,
      statusZh: this.lastError ? `连接失败：${this.lastError}` : (this.lastSyncAt > 0 ? `已连接 · ${n} 个模型` : '正在连接 Magpie 网关…'),
      statusEn: this.lastError ? `Error: ${this.lastError}` : (this.lastSyncAt > 0 ? `Connected · ${n} models` : 'Connecting to Magpie…'),
    }
  }

  async syncDefaultModel() {
    const adm = this.defaultModelService
    if (!adm || typeof adm.currentSelection !== 'function' || typeof adm.saveSelection !== 'function') return
    if (typeof adm.remembersLastSelection === 'function' && !adm.remembersLastSelection()) return
    const desiredId = this.preferredDefaultId()
    const entry = desiredId && this.entries.get(desiredId)
    if (!entry) return

    if (!this.syncState) {
      try { this.syncState = obj(JSON.parse(await readFile(syncPath(), 'utf8'))) ?? {} } catch { this.syncState = {} }
    }
    const cur = adm.currentSelection()
    const curProv = String(cur?.provider || ''), curMod = String(cur?.model || '')
    const lastMod = String(this.syncState.lastAppliedModel || ''), lastEff = String(this.syncState.lastAppliedEffort || '')
    const isStock = STOCK_PROVIDERS.has(curProv) && STOCK_MODELS.has(curMod)
    const isOurs = curProv === PROVIDER_ID && curMod !== '' && (curMod === lastMod || (!lastMod && curMod === desiredId))
    if (!isStock && !isOurs) return

    const rb = entry.reasoningBlock
    const curEff = str(cur?.reasoningEffort)
    const nextEff = curEff && rb?.efforts.some(e => e.id === curEff) ? curEff : rb?.defaultEffort
    const saveState = async () => {
      this.syncState = { lastAppliedModel: desiredId, lastAppliedEffort: nextEff || '' }
      try { const p = syncPath(); await mkdir(dirname(p), { recursive: true }); await writeFile(p, JSON.stringify(this.syncState), 'utf8') } catch {}
    }
    if (curProv === PROVIDER_ID && curMod === desiredId && (curEff || '') === (nextEff || '')) {
      if (lastMod !== desiredId || lastEff !== (nextEff || '')) await saveState()
      return
    }
    try {
      const r = await adm.saveSelection({ provider: PROVIDER_ID, model: desiredId, ...(nextEff ? { reasoningEffort: nextEff } : {}) }, cur ? { ifCurrent: cur } : {})
      if (!r || r.status === 'saved') await saveState()
    } catch {}
  }

  async refreshModels(force = false) {
    if (this.refreshing) return this.refreshing
    const ttl = Math.max(10, Number(this.cfg.refreshSeconds || 30)) * 1000
    if (!force && this.lastSyncAt > 0 && Date.now() - this.lastSyncAt < ttl) return this.modelInfos
    this.refreshing = (async () => {
      const ctrl = new AbortController()
      const t = setTimeout(() => ctrl.abort(), 15_000)
      t.unref?.()
      try {
        const { res } = await openDirectHttp({
          parsed: this.urls.models,
          url: `${this.base}/models`,
          method: 'GET',
          headers: this.jsonHeaders,
          signal: ctrl.signal,
          connectMs: 10_000,
          responseMs: 15_000,
        })
        const text = await readText(res)
        if ((res.statusCode ?? 0) < 200 || (res.statusCode ?? 0) >= 300) throw new Error(`HTTP ${res.statusCode}: ${text.slice(0, 200)}`)
        const parsed = JSON.parse(text)
        const raw = Array.isArray(parsed?.data) ? parsed.data : []
        const map = new Map()
        const list = []
        for (const item of raw) {
          const e = decodeModel(item)
          if (e && !map.has(e.id)) { map.set(e.id, e); list.push(e) }
        }
        list.sort((a, b) => (a.id === 'default' ? -1 : b.id === 'default' ? 1 : 0))
        this.entries = map
        this.modelInfos = list.map(e => e.info)
        this.lastSyncAt = Date.now()
        this.lastError = ''
        const fp = list.map(e => e.fp).join('\n')
        if (fp !== this.lastFp) {
          this.lastFp = fp
          try { this.ctx.emit?.('llm/adapters-updated') } catch {}
          try { this.ctx.emit?.('llm/models-updated', PROVIDER_ID) } catch {}
        }
        await this.syncDefaultModel()
      } catch (err) {
        this.lastError = errText(err)
      } finally {
        clearTimeout(t)
        this.refreshing = null
        this.notify()
      }
      return this.modelInfos
    })()
    return this.refreshing
  }

  async listModels(provider = PROVIDER_ID) {
    if (!this.modelInfos.length) await this.refreshModels(true)
    else void this.refreshModels(false)
    return provider === PROVIDER_ID ? this.modelInfos : this.modelInfos.map(m => ({ ...m, provider }))
  }

  async resolveModel(provider, model) {
    if (!this.modelInfos.length) await this.refreshModels(true)
    const id = stripPrefix(model)
    const info = this.entries.get(id)?.info
    const p = provider || PROVIDER_ID
    if (info) return p === PROVIDER_ID ? info : { ...info, provider: p }
    return { provider: p, id, name: id, inputModalities: ['text'], context: { contextWindow: DEFAULT_CW }, defaultMaxTokens: defaultBudget(DEFAULT_CW) }
  }

  async prepareCall(provider, model, signal) {
    const info = await this.resolveModel(provider, model)
    return {
      model: info,
      stream: opts => this.stream({
        ...opts,
        provider: provider || PROVIDER_ID,
        model: info.id,
        signal: signal && opts?.signal ? AbortSignal.any([signal, opts.signal]) : (signal || opts?.signal),
      }),
    }
  }

  async *stream(options) {
    const modelId = stripPrefix(options?.model)
    if (!this.modelInfos.length) await this.refreshModels(true)
    const entry = this.entries.get(modelId)
    const useResp = entry?.useResponses === true
    const firstMs = Math.max(15_000, Number(this.cfg.firstEventTimeoutMs || 300_000))
    const idleMs = Math.max(15_000, Number(this.cfg.idleTimeoutMs || 180_000))

    let payload
    try { payload = await buildBody(modelId, options, entry, this.attachments, useResp) }
    catch (err) { yield failEvent(`Build request failed: ${errText(err)}`); return }

    let conn
    try {
      conn = await openDirectHttp({
        parsed: useResp ? this.urls.resp : this.urls.chat,
        url: `${this.base}${useResp ? '/responses' : '/chat/completions'}`,
        method: 'POST',
        headers: this.sseHeaders,
        body: JSON.stringify(payload),
        signal: options?.signal,
        connectMs: 25_000,
        responseMs: firstMs,
      })
    } catch (err) {
      if (options?.signal?.aborted) { yield ABORT_EVENT; return }
      const d = errText(err)
      yield failEvent(`Magpie gateway unreachable: ${d}${/ECONNREFUSED|ETIMEDOUT/.test(d) ? '（请确认 Magpie 正在运行且已关闭电池优化）' : ''}`)
      return
    }

    const { res } = conn
    const status = res.statusCode ?? 0
    if (status < 200 || status >= 300) {
      const detail = await readText(res).catch(() => '')
      yield failEvent(`Magpie HTTP ${status}: ${detail.slice(0, 500)}`, status, parseRetryAfter(res.headers))
      return
    }

    const writer = new BlockWriter()
    const callIds = useResp ? new Map() : null
    let sawTool = false, finishReason = ''

    try {
      for await (const ev of readSse(res, idleMs, options?.signal)) {
        if (ev.data === '[DONE]') break
        let json
        try { json = JSON.parse(ev.data) } catch { continue }

        if (useResp) {
          const type = str(json?.type) || ev.event
          if (type === 'error' || type === 'response.failed') {
            const e = obj(json?.error) || obj(json?.response?.error)
            yield failEvent(String(e?.message || e?.code || 'Upstream Responses error'))
            return
          }
          if (type === 'response.output_text.delta' && typeof json.delta === 'string') writer.text(json.delta)
          else if ((type === 'response.reasoning_summary_text.delta' || type === 'response.reasoning_text.delta') && typeof json.delta === 'string') writer.reasoning(json.delta)
          else if (type === 'response.output_item.added' && json?.item?.type === 'function_call') {
            sawTool = true
            const k = String(json.item.id || json.output_index || '0')
            const cid = str(json.item.call_id) || str(json.item.id) || `call_${k}`
            callIds.set(k, cid)
            writer.tool(`resp:${k}`, { id: cid, name: str(json.item.name), argumentsDelta: str(json.item.arguments) || '' })
          } else if (type === 'response.function_call_arguments.delta') {
            sawTool = true
            const k = String(json.item_id || json.output_index || '0')
            writer.tool(`resp:${k}`, { id: callIds.get(k), argumentsDelta: str(json.delta) || '' })
          } else if (type === 'response.completed' || type === 'response.incomplete') {
            const u = extractUsage(json?.response?.usage, true)
            if (u) writer.usage = u
            if (type === 'response.incomplete') finishReason = 'length'
          }
        } else {
          const e = obj(json?.error)
          if (e) { yield failEvent(String(e.message || e.code || 'Upstream error')); return }
          const u = extractUsage(json?.usage, false)
          if (u) writer.usage = u
          const choice = obj(json?.choices?.[0])
          if (choice) {
            const delta = obj(choice.delta)
            if (delta) {
              const r = str(delta.reasoning_content) ?? str(delta.reasoning)
              if (r) writer.reasoning(r)
              if (typeof delta.content === 'string') writer.text(delta.content)
              if (Array.isArray(delta.tool_calls)) {
                for (let i = 0; i < delta.tool_calls.length; i++) {
                  const c = obj(delta.tool_calls[i])
                  if (!c) continue
                  sawTool = true
                  const fn = obj(c.function)
                  writer.tool(`tool:${typeof c.index === 'number' ? c.index : i}`, { id: str(c.id), name: str(fn?.name), argumentsDelta: str(fn?.arguments) })
                }
              }
            }
            const fr = str(choice.finish_reason)
            if (fr) finishReason = fr
          }
        }
        yield* writer.drain()
      }

      writer.finish = finishReason === 'length' || finishReason === 'max_tokens'
        ? { kind: 'max-tokens' }
        : (sawTool || finishReason === 'tool_calls' || finishReason === 'function_call' ? { kind: 'tool-calls' } : { kind: 'stop' })
      yield* writer.finalize()
    } catch (err) {
      yield options?.signal?.aborted ? ABORT_EVENT : failEvent(`Magpie stream failed: ${errText(err)}`)
    }
  }
}

export function apply(ctx, options = {}) {
  const adapter = new MagpieBridgeAdapter(ctx, options)
  const handle = ctx.llm.registerAdapter([PROVIDER_ID], adapter)

  ctx.inject?.(['attachment'], c => { adapter.attachments = c.attachment; return () => { adapter.attachments = undefined } })
  ctx.inject?.(['agentDefaultModel'], c => { adapter.defaultModelService = c.agentDefaultModel; void adapter.syncDefaultModel(); return () => { adapter.defaultModelService = undefined } })

  void adapter.refreshModels(true)
  const timer = setInterval(() => void adapter.refreshModels(false), Math.max(15, Number(options.refreshSeconds || 30)) * 1000)
  timer.unref?.()

  ctx.effect(() => () => {
    clearInterval(timer)
    if (typeof handle === 'function') handle()
    else handle?.dispose?.()
  })

  ctx.inject?.(['dshGo'], dshCtx => {
    dshCtx.dshGo.panel('magpie-bridge', {
      view: (_s, caps) => {
        const en = String(caps?.locale || '').startsWith('en')
        return {
          type: 'stack',
          title: 'Magpie',
          children: [
            {
              type: 'keyValue',
              items: [
                [en ? 'Status' : '状态', { $bind: en ? 'statusEn' : 'statusZh' }],
                [en ? 'Gateway' : '网关地址', { $bind: 'baseUrl' }],
                [en ? 'Models' : '可用模型', { $bind: 'modelCount' }],
                [en ? 'Default' : '默认模型', { $bind: 'defaultModel' }],
              ],
            },
            { type: 'actions', items: [{ label: en ? 'Refresh models' : '刷新模型列表', action: 'refresh', style: 'primary' }] },
          ],
        }
      },
      data: (_s, emit) => { emit(adapter.snapshot()); return adapter.subscribe(emit) },
      actions: {
        refresh: async () => {
          await adapter.refreshModels(true)
          const snap = adapter.snapshot()
          return [
            { type: 'toast', text: snap.lastError ? `刷新失败: ${snap.lastError}` : `已同步 ${snap.modelCount} 个模型` },
            { type: 'patch', data: snap },
          ]
        },
      },
    })
  })
}
