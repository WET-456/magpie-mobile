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
const DSH_USER_AGENT = 'deepseek-harness/0.3.0 (+https://github.com/deepseek-ai/deepseek-harness)'
const COMPACTION_HEADROOM_TOKENS = 65536
const DEFAULT_CONTEXT_WINDOW = 262144
const DEFAULT_MAX_TOKENS = 32768

const EFFORT_ORDER = ['none', 'minimal', 'low', 'medium', 'high', 'xhigh', 'max', 'ultra']
const STRENGTH_ORDER = ['minimal', 'low', 'medium', 'high', 'xhigh', 'max', 'ultra']
const EFFORT_LABELS = {
  none: { name: 'None', description: '关闭思考，直接回答' },
  minimal: { name: 'Minimal', description: '最少思考，最快' },
  low: { name: 'Low', description: '轻量思考，适合简单问答' },
  medium: { name: 'Medium', description: '均衡质量与速度' },
  high: { name: 'High', description: '深度思考，适合复杂编码' },
  xhigh: { name: 'Extra high', description: '超高思考强度' },
  max: { name: 'Max', description: '最强思考' },
  ultra: { name: 'Ultra', description: '极限思考（网关直通）' },
}

const STOCK_DSH_PROVIDERS = new Set(['', 'deepseek', 'deepseek-account', 'llm-deepseek'])
const STOCK_DSH_MODELS = new Set(['', 'deepseek-flash', 'deepseek-v4-flash', 'deepseek-v4-pro', 'deepseek-chat', 'deepseek-reasoner'])

function asRecord(v) {
  return v !== null && typeof v === 'object' && !Array.isArray(v) ? v : undefined
}

function asArray(v) {
  return Array.isArray(v) ? v : undefined
}

function textOf(v) {
  return typeof v === 'string' ? v : undefined
}

function numOf(v) {
  return typeof v === 'number' && Number.isFinite(v) && v > 0 ? Math.floor(v) : undefined
}

function normalizeEffort(raw) {
  if (typeof raw !== 'string') return undefined
  const level = raw.trim().toLowerCase()
  return EFFORT_ORDER.includes(level) ? level : undefined
}

function canonicalEfforts(values) {
  if (!Array.isArray(values)) return undefined
  const out = []
  for (const v of values) {
    const raw = typeof v === 'object' && v !== null ? (v.effort ?? v.id ?? v.level) : v
    const level = normalizeEffort(raw)
    if (level && !out.includes(level)) out.push(level)
  }
  if (out.length === 0) return undefined
  return EFFORT_ORDER.filter(level => out.includes(level))
}

function effortsFor(efforts) {
  const allowed = new Set(efforts ?? [])
  return EFFORT_ORDER.filter(level => allowed.has(level)).map(level => {
    const info = EFFORT_LABELS[level] ?? { name: level, description: '' }
    return { id: level, name: info.name, description: info.description }
  })
}

function defaultOutputBudget(contextWindow, outputLimit) {
  const limit = outputLimit ?? DEFAULT_MAX_TOKENS
  if (!contextWindow) return limit
  const room = Math.max(1, Math.floor(contextWindow / 4), Math.floor(contextWindow / 2) - COMPACTION_HEADROOM_TOKENS)
  return Math.min(limit, room)
}

function requiresResponsesApi(nativeEndpoints) {
  const list = Array.isArray(nativeEndpoints) ? nativeEndpoints : []
  if (list.some(e => typeof e === 'string' && e.includes('/chat/completions'))) return false
  return list.some(e => typeof e === 'string' && e.includes('/responses'))
}

function displayNameFor(raw) {
  const id = typeof raw?.id === 'string' ? raw.id.trim() : ''
  const name = typeof raw?.display_name === 'string' ? raw.display_name.trim()
    : (typeof raw?.name === 'string' ? raw.name.trim() : '')
  if (!name) return id
  const label = typeof raw?.magpie_label === 'string' ? raw.magpie_label.trim() : ''
  const at = label.lastIndexOf('\u00B7')
  const parsedGroup = at >= 0 ? label.slice(at + 1).trim() : ''
  const rawPrefix = id.includes('/') ? id.split('/', 1)[0].trim() : ''
  const idGroup = rawPrefix ? rawPrefix[0].toUpperCase() + rawPrefix.slice(1) : ''
  const routingPrefix = id.startsWith('auto/') || id.startsWith('group/')
  const group = routingPrefix ? idGroup : (parsedGroup || idGroup)
  if (!group || name.toLowerCase().startsWith(group.toLowerCase() + '/')) return name
  return `${group}/${name}`
}

function decodeModelEntry(raw) {
  if (!raw || typeof raw !== 'object') return null
  const id = typeof raw.id === 'string' ? raw.id.trim() : ''
  if (!id) return null
  const contextWindow = numOf(raw.context_window) ?? numOf(raw.context_length) ?? numOf(raw.max_input_tokens)
  const outputLimit = numOf(raw.max_output_tokens) ?? numOf(raw.max_tokens)
  const inputModalities = Array.isArray(raw?.modalities?.input)
    ? raw.modalities.input.map(x => String(x).toLowerCase())
    : []
  const declaredImage = inputModalities.length > 0
  const image = declaredImage ? inputModalities.includes('image') : false
  const nativeEndpoints = Array.isArray(raw.native_endpoints)
    ? raw.native_endpoints.filter(e => typeof e === 'string')
    : []
  const rawLevels = Array.isArray(raw.supported_reasoning_levels) && raw.supported_reasoning_levels.length > 0
    ? raw.supported_reasoning_levels
    : (Array.isArray(raw.reasoning_levels) ? raw.reasoning_levels : undefined)
  const efforts = canonicalEfforts(rawLevels)
  const reasoning = raw.reasoning === true || (efforts !== undefined && efforts.length > 0)
  const serviceTiers = Array.isArray(raw.service_tiers)
    ? raw.service_tiers.map(t => (typeof t === 'string' ? t : t?.id)).filter(x => typeof x === 'string' && x)
    : []
  return {
    id,
    displayName: displayNameFor(raw),
    contextWindow,
    outputLimit,
    image,
    nativeEndpoints,
    reasoning,
    efforts,
    serviceTiers,
  }
}

