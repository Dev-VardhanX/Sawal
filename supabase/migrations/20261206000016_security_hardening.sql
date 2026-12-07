-- Migration: 20261206000016_security_hardening.sql
-- Concern: Revoke PUBLIC/anon/authenticated EXECUTE privilege from the internal
--          updated_at trigger helper and lock down default function privileges in public.

-- Trigger functions are invoked internally by Postgres triggers and must never be
-- directly executable by PUBLIC, anon, or authenticated API roles.
revoke all on function public.set_updated_at() from public, anon, authenticated;

-- Prevent future functions created by postgres in public from receiving default
-- EXECUTE grants to PUBLIC, anon, or authenticated until explicitly granted.
alter default privileges for role postgres in schema public
    revoke all on functions from public, anon, authenticated;
