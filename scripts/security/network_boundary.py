#!/usr/bin/env python3
"""Inspect effective project port mappings and host listeners, not configuration claims."""
import json,subprocess,sys
network=json.loads(subprocess.check_output(['docker','network','inspect','sprint-health-loopback']))[0]
assert network['Options']['com.docker.network.bridge.host_binding_ipv4']=='127.0.0.1'
names=subprocess.check_output(['docker','ps','--format','{{.Names}}'],text=True).splitlines()
names=[name for name in names if name.startswith('supabase_') and name.endswith('_sprint-health')]
assert names,'Sprint services missing'
containers=json.loads(subprocess.check_output(['docker','inspect',*names]))
ports=set()
for obj in containers:
    assert 'sprint-health-loopback' in obj['NetworkSettings']['Networks'], 'Wrong project container network'
    for mapping in obj['NetworkSettings']['Ports'].values():
        for address in mapping or []:
            assert address['HostIp'] in ('127.0.0.1','::1'),'Non-loopback container publication'
            ports.add(int(address['HostPort']))
assert {54321,54322,54323,54324,54327}<=ports
for port in sorted(ports):
    data=subprocess.check_output(['lsof','-nP',f'-iTCP:{port}','-sTCP:LISTEN','-Fn'],text=True)
    addresses=[line[1:] for line in data.splitlines() if line.startswith('n')]
    assert addresses and all(x.startswith(('127.0.0.1:','[::1]:')) for x in addresses),'Non-loopback host forwarding'
    print('PASS project loopback listener',port)
if sys.argv[1:]==['--emulator']:
    subprocess.run(['adb','-s','emulator-5554','shell','nc','-z','-w','2','10.0.2.2','54321'],check=True,stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL)
    print('PASS SprintPixel host-alias reachability after loopback correction')
else: assert not sys.argv[1:]
