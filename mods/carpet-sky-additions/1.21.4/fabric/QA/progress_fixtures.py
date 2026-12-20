"""Generate gameplay stimuli and completion checks from the player's unmodified 4.4.2 file."""
import os, json, zipfile, hashlib
from pathlib import Path

def fixtures(out, mode):
    ref=Path(os.environ.get("CSA_REFERENCE", "carpetskyadditions-1.20.6-4.4.2.jar"))
    assert hashlib.sha256(ref.read_bytes()).hexdigest()=="25077bd8692da652bef416a12637bfe19ee7763fa92a96a402be414a310562a4"
    cases={}
    with zipfile.ZipFile(ref) as z:
        for pack in (['skyblock','skyblock_acacia'] if mode=='acacia' else ['skyblock']):
            for name in z.namelist():
                if not name.startswith("resourcepacks/"+pack+"/data/") or '/advancements/' not in name or not name.endswith('.json'):continue
                key=name.split('/')[3]+':'+name.split('/advancements/')[1][:-5]
                if key.startswith('skyblock:challenges/') and not key.endswith('/root'):continue
                cases[key]=(pack,json.loads(z.read(name)))
    rows=[]
    for key,(pack,c) in sorted(cases.items()):
        items=[]
        for cond in c['criteria'].values():
            if cond['trigger']!='minecraft:inventory_changed':continue
            for req in cond['conditions']['items']:
                if 'items' not in req:continue
                ids=req['items']
                items.append((ids[0] if isinstance(ids,list) else ids).split(':')[-1]+'@'+str(req.get('count',1)))
        unlock=c.get('rewards',{}).get('recipes',[])
        rows.append('|'.join((key,pack,','.join(items),','.join(unlock))))
    (out/'progress.txt').write_text('\n'.join(rows),encoding='utf8')
