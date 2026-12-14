create table admin_private.magin_local_backup (
  sub text primary key references public.mx_accounts(sub) on delete cascade,
  payload text not null check (octet_length(payload) between 1 and 6000000),
  revision text not null,
  saved_at timestamptz not null default now()
);
alter table admin_private.magin_local_backup enable row level security;
revoke all on admin_private.magin_local_backup from public, anon, authenticated;
create function public.mx_local_v1(p_tok text, p_subject text, p_base text, p_payload text) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare s text := admin_private.mx_sub(p_tok); r admin_private.magin_local_backup%rowtype;
begin
  if s is null or s is distinct from p_subject then return jsonb_build_object('ok',false,'error','signed_out'); end if;
  perform 1 from public.mx_accounts where sub=s for update;
  if not found then return jsonb_build_object('ok',false,'error','signed_out'); end if;
  select * into r from admin_private.magin_local_backup where sub=s;
  if p_payload is not null and p_payload is distinct from r.payload then
    if p_base is distinct from coalesce(r.revision,'') then return jsonb_build_object('ok',false,'error','conflict','revision',r.revision); end if;
    insert into admin_private.magin_local_backup(sub,payload,revision) values(s,p_payload,encode(sha256(convert_to(p_payload,'UTF8')),'hex'))
      on conflict(sub) do update set payload=excluded.payload,revision=excluded.revision,saved_at=now() returning * into r;
  end if;
  return jsonb_build_object('ok',true,'sub',s,'revision',coalesce(r.revision,''),'saved_at',r.saved_at,'payload',case when p_payload is null and p_base='download' then r.payload end);
end $$;
revoke all on function public.mx_local_v1(text,text,text,text) from public;
grant execute on function public.mx_local_v1(text,text,text,text) to anon, authenticated;
