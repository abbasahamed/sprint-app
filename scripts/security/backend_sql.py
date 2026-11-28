#!/usr/bin/env python3
"""Strict local psql runner: status plus mandatory execution markers, no response dumps."""
import os, pathlib, subprocess, sys
assert pathlib.Path('supabase/config.toml').read_text().splitlines()[1]=='project_id = "sprint-health"'
env=dict(os.environ,PGPASSWORD='postgres')
command=['psql','-X','-h','127.0.0.1','-p','54322','-U','postgres','-d','postgres','-v','ON_ERROR_STOP=1']
expected={'20261115000000','20261115010000','20261115020000','20261115030000','20261115040000','20261115050000','20261115060000','20261115070000','20261115080000','20261115090000','20261116000000','20261117000000','20261128000000','20261128010000','20261128020000','20261128030000','20261128040000'}
assert {p.name.split('_')[0] for p in pathlib.Path('supabase/migrations').glob('*.sql')} == expected, 'Required migration file missing or unexpected inventory'
r=subprocess.run(command+['-Atc','select version from supabase_migrations.schema_migrations'],env=env,text=True,capture_output=True)
assert r.returncode==0 and set(r.stdout.split())==expected, 'Required migration not applied or local backend unreachable'
print('PASS migration ledger: all seventeen required migrations applied')
for name,count in [('auth_rls_test.sql',10),('sync_rls_test.sql',5),('training_graph_revision_test.sql',19)]:
 r=subprocess.run(command+['-f','supabase/tests/'+name],env=env,text=True,capture_output=True)
 markers=[x for x in r.stdout.splitlines() if x.startswith('PASS '+name)]
 for m in markers: print(m)
 if r.returncode or len(markers)!=count or 'ROLLBACK' not in r.stdout:
  print('FAIL SQL suite',name,'exit',r.returncode,'assertions',len(markers),'expected',count)
  sys.exit(1)
 print('SQL suite',name,'passed',count,'failed=0 skipped=0')
