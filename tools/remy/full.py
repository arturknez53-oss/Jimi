import sys; sys.path.insert(0,'/tmp/fbx'); sys.path.insert(0,'/tmp/gen')
from figv import *
import os
out='/tmp/fbx/out/'; os.makedirs(out,exist_ok=True)
for an in ['idle','walk','walk_berry','gather_berry','fish','build','farm','chop','mine','hunt']:
    for d in wies.DIRS:
        for team,suf in ((0,''),(1,'_r')):
            wies.strip(d,an,team).save(out+'rolnik_%s_%s%s.webp'%(an,d,suf),lossless=True,quality=100,method=6)
    print(an,flush=True)
print('DONE',flush=True)
