-- Bring the legacy owner-console Brain and global catalog controls behind the
-- Magin ID admin session used by the hosted console. The old admin_mx_* RPCs use
-- a project-wide owner key and must never be called from browser code.
alter table admin_private.magin_admin_audit
  drop constraint magin_admin_audit_action_check;
alter table admin_private.magin_admin_audit
  add constraint magin_admin_audit_action_check check (action in (
    'admin_added','admin_removed','user_suspended','user_restored',
    'announcement_published','announcement_archived',
    'brain_entry_saved','brain_entry_deleted','catalog_item_saved','catalog_item_deleted'
  ));

create or replace function public.mx_admin_brain_list(p_tok text)
returns jsonb
language plpgsql security definer set search_path = '' as $$
declare actor text := admin_private.magin_admin_actor(p_tok);
begin
  if actor is null then return jsonb_build_object('ok',false,'error','admin_required'); end if;
  return jsonb_build_object(
    'ok',true,
    'ver',admin_private.mx_brain_ver(),
    'entries',coalesce((
      select jsonb_agg(jsonb_build_object('id',b.id,'kind',b.kind,'data',b.data,
        'enabled',b.enabled,'sort',b.sort,'updated_at',b.updated_at,'size',length(b.data::text))
        order by b.kind,b.sort,b.id)
      from public.mx_brain b
    ),'[]'::jsonb)
  );
end $$;
revoke all on function public.mx_admin_brain_list(text) from public;
grant execute on function public.mx_admin_brain_list(text) to anon, authenticated;

create or replace function public.mx_admin_brain_put(
  p_tok text,p_id text,p_kind text,p_data jsonb,p_enabled boolean,p_sort integer
) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare actor text := admin_private.magin_admin_actor(p_tok);
begin
  if actor is null then return jsonb_build_object('ok',false,'error','admin_required'); end if;
  if p_kind is null or p_kind not in ('person','group','lore','rule') then return jsonb_build_object('ok',false,'error','Unknown brain type'); end if;
  if p_id is null or p_id !~ '^[a-z0-9_-]{2,64}$' then return jsonb_build_object('ok',false,'error','ID must be 2–64 lowercase letters, digits, - or _.'); end if;
  if p_data is null or jsonb_typeof(p_data)<>'object' or length(p_data::text)>5000000 then
    return jsonb_build_object('ok',false,'error','Brain entry data is invalid or too large.');
  end if;
  if coalesce(trim(p_data->>'name'),'')='' then return jsonb_build_object('ok',false,'error','A title is required.'); end if;
  insert into public.mx_brain(id,kind,data,enabled,sort,updated_at)
  values(p_id,p_kind,p_data,coalesce(p_enabled,true),coalesce(p_sort,100),now())
  on conflict(id) do update set kind=excluded.kind,data=excluded.data,
    enabled=excluded.enabled,sort=excluded.sort,updated_at=now();
  insert into admin_private.magin_admin_audit(actor_sub,action,detail)
    values(actor,'brain_entry_saved',jsonb_build_object('id',p_id,'kind',p_kind));
  return jsonb_build_object('ok',true,'ver',admin_private.mx_brain_bump());
end $$;
revoke all on function public.mx_admin_brain_put(text,text,text,jsonb,boolean,integer) from public;
grant execute on function public.mx_admin_brain_put(text,text,text,jsonb,boolean,integer) to anon, authenticated;

create or replace function public.mx_admin_brain_delete(p_tok text,p_id text)
returns jsonb
language plpgsql security definer set search_path = '' as $$
declare actor text := admin_private.magin_admin_actor(p_tok); removed text;
begin
  if actor is null then return jsonb_build_object('ok',false,'error','admin_required'); end if;
  delete from public.mx_brain where id=p_id returning id into removed;
  if removed is null then return jsonb_build_object('ok',false,'error','not_found'); end if;
  insert into admin_private.magin_admin_audit(actor_sub,action,detail)
    values(actor,'brain_entry_deleted',jsonb_build_object('id',p_id));
  return jsonb_build_object('ok',true,'ver',admin_private.mx_brain_bump());
end $$;
revoke all on function public.mx_admin_brain_delete(text,text) from public;
grant execute on function public.mx_admin_brain_delete(text,text) to anon, authenticated;

create or replace function public.mx_admin_catalog_list(p_tok text,p_kind text default null)
returns jsonb
language plpgsql security definer set search_path = '' as $$
declare actor text := admin_private.magin_admin_actor(p_tok);
begin
  if actor is null then return jsonb_build_object('ok',false,'error','admin_required'); end if;
  if p_kind is not null and p_kind not in ('plugin','skill','template') then
    return jsonb_build_object('ok',false,'error','Unknown catalog kind');
  end if;
  return jsonb_build_object(
    'ok',true,'ver',admin_private.mx_ver(),
    'items',coalesce((
      select jsonb_agg(jsonb_build_object('kind',c.kind,'id',c.id,'data',c.data,
        'enabled',c.enabled,'sort',c.sort,'updated_at',c.updated_at)
        order by c.sort,c.id)
      from public.mx_catalog c where p_kind is null or c.kind=p_kind
    ),'[]'::jsonb)
  );
