# Changing the Anam API key

Anam renders the lip-synced video calls. Avatars and voices in Anam belong to the
account that owns the API key, so what you must do depends on whether the new key
is from the **same** Anam account (rotated key) or a **different** one.

## Quick path

1. Put the new key in your `.dev.vars` (`backend/.dev.vars` or repo-root `.dev.vars`):
   `ANAM_API_KEY="..."`
2. Dry run, then run for real:

   ```sh
   node backend/scripts/rotate-anam-key.mjs --new-account --dry-run
   node backend/scripts/rotate-anam-key.mjs --new-account
   ```

   Use `--same-account` instead for a rotated key from the same account.
3. Before a demo, have each person launch one video call so their avatar and voice
   are built under the new account ahead of time (otherwise the first call waits
   for it).

Needs: `pnpm --dir backend install` and `cf login` with access to the Cloudflare account.

## What the script does

| Step | Same account | New account |
| --- | --- | --- |
| Check the key against `GET api.anam.ai/v1/avatars` | ✓ | ✓ |
| Check the optional fallback `ANAM_AVATAR_ID` / `ANAM_VOICE_ID`; upload only those that exist under the new key | ✓ | ✓ |
| Upload `ANAM_API_KEY` as a Worker secret (one at a time, so other production secrets stay untouched) | ✓ | ✓ |
| Clear per-user Anam ids in D1 (`avatar_clones.anam_*`, `voice_clones.anam_*`) | – | ✓ |
| Check `https://fish.unexcellent.com/api/health` | ✓ | ✓ |

Secret values are never printed.

## Why the D1 reset matters (new account)

Each person's Anam avatar (from their face photo) and Anam voice (imported from
their ElevenLabs clone, if `ANAM_IMPORT_VOICES=1`) are created automatically and their
ids are stored in D1 as `ready`. The backend trusts `ready`, so ids from the old
account would make every render fail. After the reset, the next launch re-creates them
under the new account. Face photos and ElevenLabs clones are not touched.

Run `--new-account` **once, right at the switch**. It clears all Anam ids, so a later run
also throws away avatars already rebuilt with the new key (harmless, but they get
rebuilt again).

## Things you don't need to do

- **Fallback ids**: `ANAM_AVATAR_ID` / `ANAM_VOICE_ID` are optional. The avatar fallback
  is only used for `ANAM_OWNER_EMAIL` when their own avatar fails. A stale fallback
  avatar only causes a logged error before the call rings as audio.
- **Redeploying code**: secrets apply without a code deploy.
- **Pre-rendered Uni crew calls**: finished videos are stored in KV and keep playing.

## If Anam fails

A video call with no rendered video rings as a **normal audio call** with the cloned
voice. It never falls back to showing the face photo. Check the reason with
`pnpm --dir backend exec wrangler tail hackyourmates-backend` (look for `[lipsync]` and
`[anam]` lines).

## Manual equivalent

```sh
export CLOUDFLARE_ACCOUNT_ID=1b656205ab6ad6920588f2b70b067015
cd backend
node_modules/.bin/cf workers secrets update ANAM_API_KEY --script-name hackyourmates-backend --type secret_text --text "<new key>"
# new account only:
node_modules/.bin/cf d1 query 4bdcf02a-f7e1-4a5f-bd4d-9ff1c7ca93d2 --sql "UPDATE avatar_clones SET anam_avatar_id=NULL, anam_status='none', anam_updated_at=NULL;"
node_modules/.bin/cf d1 query 4bdcf02a-f7e1-4a5f-bd4d-9ff1c7ca93d2 --sql "UPDATE voice_clones SET anam_voice_id=NULL, anam_voice_status='none', anam_updated_at=NULL;"
```

Prefer this per-secret update over `cf deploy --secrets-file` for a key change: production
has secrets that are not in `.dev.vars` (for example `FCM_SERVICE_ACCOUNT`,
`ANAM_IMPORT_VOICES`), and a single-secret update can't touch them.
