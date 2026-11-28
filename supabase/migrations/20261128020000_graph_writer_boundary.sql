-- Restrict authoritative graph context to a non-login, RLS-subject execution role.
-- Existing invoker RPCs and REST callers remain on their authenticated role.
do $$
begin
    if not exists (select 1 from pg_roles where rolname = 'sprint_graph_writer') then
        create role sprint_graph_writer nologin nosuperuser nocreatedb nocreaterole inherit nobypassrls;
    end if;
    if exists (select 1 from pg_roles where rolname = 'sprint_graph_writer'
               and (rolcanlogin or rolsuper or rolcreatedb or rolcreaterole or rolreplication or rolbypassrls or not rolinherit))
       or exists (select 1 from pg_auth_members m join pg_roles r on r.oid = m.roleid
                 join pg_roles member on member.oid = m.member
                 where (member.rolname = 'sprint_graph_writer' and r.rolname <> 'authenticated')
                    or r.rolname = 'sprint_graph_writer') then
        raise exception 'Unsafe graph writer role';
    end if;
end $$;
grant authenticated to sprint_graph_writer;
grant usage on schema public, auth, sprint_private to sprint_graph_writer;

create or replace function sprint_private.graph_authority() returns boolean
language sql stable security invoker set search_path = pg_catalog as $$
    select current_user = 'sprint_graph_writer'
       and coalesce(current_setting('sprint.graph_authority', true), '') = txid_current()::text
$$;

alter function sprint_private.record_graph_receipt(text,text,text,text,integer) security invoker;
revoke all on function sprint_private.record_graph_receipt(text,text,text,text,integer) from authenticated;
grant execute on function sprint_private.record_graph_receipt(text,text,text,text,integer) to sprint_graph_writer;
grant insert on sprint_private.graph_receipts to sprint_graph_writer;
create policy issue_graph_receipt on sprint_private.graph_receipts for insert to sprint_graph_writer
    with check (user_id = auth.uid() and sprint_private.graph_authority());

alter function public.put_training_graph_v3(text,jsonb,text) set schema sprint_private;
alter function sprint_private.put_training_graph_v3(text,jsonb,text) rename to commit_training_graph;
revoke all on function sprint_private.commit_training_graph(text,jsonb,text) from authenticated;
grant execute on function sprint_private.commit_training_graph(text,jsonb,text) to sprint_graph_writer;

create function public.put_training_graph_v3(p_kind text, p_graph jsonb, p_mutation_id text)
returns jsonb language sql security definer set search_path = pg_catalog as $$
    select sprint_private.commit_training_graph(p_kind, p_graph, p_mutation_id)
$$;
revoke all on function public.put_training_graph_v3(text,jsonb,text) from public, anon, authenticated;
grant execute on function public.put_training_graph_v3(text,jsonb,text) to authenticated;
-- Ownership transfer requires CREATE on the containing schema and membership of the target
-- role. Neither capability is granted to any application role.
grant sprint_graph_writer to current_user;
grant create on schema public to sprint_graph_writer;
alter function public.put_training_graph_v3(text,jsonb,text) owner to sprint_graph_writer;
revoke create on schema public from sprint_graph_writer;
revoke sprint_graph_writer from current_user;


-- An absent root cannot be row-locked. Every root INSERT (including an UPSERT) joins
-- the existing v1/v3 advisory lock before uniqueness resolution. Direct UPDATE still
-- uses the row lock, avoiding reversal of the row/advisory lock order for updates.
create function public.fence_graph_root_insert() returns trigger
language plpgsql security invoker set search_path = pg_catalog as $$
begin
    perform pg_advisory_xact_lock(hashtextextended(new.user_id::text || ':' || TG_TABLE_NAME || ':' || new.id, 0));
    return new;
end $$;
revoke all on function public.fence_graph_root_insert() from public, anon, authenticated;
create trigger ab_graph_insert_fence before insert on public.user_workout_sessions
    for each row execute function public.fence_graph_root_insert();
create trigger ab_graph_insert_fence before insert on public.user_workout_routines
    for each row execute function public.fence_graph_root_insert();
