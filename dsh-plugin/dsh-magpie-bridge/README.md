# dsh-magpie-bridge

Lightweight zero-dependency Cordis plugin that bridges **DSH Go** directly to your local **Magpie Mobile** gateway (`http://127.0.0.1:3425/v1`).

## Features
- Uses direct `node:http` / `node:https` IPv4 loopback sockets (bypassing Android proxy env vars and undici's 10s connect timeout).
- Imports full model metadata from Magpie `/v1/models`: reasoning effort ladders (`none` / `minimal` / `low` / `medium` / `high` / `xhigh` / `max` / `ultra`), context windows, output budgets, image vision input, and native `/v1/responses` vs `/v1/chat/completions` routing.
- Automatically follows Magpie Mobile's selected default model via `agentDefaultModel`, while respecting any explicit default model override set inside DSH Go.
- Works cleanly on Android 17+ without any cross-app filesystem writes — simply export the pre-configured `.tgz` from Magpie Mobile and install via **DSH Go → 插件 → 从文件安装**.
