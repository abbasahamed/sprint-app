-- Package 4A.2: the local HTTP probe demonstrated anonymous execution of the
-- self-service deletion RPC. No data rewrite or historical migration change.
-- Trigger execution does not require API callers to have function EXECUTE.
revoke all on function public.handle_new_user() from public, anon, authenticated;
revoke all on function public.delete_user_account() from public, anon;
grant execute on function public.delete_user_account() to authenticated;

create or replace function public.delete_user_account()
returns void language plpgsql security definer set search_path = pg_catalog
as $$
declare caller uuid := auth.uid();
begin
    if caller is null then
        raise exception 'Authentication required' using errcode = '28000';
    end if;
    delete from auth.users where id = caller;
    if not found then
        raise exception 'Account no longer exists' using errcode = '28000';
    end if;
end;
$$;
-- All dependent public records already reference auth.users with CASCADE.
-- RLS does not govern TRUNCATE; restricted application roles must not hold it.
revoke truncate, references, trigger on all tables in schema public from anon, authenticated;
revoke create on schema public from public, anon, authenticated;
