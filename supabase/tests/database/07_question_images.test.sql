-- Test 07: S5 storage bucket/policies for question-images, path-only image_url,
--          optional body with image, tightened limits, remove_question RPC,
--          and revoked direct UPDATE on quiz_questions.
begin;
set local search_path = public, extensions;

select plan(25);

create function pg_temp.create_auth_user(p_id uuid, p_email text)
returns void
language plpgsql
as $$
begin
    insert into auth.users (
        instance_id, id, aud, role, email, encrypted_password,
        email_confirmed_at, raw_app_meta_data, raw_user_meta_data,
        created_at, updated_at
    )
    values (
        '00000000-0000-0000-0000-000000000000',
        p_id,
        'authenticated',
        'authenticated',
        p_email,
        '',
        now(),
        '{"provider":"email","providers":["email"]}'::jsonb,
        '{}'::jsonb,
        now(),
        now()
    );
end;
$$;

-- Seed users: student, pending faculty, faculty1, faculty2, admin
select pg_temp.create_auth_user('11111111-1111-1111-1111-111111111701', 's7_student@college.edu');
select pg_temp.create_auth_user('11111111-1111-1111-1111-111111111702', 's7_pending@college.edu');
select pg_temp.create_auth_user('11111111-1111-1111-1111-111111111703', 's7_fac1@college.edu');
select pg_temp.create_auth_user('11111111-1111-1111-1111-111111111704', 's7_fac2@college.edu');
select pg_temp.create_auth_user('11111111-1111-1111-1111-111111111705', 's7_admin@college.edu');

update public.profiles
set role = 'student', status = 'active', name = 'S7 Student', branch = 'CSE', year = 2, section = 'A', college_roll = 'S7-001'
where id = '11111111-1111-1111-1111-111111111701';

update public.profiles
set role = 'faculty', status = 'pending', name = 'S7 Pending', department = 'CSE'
where id = '11111111-1111-1111-1111-111111111702';

update public.profiles
set role = 'faculty', status = 'active', name = 'S7 Fac1', department = 'CSE'
where id = '11111111-1111-1111-1111-111111111703';

update public.profiles
set role = 'faculty', status = 'active', name = 'S7 Fac2', department = 'CSE'
where id = '11111111-1111-1111-1111-111111111704';

update public.profiles
set role = 'admin', status = 'active', name = 'S7 Admin'
where id = '11111111-1111-1111-1111-111111111705';

insert into public.subjects (id, branch, year, semester, name, created_by)
values ('22222222-2222-2222-2222-222222222701', 'CSE', 2, 3, 'Discrete Math S7', '11111111-1111-1111-1111-111111111703');

insert into public.units (id, subject_id, name, position)
values ('22222222-2222-2222-2222-222222222711', '22222222-2222-2222-2222-222222222701', 'Logic', 0);

-- 1. Bucket metadata matches spec
select is(
    (
        select public::text || '|' || file_size_limit::text || '|' || array_to_string(allowed_mime_types, ',')
        from storage.buckets
        where id = 'question-images'
    ),
    'true|307200|image/jpeg,image/png,image/webp',
    'Bucket question-images is public read, 300 KB limit, JPEG/PNG/WebP only'
);

-- 2. Student cannot upload to question-images
set local role authenticated;
select set_config(
    'request.jwt.claims',
    '{"sub":"11111111-1111-1111-1111-111111111701","role":"authenticated"}',
    true
);
select throws_ok(
    $$insert into storage.objects (bucket_id, name, owner) values ('question-images', '11111111-1111-1111-1111-111111111701/aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaa1.jpg', '11111111-1111-1111-1111-111111111701')$$,
    '42501',
    null,
    'Student cannot insert into question-images bucket'
);

-- 3. Pending faculty cannot upload to question-images
select set_config(
    'request.jwt.claims',
    '{"sub":"11111111-1111-1111-1111-111111111702","role":"authenticated"}',
    true
);
select throws_ok(
    $$insert into storage.objects (bucket_id, name, owner) values ('question-images', '11111111-1111-1111-1111-111111111702/aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaa2.jpg', '11111111-1111-1111-1111-111111111702')$$,
    '42501',
    null,
    'Pending faculty cannot insert into question-images bucket'
);

