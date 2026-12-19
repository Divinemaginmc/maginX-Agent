-- Private, Magin-session-gated operator console. No service-role key reaches a browser.
create table admin_private.magin_admin_allowlist (
  email text primary key check (email=lower(btrim(email)) and length(email) between 3 and 256),
  created_at timestamptz not null default now(),
  created_by text
);
alter table admin_private.magin_admin_allowlist enable row level security;
revoke all on admin_private.magin_admin_allowlist from public, anon, authenticated;
-- Seed the explicitly selected first operator; the login still requires an active Magin ID account.
insert into admin_private.magin_admin_allowlist(email,created_by)
values ('jevibeapexer@gmail.com','initial_operator')
on conflict (email) do nothing;

create table admin_private.magin_admin_audit (
  id bigint generated always as identity primary key,
  actor_sub text not null,
  action text not null check (action in ('admin_added','admin_removed','user_suspended','user_restored','announcement_published','announcement_archived')),
  target_sub text,
  detail jsonb not null default '{}'::jsonb,
  created_at timestamptz not null default now()
);
alter table admin_private.magin_admin_audit enable row level security;
revoke all on admin_private.magin_admin_audit from public, anon, authenticated;

create table admin_private.magin_announcements (
  id uuid primary key default gen_random_uuid(),
  title text not null check (length(title) between 1 and 120),
  body text not null check (length(body) between 1 and 3000),
  created_by text not null,
  created_at timestamptz not null default now(),
  published_at timestamptz not null default now(),
  revoked_at timestamptz
);
alter table admin_private.magin_announcements enable row level security;
revoke all on admin_private.magin_announcements from public, anon, authenticated;
create index magin_announcements_visible on admin_private.magin_announcements(published_at desc) where revoked_at is null;

create function admin_private.magin_admin_actor(p_tok text) returns text
language plpgsql security definer set search_path = '' as $$
declare s text := admin_private.mx_sub(p_tok); e text;
begin
  if s is null then return null; end if;
  select lower(btrim(email)) into e from public.mx_accounts where sub=s and not disabled;
  if e is null or not exists (
    select 1 from admin_private.magin_admin_allowlist a where a.email=e
  ) then return null; end if;
  return s;
end $$;
revoke all on function admin_private.magin_admin_actor(text) from public, anon, authenticated;

create function public.mx_admin_stats(p_tok text) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare actor text := admin_private.magin_admin_actor(p_tok); total bigint; enabled bigint; online bigint; notices bigint;
begin
  if actor is null then return jsonb_build_object('ok',false,'error','admin_required'); end if;
  select count(*), count(*) filter (where not disabled) into total,enabled from public.mx_accounts;
  select count(distinct s.sub) into online from public.mx_sessions s join public.mx_accounts a on a.sub=s.sub
    where s.expires_at>now() and not a.disabled;
  select count(*) into notices from admin_private.magin_announcements where revoked_at is null and published_at<=now();
  return jsonb_build_object('ok',true,'total_users',total,'enabled_users',enabled,'online_now',online,
    'active_announcements',notices,'refreshed_at',now());
end $$;

create function public.mx_admin_users(p_tok text,p_search text default '',p_offset integer default 0,p_limit integer default 50) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare actor text := admin_private.magin_admin_actor(p_tok); q text := left(lower(btrim(coalesce(p_search,''))),120); total bigint; rows jsonb;
begin
  if actor is null then return jsonb_build_object('ok',false,'error','admin_required'); end if;
  select count(*) into total from public.mx_accounts a where q='' or lower(coalesce(a.email,'')) like '%'||q||'%' or lower(coalesce(a.name,'')) like '%'||q||'%';
  select coalesce(jsonb_agg(jsonb_build_object('sub',u.sub,'email',u.email,'name',u.name,'provider',u.provider,
    'created_at',u.created_at,'last_seen',u.last_seen,'disabled',u.disabled,'online',u.online) order by u.online desc,u.last_seen desc nulls last,u.created_at desc),'[]'::jsonb)
    into rows from (
      select a.sub,a.email,a.name,a.provider,a.created_at,a.last_seen,a.disabled,
        (not a.disabled and exists(select 1 from public.mx_sessions s where s.sub=a.sub and s.expires_at>now())) as online
      from public.mx_accounts a where q='' or lower(coalesce(a.email,'')) like '%'||q||'%' or lower(coalesce(a.name,'')) like '%'||q||'%'
      order by (not a.disabled and exists(select 1 from public.mx_sessions s where s.sub=a.sub and s.expires_at>now())) desc,a.last_seen desc nulls last,a.created_at desc
      offset greatest(0,least(coalesce(p_offset,0),100000)) limit greatest(1,least(coalesce(p_limit,50),100))
    ) u;
  return jsonb_build_object('ok',true,'total',total,'offset',greatest(0,coalesce(p_offset,0)),'users',rows);
