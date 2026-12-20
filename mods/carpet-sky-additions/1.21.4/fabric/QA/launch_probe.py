from pathlib import Path
import zipfile,json,os,subprocess,sys,shutil,time,hashlib
root=Path.cwd().resolve()
qa=root/'QA'
client=root/'.runtime/client'
base=root/'SkyAdditions-1.21.4'
cache=root/'.build/gradle/caches'
suite=os.getenv('CSA_SUITE','')
assert suite in ('','QuestRuntime','MobRuntime','WorldRuntime','CommandRuntime','ProgressRuntime','FieldRuntime','TradeRuntime')
work=root/'.build/qa'
if suite:work=work/suite
work.mkdir(exist_ok=True,parents=True)
bin=Path(os.environ['APPDATA'])/'.minecraft/runtime/java-runtime-delta/bin'
java=bin/'java.exe'
jvm=['-Djdk.net.unixdomain.tmpdir=C:/not-a-real-path-csa/socket']
def compile_probe():
    tmp=work/'classes'
    tmp.mkdir(exist_ok=True)
    jars=[p for p in (base/'.gradle').rglob('*.jar') if 'sources' not in p.name]
    game=next(p for p in jars if p.name.startswith('minecraft-merged-'))
    deps=[p for p in (client/'classpath.txt').read_text(encoding='utf-8-sig').splitlines() if p.endswith('.jar') and not p.endswith('1.21.4.jar')]
    cp=[str(base/'build/classes/java/main')]+list(map(str,jars))+deps
    f=work/'compile.args'
    f.write_text('-proc:none\n-encoding UTF-8\n-d "'+tmp.as_posix()+'"\n-classpath "'+';'.join(cp).replace(chr(92),'/')+'"\n"'+(qa/'Probe.java').as_posix()+'"\n"'+(qa/'Mechanisms.java').as_posix()+'"\n',encoding='utf8')
    if suite:
        with f.open('a',encoding='utf8') as args:args.write('"'+(qa/(suite+'.java')).as_posix()+'"\n')
    subprocess.run([str(bin/'javac.exe'),'-J-Dfile.encoding=UTF-8','@'+str(f)],check=True)
    with zipfile.ZipFile(work/'probe-named.jar','w') as z:
        for p in tmp.rglob('*.class'):z.write(p,p.relative_to(tmp).as_posix())
        z.writestr('fabric.mod.json',json.dumps({'schemaVersion':1,'id':'csa_qa','environment':'client','name':'Disposable test harness','version':'1.0.0','entrypoints':{'client':['qa.Probe']},'depends':{'carpetskyadditions':'*'}}))
    cp2=[str(p) for p in (cache/'modules-2/files-2.1').rglob('*.jar') if p.name.startswith(('tiny-remapper-','mapping-io-','asm-')) and 'sources' not in p.name]
    mappings=next((cache/'fabric-loom/1.21.4').rglob('mappings.tiny'))
    probe=work/'qa-probe.jar'
    if probe.exists():probe.unlink()
    subprocess.run([str(java),*jvm,'-cp',';'.join(cp2),'net.fabricmc.tinyremapper.Main',str(work/'probe-named.jar'),str(probe),str(mappings),'named','intermediary',str(game)],check=True)
def run(mode):
    assert mode in ('oak','acacia','normal')
    out=work/(mode+'-'+time.strftime('%H%M%S'))
    out.mkdir()
    (out/'QA_SANDBOX').touch()
    (out/'mods').mkdir()
    (out/'options.txt').write_text('version:4189\nfullscreen:false\nonboardAccessibility:false\nsoundCategory_master:0.0\nrenderDistance:3\nsimulationDistance:5\nmaxFps:40\nlang:en_us\n'.replace('lang:en_us','lang:zh_cn' if mode=='acacia' else 'lang:en_us'),encoding='utf8')
    release=root/'空岛模组-1.21.4'
    prod=next(release.glob('carpetskyadditions-*.jar'))
    with zipfile.ZipFile(next(release.glob('*含前置.zip'))) as bundle:
        for n in bundle.namelist():
            if n.startswith('mods/') and n.endswith('.jar'):
                (out/'mods'/Path(n).name).write_bytes(bundle.read(n))
    assert prod.read_bytes()==(out/'mods'/prod.name).read_bytes()
    (out/'hashes.txt').write_text(''.join(hashlib.sha256(p.read_bytes()).hexdigest()+'  '+p.name+'\n' for p in sorted((out/'mods').glob('*.jar'))))
    shutil.copy2(work/'qa-probe.jar',out/'mods'/'qa-probe.jar')
    if suite=='ProgressRuntime':
        from progress_fixtures import fixtures
        fixtures(out,mode)
    if mode=='acacia' and not suite:
        with zipfile.ZipFile(out/'mods'/'qa-probe.jar','a') as z:
            z.writestr('data/carpetskyadditions/worldgen/configured_feature/sky_island.json',
                json.dumps({'type':'carpetskyadditions:locatable_structure','config':{'structure':'carpetskyadditions:spawn_platform','pos':[-4,82,-1]}}))
    targets=[]
    with zipfile.ZipFile(prod) as z:
        for n in z.namelist():
            v=n.split('/')
            if len(v)<6 or v[:3]!=['resourcepacks','skyblock','data'] or v[4] not in ['advancement','recipe','loot_table','function'] or n.endswith('/'):continue
            targets.append(v[4]+' '+v[3]+':'+'/'.join(v[5:]).rsplit('.',1)[0])
    (out/'targets.txt').write_text('\n'.join(targets))
    args=json.loads((client/'launch.json').read_text(encoding='utf-8-sig'))
    args[args.index('--gameDir')+1]=str(out)
    args[args.index('--width')+1]='780'
    args[args.index('--height')+1]='460'
    si=subprocess.STARTUPINFO()
    si.dwFlags|=subprocess.STARTF_USESHOWWINDOW
    si.wShowWindow=subprocess.SW_HIDE
    print(out,flush=True)
    with (out/'console.log').open('wb') as log:
        p=subprocess.Popen([str(java),*jvm,'-Dqa.mode='+mode,'-Dqa.suite='+suite,*args],cwd=out,stdout=log,stderr=subprocess.STDOUT,stdin=subprocess.DEVNULL,creationflags=subprocess.CREATE_NO_WINDOW,startupinfo=si)
        try:p.wait(timeout=210)
        except subprocess.TimeoutExpired:p.terminate();p.wait(timeout=10)
    txt=(out/'console.log').read_text(encoding='utf8',errors='replace')
    print('\n'.join(l[:380] for l in txt.splitlines() if any(key in l for key in ['CSA_TEST','Caused by:','Exception in thread','ERROR]','Description:','Failed to initialize','Game crashed','Incompatible mod','MIXIN']))[-3600:],flush=True)
    if 'CSA_TEST PASS '+mode not in txt or 'CSA_TEST FAIL' in txt or p.returncode:sys.exit(1)
for mode in sys.argv[1:]:
    if mode=='compile':compile_probe()
    else:run(mode)
