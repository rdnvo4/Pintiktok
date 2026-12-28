# Supabase setup
1. Create a Supabase project.
2. Open SQL Editor and run `migrations/001_init.sql`.
3. Enable Email OTP or another supported Auth provider.
4. Android and Electron must sign in as the same user to share profiles.
5. Put only the project URL and anon/publishable key in client configuration. Never put `service_role` in client code.
6. RLS restricts profiles, devices and logs to `auth.uid()`. Control lease RPCs enforce one active controller per profile.
7. Configure backups and review Supabase Auth redirect URLs before release.

The starter does not include a login UI yet. Do not disable RLS to make the prototype work.