function reasoningBlockFor(entry) {
  if (!entry?.reasoning || !entry.efforts || entry.efforts.length === 0) return undefined
  const choices = effortsFor(entry.efforts)
  if (choices.length === 0) return undefined
  const defaultEffort = entry.efforts.includes('medium')
    ? 'medium'
    : (entry.efforts.includes('high') ? 'high' : entry.efforts[Math.floor(entry.efforts.length / 2)])
  return { efforts: choices, defaultEffort }
}

function planReasoningEffort(requested, entry) {
  if (typeof requested !== 'string') return undefined
  const level = requested.trim().toLowerCase()
  if (!level) return undefined
  if (!entry?.reasoning) return undefined
  const normalized = level === 'off' ? 'none' : level
  const ladder = entry.efforts
  if (!ladder || ladder.length === 0) {
    return normalized === 'none' ? undefined : (STRENGTH_ORDER.includes(normalized) ? normalized : undefined)
  }
  if (normalized === 'none') return ladder.includes('none') ? 'none' : undefined
  if (!STRENGTH_ORDER.includes(normalized)) return undefined
  if (ladder.includes(normalized)) return normalized
  const idx = STRENGTH_ORDER.indexOf(normalized)
  for (let i = idx + 1; i < STRENGTH_ORDER.length; i++) {
    if (ladder.includes(STRENGTH_ORDER[i])) return STRENGTH_ORDER[i]
  }
  for (let i = idx - 1; i >= 0; i--) {
    if (ladder.includes(STRENGTH_ORDER[i])) return STRENGTH_ORDER[i]
  }
  return undefined
}

function describeError(err) {
  if (!err) return 'unknown error'
  const parts = []
  const msg = err instanceof Error ? err.message : String(err)
  if (msg) parts.push(msg)
  const code = err?.code || err?.cause?.code
  if (code && !msg.includes(String(code))) parts.push(`(${code})`)
  const causeMsg = err?.cause instanceof Error ? err.cause.message : (typeof err?.cause === 'string' ? err.cause : '')
  if (causeMsg && causeMsg !== msg) parts.push(`cause: ${causeMsg}`)
  return parts.join(' ')
}

function classifyFailure(message, status, retryAfterMs) {
  const extra = {
    ...(status !== undefined ? { status } : {}),
    ...(retryAfterMs !== undefined ? { providerRetryAfterMs: retryAfterMs } : {}),
  }
  let code = 'MAGPIE_GENERATION_FAILED'
  if (status === 401 || status === 403) code = 'AUTH'
  else if (status === 429) code = 'RATE_LIMIT'
  else if (status === 408 || status === 504) code = 'TIMEOUT'
  else if (status !== undefined && status >= 500) code = 'SERVER'
  else if (status !== undefined) code = `HTTP_${status}`
  else if (/context.{0,20}(length|window|limit)|maximum context/i.test(message)) code = 'CONTEXT_WINDOW_EXCEEDED'
  else if (/timed?\s*out|timeout|ETIMEDOUT/i.test(message)) code = 'TIMEOUT'
  else if (/ECONNREFUSED|ECONNRESET|EPIPE|EHOSTUNREACH|ENETUNREACH|socket|fetch|network|premature|terminated|truncated/i.test(message)) {
    code = 'TRANSPORT'
  }
  return { code, message, ...extra }
}

function parseRetryAfter(headers) {
  const raw = headers?.['retry-after']
  if (!raw) return undefined
  const text = String(Array.isArray(raw) ? raw[0] : raw).trim()
  const sec = Number(text)
  if (Number.isFinite(sec) && sec > 0) return sec * 1000
  const parsed = Date.parse(text) - Date.now()
  return Number.isFinite(parsed) && parsed > 0 ? parsed : undefined
}

function isLoopbackHost(hostname) {
  return hostname === '127.0.0.1' || hostname === 'localhost' || hostname === '::1'
}

/**
 * Direct `node:http` / `node:https` request that completely bypasses `HTTP_PROXY` / `HTTPS_PROXY`
 * and Node/undici's hidden 10-second `UND_ERR_CONNECT_TIMEOUT`, forces IPv4 on loopback
 * (`127.0.0.1`), enables TCP keep-alive + noDelay, and reports real socket error codes.
 */
function openDirectHttp({ url, method, headers, body, signal, connectTimeoutMs = 25_000, responseTimeoutMs = 300_000 }) {
  return new Promise((resolve, reject) => {
    if (signal?.aborted) {
      reject(signal.reason ?? Object.assign(new Error('Request aborted'), { name: 'AbortError' }))
      return
    }
    let parsed
    try {
      parsed = new URL(url)
    } catch (err) {
      reject(err)
      return
    }
    const isHttps = parsed.protocol === 'https:'
    const mod = isHttps ? https : http
    const loopback = isLoopbackHost(parsed.hostname)
    const hostname = parsed.hostname === 'localhost' ? '127.0.0.1' : parsed.hostname
    const bodyBuf = body !== undefined ? Buffer.from(body, 'utf8') : undefined
    const reqHeaders = {
      ...headers,
      ...(bodyBuf !== undefined ? { 'Content-Length': String(bodyBuf.byteLength) } : {}),
    }

    let settled = false
    let connectTimer = null
    let responseTimer = null
    let req = null

    const cleanup = () => {
      if (connectTimer) { clearTimeout(connectTimer); connectTimer = null }
      if (responseTimer) { clearTimeout(responseTimer); responseTimer = null }
      signal?.removeEventListener?.('abort', onAbort)
    }
    const fail = (err) => {
      if (settled) return
      settled = true
      cleanup()
      try { req?.destroy() } catch {}
      reject(err)
    }
    const onAbort = () => {
      fail(signal?.reason ?? Object.assign(new Error('Request aborted'), { name: 'AbortError' }))
    }
    signal?.addEventListener?.('abort', onAbort, { once: true })

    req = mod.request(
      {
        protocol: parsed.protocol,
        hostname,
        port: parsed.port ? Number(parsed.port) : (isHttps ? 443 : 80),
        path: `${parsed.pathname}${parsed.search}`,
        method,
        headers: reqHeaders,
        agent: false, // Dedicated direct connection: never proxied, never stuck in stale pool
        ...(loopback ? { family: 4 } : {}),
      },
      res => {
        if (settled) return
        settled = true
        cleanup()
        resolve({ req, res })
      },
    )

    if (connectTimeoutMs > 0) {
      connectTimer = setTimeout(() => {
        fail(Object.assign(
          new Error(`Connect timeout (${connectTimeoutMs}ms) to ${hostname}:${parsed.port || (isHttps ? 443 : 80)}`),
          { code: 'ETIMEDOUT' },
        ))
      }, connectTimeoutMs)
    }
    if (responseTimeoutMs > 0) {
      responseTimer = setTimeout(() => {
        fail(Object.assign(
          new Error(`First-event timeout (${Math.round(responseTimeoutMs / 1000)}s) waiting for Magpie gateway`),
          { code: 'ETIMEDOUT' },
        ))
      }, responseTimeoutMs)
    }

    req.on('socket', socket => {
      try {
        socket.setNoDelay(true)
        socket.setKeepAlive(true, 15_000)
      } catch {}
      socket.once('connect', () => {
        if (connectTimer) { clearTimeout(connectTimer); connectTimer = null }
      })
    })
    req.on('error', err => fail(err))
    if (bodyBuf !== undefined) req.write(bodyBuf)
    req.end()
  })
}

