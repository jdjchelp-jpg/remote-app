/*
# Remote Profiles for Universal TV Remote web app

1. Purpose
   This app is a Material 3 Expressive remote-control UI for TVs and streaming
   sticks. Users create "Remote Profiles" (e.g. "Samsung Living Room TV") that
   remember how to connect to and control each device.

2. New Tables
   - `remote_profiles`
     - `id` (uuid, primary key)
     - `name` (text, not null) — user-facing profile name
     - `brand` (text, not null) — device brand key (samsung-legacy, samsung-tizen, androidtv, fireos, vega, sony, lg, appletv, roku, vizio)
     - `driver_key` (text, not null) — protocol driver used to control the device
     - `model` (text) — optional model string, e.g. UN43J5200AFXZA
     - `ip_address` (text) — last connected IP
     - `layout` (text, not null, default 'compact') — 'compact' or 'classic'
     - `connection_state` (text, not null, default 'disconnected')
     - `diagnostics` (jsonb, not null, default '[]') — last Connection Doctor stage results
     - `paired` (boolean, not null, default false)
     - `notes` (text) — free-form user notes
     - `created_at` (timestamp)

3. Security
   - Single-tenant app with no sign-in; all data is intentionally shared.
   - Enable RLS on `remote_profiles`.
   - Grant SELECT/INSERT/UPDATE/DELETE to `anon` + `authenticated` (Data API access).
   - Four separate CRUD policies scoped `TO anon, authenticated` using `(true)` —
     intentional public data because the app has no auth model.

4. Notes
   - No destructive operations; table is created idempotently.
*/

CREATE TABLE IF NOT EXISTS remote_profiles (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  name text NOT NULL,
  brand text NOT NULL,
  driver_key text NOT NULL,
  model text,
  ip_address text,
  layout text NOT NULL DEFAULT 'compact',
  connection_state text NOT NULL DEFAULT 'disconnected',
  diagnostics jsonb NOT NULL DEFAULT '[]'::jsonb,
  paired boolean NOT NULL DEFAULT false,
  notes text,
  created_at timestamptz NOT NULL DEFAULT now()
);

ALTER TABLE remote_profiles ENABLE ROW LEVEL SECURITY;

GRANT SELECT, INSERT, UPDATE, DELETE ON remote_profiles TO anon, authenticated;

DROP POLICY IF EXISTS "Anyone can view remote profiles" ON remote_profiles;
CREATE POLICY "Anyone can view remote profiles"
ON remote_profiles FOR SELECT
TO anon, authenticated
USING (true);

DROP POLICY IF EXISTS "Anyone can create remote profiles" ON remote_profiles;
CREATE POLICY "Anyone can create remote profiles"
ON remote_profiles FOR INSERT
TO anon, authenticated
WITH CHECK (true);

DROP POLICY IF EXISTS "Anyone can update remote profiles" ON remote_profiles;
CREATE POLICY "Anyone can update remote profiles"
ON remote_profiles FOR UPDATE
TO anon, authenticated
USING (true)
WITH CHECK (true);

DROP POLICY IF EXISTS "Anyone can delete remote profiles" ON remote_profiles;
CREATE POLICY "Anyone can delete remote profiles"
ON remote_profiles FOR DELETE
TO anon, authenticated
USING (true);