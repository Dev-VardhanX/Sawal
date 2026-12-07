# Security Review — Sawal

Reviewed against the local Supabase catalog (`migrations 01` through `16`, verified via `npx supabase db reset` and `npx supabase test db` including `05_api_grants.test.sql` and `12_security_baseline.test.sql`).

## 1. Public Tables, RLS, and Least-Privilege GRANTs

All 10 tables in `public` have Row Level Security (`rls_enabled = true`). `anon` and `PUBLIC` hold **zero** table privileges across the entire `public` schema.

| Table | `authenticated` GRANTs | RLS Policies & Scope |
|---|---|---|
| `profiles` | `SELECT` | `profiles_select_own_or_admin`: caller row (`id = auth.uid()`) or active admin (`private.is_active_admin()`). Writes go strictly through `security definer` RPCs (`complete_profile`, `request_faculty`, `review_faculty`, `set_role`) and auth trigger `private.handle_new_user()`. |
| `subjects` | `SELECT, INSERT, UPDATE, DELETE` | `subjects_select_active` (active users see non-archived; faculty/admin see all), `subjects_insert_faculty_or_admin` (`created_by = auth.uid()`), `subjects_update_owner_or_admin` (owner faculty or admin), `subjects_delete_admin_only` (admin only). |
| `units` | `SELECT, INSERT, UPDATE, DELETE` | `units_select_active` (active users if parent subject not archived; faculty/admin all), `units_insert_faculty_or_admin` (faculty on non-archived subject, or admin), `units_update_faculty_or_admin` (active faculty/admin — shared unit bank curation), `units_delete_admin_only` (admin only). |
| `quiz_questions` | `SELECT` | `quiz_questions_select_staff_only`: admins or active faculty (`removed = false` or author). Students never query `quiz_questions` directly; writes go via `create_question`, `update_question`, `remove_question`. |
| `quiz_options` | `SELECT` | `quiz_options_select_staff_only`: admins or active faculty on visible/own questions. Students receive options strictly without answer flags via `start_attempt` / `get_attempt_review`. |
| `quiz_answer_keys` | `SELECT` | `quiz_answer_keys_select_owner_or_admin`: active admins or question author (`created_by = auth.uid()`). Never readable by students or non-author faculty. |
| `quizzes` | `SELECT` | `quizzes_select_published_or_owner_or_admin`: active users see `published` quizzes; faculty see own drafts/quizzes; admins see all. Writes go via `create_quiz`, `update_quiz`, `set_quiz_status`, `delete_quiz`. |
| `quiz_quiz_questions` | `SELECT` | `quiz_quiz_questions_select_visible`: owner faculty, admin, or active user on `published` quizzes with active (`removed = false`) questions (mapping only; no text/keys). |
| `quiz_attempts` | `SELECT` | `quiz_attempts_select_owner_faculty_or_admin`: student own row (`user_id = auth.uid()`), quiz owner faculty, or active admin. Writes strictly via `start_attempt`, `show_question`, `save_answer`, `log_violation`, `submit_attempt`. |
| `quiz_attempt_questions` | `SELECT` | `quiz_attempt_questions_select_owner_faculty_or_admin`: student own attempt, quiz owner faculty, or active admin. Writes strictly via attempt RPCs. |

## 2. Database Functions (`public` and `private`)

- **`public` RPCs (25 functions):**
  - Profile/admin: `complete_profile`, `request_faculty`, `review_faculty`, `set_role`.
  - Question bank & subjects: `create_question`, `update_question`, `remove_question`, `merge_subjects`.
  - Quiz builder & timing: `create_quiz`, `update_quiz`, `set_quiz_status`, `delete_quiz`, `get_server_time`.
  - Attempt & grading: `start_attempt`, `show_question`, `save_answer`, `check_answer`, `log_violation`, `submit_attempt`.
  - Review, results & leaderboard: `get_attempt_review`, `list_my_attempts`, `get_leaderboard`, `get_quiz_results`, `get_quiz_summary`, `get_question_stats`.
  - All 25 are `SECURITY DEFINER`, pin `search_path = ''`, verify `auth.uid()` + role/status internally, revoke `EXECUTE` from `PUBLIC` and `anon`, and grant `EXECUTE` only to `authenticated`.
- **`public` trigger function (`public.set_updated_at()`):**
  - Previously created in `20261206000001` without explicit `REVOKE`, leaving default `PUBLIC`/`anon` `EXECUTE` privilege.
  - **Fixed in `20261206000016_security_hardening.sql`:** revoked `EXECUTE` on `public.set_updated_at()` from `public, anon, authenticated` and revoked default `EXECUTE` on future `public` schema functions created by `postgres`.
- **`private` schema functions (16 functions):**
  - RLS predicates `is_active_user()`, `is_active_faculty()`, `is_active_admin()`, `is_question_active(uuid)` are `SECURITY DEFINER`, `search_path = ''`, executable by `authenticated` only (called by RLS policies).
  - Internal trigger and validation/serialization helpers (`handle_new_user`, `normalize_subject_fields`, `normalize_unit_fields`, `grade_and_finalize_attempt`, `compute_live_attempt_deadline`, `format_initials`, `serialize_*`, `validate_*`) are completely revoked from `public`, `anon`, and `authenticated`.

## 3. Storage Buckets & Policies

- Bucket `question-images`: `public = true` (needed so `Coil` renders unauthenticated image URLs using unguessable UUID paths `{faculty_uid}/{question_uuid}.{ext}`), `file_size_limit = 307200` (300 KB), `allowed_mime_types = ['image/jpeg', 'image/png', 'image/webp']`.
- `storage.objects` policies:
  - `question_images_public_read` (`SELECT`, `public`): `bucket_id = 'question-images'`.
  - `question_images_insert_faculty_or_admin` (`INSERT`, `authenticated`): faculty restricted to own `{auth.uid()}/{uuid}.{ext}` path; admins allowed `{uuid}/{uuid}.{ext}`.
  - `question_images_update_owner_or_admin` (`UPDATE`, `authenticated`): owner faculty (with UUID path check) or active admin.
  - `question_images_delete_owner_or_admin` (`DELETE`, `authenticated`): owner faculty prefix or active admin.

## 4. Client & Build Security Invariants

- **Release configuration separation:** release builds (`assembleRelease`, `bundleRelease`) never read `local.properties` and require `SAWAL_PROD_SUPABASE_URL`, `SAWAL_PROD_SUPABASE_ANON_KEY`, `SAWAL_PROD_GOOGLE_WEB_CLIENT_ID`, and release keystore properties (`SAWAL_KEYSTORE_PATH`, `SAWAL_KEYSTORE_ALIAS`, `SAWAL_KEYSTORE_PASSWORD`, `SAWAL_KEY_PASSWORD`) at assembly time.
- **Cleartext traffic & debug flags:** release manifest enforces `usesCleartextTraffic="false"` (`ManifestSecurityTest`) and R8 minification/shrinking (`isMinifyEnabled = true`, `isShrinkResources = true`).
- **Telemetry & logging:** Crashlytics is enabled in release builds only (`!BuildConfig.DEBUG`), attaches only opaque Supabase user UUID + role + app version, and is never invoked for user validation, connectivity errors, or quiz content. Zero `android.util.Log` calls remain in production source.