async function readAllText(res, maxBytes = 4 * 1024 * 1024) {
  const chunks = []
  let total = 0
  for await (const chunk of res) {
    const buf = Buffer.isBuffer(chunk) ? chunk : Buffer.from(chunk)
    total += buf.byteLength
    if (total <= maxBytes) chunks.push(buf)
  }
  return Buffer.concat(chunks).toString('utf8')
}

function findEventEnd(buf) {
  for (let i = 0; i < buf.length; i++) {
    const ch = buf.charCodeAt(i)
    if (ch === 10) {
      if (buf.charCodeAt(i + 1) === 10) return { at: i, len: 2 }
      if (buf.charCodeAt(i + 1) === 13 && buf.charCodeAt(i + 2) === 10) return { at: i, len: 3 }
    } else if (ch === 13) {
      if (buf.charCodeAt(i + 1) === 10 && buf.charCodeAt(i + 2) === 13 && buf.charCodeAt(i + 3) === 10) {
        return { at: i, len: 4 }
      }
      if (buf.charCodeAt(i + 1) === 13) return { at: i, len: 2 }
      if (i === buf.length - 1) return undefined
    }
  }
  return undefined
}

async function* readNodeSse(res, idleMs, signal) {
  const decoder = new TextDecoder('utf-8')
  let buf = ''
  let first = true
  const iterator = res[Symbol.asyncIterator]()
  const onAbort = () => {
    try { res.destroy() } catch {}
  }
  signal?.addEventListener?.('abort', onAbort, { once: true })

  try {
    for (;;) {
      let timer
      const next = await new Promise((resolve, reject) => {
        if (signal?.aborted) {
          reject(signal.reason ?? Object.assign(new Error('Request aborted'), { name: 'AbortError' }))
          return
        }
        if (idleMs > 0) {
          timer = setTimeout(() => {
            try { res.destroy() } catch {}
            reject(Object.assign(new Error(`Magpie stream idle timeout (${Math.round(idleMs / 1000)}s)`), { code: 'ETIMEDOUT' }))
          }, idleMs)
        }
        iterator.next().then(
          r => { clearTimeout(timer); resolve(r) },
          e => { clearTimeout(timer); reject(e) },
        )
      })
      if (next.done) break
      if (!next.value) continue
      buf += decoder.decode(next.value, { stream: true })
      if (first) {
        first = false
        if (buf.charCodeAt(0) === 0xfeff) buf = buf.slice(1)
      }
      let end = findEventEnd(buf)
      while (end !== undefined) {
        const raw = buf.slice(0, end.at)
        buf = buf.slice(end.at + end.len)
        let eventName = ''
        const dataLines = []
        for (const line of raw.split(/\r\n|\n|\r/)) {
          if (line.startsWith('event:')) {
            eventName = line.slice(6).trim()
          } else if (line.startsWith('data:')) {
            const v = line.slice(5)
            dataLines.push(v.startsWith(' ') ? v.slice(1) : v)
          }
        }
        const data = dataLines.join('\n').trim()
        if (data !== '') yield { event: eventName, data }
        end = findEventEnd(buf)
      }
    }
  } finally {
    signal?.removeEventListener?.('abort', onAbort)
    try { await iterator.return?.() } catch {}
  }
}

function offloadedImagePlaceholder(block) {
  const name = block?.attachment?.name || block?.attachment?.attachmentId || 'image'
  return `[Image ${name} offloaded]`
}

function requestImageTargetFor(image) {
  const maxBytes = 4 * 1024 * 1024
  return {
    width: Math.min(2048, numOf(image?.width) ?? 2048),
    height: Math.min(2048, numOf(image?.height) ?? 2048),
    maxBytes,
    maxImageBytes: maxBytes,
    imageTargetBytes: 1536 * 1024,
  }
}

async function resolveImageDataUrl(block, attachments, signal) {
  if (!block || block.offloaded) return null
  if (typeof block.data === 'string' && block.data) {
    const mime = textOf(block.mediaType) || textOf(block.mimeType) || 'image/png'
    return `data:${mime};base64,${block.data}`
  }
  const ref = block.attachment
  if (!ref || !attachments) return null
  try {
    if (typeof attachments.readImageRequest === 'function') {
      const got = await attachments.readImageRequest(ref, requestImageTargetFor(ref), signal)
      if (got?.data) {
        const mime = got.mediaType || ref.mediaType || 'image/png'
        return `data:${mime};base64,${Buffer.from(got.data).toString('base64')}`
      }
    } else if (typeof attachments.readImage === 'function') {
      const got = await attachments.readImage(ref, signal)
      if (got?.data) {
        const mime = got.ref?.mediaType || ref.mediaType || 'image/png'
        return `data:${mime};base64,${Buffer.from(got.data).toString('base64')}`
      }
    }
  } catch {}
  return null
}

