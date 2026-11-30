import sys; sys.path.insert(0,'/tmp/gen')
import json,base64,numpy as np,math
import wojownik as W
from wojownik import cat
from PIL import Image
import bud
D='/home/claude/ext/rts/assets/UltimateFantasyRTS/glTF/'
CT={5120:np.int8,5121:np.uint8,5122:np.int16,5123:np.uint16,5125:np.uint32,5126:np.float32}
NC={'SCALAR':1,'VEC2':2,'VEC3':3,'VEC4':4}
def srgb(c): c=np.clip(np.array(c,float),0,1); return np.where(c<=0.0031308,12.92*c,1.055*c**(1/2.4)-0.055)*255
def qm(q):
    x,y,z,w=q; return np.array([[1-2*(y*y+z*z),2*(x*y-z*w),2*(x*z+y*w)],[2*(x*y+z*w),1-2*(x*x+z*z),2*(y*z-x*w)],[2*(x*z-y*w),2*(y*z+x*w),1-2*(x*x+y*y)]])
def load(name):
    g=json.load(open(D+name+'.gltf')); buf=[base64.b64decode(b['uri'].split(',')[1]) for b in g['buffers']]
    def acc(i):
        a=g['accessors'][i]; bv=g['bufferViews'][a['bufferView']]; n=NC[a['type']]; dt=CT[a['componentType']]
        o=bv.get('byteOffset',0)+a.get('byteOffset',0); d=np.frombuffer(buf[bv['buffer']],dt,count=a['count']*n,offset=o)
        return d.reshape(a['count'],n) if n>1 else d
    P=[];I=[];C=[];off=0
    def walk(ni,M):
        n=g['nodes'][ni]; L=np.eye(4)
        if 'matrix' in n: L=np.array(n['matrix']).reshape(4,4).T
        else:
            if 'scale' in n: L[:3,:3]=np.diag(n['scale'])
            if 'rotation' in n: L[:3,:3]=qm(n['rotation'])@L[:3,:3]
            if 'translation' in n: L[:3,3]=n['translation']
        M=M@L
        nonlocal off
        if 'mesh' in n:
            for p in g['meshes'][n['mesh']]['primitives']:
                v=acc(p['attributes']['POSITION']).astype(float); v=v@M[:3,:3].T+M[:3,3]
                idx=acc(p['indices']).astype(int).reshape(-1,3)+off; off+=len(v)
                col=srgb(g['materials'][p.get('material',0)]['pbrMetallicRoughness'].get('baseColorFactor',[.7,.7,.7])[:3])
                P.append(v); I.append(idx); C.append(np.tile(col,(len(idx),1)))
        for c in n.get('children',[]): walk(c,M)
    for r in g['scenes'][0]['nodes']: walk(r,np.eye(4))
    return np.vstack(P),np.vstack(I),np.vstack(C)
def prims_for(name,w,h,fill=0.92,rot=0,boost=1.0,seed=3):
    np.random.seed(seed)
    P,I,C=load(name)
    c=math.cos(rot); s=math.sin(rot); R=np.array([[c,0,s],[0,1,0],[-s,0,c]]); P=P@R.T
    P[:,1]-=P[:,1].min()
    ext=max(P[:,0].max()-P[:,0].min(),P[:,2].max()-P[:,2].min())
    sc=fill*max(w,h)*math.sqrt(2)/ext*boost   # rozpietosc w jednostkach swiata (kafel=sqrt2)
    cx=(P[:,0].max()+P[:,0].min())/2; cz=(P[:,2].max()+P[:,2].min())/2
    P[:,0]-=cx; P[:,2]-=cz; P*=sc
    gc=bud.G(w/2,h/2)   # srodek obrysu w swiecie
    V=np.stack([P[:,0]+gc[0],-P[:,2]+gc[1],P[:,1]],1)
    tri=V[I]; e1=tri[:,1]-tri[:,0]; e2=tri[:,2]-tri[:,0]
    nn=np.cross(e1,e2); ln=np.linalg.norm(nn,axis=1); ar=ln/2; nn=nn/np.maximum(ln,1e-9)[:,None]
    cen=tri.mean(1); mid=np.array([gc[0],gc[1],V[:,2].max()*0.4])
    nn[(nn*(cen-mid)).sum(1)<0]*=-1 if False else 1
    cnt=np.maximum(1,(ar*(W.PX*W.SS)**2*1.8).astype(int)); fi=np.repeat(np.arange(len(cnt)),cnt)
    u=np.random.rand(len(fi),2); m=u.sum(1)>1; u[m]=1-u[m]
    Pp=tri[fi,0]+u[:,:1]*e1[fi]+u[:,1:]*e2[fi]
    return Pp,nn[fi],C[fi],gc
def sprite(name,w,h,team,**kw):
    p,n,c,gc=prims_for(name,w,h,**kw)
    img=W.render((p,n,c),shadow=False)
    a=np.array(img)[:,:,3]; ys,xs=np.where(a>8); x0,x1,y0,y1=max(xs.min()-3,0),xs.max()+4,max(ys.min()-3,0),ys.max()+4
    return img.crop((x0,y0,x1,y1)),W.AX-x0,W.AY-y0
if __name__=='__main__':
    import os
    sets={'dom':('Houses_%s_1_Level%d',2,2),'ratusz':('TownCenter_%s_Level%d',3,3),'spichlerz':('Storage_%s_Level%d',2,2),'koszary':('Barracks_%s_Level%d',2,2),'wieza':('WatchTower_%s_Level%d',2,2)}
    rows=[]
    for k,(pat,w,h) in sets.items():
        ims=[]
        for age in ('FirstAge','SecondAge'):
            for lv in (1,2,3):
                nm=pat%(age,lv)
                if not os.path.exists(D+nm+'.gltf'): nm=nm.replace('Level3','Leve3')
                ims.append(sprite(nm,w,h,0)[0])
        rows.append(ims)
    Wd=max(sum(i.width+8 for i in r) for r in rows); Hs=[max(i.height for i in r) for r in rows]
    sh=Image.new('RGBA',(Wd,sum(Hs)+8*len(rows)),(86,140,58,255)); y=0
    for r,hh in zip(rows,Hs):
        x=0
        for i in r: sh.alpha_composite(i,(x,y+hh-i.height)); x+=i.width+8
        y+=hh+8
    sh.save('/tmp/gen/b2.png'); print(sh.size)
