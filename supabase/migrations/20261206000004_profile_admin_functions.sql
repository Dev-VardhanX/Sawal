-- Migration: 20261206000004_profile_admin_functions.sql
-- Concern: Profile onboarding and admin role/approval RPC functions.

-- RPC: complete_profile
-- Caller: signed-in student with status = 'incomplete'.
-- Why: sets student identity fields exactly once and activates the student account;
--      subsequent edits are restricted to admins, and college_roll must be unique.
create or replace function public.complete_profile(
    name text,
    branch text,
    year integer,
    section text,
    college_roll text
)
returns public.profiles
language plpgsql
security definer
set search_path = ''
as $$
#variable_conflict use_variable
declare
    v_user_id uuid := auth.uid();
    v_profile public.profiles;
    v_name text := btrim(coalesce(name, ''));
    v_branch text := btrim(coalesce(branch, ''));
    v_section text := btrim(coalesce(section, ''));
    v_roll text := btrim(coalesce(college_roll, ''));
begin
    if v_user_id is null then
        raise exception 'Authentication required'
            using errcode = '42501';
    end if;

    if char_length(v_name) not between 1 and 120 then
        raise exception 'Name must be between 1 and 120 characters'
            using errcode = '22023';
    end if;
    if char_length(v_branch) not between 1 and 80 then
        raise exception 'Branch must be between 1 and 80 characters'
            using errcode = '22023';
    end if;
    if year is null or year not between 1 and 6 then
        raise exception 'Year must be between 1 and 6'
            using errcode = '22023';
    end if;
    if char_length(v_section) not between 1 and 20 then
        raise exception 'Section must be between 1 and 20 characters'
            using errcode = '22023';
    end if;
    if char_length(v_roll) not between 1 and 40 then
        raise exception 'College roll must be between 1 and 40 characters'
            using errcode = '22023';
    end if;

    select p.* into v_profile
    from public.profiles p
    where p.id = v_user_id
    for update;

    if not found then
        raise exception 'Profile not found'
            using errcode = 'P0002';
    end if;

    if v_profile.role <> 'student' or v_profile.status <> 'incomplete' or v_profile.college_roll is not null then
        raise exception 'Profile has already been completed and cannot be changed'
            using errcode = '42501';
    end if;

    if exists (
        select 1
        from public.profiles p
        where p.id <> v_user_id
          and p.college_roll is not null
          and lower(btrim(p.college_roll)) = lower(v_roll)
    ) then
        raise exception 'College roll number is already registered'
            using errcode = '23505';
    end if;

    update public.profiles p
    set
        name = v_name,
        branch = v_branch,
        year = complete_profile.year::smallint,
        section = v_section,
        college_roll = v_roll,
        role = 'student',
        status = 'active'
    where p.id = v_user_id
    returning p.* into v_profile;

    return v_profile;
exception
    when unique_violation then
        raise exception 'College roll number is already registered'
            using errcode = '23505';
end;
$$;

-- RPC: request_faculty
-- Caller: any signed-in non-admin user (not already active faculty).
-- Why: switches role to 'faculty' with status = 'pending' so an admin must approve
--      before any faculty capability is granted.
create or replace function public.request_faculty(
    name text,
    department text default null
)
returns public.profiles
language plpgsql
security definer
set search_path = ''
as $$
#variable_conflict use_variable
declare
    v_user_id uuid := auth.uid();
    v_profile public.profiles;
    v_name text := btrim(coalesce(name, ''));
    v_department text := nullif(btrim(coalesce(department, '')), '');
