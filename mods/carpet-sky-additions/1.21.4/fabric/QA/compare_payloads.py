"""Check every data payload in the submitted jar against the 1.21.4 port. Python 3.10+."""
import collections,json,sys,zipfile,hashlib,re
from pathlib import Path
from compare_jar import DATA,REGISTRY,TAGS

def payloads(path):
    out={}
    with zipfile.ZipFile(path) as z:
        for n in z.namelist():
            m=DATA.fullmatch(n)
            if not m:continue
            pack,ns,cat,rel,kind=m.groups()
            cat=REGISTRY.get(cat,cat)
            if cat=='tags':
                tag,tail=rel.split('/',1);rel=TAGS.get(tag,tag)+'/'+tail
            key=(cat,pack or 'base',ns+':'+rel)
            assert key not in out,key
            out[key]=z.read(n)
    return out

def ingredient(x):
    if isinstance(x,dict):
        if set(x)=={'item'}:return x['item']
        if set(x)=={'tag'}:return '#'+x['tag']
    return x

def recipe(d):
    # Compare input cells, not arbitrary recipe key letters. Record book-only metadata separately.
    d.pop('category',None)
    if 'key' in d:
        keys=d.pop('key')
        d['pattern']=[[ingredient(keys[i]) if i!=' ' else '' for i in row] for row in d['pattern']]
    if 'ingredient' in d:d['ingredient']=ingredient(d['ingredient'])
    if 'ingredients' in d:d['ingredients']=sorted(map(ingredient,d['ingredients']))
    d['result'].setdefault('count',1)
    d.setdefault('show_notification',True)
    return d

def canonical(v):
    if isinstance(v,list):return [canonical(i) for i in v]
    if not isinstance(v,dict):return v
    v=dict(v)
    if v.get('type')=='minecraft:boat':v['type']='#minecraft:boat'
    if v.get('type')=='warden':v['type']='minecraft:warden'
    if v.get('condition')=='inverted':v['condition']='minecraft:inverted'
    if v.get('entity')=='killer':v['entity']='attacker'
    if v.get('bonus_rolls')==0:v.pop('bonus_rolls')
    if v.get('add') is False:v.pop('add')
    if v.get('type')=='minecraft:uniform' and set(v)=={'min','max','type'}:v.pop('type')
    if isinstance(v.get('items'),list) and len(v['items'])==1 and isinstance(v['items'][0],str):v['items']=v['items'][0]
    if v.get('function')=='minecraft:looting_enchant':
        v.update(function='minecraft:enchanted_count_increase',enchantment='minecraft:looting')
    if v.get('function')=='minecraft:enchant_randomly' and 'enchantments' in v:
        opts=v.pop('enchantments');v['options']=opts[0] if len(opts)==1 else opts
    if v.get('condition')=='minecraft:random_chance_with_looting':
        base=v.pop('chance');step=v.pop('looting_multiplier')
        v.update(condition='minecraft:random_chance_with_enchanted_bonus',enchantment='minecraft:looting',
                 unenchanted_chance=base,enchanted_chance={'type':'minecraft:linear','base':round(base+step,9),'per_level_above_first':step})
    if v.get('condition')=='minecraft:match_tool' and 'enchantments' in v.get('predicate',{}):
        v['predicate']['predicates']={'minecraft:enchantments':v['predicate'].pop('enchantments')}
    if set(v) in [{'enchantment'},{'enchantment','levels'}]:
        v['enchantments']=v.pop('enchantment')
    if isinstance(v.get('enchantments'),str) and set(v)<={'enchantments','levels'}:v.setdefault('levels',{'min':1})
    if 'has_requirements' in v:v['requirements']=v.pop('has_requirements')
    if isinstance(v.get('entity'),list) and len(v['entity'])==1:
        pred=v['entity'][0]
        if isinstance(pred,dict) and set(pred)=={'condition','entity','predicate'} and pred['condition']=='minecraft:entity_properties' and pred['entity']=='this':
            v['entity']=pred['predicate']
    if v.get('rolls')==1 and len(v.get('entries',[]))==1 and 'conditions' in v['entries'][0] and 'conditions' not in v:
        v['conditions']=v['entries'][0].pop('conditions')
    if 'pools' in v and len(v['pools'])==1 and 'random_sequence' in v['pools'][0]:
        v['random_sequence']=v['pools'][0].pop('random_sequence')
    return {k:canonical(value) for k,value in v.items()}

def norm(cat,b):
    if cat in ('structure','function'):return hashlib.sha256(b).hexdigest()
    d=json.loads(b)
    if cat=='advancement':d.pop('display',None)
    if cat=='recipe':d=recipe(d)
    return canonical(d)

def diff(a,b,p=''):
    if a==b:return []
    if isinstance(a,dict) and isinstance(b,dict):
        return [d for k in sorted(a.keys()|b.keys()) for d in diff(a.get(k,'<missing>'),b.get(k,'<missing>'),p+'/'+k)]
    if isinstance(a,list) and isinstance(b,list) and len(a)==len(b):
        return [d for i,(x,y) in enumerate(zip(a,b)) for d in diff(x,y,p+'/'+str(i))]
    return [[p,a,b]]

def compare(old,new):
    a,b=payloads(old),payloads(new);rows=[]
    for k in sorted(a):
        cat,pack,identifier=k
        deltas=diff(norm(cat,a[k]),norm(cat,b[k])) if k in b else [['file','present','missing']]
        row=dict(category=cat,pack=pack,id=identifier,differences=deltas,identical_bytes=a[k]==b.get(k))
        if cat=='advancement':
            left=json.loads(a[k]);right=json.loads(b.get(k,b'{}'))
            row['criteria']=len(left['criteria'])
            row['display_changed']=left.get('display')!=right.get('display')
        if cat=='recipe':row['book_categories']=[json.loads(blob).get('category') for blob in (a[k],b.get(k,b'{}'))]
        rows.append(row)
    return {'original':hashlib.sha256(old.read_bytes()).hexdigest(),'port':hashlib.sha256(new.read_bytes()).hexdigest(),
            'counts':dict(collections.Counter(r['category'] for r in rows)),'checked':len(rows),
            'criteria':sum(r.get('criteria',0) for r in rows),'unmatched':sum(bool(r['differences']) for r in rows),
            'additional':sorted(set(b)-set(a)),'rows':rows}
if __name__=='__main__':
    old,new,out=map(Path,sys.argv[1:4])
    assert out.resolve() not in [old.resolve(),new.resolve()]
    report=compare(old,new)
    out.write_text(json.dumps(report,indent=2,ensure_ascii=False)+'\n',encoding='utf8')
    print({k:v for k,v in report.items() if k!='rows'})
    for r in report['rows']:
        if r['differences']:print(r['id'],str(r['differences'])[:640])
    sys.exit(1 if report['unmatched'] else 0)
