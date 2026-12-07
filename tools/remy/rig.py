import sys; sys.path.insert(0,'/tmp'); sys.path.insert(0,'/tmp/fbx')
from load import *
def rigdata(path):
    v,n=parse(path)
    obj=[x for x in n if x[0]=='Objects'][0][2]; con=[x for x in n if x[0]=='Connections'][0][2]
    names={}; kind={}
    for c in obj:
        names[c[1][0]]=c[1][1].decode('latin1').split('\x00')[0]; kind[c[1][0]]=(c[0],c[1][2].decode('latin1') if len(c[1])>2 else '')
    par={}; clus={}; skin_geo={}; cl_skin={}; cl_bone={}
    for c in con:
        if c[1][0]!=b'OO': continue
        s,d=c[1][1],c[1][2]
        ks=kind.get(s,('',''));kd=kind.get(d,('',''))
        if ks[0]=='Model' and ks[1]=='LimbNode' and kd[0]=='Model': par[s]=d
        if ks[0]=='Deformer' and ks[1]=='Cluster' and kd[0]=='Deformer': cl_skin[s]=d
        if ks[0]=='Deformer' and ks[1]=='Skin' and kd[0]=='Geometry': skin_geo[s]=d
        if ks[0]=='Model' and ks[1]=='LimbNode' and kd[0]=='Deformer' and kd[1]=='Cluster': cl_bone[d]=s
    bones={}; 
    for c in obj:
        if c[0]=='Deformer' and c[1][2]==b'Cluster':
            cid=c[1][0]; d={x[0]:x[1][0] for x in c[2] if x[1] and isinstance(x[1][0],np.ndarray)}
            if 'Indexes' not in d: continue
            geo=names[skin_geo[cl_skin[cid]]]; b=cl_bone[cid]
            TL=d['TransformLink'].reshape(4,4).T; 
            bones.setdefault(b,dict(TL=TL))
            bones[b].setdefault('w',{})[geo]=(d['Indexes'].astype(int),d['Weights'])
    # all limb nodes (some may lack clusters)
    for c in obj:
        if c[0]=='Model' and c[1][2]==b'LimbNode' and c[1][0] not in bones:
            pass
    return names,par,bones
if __name__=='__main__':
    names,par,bones=rigdata('/mnt/user-data/uploads/89ea131b-koles_stoi.fbx')
    print(len(bones),len(par))
    for b,x in list(bones.items())[:8]: print(names[b],x['TL'][:3,3],[ (k,len(v[0])) for k,v in x['w'].items()],names.get(par.get(b)))