async function normalizeChatMessages(options, attachments, supportsImage) {
  const opts = asRecord(options) ?? {}
  const out = []
  const topSystem = textOf(opts.system)
  if (topSystem) out.push({ role: 'system', content: topSystem })

  for (const raw of asArray(opts.messages) ?? []) {
    const m = asRecord(raw)
    if (!m) continue
    const role = textOf(m.role) ?? 'user'
    const parts = []
    const toolCalls = []

    if (typeof m.content === 'string') {
      if (m.content !== '') parts.push({ type: 'text', text: m.content })
    } else if (Array.isArray(m.content)) {
      for (const item of m.content) {
        if (typeof item === 'string') {
          if (item !== '') parts.push({ type: 'text', text: item })
          continue
        }
        const b = asRecord(item)
        if (!b) continue
        const t = textOf(b.type) ?? ''
        if (t === 'text' && typeof b.text === 'string') {
          parts.push({ type: 'text', text: b.text })
        } else if (t === 'image') {
          if (b.offloaded || !supportsImage) {
            parts.push({ type: 'text', text: offloadedImagePlaceholder(b) })
          } else {
            const url = await resolveImageDataUrl(b, attachments, opts.signal)
            if (url) parts.push({ type: 'image_url', image_url: { url } })
            else parts.push({ type: 'text', text: offloadedImagePlaceholder(b) })
          }
        } else if (t === 'tool-call' || t === 'tool_use' || t === 'function_call') {
          const rawArgs = b.arguments ?? b.input ?? ''
          const argsStr = typeof rawArgs === 'string' ? rawArgs : JSON.stringify(rawArgs)
          toolCalls.push({
            id: textOf(b.id) ?? '',
            name: textOf(b.name) ?? '',
            arguments: argsStr,
          })
        } else if (t === 'reasoning' || t === 'thinking') {
          // Do not inject prior thinking as assistant plain text unless needed
        } else if (typeof b.text === 'string') {
          parts.push({ type: 'text', text: b.text })
        }
      }
    }

    const joinedText = parts.filter(p => p.type === 'text').map(p => p.text).join('\n')
    const hasImages = parts.some(p => p.type === 'image_url')

    if (role === 'system' || role === 'developer') {
      if (joinedText !== '') out.push({ role: 'system', content: joinedText })
    } else if (role === 'assistant') {
      out.push({
        role: 'assistant',
        content: joinedText === '' ? null : joinedText,
        ...(toolCalls.length === 0
          ? {}
          : {
              tool_calls: toolCalls.map((c, idx) => ({
                id: c.id || `call_${idx}`,
                type: 'function',
                function: { name: c.name, arguments: c.arguments },
              })),
            }),
      })
    } else if (role === 'tool') {
      out.push({
        role: 'tool',
        tool_call_id: textOf(m.toolCallId) ?? '',
        content: hasImages ? parts : joinedText,
      })
    } else {
      out.push({ role: 'user', content: hasImages ? parts : joinedText })
    }
  }
  return out
}

async function buildChatCompletionsBody(modelId, options, entry, attachments) {
  const opts = asRecord(options) ?? {}
  const body = {
    model: modelId,
    messages: await normalizeChatMessages(opts, attachments, entry?.image === true),
    stream: true,
    stream_options: { include_usage: true },
  }
  const tools = (asArray(opts.tools) ?? [])
    .map(asRecord)
    .filter(t => t && typeof t.name === 'string' && t.name !== '')
    .map(t => ({
      type: 'function',
      function: {
        name: t.name,
        description: textOf(t.description) ?? '',
        parameters: asRecord(t.parameters) ?? { type: 'object', properties: {} },
      },
    }))
  if (tools.length > 0) {
    body.tools = tools
    body.tool_choice = 'auto'
  }
  if (typeof opts.temperature === 'number' && Number.isFinite(opts.temperature)) body.temperature = opts.temperature
  if (typeof opts.topP === 'number' && Number.isFinite(opts.topP)) body.top_p = opts.topP
  if (numOf(opts.maxTokens) !== undefined) body.max_completion_tokens = numOf(opts.maxTokens)
  const stops = (asArray(opts.stop) ?? []).filter(s => typeof s === 'string' && s !== '')
  if (stops.length > 0) body.stop = stops
  const effort = planReasoningEffort(opts.reasoningEffort ?? asRecord(opts.reasoning)?.effort, entry)
  if (effort) body.reasoning_effort = effort
  return body
}

async function buildResponsesBody(modelId, options, entry, attachments) {
  const opts = asRecord(options) ?? {}
  const instructionsParts = []
  if (textOf(opts.system)) instructionsParts.push(opts.system)
  const input = []

  for (const raw of asArray(opts.messages) ?? []) {
    const m = asRecord(raw)
    if (!m) continue
    const role = textOf(m.role) ?? 'user'
    const blocks = Array.isArray(m.content)
      ? m.content
      : (typeof m.content === 'string' ? [{ type: 'text', text: m.content }] : [])

    if (role === 'system' || role === 'developer') {
      const txt = blocks.map(b => (typeof b === 'string' ? b : textOf(b?.text) ?? '')).filter(Boolean).join('\n')
      if (txt) instructionsParts.push(txt)
      continue
    }
    if (role === 'tool') {
      const txt = blocks.map(b => (typeof b === 'string' ? b : textOf(b?.text) ?? '')).filter(Boolean).join('\n')
      input.push({
        type: 'function_call_output',
        call_id: textOf(m.toolCallId) ?? '',
        output: txt,
      })
      continue
    }
    if (role === 'assistant') {
      const textParts = []
      const calls = []
      for (const item of blocks) {
        const b = asRecord(item)
        if (!b) continue
        const t = textOf(b.type) ?? ''
        if (t === 'text' && typeof b.text === 'string' && b.text !== '') {
          textParts.push({ type: 'output_text', text: b.text })
        } else if (t === 'tool-call' || t === 'tool_use' || t === 'function_call') {
          const rawArgs = b.arguments ?? b.input ?? ''
          calls.push({
            type: 'function_call',
            call_id: textOf(b.id) || `call_${calls.length}`,
            name: textOf(b.name) ?? '',
            arguments: typeof rawArgs === 'string' ? rawArgs : JSON.stringify(rawArgs),
          })
        }
      }
      if (textParts.length > 0) input.push({ role: 'assistant', content: textParts })
      for (const c of calls) input.push(c)
      continue
    }

    const userContent = []
    for (const item of blocks) {
      if (typeof item === 'string') {
        if (item) userContent.push({ type: 'input_text', text: item })
        continue
      }
      const b = asRecord(item)
      if (!b) continue
      const t = textOf(b.type) ?? ''
      if (t === 'text' && typeof b.text === 'string') {
        userContent.push({ type: 'input_text', text: b.text })
      } else if (t === 'image') {
        if (b.offloaded || entry?.image !== true) {
          userContent.push({ type: 'input_text', text: offloadedImagePlaceholder(b) })
        } else {
          const url = await resolveImageDataUrl(b, attachments, opts.signal)
          if (url) userContent.push({ type: 'input_image', image_url: url })
          else userContent.push({ type: 'input_text', text: offloadedImagePlaceholder(b) })
        }
      } else if (typeof b.text === 'string') {
        userContent.push({ type: 'input_text', text: b.text })
      }
    }
    input.push({ role: 'user', content: userContent })
  }

  const body = {
    model: modelId,
    input,
    stream: true,
    store: false,
  }
  if (instructionsParts.length > 0) body.instructions = instructionsParts.join('\n\n')
  const tools = (asArray(opts.tools) ?? [])
    .map(asRecord)
    .filter(t => t && typeof t.name === 'string' && t.name !== '')
    .map(t => ({
      type: 'function',
      name: t.name,
      description: textOf(t.description) ?? '',
      parameters: asRecord(t.parameters) ?? { type: 'object', properties: {} },
    }))
  if (tools.length > 0) body.tools = tools
  if (typeof opts.temperature === 'number' && Number.isFinite(opts.temperature)) body.temperature = opts.temperature
  if (numOf(opts.maxTokens) !== undefined) body.max_output_tokens = numOf(opts.maxTokens)
  const effort = planReasoningEffort(opts.reasoningEffort ?? asRecord(opts.reasoning)?.effort, entry)
  if (effort) body.reasoning = { effort, summary: 'auto' }
  return body
}