end $$;

create function public.mx_admin_admins(p_tok text) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare actor text := admin_private.magin_admin_actor(p_tok); rows jsonb;
begin
  if actor is null then return jsonb_build_object('ok',false,'error','admin_required'); end if;
  select coalesce(jsonb_agg(jsonb_build_object('email',l.email,'created_at',l.created_at) order by l.email),'[]'::jsonb)
    into rows from admin_private.magin_admin_allowlist l
    join public.mx_accounts a on l.email=lower(btrim(a.email)) and not a.disabled;
  return jsonb_build_object('ok',true,'admins',rows);
end $$;

create function public.mx_admin_add_email(p_tok text,p_email text) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare actor text := admin_private.magin_admin_actor(p_tok); e text := lower(btrim(coalesce(p_email,'')));
begin
  if actor is null then return jsonb_build_object('ok',false,'error','admin_required'); end if;
  if length(e)>256 or e !~ '^[a-z0-9._%+\-]+@gmail\.com$' then return jsonb_build_object('ok',false,'error','invalid_email'); end if;
  if not exists(select 1 from public.mx_accounts where lower(btrim(email))=e and not disabled) then
    return jsonb_build_object('ok',false,'error','account_required');
  end if;
  insert into admin_private.magin_admin_allowlist(email,created_by) values(e,actor) on conflict do nothing;
  if not found then return jsonb_build_object('ok',false,'error','already_admin'); end if;
  insert into admin_private.magin_admin_audit(actor_sub,action,detail) values(actor,'admin_added',jsonb_build_object('email',e));
  return jsonb_build_object('ok',true,'email',e);
end $$;

create function public.mx_admin_remove_email(p_tok text,p_email text) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare actor text := admin_private.magin_admin_actor(p_tok); e text := lower(btrim(coalesce(p_email,''))); n bigint;
begin
  if actor is null then return jsonb_build_object('ok',false,'error','admin_required'); end if;
  if not exists(select 1 from admin_private.magin_admin_allowlist where email=e) then return jsonb_build_object('ok',false,'error','not_found'); end if;
  select count(*) into n from admin_private.magin_admin_allowlist l
    join public.mx_accounts a on l.email=lower(btrim(a.email)) and not a.disabled;
  if n<=1 and exists(select 1 from public.mx_accounts a where lower(btrim(a.email))=e and not a.disabled) then
    return jsonb_build_object('ok',false,'error','last_admin');
  end if;
  delete from admin_private.magin_admin_allowlist where email=e;
  insert into admin_private.magin_admin_audit(actor_sub,action,detail) values(actor,'admin_removed',jsonb_build_object('email',e));
  return jsonb_build_object('ok',true);
end $$;

create function public.mx_admin_set_disabled(p_tok text,p_sub text,p_disabled boolean) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare actor text := admin_private.magin_admin_actor(p_tok); e text;
begin
  if actor is null then return jsonb_build_object('ok',false,'error','admin_required'); end if;
  if p_sub is null or p_sub=actor then return jsonb_build_object('ok',false,'error','self_action_blocked'); end if;
  select lower(btrim(email)) into e from public.mx_accounts where sub=p_sub for update;
  if not found then return jsonb_build_object('ok',false,'error','not_found'); end if;
  if exists(select 1 from admin_private.magin_admin_allowlist where email=e) then return jsonb_build_object('ok',false,'error','admin_protected'); end if;
  update public.mx_accounts set disabled=coalesce(p_disabled,false) where sub=p_sub;
  if coalesce(p_disabled,false) then delete from public.mx_sessions where sub=p_sub; end if;
  insert into admin_private.magin_admin_audit(actor_sub,action,target_sub)
    values(actor,case when coalesce(p_disabled,false) then 'user_suspended' else 'user_restored' end,p_sub);
  return jsonb_build_object('ok',true,'disabled',coalesce(p_disabled,false));
end $$;

create function public.mx_admin_announcements(p_tok text) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare actor text := admin_private.magin_admin_actor(p_tok); rows jsonb;
begin
  if actor is null then return jsonb_build_object('ok',false,'error','admin_required'); end if;
  select coalesce(jsonb_agg(jsonb_build_object('id',id,'title',title,'body',body,'created_at',created_at,
    'published_at',published_at,'revoked_at',revoked_at) order by published_at desc),'[]'::jsonb)
    into rows from (select * from admin_private.magin_announcements order by published_at desc limit 100) a;
  return jsonb_build_object('ok',true,'announcements',rows);
end $$;

