"""Splits src/ into shared files and versions/<v>/ from two git trees; every written byte comes from a blob."""
import subprocess,sys,os,re
W,A,B,packmode=sys.argv[1],sys.argv[2],sys.argv[3],len(sys.argv)>4
def git(*a,inp=None): return subprocess.run(['git','-C',W,*a],input=inp,capture_output=True,check=True).stdout
def tree(ref):
    o={}
    for e in git('ls-tree','-r','-z',ref,'--',*([] if packmode else ['src','libs'])).decode().split('\0'):
        if e: m,p=e.split('\t'); o[p]=(m.split()[0],m.split()[2])
    return o
V={'1.20.1':tree(A),'1.21.1':tree(B)}
KEEP_A=('AGENTS.md','CLAUDE.md','README.md','LICENSE','.gitignore','.gitattributes','CHANGELOG.md','fmu-module.gradle') if packmode else ('AGENTS.md','CLAUDE.md')
PACKS=('manuspacks','officialpacks','warfare44pack')
def target(p,v):
    if packmode:
        m=re.match(r'((?:archive\w+/)?)(java|resources)/(.*)',p); return f'{m[1]}versions/{v}/{m[2]}/{m[3]}' if m else None
    s=p.split('/')
    if s[0]=='libs': return p
    if s[1] in PACKS: return f'src/{s[1]}/versions/{v}/'+'/'.join(s[2:])
    return f'versions/{v}/'+p
new={};report={'shared':0,'1.20.1':0,'1.21.1':0};byhand=[]
for p in sorted(set(V['1.20.1'])|set(V['1.21.1'])):
    a,b=V['1.20.1'].get(p),V['1.21.1'].get(p)
    if a==b or (a and b and a[1]==b[1]): new[p]=a; report['shared']+=1
    elif p.split('/')[-1] in KEEP_A and a: new[p]=a; byhand+= [p] if b else []
    else:
        for v,x in (('1.20.1',a),('1.21.1',b)):
            if x: new[target(p,v) or p]=x; report[v]+=1
lines=[]
for p in V['1.20.1']:
    if p not in new: lines.append(f'0 {"0"*40}\t{p}')
for p,(m,h) in new.items(): lines.append(f'{m} {h}\t{p}')
git('update-index','-z','--index-info',inp=('\0'.join(lines)+'\0').encode())
print(report,'keep 1.20.1 copy, merge by hand:',byhand)