class BlockWriter {
  nextIndex = 0
  open = new Map()
  order = []
  pending = []
  usage = undefined
  finish = undefined

  drain() {
    if (this.pending.length === 0) return []
    const out = this.pending.slice()
    this.pending.length = 0
    return out
  }

  begin(key, kind) {
    const cur = this.open.get(key)
    if (cur) {
      if (cur.kind === kind) return cur
      this.close(key)
    }
    const index = this.nextIndex++
    const b = kind === 'tool-call'
      ? { kind, index, id: '', name: '', args: '', announced: false }
      : { kind, index, text: '' }
    this.open.set(key, b)
    this.order.push(key)
    this.pending.push({ type: 'block-start', index, blockType: kind })
    return b
  }

  text(delta) {
    if (!delta) return
    const b = this.begin('text', 'text')
    b.text += delta
    this.pending.push({ type: 'text-delta', index: b.index, text: delta })
  }

  reasoning(delta) {
    if (!delta) return
    const b = this.begin('reasoning', 'reasoning')
    b.text += delta
    this.pending.push({ type: 'reasoning-delta', index: b.index, text: delta })
  }

  tool(key, delta) {
    const b = this.begin(key, 'tool-call')
    const args = delta.argumentsDelta ?? ''
    if (delta.id) b.id = delta.id
    if (delta.name) b.name = delta.name
    b.args += args
    if (!b.announced) {
      if (!b.id) b.id = `call_${b.index}`
      this.pending.push({
        type: 'tool-call-delta',
        index: b.index,
        id: b.id,
        ...(b.name ? { name: b.name } : {}),
        argumentsDelta: args,
      })
      b.announced = true
    } else if (args !== '') {
      this.pending.push({ type: 'tool-call-delta', index: b.index, id: b.id, argumentsDelta: args })
    }
  }

  close(key) {
    const b = this.open.get(key)
    if (!b) return
    this.open.delete(key)
    const at = this.order.indexOf(key)
    if (at !== -1) this.order.splice(at, 1)
    const block = b.kind === 'tool-call'
      ? { type: 'tool-call', id: b.id || `call_${b.index}`, name: b.name, arguments: b.args }
      : { type: b.kind, text: b.text }
    this.pending.push({ type: 'block-end', index: b.index, block })
  }

  finalize() {
    for (const key of this.order.slice()) this.close(key)
    if (this.usage) this.pending.push({ type: 'usage', usage: this.usage })
    this.pending.push({ type: 'finish', reason: this.finish ?? { kind: 'stop' } })
    return this.drain()
  }
}

function stateFilePath() {
  const dshHome = process.env.DSH_HOME || join(homedir() || tmpdir(), '.dsh')
  return join(dshHome, 'storages', 'dsh-magpie-bridge', 'default-sync.json')
}

async function readSyncState() {
  try {
    const raw = await readFile(stateFilePath(), 'utf8')
    const parsed = JSON.parse(raw)
    return asRecord(parsed) ?? {}
  } catch {
    return {}
  }
}

async function writeSyncState(next) {
  try {
    const file = stateFilePath()
    await mkdir(dirname(file), { recursive: true })
    await writeFile(file, JSON.stringify(next), 'utf8')
  } catch {}
}

class MagpieBridgeAdapter extends LlmAdapter {
  constructor(ctx, cfg) {
    super()
    this.ctx = ctx
    this.cfg = cfg
    this.entries = new Map()
    this.orderedIds = []
    this.lastSyncAt = 0
    this.lastError = ''
    this.lastFingerprint = ''
    this.refreshing = null
    this.listeners = new Set()
    this.attachments = undefined
    this.defaultModelService = undefined
    this.syncStateLoaded = false
    this.syncState = {}
  }

  get providers() {
    return [PROVIDER_ID]
  }

  providerInfo(provider) {
    return { id: provider, name: this.cfg.displayName || 'Magpie' }
  }

  providerRetryPolicy() {
    return {
      mode: 'normal',
      maxRetries: 6,
      backoff: { initialDelayMs: 1000, maxDelayMs: 30_000, jitterRatio: 0.2 },
    }
  }

  imageRequestPricing() {
    return undefined
  }

  imageRequestTarget(_provider, _model, image) {
    return requestImageTargetFor(image)
  }

  baseUrl() {
    return String(this.cfg.baseUrl || DEFAULT_BASE_URL).replace(/\/+$/, '')
  }

  headers() {
    const h = {
      'Accept': 'application/json',
      'Content-Type': 'application/json',
      'User-Agent': DSH_USER_AGENT,
      'X-Magpie-Client': 'dsh-go',
    }
    if (this.cfg.apiKey) h.Authorization = `Bearer ${this.cfg.apiKey}`
    return h
  }

  subscribe(fn) {
    this.listeners.add(fn)
    return () => this.listeners.delete(fn)
  }

  notify() {
    const snap = this.snapshot()
    for (const fn of this.listeners) {
      try { fn(snap) } catch {}
    }
  }