create function public.mx_admin_publish_announcement(p_tok text,p_title text,p_body text) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare actor text := admin_private.magin_admin_actor(p_tok); notice admin_private.magin_announcements%rowtype;
begin
  if actor is null then return jsonb_build_object('ok',false,'error','admin_required'); end if;
  if length(btrim(coalesce(p_title,''))) not between 1 and 120 or length(btrim(coalesce(p_body,''))) not between 1 and 3000 then
    return jsonb_build_object('ok',false,'error','invalid_announcement'); end if;
  insert into admin_private.magin_announcements(title,body,created_by) values(btrim(p_title),btrim(p_body),actor) returning * into notice;
  insert into admin_private.magin_admin_audit(actor_sub,action,target_sub,detail)
    values(actor,'announcement_published',notice.id::text,jsonb_build_object('title',notice.title));
  return jsonb_build_object('ok',true,'id',notice.id,'published_at',notice.published_at);
end $$;

create function public.mx_admin_archive_announcement(p_tok text,p_id uuid) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare actor text := admin_private.magin_admin_actor(p_tok); notice admin_private.magin_announcements%rowtype;
begin
  if actor is null then return jsonb_build_object('ok',false,'error','admin_required'); end if;
  update admin_private.magin_announcements set revoked_at=now() where id=p_id and revoked_at is null returning * into notice;
  if not found then return jsonb_build_object('ok',false,'error','not_found'); end if;
  insert into admin_private.magin_admin_audit(actor_sub,action,target_sub,detail)
    values(actor,'announcement_archived',notice.id::text,jsonb_build_object('title',notice.title));
  return jsonb_build_object('ok',true);
end $$;

create function public.mx_admin_audit(p_tok text,p_limit integer default 50) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare actor text := admin_private.magin_admin_actor(p_tok); rows jsonb;
begin
  if actor is null then return jsonb_build_object('ok',false,'error','admin_required'); end if;
  select coalesce(jsonb_agg(jsonb_build_object('id',x.id,'action',x.action,'actor',coalesce(a.email,'Admin'),
    'target',coalesce(t.email,x.target_sub),'detail',x.detail,'created_at',x.created_at) order by x.created_at desc),'[]'::jsonb)
    into rows from (select * from admin_private.magin_admin_audit order by created_at desc limit greatest(1,least(coalesce(p_limit,50),100))) x
    left join public.mx_accounts a on a.sub=x.actor_sub left join public.mx_accounts t on t.sub=x.target_sub;
  return jsonb_build_object('ok',true,'events',rows);
end $$;

create function public.mx_announcements_public() returns jsonb
language sql security definer stable set search_path = '' as $$
  select coalesce(jsonb_agg(jsonb_build_object('id',id,'title',title,'body',body,'published_at',published_at) order by published_at desc),'[]'::jsonb)
  from (select id,title,body,published_at from admin_private.magin_announcements
    where revoked_at is null and published_at<=now() order by published_at desc limit 25) n
$$;

-- Every public RPC accepts only a custom Magin session and performs its own role check.
revoke all on function public.mx_admin_stats(text) from public;
revoke all on function public.mx_admin_users(text,text,integer,integer) from public;
revoke all on function public.mx_admin_admins(text) from public;
revoke all on function public.mx_admin_add_email(text,text) from public;
revoke all on function public.mx_admin_remove_email(text,text) from public;
revoke all on function public.mx_admin_set_disabled(text,text,boolean) from public;
revoke all on function public.mx_admin_announcements(text) from public;
revoke all on function public.mx_admin_publish_announcement(text,text,text) from public;
revoke all on function public.mx_admin_archive_announcement(text,uuid) from public;
revoke all on function public.mx_admin_audit(text,integer) from public;
revoke all on function public.mx_announcements_public() from public;
grant execute on function public.mx_admin_stats(text) to anon,authenticated;
grant execute on function public.mx_admin_users(text,text,integer,integer) to anon,authenticated;
grant execute on function public.mx_admin_admins(text) to anon,authenticated;
grant execute on function public.mx_admin_add_email(text,text) to anon,authenticated;
grant execute on function public.mx_admin_remove_email(text,text) to anon,authenticated;
grant execute on function public.mx_admin_set_disabled(text,text,boolean) to anon,authenticated;
grant execute on function public.mx_admin_announcements(text) to anon,authenticated;
grant execute on function public.mx_admin_publish_announcement(text,text,text) to anon,authenticated;
grant execute on function public.mx_admin_archive_announcement(text,uuid) to anon,authenticated;
grant execute on function public.mx_admin_audit(text,integer) to anon,authenticated;
grant execute on function public.mx_announcements_public() to anon,authenticated;