end $$;
revoke all on function public.mx_admin_catalog_list(text,text) from public;
grant execute on function public.mx_admin_catalog_list(text,text) to anon, authenticated;

create or replace function public.mx_admin_catalog_put(
  p_tok text,p_kind text,p_id text,p_data jsonb,p_enabled boolean,p_sort integer
) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare
  actor text := admin_private.magin_admin_actor(p_tok);
  data_to_save jsonb := p_data;
  requested_auto_install boolean := true;
begin
  if actor is null then return jsonb_build_object('ok',false,'error','admin_required'); end if;
  if p_kind is null or p_kind not in ('plugin','skill','template') then return jsonb_build_object('ok',false,'error','Unknown catalog kind'); end if;
  if p_id is null or p_id !~ '^[a-z0-9_-]{2,48}$' then return jsonb_build_object('ok',false,'error','ID must be 2–48 lowercase letters, digits, - or _.'); end if;
  if p_data is null or jsonb_typeof(p_data)<>'object' or length(p_data::text)>60000 then
    return jsonb_build_object('ok',false,'error','Catalog data is invalid or too large.');
  end if;
  if coalesce(trim(p_data->>'name'),'')='' then return jsonb_build_object('ok',false,'error','A name is required.'); end if;

  if p_kind='plugin' then
    if coalesce(p_data->>'url','') !~ '^https://[^[:space:]]+' then
      return jsonb_build_object('ok',false,'error','The MCP endpoint must use HTTPS.');
    end if;
    if jsonb_typeof(coalesce(p_data->'settings','[]'::jsonb))<>'array' or
       jsonb_typeof(coalesce(p_data->'headers','{}'::jsonb))<>'object' then
      return jsonb_build_object('ok',false,'error','MCP settings must be an array and headers must be an object.');
    end if;
    if exists (
      select 1 from jsonb_array_elements(coalesce(p_data->'settings','[]'::jsonb)) s
      where admin_private.looks_like_secret(s->>'key') or admin_private.looks_like_secret(s->>'label')
    ) or exists (
      select 1 from jsonb_each_text(coalesce(p_data->'headers','{}'::jsonb)) h,
        regexp_matches(h.value,'\{([^}]+)\}','g') m
      where admin_private.looks_like_secret(m[1])
    ) then
      return jsonb_build_object('ok',false,'error','Do not publish real API keys. Use placeholders such as {api_key}; each user supplies their own secret.');
    end if;
    if jsonb_typeof(p_data->'auto_install_all')='boolean' then
      requested_auto_install := (p_data->>'auto_install_all')::boolean;
    end if;
    data_to_save := data_to_save || jsonb_build_object('auto_install_all',requested_auto_install);
  elsif p_kind='skill' then
    if coalesce(length(trim(p_data->>'instruction')),0)<20 then
      return jsonb_build_object('ok',false,'error','Add a skill instruction of at least 20 characters.');
    end if;
    if jsonb_typeof(p_data->'default_on')<>'boolean' then
      data_to_save := data_to_save || jsonb_build_object('default_on',true);
    end if;
  elsif coalesce(length(trim(p_data->>'prompt')),0)<8 then
    return jsonb_build_object('ok',false,'error','Add an image prompt template.');
  end if;

  insert into public.mx_catalog(kind,id,data,enabled,sort,updated_at)
  values(p_kind,p_id,data_to_save,coalesce(p_enabled,true),coalesce(p_sort,100),now())
  on conflict(kind,id) do update set data=excluded.data,enabled=excluded.enabled,
    sort=excluded.sort,updated_at=now();
  insert into admin_private.magin_admin_audit(actor_sub,action,detail)
    values(actor,'catalog_item_saved',jsonb_build_object('kind',p_kind,'id',p_id));
  return jsonb_build_object('ok',true,'ver',admin_private.mx_bump());
end $$;
revoke all on function public.mx_admin_catalog_put(text,text,text,jsonb,boolean,integer) from public;
grant execute on function public.mx_admin_catalog_put(text,text,text,jsonb,boolean,integer) to anon, authenticated;

create or replace function public.mx_admin_catalog_delete(p_tok text,p_kind text,p_id text)
returns jsonb
language plpgsql security definer set search_path = '' as $$
declare actor text := admin_private.magin_admin_actor(p_tok); removed text;
begin
  if actor is null then return jsonb_build_object('ok',false,'error','admin_required'); end if;
  delete from public.mx_catalog where kind=p_kind and id=p_id returning id into removed;
  if removed is null then return jsonb_build_object('ok',false,'error','not_found'); end if;
  insert into admin_private.magin_admin_audit(actor_sub,action,detail)
    values(actor,'catalog_item_deleted',jsonb_build_object('kind',p_kind,'id',p_id));
  return jsonb_build_object('ok',true,'ver',admin_private.mx_bump());
end $$;
revoke all on function public.mx_admin_catalog_delete(text,text,text) from public;
grant execute on function public.mx_admin_catalog_delete(text,text,text) to anon, authenticated;
