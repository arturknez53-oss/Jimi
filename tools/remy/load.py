import sys; sys.path.insert(0,'/tmp')
from fbxp import *
import numpy as np, io, pickle
from PIL import Image
def load(path):
    v,n=parse(path); obj=[x for x in n if x[0]=='Objects'][0][2]
    tex={}
    for c in obj:
        if c[0]=='Video':
            nm=c[1][1].decode('latin1').split('\x00')[0]
            for x in c[2]:
                if x[0]=='Content' and x[1] and len(x[1][0])>100: tex[nm]=Image.open(io.BytesIO(bytes(x[1][0]))).convert('RGBA')
    meshes={}
    for c in obj:
        if c[0]!='Geometry': continue
        nm=c[1][1].decode('latin1').split('\x00')[0]; d={x[0]:x for x in c[2]}
        vt=d['Vertices'][1][0].reshape(-1,3); pi=d['PolygonVertexIndex'][1][0]
        uv=None;uvi=None
        for x in c[2]:
            if x[0]=='LayerElementUV':
                dd={y[0]:y for y in x[2]}; uv=dd['UV'][1][0].reshape(-1,2); uvi=dd['UVIndex'][1][0] if 'UVIndex' in dd else None
        tris=[];tuv=[];poly=[]
        for i,ix in enumerate(pi):
            poly.append(i)
            if ix<0:
                idx=[ (pi[j] if pi[j]>=0 else -pi[j]-1) for j in poly]
                for k in range(1,len(poly)-1): tris.append((idx[0],idx[k],idx[k+1])); tuv.append((poly[0],poly[k],poly[k+1]))
                poly=[]
        tris=np.array(tris); tuv=np.array(tuv)
        if uv is not None and uvi is not None: tuv=uvi[tuv]
        meshes[nm]=dict(v=vt,t=tris,uv=uv,tuv=tuv)
    return meshes,tex,obj
if __name__=='__main__':
    m,t,obj=load('/mnt/user-data/uploads/89ea131b-koles_stoi.fbx')
    for k,x in m.items(): print(k,x['v'].shape,x['t'].shape,x['v'].min(0),x['v'].max(0), None if x['uv'] is None else x['uv'].shape)
    print({k:v.size for k,v in t.items()})
    pickle.dump((m,{k:np.array(v) for k,v in t.items() if 'Diffuse' in k or 'Opacity' in k}),open('/tmp/fbx/data.pkl','wb'))
