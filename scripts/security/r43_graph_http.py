#!/usr/bin/env python3
"""Loopback PostgREST acceptance and deterministic mixed-writer creation interleavings."""
import concurrent.futures
import json
import os
import subprocess
import time
import uuid

import backend_http as http

PSQL = ['psql', '-XqAt', '-h', '127.0.0.1', '-p', '54322', '-U', 'postgres',
        '-d', 'postgres', '-v', 'ON_ERROR_STOP=1']
ENV = dict(os.environ, PGPASSWORD='postgres')
ROOT = 'user_workout_routines'
KIND = 'WORKOUT_ROUTINE'


def sql(query):
    result = subprocess.run(PSQL, input=query, text=True, env=ENV, capture_output=True, timeout=20)
    if result.returncode:
        raise AssertionError('Local SQL fixture failed')
    return result.stdout.strip()


def literal(value):
    return "'" + value.replace("'", "''") + "'"


def j(value):
    return literal(json.dumps(value)) + '::jsonb'


def graph(user, prefix):
    rows = http.rows(user)
    return dict(rows[ROOT], name=prefix, description='', target_muscles='', equipment='',
                difficulty='', estimated_minutes=20, is_custom=True, graph_version=1,
                updated_at='2026-11-27T12:00:00Z', created_at='2026-11-27T12:00:00Z',
                exercises=[rows['user_routine_exercises']], sets=[rows['user_routine_sets']])


def commit(user, value, mutation):
    return http.req('/rest/v1/rpc/put_training_graph_v3', 'POST',
                    dict(p_kind=KIND, p_graph=value, p_mutation_id=mutation), user['token'])


def await_advisory_wait(blocker, request):
    deadline = time.monotonic() + 8
    while time.monotonic() < deadline and not request.done():
        waiting = sql(
            f"SELECT EXISTS (SELECT 1 FROM pg_stat_activity WHERE wait_event_type='Lock' "
            f"AND lower(wait_event)='advisory' AND {blocker}=ANY(pg_blocking_pids(pid)));")
        if waiting == 't':
            return True
        time.sleep(0.05)
    return False


def race(user, writer):
    winner = graph(user, 'Winning ' + writer)
    rid = winner['id']
    mutation = 'losing-' + uuid.uuid4().hex
    operations = {
        'direct': f'''INSERT INTO public.{ROOT}(id,user_id,name,is_custom,updated_at)
            VALUES ({literal(rid)}, {literal(user['id'])}, {literal(winner['name'])}, true, now());
            INSERT INTO public.user_routine_exercises (id,user_id,routine_id,exercise_catalog_id,
                 exercise_name,display_order,target_sets,target_reps_or_duration,rest_seconds)
            SELECT id,user_id,routine_id,exercise_catalog_id,exercise_name,display_order,
                   target_sets,target_reps_or_duration,rest_seconds FROM
                   jsonb_populate_record(null::public.user_routine_exercises,{j(winner['exercises'][0])});
            INSERT INTO public.user_routine_sets (id,user_id,routine_exercise_id,set_number)
            SELECT id,user_id,routine_exercise_id,set_number FROM
                   jsonb_populate_record(null::public.user_routine_sets,{j(winner['sets'][0])});''',
        'legacy': f"SELECT public.put_training_graph('{KIND}', {j(winner)});",
        'v3': f"SELECT public.put_training_graph_v3('{KIND}', {j(winner)}, {literal('winner-'+mutation)});",
    }
    losing = graph(user, 'Losing authoritative create')
    losing['id'] = rid
    losing['exercises'][0]['routine_id'] = rid
    proc = subprocess.Popen(PSQL, env=ENV, stdin=subprocess.PIPE, stdout=subprocess.PIPE,
                            stderr=subprocess.DEVNULL, text=True, bufsize=1)
    try:
        proc.stdin.write(f"BEGIN; SET LOCAL statement_timeout='8s'; "
                         f"SET LOCAL request.jwt.claim.sub={literal(user['id'])}; SET LOCAL ROLE authenticated;\n"
                         + operations[writer] + f"\nSELECT 'READY:'||pg_backend_pid()||':'||revision FROM public.{ROOT} WHERE id={literal(rid)};\n")
        proc.stdin.flush()
        for line in proc.stdout:
            if line.startswith('READY:'):
                blocker, winning_revision = map(int, line.strip().split(':')[1:])
                break
        else:
            raise AssertionError('Synthetic winning writer failed')
        with concurrent.futures.ThreadPoolExecutor(1) as pool:
            request = pool.submit(commit, user, losing, mutation)
            observed = await_advisory_wait(blocker, request)
            proc.stdin.write("COMMIT;\n\\q\n")
            proc.stdin.flush()
            assert proc.wait(timeout=10) == 0
            status, response = request.result(timeout=20)
        http.check(writer+' versus v3 waits on shared creation lock', observed)
        http.check(writer+' winner yields genuine conflict', status == 409 and response.get('code') == '23505')
        root = http.req(f'/rest/v1/{ROOT}?id=eq.{rid}', token=user['token'])[1]
        children = http.req(f'/rest/v1/user_routine_exercises?routine_id=eq.{rid}', token=user['token'])[1]
        http.check(writer+' winning root and revision preserved',
                   len(root) == 1 and root[0]['name'] == winner['name'] and root[0]['revision'] == winning_revision)
        http.check(writer+' winning member preserved', [r['id'] for r in children] == [winner['exercises'][0]['id']]
                   and children[0]['deleted_at'] is None)
        sets = http.req("/rest/v1/user_routine_sets?routine_exercise_id=eq." + winner['exercises'][0]['id'],
                        token=user['token'])[1]
        http.check(writer+' winning set preserved', [r['id'] for r in sets] == [winner['sets'][0]['id']]
                   and sets[0]['deleted_at'] is None)
        http.check(writer+' losing receipt absent', sql(
            f"SELECT count(*) FROM sprint_private.graph_receipts WHERE mutation_id={literal(mutation)};") == '0')
    finally:
        if proc.poll() is None:
            proc.kill()
            proc.wait()


