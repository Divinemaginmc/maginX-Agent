-- Admin console access uses the Magin ID password plus the explicit admin allowlist.
-- Do not require a second Supabase Auth email-confirmation/link flow for operators.
-- This keeps the console login independent of confirmation-email delivery while
-- retaining password verification, lockout handling, active-account checks, and the
-- server-side admin allowlist gate.
create or replace function public.magin_id_login(p_email text, p_password text)
returns jsonb
language plpgsql
security definer
set search_path = ''
set statement_timeout = '8s'
as $$
declare
  e text := lower(btrim(coalesce(p_email,'')));
  r jsonb;
  denied constant jsonb := '{"ok":false,"error":"credentials"}';
begin
  if length(e) not between 3 and 256 or length(coalesce(p_password,'')) not between 1 and 200 then
    return denied;
  end if;

  perform 1 from admin_private.mx_passwords p where p.email=e for update;
  r := public.mx_login(e,p_password);
  if (r->>'ok') is distinct from 'true' then
    if r->>'error' ilike 'too many%' then
      return '{"ok":false,"error":"locked"}'::jsonb;
    end if;
    return denied;
  end if;

  -- Only issue the console login response to an active, explicitly allowlisted account.
  -- Email confirmation is intentionally not part of this private-console authorization:
  -- the account password and allowlist are the credentials/access controls here.
  if not exists (
    select 1
    from public.mx_accounts a
    join admin_private.magin_admin_allowlist l
      on l.email=lower(btrim(a.email))
    where a.sub=(r->>'sub')
      and lower(btrim(a.email))=e
      and a.provider='magin'
      and not a.disabled
  ) then
    return '{"ok":false,"error":"admin_required"}'::jsonb;
  end if;

  return r;
end
$$;