  preferredMagpieDefaultId() {
    // 1. Live caller-key `default` alias from Magpie Mobile (auto-updates without re-exporting!)
    if (this.entries.has('default')) return 'default'
    // 2. Configured defaultModel baked when exporting the plugin from Magpie Mobile
    const configured = String(this.cfg.defaultModel || '').trim()
    if (configured && this.entries.has(configured)) return configured
    // 3. First exposed model when catalog is ready
    return this.orderedIds[0] || configured || ''
  }

  snapshot() {
    const prefId = this.preferredMagpieDefaultId()
    const prefEntry = prefId ? this.entries.get(prefId) : undefined
    return {
      connected: this.lastSyncAt > 0 && this.lastError === '',
      baseUrl: this.baseUrl(),
      modelCount: this.orderedIds.length,
      defaultModel: prefEntry ? prefEntry.displayName : (prefId || '-'),
      lastError: this.lastError,
      statusZh: this.lastError
        ? `连接失败：${this.lastError}`
        : this.lastSyncAt > 0
          ? `已连接 · ${this.orderedIds.length} 个模型`
          : '正在连接 Magpie 网关…',
      statusEn: this.lastError
        ? `Error: ${this.lastError}`
        : this.lastSyncAt > 0
          ? `Connected · ${this.orderedIds.length} models`
          : 'Connecting to Magpie…',
    }
  }

  toResolvedModelInfo(provider, entry, fallbackId = '') {
    const id = entry?.id || fallbackId
    const cw = entry?.contextWindow ?? DEFAULT_CONTEXT_WINDOW
    const reasoning = reasoningBlockFor(entry)
    return {
      provider: provider || PROVIDER_ID,
      id,
      name: entry?.displayName || id,
      inputModalities: entry?.image ? ['text', 'image'] : ['text'],
      context: { contextWindow: cw },
      defaultMaxTokens: defaultOutputBudget(cw, entry?.outputLimit),
      ...(reasoning ? { reasoning } : {}),
    }
  }

  /**
   * Syncs Magpie's selected default model into DSH Go's `agentDefaultModel` service,
   * strictly respecting any explicit user override inside DSH Go:
   * - Never writes if user turned off `rememberLastSelection` (fixed default in DSH Go).
   * - Only writes when DSH Go is still on its unconfigured stock DeepSeek default OR still on
   *   the exact model previously applied by this bridge; if the user chose another model/provider
   *   inside DSH Go, their choice wins.
   */
  async syncDefaultModelIfUnset() {
    const adm = this.defaultModelService
    if (!adm || typeof adm.currentSelection !== 'function' || typeof adm.saveSelection !== 'function') return
    if (typeof adm.remembersLastSelection === 'function' && !adm.remembersLastSelection()) return

    const desiredId = this.preferredMagpieDefaultId()
    if (!desiredId) return
    const desiredEntry = this.entries.get(desiredId)
    if (!desiredEntry) return

    if (!this.syncStateLoaded) {
      this.syncState = await readSyncState()
      this.syncStateLoaded = true
    }

    const cur = adm.currentSelection?.()
    const curProvider = String(cur?.provider || '')
    const curModel = String(cur?.model || '')
    const lastApplied = String(this.syncState.lastAppliedModel || '')
    const lastAppliedEffort = String(this.syncState.lastAppliedEffort || '')

    const isStockDefault = STOCK_DSH_PROVIDERS.has(curProvider) && STOCK_DSH_MODELS.has(curModel)
    const isStillOurApplied = curProvider === PROVIDER_ID && curModel !== '' && (curModel === lastApplied || (!lastApplied && curModel === desiredId))
    if (!isStockDefault && !isStillOurApplied) {
      // User explicitly chose a different provider or model inside DSH Go -> honor their setting!
      return
    }

    const reasoning = reasoningBlockFor(desiredEntry)
    const allowedEfforts = reasoning?.efforts?.map(e => e.id) ?? []
    const curEffort = typeof cur?.reasoningEffort === 'string' ? cur.reasoningEffort : undefined
    const nextEffort = curEffort && allowedEfforts.includes(curEffort)
      ? curEffort
      : reasoning?.defaultEffort

    if (curProvider === PROVIDER_ID && curModel === desiredId && (curEffort || '') === (nextEffort || '')) {
      if (lastApplied !== desiredId || lastAppliedEffort !== (nextEffort || '')) {
        this.syncState = { lastAppliedModel: desiredId, lastAppliedEffort: nextEffort || '' }
        await writeSyncState(this.syncState)
      }
      return
    }

    try {
      const next = {
        provider: PROVIDER_ID,
        model: desiredId,
        ...(nextEffort ? { reasoningEffort: nextEffort } : {}),
      }
      const receipt = await adm.saveSelection(next, cur ? { ifCurrent: cur } : {})
      if (!receipt || receipt.status === 'saved') {
        this.syncState = { lastAppliedModel: desiredId, lastAppliedEffort: nextEffort || '' }
        await writeSyncState(this.syncState)
      }
    } catch {}
  }

  fingerprintOf(map, ids) {
    return ids.map(id => {
      const e = map.get(id)
      return `${id}|${e?.displayName}|${e?.image ? 1 : 0}|${e?.contextWindow || 0}|${e?.outputLimit || 0}|${(e?.efforts || []).join(',')}`
    }).join('\n')
  }

  currentModels(provider = PROVIDER_ID) {
    return this.orderedIds.map(id => this.toResolvedModelInfo(provider, this.entries.get(id), id))
  }

