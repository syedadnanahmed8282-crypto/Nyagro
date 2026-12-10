# Nyagro (ন্যগ্রোধ)

Private, client-side-encrypted cloud drive that uses Telegram as storage. Early development.

## Status (drop 1)
- Done and unit-tested on a JVM: AES-256-GCM frame/chunk encryption, key hierarchy, recovery key, Argon2id, key wrap.
- Done, not yet run on a device: splash, recovery-key screen, Keystore vault.
- Not built yet: Telegram (TDLib), upload/download engine, file manager, gallery, notes, players.

## Updates by zip
Put a `*.zip` in the repo root and push. CI extracts it to the same paths, deletes the zip, commits, builds the APK.
A zip may contain `_delete.txt` (one path per line) to remove files. `.github/workflows/` is never touched by zips.
Artifacts of each run: `nyagro-debug-apk` and `build-log`.
