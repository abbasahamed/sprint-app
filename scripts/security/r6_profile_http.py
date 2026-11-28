#!/usr/bin/env python3
"""Synthetic profile RPC, direct writer, grant and creation race acceptance on loopback."""
import concurrent.futures
import subprocess

import backend_http as http
from r43_graph_http import ENV, PSQL, literal, sql


def write(user, version, name):
    return http.req('/rest/v1/rpc/upsert_profile_v2', 'POST',
                    {'p_display_name': name, 'p_expected_version': version,
                     'p_onboarding_completed': True}, user['token'])


def main():
    a, b = http.account(), http.account()
    path = '/rest/v1/profiles?id=eq.' + a['id']
    try:
        baseline = http.req(path, token=a['token'])[1][0]
        version = baseline['record_version']
        status, first = write(a, version, 'Synthetic v2')
        http.check('verified profile commit', status == 200 and first['status'] == 'acknowledged'
                   and first['profile']['record_version'] == version + 1)
        status, direct = http.req(path, 'PATCH', {'preferred_units': 'IMPERIAL', 'onboarding_completed': False,
                                 'record_version': 99999, 'updated_at': '2099-01-01T00:00:00Z'}, a['token'])
        http.check('direct writer cannot forge metadata or undo onboarding', status == 200
                   and direct[0]['record_version'] == version + 2 and direct[0]['onboarding_completed']
                   and not direct[0]['updated_at'].startswith('2099'))
        for stale in (version + 1, None):
            status, conflict = write(a, stale, 'Must not overwrite direct edit')
            http.check('CAS rejects stale or unspecified baseline', status == 200 and conflict['status'] == 'conflict'
                       and conflict['profile']['preferred_units'] == 'IMPERIAL'
                       and conflict['profile']['display_name'] == 'Synthetic v2')
        http.check('foreign profile remains invisible', http.req(path, token=b['token'])[1] == [])
        http.check('foreign profile update denied', http.req(path, 'PATCH', {'display_name': 'Other'}, b['token'])[1] == [])
        http.check('anonymous RPC denied', write({'token': None}, 1, 'Anonymous')[0] >= 400)
        http.check('direct delete does not reset revision', http.req(path, 'DELETE', token=a['token'])[1] == []
                   and http.req(path, token=a['token'])[1][0]['record_version'] == version + 2)
        # Only this freshly created synthetic identity is used for the missing-row race.
        owner = literal(a['id'])
        sql(f'DELETE FROM public.profiles WHERE id={owner};')
        proc = subprocess.Popen(PSQL, env=ENV, stdin=subprocess.PIPE, stdout=subprocess.PIPE,
                                stderr=subprocess.DEVNULL, text=True, bufsize=1)
        try:
            proc.stdin.write(f"""BEGIN; SET LOCAL statement_timeout='8s';
                SET LOCAL request.jwt.claim.sub={owner}; SET LOCAL ROLE authenticated;
                INSERT INTO public.profiles(id,display_name,record_version,created_at,updated_at)
                VALUES ({owner},'Direct winner',99999,'2099-01-01','2099-01-01');
                SELECT 'READY:'||pg_backend_pid();\n""")
            proc.stdin.flush()
            for line in proc.stdout:
                if line.startswith('READY:'):
                    blocker = int(line.partition(':')[2])
                    break
            else:
                raise AssertionError('Synthetic direct insert failed')
            with concurrent.futures.ThreadPoolExecutor(1) as pool:
                future = pool.submit(write, a, 1, 'RPC challenger')
                import time
                until = time.monotonic() + 8
                observed = False
                while time.monotonic() < until and not future.done():
                    observed = sql(f"""SELECT EXISTS (SELECT 1 FROM pg_stat_activity
                        WHERE wait_event_type='Lock' AND {blocker}=ANY(pg_blocking_pids(pid)));""") == 't'
                    if observed:
                        break
                    time.sleep(.05)
                proc.stdin.write('COMMIT;\n\\q\n')
                proc.stdin.flush()
                assert proc.wait(timeout=10) == 0
                status, loser = future.result(timeout=20)
            http.check('RPC creation waits behind actual direct insert', observed)
            http.check('creation loser returns the winner without rewriting', status == 200 and loser['status'] == 'conflict'
                       and loser['profile']['display_name'] == 'Direct winner' and loser['profile']['record_version'] == 1
                       and not loser['profile']['updated_at'].startswith('2099')
                       and not loser['profile']['created_at'].startswith('2099'))
        finally:
            if proc.poll() is None:
                proc.kill()
                proc.wait()
    finally:
        for user in (a, b):
            http.check('synthetic account cleanup', http.req('/rest/v1/rpc/delete_user_account', 'POST', {}, user['token'])[0] in (200, 204))
    http.check('deleted account profile was cascaded', sql(f'SELECT count(*) FROM public.profiles WHERE id={literal(a["id"])};') == '0')
    print(f'R6 HTTP assertions={http.passed}')


if __name__ == '__main__':
    main()