begin
    if v_user_id is null then
        raise exception 'Authentication required'
            using errcode = '42501';
    end if;

    if char_length(v_name) not between 1 and 120 then
        raise exception 'Name must be between 1 and 120 characters'
            using errcode = '22023';
    end if;
    if v_department is not null and char_length(v_department) > 120 then
        raise exception 'Department must be at most 120 characters'
            using errcode = '22023';
    end if;

    select p.* into v_profile
    from public.profiles p
    where p.id = v_user_id
    for update;

    if not found then
        raise exception 'Profile not found'
            using errcode = 'P0002';
    end if;

    if v_profile.role = 'admin' then
        raise exception 'Admins cannot request faculty status'
            using errcode = '42501';
    end if;
    if v_profile.role = 'faculty' and v_profile.status = 'active' then
        raise exception 'Faculty account is already active'
            using errcode = '42501';
    end if;

    update public.profiles p
    set
        name = v_name,
        department = v_department,
        role = 'faculty',
        status = 'pending'
    where p.id = v_user_id
    returning p.* into v_profile;

    return v_profile;
end;
$$;

-- RPC: review_faculty
-- Caller: active admin only.
-- Why: approves (active) or rejects (rejected) a pending faculty request.
create or replace function public.review_faculty(
    user_id uuid,
    approve boolean
)
returns public.profiles
language plpgsql
security definer
set search_path = ''
as $$
#variable_conflict use_variable
declare
    v_caller_id uuid := auth.uid();
    v_caller public.profiles;
    v_target public.profiles;
begin
    if v_caller_id is null then
        raise exception 'Authentication required'
            using errcode = '42501';
    end if;

    select p.* into v_caller
    from public.profiles p
    where p.id = v_caller_id;

    if not found or v_caller.role <> 'admin' or v_caller.status <> 'active' then
        raise exception 'Only active admins can review faculty accounts'
            using errcode = '42501';
    end if;

    if user_id is null or approve is null then
        raise exception 'user_id and approve are required'
            using errcode = '22023';
    end if;

    if user_id = v_caller_id then
        raise exception 'Cannot review your own account'
            using errcode = '42501';
    end if;

    select p.* into v_target
    from public.profiles p
    where p.id = user_id
    for update;

    if not found then
        raise exception 'Target user profile not found'
            using errcode = 'P0002';
    end if;

    if v_target.role <> 'faculty' or v_target.status <> 'pending' then
        raise exception 'Target user is not a pending faculty request'
            using errcode = '22023';
    end if;

    update public.profiles p
    set status = case when approve then 'active'::public.account_status else 'rejected'::public.account_status end
    where p.id = user_id
    returning p.* into v_target;

    return v_target;
end;
$$;

-- RPC: set_role
-- Caller: active admin only.
-- Why: changes a user's role; prevents self-demotion from admin.
create or replace function public.set_role(
    user_id uuid,
    role public.user_role
)
returns public.profiles
language plpgsql
security definer
set search_path = ''
as $$
#variable_conflict use_variable
declare
    v_caller_id uuid := auth.uid();
    v_caller public.profiles;
    v_target public.profiles;
begin
    if v_caller_id is null then
        raise exception 'Authentication required'
            using errcode = '42501';
    end if;

    select p.* into v_caller
    from public.profiles p
    where p.id = v_caller_id;

    if not found or v_caller.role <> 'admin' or v_caller.status <> 'active' then
        raise exception 'Only active admins can change roles'
            using errcode = '42501';
    end if;

    if user_id is null or role is null then
        raise exception 'user_id and role are required'
            using errcode = '22023';
    end if;

    if user_id = v_caller_id and role <> 'admin' then
        raise exception 'Admins cannot demote themselves'
            using errcode = '42501';
    end if;

    update public.profiles p
    set role = set_role.role
    where p.id = set_role.user_id
    returning p.* into v_target;

    if not found then
        raise exception 'Target user profile not found'
            using errcode = 'P0002';
    end if;

    return v_target;
end;
$$;

revoke all on function public.complete_profile(text, text, integer, text, text) from public, anon;
revoke all on function public.request_faculty(text, text) from public, anon;
revoke all on function public.review_faculty(uuid, boolean) from public, anon;
revoke all on function public.set_role(uuid, public.user_role) from public, anon;

grant execute on function public.complete_profile(text, text, integer, text, text) to authenticated;
grant execute on function public.request_faculty(text, text) to authenticated;
grant execute on function public.review_faculty(uuid, boolean) to authenticated;
grant execute on function public.set_role(uuid, public.user_role) to authenticated;
