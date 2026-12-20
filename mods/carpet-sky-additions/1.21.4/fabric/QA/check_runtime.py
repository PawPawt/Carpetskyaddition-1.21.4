"""Collect only observed checks and progress saved by the game. Fail closed on a missing run."""
from pathlib import Path
import zipfile, hashlib, json, sys, re
from collections import Counter

root=Path(__file__).resolve().parent.parent
qa=root/'.build/qa'
release=root/'空岛模组-1.21.4'
inventory=json.loads((qa/'fullcheck.json').read_text(encoding='utf-8'))
assert inventory['unmatched']==0 and inventory['checked']==198
bundle=next(release.glob('*含前置.zip'))
with zipfile.ZipFile(bundle) as z:
    mods={n:hashlib.sha256(z.read(n)).hexdigest() for n in z.namelist() if n.startswith('mods/') and n.endswith('.jar')}
assert len(mods)==5 and inventory['port'] in mods.values()
assert hashlib.sha256(next(release.glob('carpetskyadditions-*.jar')).read_bytes()).hexdigest()==inventory['port']
def latest(suite,mode):
    return max((qa/suite).glob(mode+'-*'),key=lambda p:p.stat().st_mtime_ns)
specs=[('',m) for m in ('oak','acacia','normal')]+[(k+'Runtime','oak') for k in ('World','Command','Quest','Mob','Field','Trade','Progress')]+[('ProgressRuntime','acacia')]
files={}
results={}
saved={}
for suite,mode in specs:
    p=latest(suite,mode)
    label=(suite or 'Base')+'-'+mode
    text=(p/'console.log').read_text(encoding='utf-8',errors='replace')
    assert 'CSA_TEST PASS '+mode in text and 'CSA_TEST FAIL' not in text and '/ERROR]' not in text,label
    assert 'All dimensions are saved' in text,label
    assert all(hashlib.sha256((p/n).read_bytes()).hexdigest()==v for n,v in mods.items()),label
    assert set(x.name for x in (p/'mods').glob('*.jar'))=={Path(n).name for n in mods}|{'qa-probe.jar'}
    lines=[l for l in text.splitlines() if 'CSA_' in l or '/WARN]' in l or 'All dimensions are saved' in l or 'Starting integrated minecraft server version' in l]
    files['logs/'+label+'.txt']='\n'.join(lines)+'\n'
    results[label]={'run':p.relative_to(qa).as_posix(),'warnings':[l for l in lines if '/WARN]' in l],'matches_install_bundle':True}
    if suite in ('ProgressRuntime','QuestRuntime'):
        raw=json.loads(next(p.glob('saves/*/advancements/0000*.json')).read_text(encoding='utf-8'))
        saved[label]={k:v for k,v in raw.items() if k.startswith('skyblock:') or k=='minecraft:nether/loot_bastion'}
        files['progress/'+label+'.json']=json.dumps(saved[label],indent=2,ensure_ascii=False)+'\n'
        if suite=='ProgressRuntime':
            files['progress/'+label+'-inputs.txt']=(p/'progress.txt').read_text(encoding='utf-8')
            assert 'recipe unlocks=25 failed=[]' in text
        else:assert 'passed=11/11 failures=[]' in text
    if suite=='CommandRuntime':
        for val in ['true','false','ops']:
            for i in range(5):
                assert f'commandTick={val} level={i} /tick query allowed={str(i>=3).lower()}' in text
        assert 'PASS fake player on separate island' in text
    if suite=='MobRuntime':assert 'PASS all 8 groups' in text and '19/19' in text
    if suite=='FieldRuntime':assert 'SUMMARY 730 ticks' in text and 'failed=[]' in text
    if suite=='WorldRuntime':assert text.count('CSA_WORLD PASS ')==11
    if suite=='TradeRuntime':assert text.count('CSA_TRADE PASS ')==8
    if not suite and mode=='oak':assert '26 original recipe inputs and outputs' in text and 'all 36 rules changed and restored' in text
checks=[]
for row in inventory['rows']:
    if row['category']!='advancement':continue
    k=row['id']
    label='ProgressRuntime-'+('acacia' if row['pack']=='skyblock_acacia' else 'oak')
    if k.startswith('skyblock:challenges/') and not k.endswith('/root'): label='QuestRuntime-oak'
    actual=saved[label].get(k,{}).get('done',False)
    expected=k!='minecraft:nether/loot_bastion'
    assert actual==expected,(label,k,actual)
    checks.append(dict(pack=row['pack'],id=k,run=label,expected=expected,saved_done=actual))
assert len(checks)==135 and sum(r['saved_done'] for r in checks)==134
files['progress/135-checks.json']=json.dumps(checks,ensure_ascii=False,indent=2)+'\n'
files['bundle-hashes.txt']=''.join(v+'  '+n+'\n' for n,v in mods.items())
files['runs.json']=json.dumps(results,ensure_ascii=False,indent=2)+'\n'
files['reference-data.json']=(qa/'fullcheck.json').read_text(encoding='utf-8')
print('sessions',len(results),'warnings',sum(len(r['warnings']) for r in results.values()),'advancements',Counter(r['run'] for r in checks))
if '--archive' in sys.argv:
    target=release/'1.21.4-游戏实测证据.zip'
    with zipfile.ZipFile(target,'w',zipfile.ZIP_DEFLATED) as z:
        for name,data in files.items():z.writestr(name,data)
        for path in [*sorted((root/'QA').glob('*.java')),*sorted((root/'QA').glob('*.py'))]:
            z.write(path,'QA/'+path.name)
        notes=release/'1.21.4-游戏实测记录.txt'
        z.write(notes,notes.name)
    with zipfile.ZipFile(target) as z:
        assert z.testzip() is None
        print('archive',target,len(z.namelist()),target.stat().st_size)