-- 4. Active faculty cannot upload under another user's prefix
select set_config(
    'request.jwt.claims',
    '{"sub":"11111111-1111-1111-1111-111111111703","role":"authenticated"}',
    true
);
select throws_ok(
    $$insert into storage.objects (bucket_id, name, owner) values ('question-images', '11111111-1111-1111-1111-111111111704/aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaa3.jpg', '11111111-1111-1111-1111-111111111703')$$,
    '42501',
    null,
    'Active faculty cannot upload under another user prefix'
);

-- 5. Active faculty cannot upload invalid non-UUID filename path
select throws_ok(
    $$insert into storage.objects (bucket_id, name, owner) values ('question-images', '11111111-1111-1111-1111-111111111703/not-a-uuid.jpg', '11111111-1111-1111-1111-111111111703')$$,
    '42501',
    null,
    'Active faculty cannot upload with invalid non-UUID object name'
);

-- 6. Active faculty CAN upload under their own {user_id}/{uuid}.jpg prefix
select lives_ok(
    $$insert into storage.objects (bucket_id, name, owner) values ('question-images', '11111111-1111-1111-1111-111111111703/aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaa4.jpg', '11111111-1111-1111-1111-111111111703')$$,
    'Active faculty can insert under their own user_id/{uuid}.ext prefix'
);

-- Seed a second object owned by fac1 for admin deletion test
select lives_ok(
    $$insert into storage.objects (bucket_id, name, owner) values ('question-images', '11111111-1111-1111-1111-111111111703/aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaa5.jpg', '11111111-1111-1111-1111-111111111703')$$,
    'Active faculty can upload a second image under own prefix'
);

-- 7 & 8. Another active faculty (fac2) cannot update or delete fac1's object
reset role;
do $$
declare
    v_cnt integer;
begin
    perform set_config('storage.allow_delete_query', 'true', true);
    perform set_config(
        'request.jwt.claims',
        '{"sub":"11111111-1111-1111-1111-111111111704","role":"authenticated"}',
        true
    );
    set local role authenticated;

    update storage.objects
    set metadata = '{"tampered":true}'::jsonb
    where bucket_id = 'question-images'
      and name = '11111111-1111-1111-1111-111111111703/aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaa4.jpg';
    get diagnostics v_cnt = row_count;
    perform set_config('test.fac2_upd', v_cnt::text, true);

    delete from storage.objects
    where bucket_id = 'question-images'
      and name = '11111111-1111-1111-1111-111111111703/aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaa4.jpg';
    get diagnostics v_cnt = row_count;
    perform set_config('test.fac2_del', v_cnt::text, true);
end $$;

select is(
    current_setting('test.fac2_upd')::integer,
    0,
    'Other faculty cannot update another faculty object in question-images'
);
select is(
    current_setting('test.fac2_del')::integer,
    0,
    'Other faculty cannot delete another faculty object in question-images'
);

-- 9. Owner (fac1) CAN delete own object
reset role;
do $$
declare
    v_cnt integer;
begin
    perform set_config('storage.allow_delete_query', 'true', true);
    perform set_config(
        'request.jwt.claims',
        '{"sub":"11111111-1111-1111-1111-111111111703","role":"authenticated"}',
        true
    );
    set local role authenticated;

    delete from storage.objects
    where bucket_id = 'question-images'
      and name = '11111111-1111-1111-1111-111111111703/aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaa4.jpg';
    get diagnostics v_cnt = row_count;
    perform set_config('test.owner_del', v_cnt::text, true);
end $$;

select is(
    current_setting('test.owner_del')::integer,
    1,
    'Owner active faculty can delete their own object in question-images'
);

-- 10. Admin CAN delete any user's object
reset role;
do $$
declare
    v_cnt integer;
