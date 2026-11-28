#!/usr/bin/env python3
"""Run explicitly local CLI operations without relaying credential-bearing output."""
import pathlib,subprocess,sys
root=pathlib.Path(__file__).resolve().parents[2]
allowed={('start','--network-id','sprint-health-loopback'),('stop',),('db','reset','--local','--network-id','sprint-health-loopback')}
args=tuple(sys.argv[1:])
assert args in allowed, 'Only allowlisted local operations are supported'
assert 'project_id = "sprint-health"' in (root/'supabase/config.toml').read_text()
result=subprocess.run(['supabase',*args],cwd=root,stdout=subprocess.PIPE,stderr=subprocess.PIPE)
print('Local CLI operation',args[0],'exit',result.returncode,'(credential-bearing output suppressed)')
sys.exit(result.returncode)