  async refreshModels(force = false) {
    if (this.refreshing) return this.refreshing
    const ttlMs = Math.max(10, Number(this.cfg.refreshSeconds || 30)) * 1000
    if (!force && this.lastSyncAt > 0 && Date.now() - this.lastSyncAt < ttlMs) {
      return this.currentModels(PROVIDER_ID)
    }
    this.refreshing = (async () => {
      const ctrl = new AbortController()
      const timer = setTimeout(() => ctrl.abort(), 15_000)
      try {
        const { res } = await openDirectHttp({
          url: `${this.baseUrl()}/models`,
          method: 'GET',
          headers: this.headers(),
          signal: ctrl.signal,
          connectTimeoutMs: 10_000,
          responseTimeoutMs: 15_000,
        })
        const text = await readAllText(res)
        if ((res.statusCode ?? 0) < 200 || (res.statusCode ?? 0) >= 300) {
          throw new Error(`HTTP ${res.statusCode}: ${text.slice(0, 200)}`)
        }
        const json = JSON.parse(text)
        const raw = Array.isArray(json?.data) ? json.data : []
        const nextMap = new Map()
        const nextIds = []
        for (const item of raw) {
          const entry = decodeModelEntry(item)
          if (entry && !nextMap.has(entry.id)) {
            nextMap.set(entry.id, entry)
            nextIds.push(entry.id)
          }
        }
        // Keep `default` first if present so picker surfaces Magpie's chosen model right at the top
        nextIds.sort((a, b) => (a === 'default' ? -1 : b === 'default' ? 1 : 0))
        this.entries = nextMap
        this.orderedIds = nextIds
        this.lastSyncAt = Date.now()
        this.lastError = ''

        const fp = this.fingerprintOf(nextMap, nextIds)
        if (fp !== this.lastFingerprint) {
          this.lastFingerprint = fp
          try { this.ctx.emit?.('llm/adapters-updated') } catch {}
          try { this.ctx.emit?.('llm/models-updated', PROVIDER_ID) } catch {}
        }
        await this.syncDefaultModelIfUnset()
      } catch (err) {
        this.lastError = describeError(err)
      } finally {
        clearTimeout(timer)
        this.refreshing = null
        this.notify()
      }
      return this.currentModels(PROVIDER_ID)
    })()
    return this.refreshing
  }

  async listModels(provider = PROVIDER_ID) {
    if (this.orderedIds.length === 0) {
      await this.refreshModels(true)
    } else {
      void this.refreshModels(false)
    }
    return this.currentModels(provider)
  }

  async resolveModel(provider, model) {
    if (this.orderedIds.length === 0) {
      await this.refreshModels(true)
    }
    const cleanId = String(model || '').startsWith(`${PROVIDER_ID}/`)
      ? String(model).slice(PROVIDER_ID.length + 1)
      : String(model || '')
    const entry = this.entries.get(cleanId)
    return this.toResolvedModelInfo(provider || PROVIDER_ID, entry, cleanId)
  }

  async prepareCall(provider, model, signal) {
    const info = await this.resolveModel(provider, model)
    return {
      model: info,
      stream: (options) => {
        const mergedSignal = signal && options?.signal
          ? AbortSignal.any([signal, options.signal])
          : (signal || options?.signal)
        return this.stream({ ...options, provider: provider || PROVIDER_ID, model: info.id, signal: mergedSignal })
      },
    }
  }

  async *stream(options) {
    const rawModel = String(options?.model ?? '')
    const modelId = rawModel.startsWith(`${PROVIDER_ID}/`)
      ? rawModel.slice(PROVIDER_ID.length + 1)
      : rawModel
    if (this.orderedIds.length === 0) {
      await this.refreshModels(true)
    }
    const entry = this.entries.get(modelId)
    const useResponses = requiresResponsesApi(entry?.nativeEndpoints)
    const endpoint = useResponses ? `${this.baseUrl()}/responses` : `${this.baseUrl()}/chat/completions`
    const firstMs = Math.max(15_000, Number(this.cfg.firstEventTimeoutMs || 300_000))
    const idleMs = Math.max(15_000, Number(this.cfg.idleTimeoutMs || 180_000))

    let payload
    try {
      payload = useResponses
        ? await buildResponsesBody(modelId, options, entry, this.attachments)
        : await buildChatCompletionsBody(modelId, options, entry, this.attachments)
    } catch (err) {
      yield { type: 'finish', reason: { kind: 'error', failure: classifyFailure(`Build request failed: ${describeError(err)}`) } }
      return
    }

    let conn
    try {
      conn = await openDirectHttp({
        url: endpoint,
        method: 'POST',
        headers: this.headers(),
        body: JSON.stringify(payload),
        signal: options?.signal,
        connectTimeoutMs: 25_000,
        responseTimeoutMs: firstMs,
      })
    } catch (err) {
      if (options?.signal?.aborted) {
        yield { type: 'finish', reason: { kind: 'aborted', failure: { code: 'ABORTED', message: 'Request aborted' } } }
        return
      }
      const desc = describeError(err)
      const hint = /ECONNREFUSED|ETIMEDOUT/.test(desc)
        ? '（请确认 Magpie 正在运行且已关闭电池优化）'
        : ''
      yield {
        type: 'finish',
        reason: { kind: 'error', failure: classifyFailure(`Magpie gateway unreachable: ${desc}${hint}`) },
      }
      return
    }

    const { res } = conn
    const status = res.statusCode ?? 0
    if (status < 200 || status >= 300) {
      const detail = await readAllText(res).catch(() => '')
      const retryAfterMs = parseRetryAfter(res.headers)
      yield {
        type: 'finish',
        reason: {
          kind: 'error',
          failure: classifyFailure(`Magpie HTTP ${status}: ${detail.slice(0, 500)}`, status, retryAfterMs),
        },
      }
      return
    }

    const writer = new BlockWriter()
    let sawToolCall = false
    let finishReason = ''

    try {
      if (useResponses) {
        const callIdsByItem = new Map()
        for await (const ev of readNodeSse(res, idleMs, options?.signal)) {
          if (ev.data === '[DONE]') break
          let json
          try { json = JSON.parse(ev.data) } catch { continue }
          const type = textOf(json?.type) || ev.event
          if (type === 'error' || type === 'response.failed') {
            const errObj = asRecord(json?.error) || asRecord(json?.response?.error)
            const msg = String(errObj?.message || errObj?.code || 'Upstream Responses error')
            yield { type: 'finish', reason: { kind: 'error', failure: classifyFailure(msg) } }
            return
          }
          if (type === 'response.output_text.delta' && typeof json.delta === 'string') {
            writer.text(json.delta)
          } else if (
            (type === 'response.reasoning_summary_text.delta' || type === 'response.reasoning_text.delta') &&
            typeof json.delta === 'string'
          ) {
            writer.reasoning(json.delta)
          } else if (type === 'response.output_item.added' && json?.item?.type === 'function_call') {
            sawToolCall = true
            const itemKey = String(json.item.id || json.output_index || '0')
            const callId = textOf(json.item.call_id) || textOf(json.item.id) || `call_${itemKey}`
            callIdsByItem.set(itemKey, callId)
            writer.tool(`resp:${itemKey}`, {
              id: callId,
              name: textOf(json.item.name),
              argumentsDelta: textOf(json.item.arguments) || '',
            })
          } else if (type === 'response.function_call_arguments.delta') {
            sawToolCall = true
            const itemKey = String(json.item_id || json.output_index || '0')
            writer.tool(`resp:${itemKey}`, {
              id: callIdsByItem.get(itemKey),
              argumentsDelta: textOf(json.delta) || '',
            })
          } else if (type === 'response.completed' || type === 'response.incomplete') {
            const u = asRecord(json?.response?.usage)
            if (u) {
              const input = numOf(u.input_tokens) ?? 0
              const output = numOf(u.output_tokens) ?? 0
              const cached = numOf(asRecord(u.input_tokens_details)?.cached_tokens)
              const reasoning = numOf(asRecord(u.output_tokens_details)?.reasoning_tokens)
              writer.usage = {
                inputTokens: cached === undefined ? input : Math.max(0, input - cached),
                outputTokens: output,
                ...(cached !== undefined ? { cacheReadTokens: cached } : {}),
                ...(reasoning !== undefined ? { reasoningTokens: reasoning } : {}),
              }
            }
            if (type === 'response.incomplete') finishReason = 'length'
          }
          for (const chunk of writer.drain()) yield chunk
        }
      } else {
        for await (const ev of readNodeSse(res, idleMs, options?.signal)) {
          if (ev.data === '[DONE]') break
          let json
          try { json = JSON.parse(ev.data) } catch { continue }
          const errObj = asRecord(json?.error)
          if (errObj) {
            const msg = String(errObj.message || errObj.code || 'Upstream error')
            yield { type: 'finish', reason: { kind: 'error', failure: classifyFailure(msg) } }
            return
          }
          const usage = asRecord(json?.usage)
          if (usage) {
            const prompt = numOf(usage.prompt_tokens) ?? numOf(usage.input_tokens)
            const completion = numOf(usage.completion_tokens) ?? numOf(usage.output_tokens)
            const cached = numOf(asRecord(usage.prompt_tokens_details)?.cached_tokens)
            const reasoning = numOf(asRecord(usage.completion_tokens_details)?.reasoning_tokens)
            if (prompt !== undefined || completion !== undefined) {
              writer.usage = {
                inputTokens: prompt === undefined ? 0 : (cached === undefined ? prompt : Math.max(0, prompt - cached)),
                outputTokens: completion ?? 0,
                ...(cached === undefined ? {} : { cacheReadTokens: cached }),
                ...(reasoning === undefined ? {} : { reasoningTokens: reasoning }),
              }
            }
          }
          const choice = asRecord((asArray(json?.choices) ?? [])[0])
          if (choice) {
            const delta = asRecord(choice.delta)
            if (delta) {
              const rText = textOf(delta.reasoning_content) ?? textOf(delta.reasoning)
              if (rText) writer.reasoning(rText)
              if (typeof delta.content === 'string') writer.text(delta.content)
              for (const [pos, rawCall] of (asArray(delta.tool_calls) ?? []).entries()) {
                const c = asRecord(rawCall)
                if (!c) continue
                sawToolCall = true
                const fn = asRecord(c.function)
                const idx = typeof c.index === 'number' ? c.index : pos
                writer.tool(`tool:${idx}`, {
                  id: textOf(c.id),
                  name: textOf(fn?.name),
                  argumentsDelta: textOf(fn?.arguments),
                })
              }
            }
            const fr = textOf(choice.finish_reason)
            if (fr) finishReason = fr
          }
          for (const chunk of writer.drain()) yield chunk
        }
      }

      if (finishReason === 'length' || finishReason === 'max_tokens') {
        writer.finish = { kind: 'max-tokens' }
      } else if (sawToolCall || finishReason === 'tool_calls' || finishReason === 'function_call') {
        writer.finish = { kind: 'tool-calls' }
      } else {
        writer.finish = { kind: 'stop' }
      }
      for (const chunk of writer.finalize()) yield chunk
    } catch (err) {
      if (options?.signal?.aborted) {
        yield { type: 'finish', reason: { kind: 'aborted', failure: { code: 'ABORTED', message: 'Request aborted' } } }
        return
      }
      yield {
        type: 'finish',
        reason: { kind: 'error', failure: classifyFailure(`Magpie stream failed: ${describeError(err)}`) },
      }
    }
  }
}