begin
    perform set_config('storage.allow_delete_query', 'true', true);
    perform set_config(
        'request.jwt.claims',
        '{"sub":"11111111-1111-1111-1111-111111111705","role":"authenticated"}',
        true
    );
    set local role authenticated;

    delete from storage.objects
    where bucket_id = 'question-images'
      and name = '11111111-1111-1111-1111-111111111703/aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaa5.jpg';
    get diagnostics v_cnt = row_count;
    perform set_config('test.admin_del', v_cnt::text, true);
end $$;

select is(
    current_setting('test.admin_del')::integer,
    1,
    'Active admin can delete any object in question-images'
);

-- 11. Image-only question succeeds via create_question and stores null body
select set_config(
    'request.jwt.claims',
    '{"sub":"11111111-1111-1111-1111-111111111703","role":"authenticated"}',
    true
);
reset role;
do $$
declare
    v_q jsonb;
    v_q2 jsonb;
begin
    perform set_config(
        'request.jwt.claims',
        '{"sub":"11111111-1111-1111-1111-111111111703","role":"authenticated"}',
        true
    );
    set local role authenticated;

    v_q := public.create_question(
        '22222222-2222-2222-2222-222222222701'::uuid,
        '22222222-2222-2222-2222-222222222711'::uuid,
        null,
        '[{"body":"True"},{"body":null,"image_url":"11111111-1111-1111-1111-111111111703/bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbb1.jpg"}]'::jsonb,
        array[1],
        'Option B image shows the truth table',
        '11111111-1111-1111-1111-111111111703/bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbb2.jpg',
        'single',
        45,
        true
    );
    perform set_config('test.s7_q1', v_q ->> 'id', true);

    v_q2 := public.create_question(
        '22222222-2222-2222-2222-222222222701'::uuid,
        '22222222-2222-2222-2222-222222222711'::uuid,
        'Second question for admin removal',
        '[{"body":"Yes"},{"body":"No"}]'::jsonb,
        array[0]
    );
    perform set_config('test.s7_q2', v_q2 ->> 'id', true);
end $$;

set local role authenticated;
select set_config(
    'request.jwt.claims',
    '{"sub":"11111111-1111-1111-1111-111111111703","role":"authenticated"}',
    true
);

select is(
    (select (body is null)::text || '|' || image_url || '|' || lock_option_order::text
     from public.quiz_questions
     where id = current_setting('test.s7_q1')::uuid),
    'true|11111111-1111-1111-1111-111111111703/bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbb2.jpg|true',
    'create_question allows image-only question with storage path'
);

-- 12. Reject empty body without image
select throws_ok(
    $$select public.create_question(
        '22222222-2222-2222-2222-222222222701'::uuid,
        null,
        '   ',
        '[{"body":"A"},{"body":"B"}]'::jsonb,
        array[0]
    )$$,
    '22023',
    null,
    'create_question rejects blank body when image_url is null'
);

-- 13. Reject full URL in question image_url
select throws_ok(
    $$select public.create_question(
        '22222222-2222-2222-2222-222222222701'::uuid,
        null,
        'URL test',
        '[{"body":"A"},{"body":"B"}]'::jsonb,
        array[0],
        null,
        'https://example.supabase.co/storage/v1/object/public/question-images/foo.jpg'
    )$$,
    '22023',
    null,
    'create_question rejects full URL in question image_url'
);

-- 14. Reject full URL in option image_url
select throws_ok(
    $$select public.create_question(
        '22222222-2222-2222-2222-222222222701'::uuid,
        null,
        'Option URL test',
        '[{"body":"A","image_url":"https://evil.test/img.jpg"},{"body":"B"}]'::jsonb,
        array[0]
    )$$,
    '22023',
    null,
    'create_question rejects full URL in option image_url'
);

-- 15. Reject time_limit_sec > 600
select throws_ok(
    $$select public.create_question(
        '22222222-2222-2222-2222-222222222701'::uuid,
        null,
        'Time limit too high',
        '[{"body":"A"},{"body":"B"}]'::jsonb,
        array[0],
        null,
        null,
        'single',
        601,
        false
    )$$,
    '22023',
    null,
    'create_question rejects time_limit_sec above 600 seconds'
);