def main():
    user = http.account()
    try:
        grants = sql("""
            SELECT NOT pg_has_role('authenticated','sprint_graph_writer','MEMBER')
              AND NOT has_function_privilege('authenticated',
                'sprint_private.record_graph_receipt(text,text,text,text,integer)','EXECUTE')
              AND NOT has_function_privilege('authenticated',
                'sprint_private.commit_training_graph(text,jsonb,text)','EXECUTE')
              AND NOT has_table_privilege('authenticated','sprint_private.graph_receipts','INSERT')
              AND EXISTS (SELECT 1 FROM pg_roles WHERE rolname='sprint_graph_writer'
                          AND NOT (rolcanlogin OR rolbypassrls OR rolsuper));
        """)
        http.check('writer role is non-login, RLS subject and inaccessible to application role', grants == 't')
        for writer in ('direct', 'legacy', 'v3'):
            race(user, writer)
        value = graph(user, 'Receipt replay')
        mutation = uuid.uuid4().hex
        status, first = commit(user, value, mutation)
        http.check('v3 new receipt', status == 200 and first == {'revision': 1, 'replayed': False})
        newer = dict(value, name='Interleaved edit', expected_revision=1)
        http.check('interleaved v3 write', commit(user, newer, uuid.uuid4().hex) == (200, {'revision': 2, 'replayed': False}))
        http.check('historical replay returns original revision', commit(user, value, mutation) == (200, {'revision': 1, 'replayed': True}))
        status, error = commit(user, dict(value, name='Different payload'), mutation)
        http.check('changed payload for same mutation rejected', status == 400 and error.get('code') == '22023')
        http.check('private receipt helper remains off HTTP', http.req(
            '/rest/v1/rpc/record_graph_receipt', 'POST', {}, user['token'])[0] == 404)
        http.check('private receipt table remains off HTTP', http.req(
            '/rest/v1/graph_receipts', token=user['token'])[0] == 404)
        http.check('anonymous v3 denied', commit({'token': None}, value, uuid.uuid4().hex)[0] >= 400)
    finally:
        http.check('synthetic user cleanup', http.req('/rest/v1/rpc/delete_user_account', 'POST', {}, user['token'])[0] in (200, 204))
    print(f'R4.3 HTTP assertions={http.passed}')


if __name__ == '__main__':
    main()