export function apply(ctx, options = {}) {
  const adapter = new MagpieBridgeAdapter(ctx, options)
  const handle = ctx.llm.registerAdapter([PROVIDER_ID], adapter)

  // Optional attachment store for multimodal image input
  ctx.inject?.(['attachment'], attCtx => {
    adapter.attachments = attCtx.attachment
    return () => { adapter.attachments = undefined }
  })

  // Optional DSH Go default-model service: keeps DSH Go synced with Magpie's selected model
  // unless the user explicitly chose/pinned another default model inside DSH Go.
  ctx.inject?.(['agentDefaultModel'], admCtx => {
    adapter.defaultModelService = admCtx.agentDefaultModel
    void adapter.syncDefaultModelIfUnset()
    return () => { adapter.defaultModelService = undefined }
  })

  void adapter.refreshModels(true)
  const intervalMs = Math.max(15, Number(options.refreshSeconds || 30)) * 1000
  const timer = setInterval(() => void adapter.refreshModels(false), intervalMs)
  if (typeof timer.unref === 'function') timer.unref()

  ctx.effect(() => () => {
    clearInterval(timer)
    if (typeof handle === 'function') handle()
    else handle?.dispose?.()
  })

  ctx.inject?.(['dshGo'], dshCtx => {
    dshCtx.dshGo.panel('magpie-bridge', {
      view: (_scope, caps) => {
        const isEn = String(caps?.locale || '').startsWith('en')
        return {
          type: 'stack',
          title: 'Magpie',
          children: [
            {
              type: 'keyValue',
              items: [
                [isEn ? 'Status' : '状态', { $bind: isEn ? 'statusEn' : 'statusZh' }],
                [isEn ? 'Gateway' : '网关地址', { $bind: 'baseUrl' }],
                [isEn ? 'Models' : '可用模型', { $bind: 'modelCount' }],
                [isEn ? 'Default' : '默认模型', { $bind: 'defaultModel' }],
              ],
            },
            {
              type: 'actions',
              items: [
                {
                  label: isEn ? 'Refresh models' : '刷新模型列表',
                  action: 'refresh',
                  style: 'primary',
                },
              ],
            },
          ],
        }
      },
      data: (_scope, emit) => {
        emit(adapter.snapshot())
        return adapter.subscribe(snap => emit(snap))
      },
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
