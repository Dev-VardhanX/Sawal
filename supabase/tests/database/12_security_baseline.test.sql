-- Test 12: Automated security baseline invariants for tables, grants, functions, and storage.
begin;
set local search_path = public, extensions;

select plan(8);

-- 1. Every table in public must have RLS enabled.
select is(
    (
        select count(*)::bigint
        from pg_class c
        join pg_namespace n on n.oid = c.relnamespace
        where n.nspname = 'public'
          and c.relkind in ('r', 'p')
          and c.relrowsecurity = false
    ),
    0::bigint,
    'Every table in public schema has RLS enabled'
);

-- 2. anon must have ZERO privileges on any table in public.
select is(
    (
        select count(*)::bigint
        from pg_class c
        join pg_namespace n on n.oid = c.relnamespace
        where n.nspname = 'public'
          and c.relkind in ('r', 'p')
          and has_table_privilege(
              'anon',
              c.oid,
              'SELECT, INSERT, UPDATE, DELETE, TRUNCATE, REFERENCES, TRIGGER'
          )
    ),
    0::bigint,
    'anon has no privileges on any public table'
);

-- 3. PUBLIC pseudo-role must have ZERO privileges on any table in public.
select is(
    (
        select count(*)::bigint
        from pg_class c
        join pg_namespace n on n.oid = c.relnamespace
        where n.nspname = 'public'
          and c.relkind in ('r', 'p')
          and has_table_privilege(
              'public',
              c.oid,
              'SELECT, INSERT, UPDATE, DELETE, TRUNCATE, REFERENCES, TRIGGER'
          )
    ),
    0::bigint,
    'PUBLIC has no privileges on any public table'
);

-- 4. No function in public is executable by anon.
select is(
    (
        select count(*)::bigint
        from pg_proc p
        join pg_namespace n on n.oid = p.pronamespace
        where n.nspname = 'public'
          and p.prokind = 'f'
          and has_function_privilege('anon', p.oid, 'EXECUTE')
    ),
    0::bigint,
    'No function in public schema is executable by anon'
);

-- 5. No function in public is executable by PUBLIC.
select is(
    (
        select count(*)::bigint
        from pg_proc p
        join pg_namespace n on n.oid = p.pronamespace
        where n.nspname = 'public'
          and p.prokind = 'f'
          and has_function_privilege('public', p.oid, 'EXECUTE')
    ),
    0::bigint,
    'No function in public schema is executable by PUBLIC'
);

-- 6. No function in private is executable by anon or PUBLIC.
select is(
    (
        select count(*)::bigint
        from pg_proc p
        join pg_namespace n on n.oid = p.pronamespace
        where n.nspname = 'private'
          and p.prokind = 'f'
          and (
              has_function_privilege('anon', p.oid, 'EXECUTE')
              or has_function_privilege('public', p.oid, 'EXECUTE')
          )
    ),
    0::bigint,
    'No function in private schema is executable by anon or PUBLIC'
);

-- 7. Every SECURITY DEFINER function in public/private explicitly sets search_path.
select is(
    (
        select count(*)::bigint
        from pg_proc p
        join pg_namespace n on n.oid = p.pronamespace
        where n.nspname in ('public', 'private')
          and p.prokind = 'f'
          and p.prosecdef = true
          and not exists (
              select 1
              from unnest(coalesce(p.proconfig, '{}'::text[])) cfg
              where cfg like 'search_path=%'
          )
    ),
    0::bigint,
    'Every SECURITY DEFINER function in public and private pins search_path'
);

-- 8. question-images bucket restricts size to <= 307200 bytes and image MIME types only.
select ok(
    exists (
        select 1
        from storage.buckets b
        where b.id = 'question-images'
          and b.file_size_limit = 307200
          and b.allowed_mime_types = array['image/jpeg', 'image/png', 'image/webp']
    ),
    'question-images bucket enforces 300 KB cap and image-only MIME allowlist'
);

select * from finish();
rollback;