-- 16. Reject explanation > 1000 characters
select throws_ok(
    format(
        $$select public.create_question(
            '22222222-2222-2222-2222-222222222701'::uuid,
            null,
            'Long explanation test',
            '[{"body":"A"},{"body":"B"}]'::jsonb,
            array[0],
            %L
        )$$,
        repeat('x', 1001)
    ),
    '22023',
    null,
    'create_question rejects explanation longer than 1000 characters'
);

-- 17. Direct UPDATE on quiz_questions is denied even for active admin
select set_config(
    'request.jwt.claims',
    '{"sub":"11111111-1111-1111-1111-111111111705","role":"authenticated"}',
    true
);
select throws_ok(
    format($$update public.quiz_questions set removed = true where id = %L::uuid$$, current_setting('test.s7_q1')),
    '42501',
    null,
    'Direct UPDATE on quiz_questions is denied for authenticated even as admin'
);

-- 18. Student cannot call remove_question
select set_config(
    'request.jwt.claims',
    '{"sub":"11111111-1111-1111-1111-111111111701","role":"authenticated"}',
    true
);
select throws_ok(
    format($$select public.remove_question(%L::uuid)$$, current_setting('test.s7_q1')),
    '42501',
    null,
    'Student cannot call remove_question'
);

-- 19. Pending faculty cannot call remove_question
select set_config(
    'request.jwt.claims',
    '{"sub":"11111111-1111-1111-1111-111111111702","role":"authenticated"}',
    true
);
select throws_ok(
    format($$select public.remove_question(%L::uuid)$$, current_setting('test.s7_q1')),
    '42501',
    null,
    'Pending faculty cannot call remove_question'
);

-- 20. Other active faculty cannot call remove_question on fac1's question
select set_config(
    'request.jwt.claims',
    '{"sub":"11111111-1111-1111-1111-111111111704","role":"authenticated"}',
    true
);
select throws_ok(
    format($$select public.remove_question(%L::uuid)$$, current_setting('test.s7_q1')),
    '42501',
    null,
    'Other faculty cannot remove another faculty question'
);

-- 21. Owner active faculty CAN remove own question and it disappears from student select
select set_config(
    'request.jwt.claims',
    '{"sub":"11111111-1111-1111-1111-111111111703","role":"authenticated"}',
    true
);
select is(
    (public.remove_question(current_setting('test.s7_q1')::uuid) ->> 'removed')::boolean,
    true,
    'Owner active faculty can remove own question via remove_question'
);

-- Verify student cannot see removed question or its options
select set_config(
    'request.jwt.claims',
    '{"sub":"11111111-1111-1111-1111-111111111701","role":"authenticated"}',
    true
);
select is_empty(
    format(
        $$select id from public.quiz_questions where id = %L::uuid$$,
        current_setting('test.s7_q1')
    ),
    'Student cannot see removed question after remove_question'
);

-- 22. Admin CAN remove any faculty question via remove_question
select set_config(
    'request.jwt.claims',
    '{"sub":"11111111-1111-1111-1111-111111111705","role":"authenticated"}',
    true
);
select is(
    (public.remove_question(current_setting('test.s7_q2')::uuid) ->> 'removed')::boolean,
    true,
    'Active admin can remove any question via remove_question'
);

-- 23. remove_question security definer / search_path / revoke check
select ok(
    exists (
        select 1
        from pg_proc p
        where p.pronamespace = 'public'::regnamespace
          and p.proname = 'remove_question'
          and p.prosecdef = true
          and exists (select 1 from unnest(p.proconfig) c where c in ('search_path=', 'search_path=""'))
          and not has_function_privilege('public', p.oid, 'EXECUTE')
          and not has_function_privilege('anon', p.oid, 'EXECUTE')
          and has_function_privilege('authenticated', p.oid, 'EXECUTE')
    ),
    'remove_question is security definer with empty search_path and least-privilege grants'
);

reset role;
select * from finish();
rollback;
