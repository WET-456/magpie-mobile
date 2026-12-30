# dsh-magpie-bridge

Ultra-lightweight zero-dependency Cordis plugin (`v0.3.0`) connecting **DSH Go** directly to your **Magpie Mobile** gateway (`http://127.0.0.1:3425/v1` or remote Magpie).

## Highlights
- Direct keep-alive `node:http` / `node:https` sockets with IPv4 loopback fast path and transparent zero-backoff stale-socket replay (bypasses Android proxy env vars and undici timeouts).
- Zero-churn SSE streaming parser (native socket idle timeout + fast-path `\n\n` boundary scan) and precomputed model metadata for minimal TTFT & CPU overhead.
- Imports full model metadata from `/v1/models`: reasoning effort ladders (`none`..`ultra`), context windows, output budgets, parallel multimodal image resolution, and automatic `/v1/responses` vs `/v1/chat/completions` routing.
- Automatically follows Magpie Mobile's selected default model via `agentDefaultModel` while honoring any explicit default model override set inside DSH Go.
- Android 17+ safe: export the pre-configured `.tgz` from Magpie Mobile and install via **DSH Go → 插件 → 从文件安装**.
