# Nyagro (ন্যগ্রোধ)

Private, client-side-encrypted cloud drive that uses Telegram as storage. Early development.

## Status (drop 2)
- Unit-tested on a JVM: AES-256-GCM frame/chunk encryption, key hierarchy, recovery key, Argon2id, key wrap.
- Built in CI, not yet run on a device: splash, recovery-key screen, Keystore vault, TDLib login (phone, code, 2FA).
- Not built yet: storage channel, upload/download engine, file manager, gallery, notes, players.

## Telegram keys
Create `TG_API_ID` and `TG_API_HASH` under Settings, Secrets and variables, Actions. Never commit them.

## TDLib
CI builds TDLib from source with the official scripts and caches it. Put a commit hash in `ci/TDLIB_COMMIT` to pin it.

## Updates by zip
Put a `*.zip` in the repo root and push. CI extracts it to the same paths, deletes the zip, commits, builds the APK.
A zip may contain `_delete.txt` (one path per line) to remove files. `.github/workflows/` is never touched by zips.
Artifacts of each run: `nyagro-debug-apk` and `build-log`.
