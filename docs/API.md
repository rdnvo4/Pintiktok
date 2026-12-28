# Pintiktok API contract (v1)

## Authentication
All profile/device/log calls require a Supabase Auth user access token. Client headers:
- `apikey: <anon-or-publishable-key>`
- `Authorization: Bearer <user-access-token>`
- `Content-Type: application/json`

Never ship a `service_role` key in Android or Electron.

## Shared config
- `GET /rest/v1/config_profiles?id=eq.{profileId}&select=id,name,config,revision,updated_at`
- `POST /rest/v1/config_profiles` with `Prefer: resolution=merge-duplicates,return=representation`
- `PATCH /rest/v1/config_profiles?id=eq.{profileId}` for controlled updates; increment `revision` and set `updated_at`.
- `GET /rest/v1/config_profiles?select=id,name,revision,updated_at`

The canonical document is `shared/config.schema.json`. Defaults must keep `safety.dryRun=true`.

## Device registry
- `POST /rest/v1/devices` to register `{device_name, platform}`.
- `PATCH /rest/v1/devices?id=eq.{deviceId}` to update `last_seen_at`.

## Single-controller lease
- `POST /rest/v1/rpc/acquire_control_lease` body:
  `{ "p_profile_id":"<uuid>", "p_device_id":"<uuid>", "p_ttl_seconds":45 }`
- `POST /rest/v1/rpc/release_control_lease` body:
  `{ "p_profile_id":"<uuid>", "p_device_id":"<uuid>" }`

The lease is a coordination guard, not proof that TikTok's own state is correct. A device must re-read the LIVE UI and verify the target before any permitted action. If lease acquisition fails, remain monitor-only.

## Activity logs
- `POST /rest/v1/activity_logs` with `event_type`, `severity`, `message`, optional `profile_id`, `device_id`, and `details`.
- `GET /rest/v1/activity_logs?profile_id=eq.{profileId}&order=created_at.desc&limit=100`

## Conflict rules
- Treat config `revision` as optimistic concurrency metadata.
- If a newer revision exists, stop and reload before proceeding.
- Never merge concurrent product identity changes silently.
- Device lease expires after 45 seconds by default; renew periodically while controlling.
- Release lease on STOP, app shutdown, CAPTCHA, UI uncertainty or permission loss.
