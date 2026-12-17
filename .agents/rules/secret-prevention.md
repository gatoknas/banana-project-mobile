---
trigger: always_on
description: Prevent signing keystores, local.properties, credentials, and hardcoded secrets from being committed or exposed.
---

# Sensitive Data & Secret Prevention (Android Mobile)

- **Zero hardcoded credentials:** Never embed API keys, OAuth secrets, passwords, or private keys in Kotlin sources, `BuildConfig`, XML resources, issues, or PRs.
- **Forbidden local files:** Keep `local.properties`, `*.keystore`, `*.jks`, `google-services.json`, and real `.env*` files git-ignored and unread by agents.
- **Deterministic enforcement:** Secret scanning runs via `scripts/secret_scanner.py` in pre-commit (`lefthook`) and agent `PreToolUse` hooks/plugins. If blocked, unstage with `git restore --staged <file>` and remove the secret.
