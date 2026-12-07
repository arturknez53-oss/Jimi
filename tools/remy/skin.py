import sys; sys.path.insert(0,'/tmp/gen'); sys.path.insert(0,'/tmp'); sys.path.insert(0,'/tmp/fbx')
import numpy as np, math, pickle
from rig import *
import wojownik as W
from wojownik import render, TEAM
PATH='/mnt/user-data/uploads/89ea131b-koles_stoi.fbx'
m,tex,obj=load(PATH); names,par,bones=rigdata(PATH)
short={b:names[b].replace('mixamorig:','') for b in bones}
byname={v:k for k,v in short.items()}
# wagi na wierzchołek
NB=len(bones); bidx={b:i for i,b in enumerate(bones)}
for g,mm in m.items():
    nv=len(mm['v']); w=np.zeros((nv,NB),np.float32)
    for b,x in bones.items():
        if g in x['w']: i,ww=x['w'][g]; w[i,bidx[b]]=ww
    s=w.sum(1,keepdims=True); w=w/np.maximum(s,1e-6); mm['W']=w
HEIGHT=374.0-3.0; SC=1.9/HEIGHT
def rotm(ax,ang):
    c,s=math.cos(ang),math.sin(ang)
    return {'x':np.array([[1,0,0],[0,c,-s],[0,s,c]]),'y':np.array([[c,0,s],[0,1,0],[-s,0,c]]),'z':np.array([[c,-s,0],[s,c,0],[0,0,1]])}[ax]
def rot_xyz(r): return rotm('y',r[1])@rotm('x',r[0])@rotm('z',r[2])
def mats(pose,root=(0,0,0)):
    """pose: {nazwa kości: (rx,ry,rz) w osiach modelu (X lewo, Y góra, Z przód) wokół jej stawu}. Zwraca macierze 4x4 skórowania."""
    D={}
    order=[]
    def depth(b):
        d=0
        while b in par: b=par[b]; d+=1
        return d
    allb=sorted(set(bones)|set(par.values())&set(bones),key=depth)
    for b in sorted(bones,key=depth):
        p=par.get(b); Dp=D.get(p,np.eye(4)) if p in bones or p in D else np.eye(4)
        j=bones[b]['TL'][:3,3]; R=rot_xyz(pose.get(short[b],(0,0,0)))
        T=np.eye(4); T[:3,:3]=R; T[:3,3]=j-R@j
        D[b]=Dp@T
    return D
def skin_mesh(g,D):
    mm=m[g]; v=mm['v']; W_=mm['W']
    M=np.zeros((len(v),4,4)); 
    for b,i in bidx.items():
        col=W_[:,i]; nz=col>0
        if nz.any(): M[nz]+=col[nz,None,None]*D[b][None]
    vh=np.concatenate([v,np.ones((len(v),1))],1)
    return np.einsum('nij,nj->ni',M,vh)[:,:3], M
def normals(vp,t):
    n=np.zeros_like(vp); fn=np.cross(vp[t[:,1]]-vp[t[:,0]],vp[t[:,2]]-vp[t[:,0]])
    for k in range(3): np.add.at(n,t[:,k],fn)
    return n/ (np.linalg.norm(n,axis=1,keepdims=True)+1e-9), np.linalg.norm(fn,axis=1)/2
def tex_for(g):
    return {'Shoes':'Remy_Shoes_Diffuse','Tops':'Remy_Top_Diffuse','Bottoms':'Remy_Bottom_Diffuse','Hair':'Remy_Hair_Diffuse','Body':'Remy_Body_Diffuse','Eyes':'Remy_Body_Diffuse','Eyelashes':None}[g]
TEXS={k:np.array(v) for k,v in tex.items() if k in('Remy_Shoes_Diffuse','Remy_Top_Diffuse','Remy_Bottom_Diffuse','Remy_Hair_Diffuse','Remy_Body_Diffuse','Remy_Hair_Opacity')}
def cloud(pose,theta,team=0,parts=('Body','Hair','Eyes','Tops','Bottoms','Shoes'),tint=None,dens=2.0,seed=3,root=(0,0,0)):
    rng=np.random.default_rng(seed); D=mats(pose); P=[];N=[];C=[]
    ct,st=math.cos(theta),math.sin(theta)
    for g in parts:
        mm=m[g]; vp,Mv=skin_mesh(g,D); t=mm['t']
        # normalne: obrót częścią liniową
        vn,area=normals(vp,t)
        a=area*SC*SC; cnt=np.maximum((a*(PXSS**2)*dens).astype(int),0)+ (rng.random(len(a))<((a*(PXSS**2)*dens)%1)).astype(int)
        tri=np.repeat(np.arange(len(t)),cnt)
        r1=rng.random(len(tri)); r2=rng.random(len(tri)); fl=r1+r2>1; r1=np.where(fl,1-r1,r1); r2=np.where(fl,1-r2,r2)
        w0=1-r1-r2
        pos=w0[:,None]*vp[t[tri,0]]+r1[:,None]*vp[t[tri,1]]+r2[:,None]*vp[t[tri,2]]
        nn=w0[:,None]*vn[t[tri,0]]+r1[:,None]*vn[t[tri,1]]+r2[:,None]*vn[t[tri,2]]
        if g=='Eyelashes': continue
        tn=tex_for(g); 
        uv=mm['uv']; ui=mm['tuv'][tri]
        uvp=w0[:,None]*uv[ui[:,0]]+r1[:,None]*uv[ui[:,1]]+r2[:,None]*uv[ui[:,2]]
        T=TEXS[tn]; h,w_=T.shape[:2]
        px=np.clip((uvp[:,0]%1)*w_,0,w_-1).astype(int); py=np.clip((1-(uvp[:,1]%1))*h,0,h-1).astype(int)
        col=T[py,px,:3].astype(float)
        keep=np.ones(len(col),bool)
        if g=='Hair':
            O=TEXS['Remy_Hair_Opacity']; oh,ow=O.shape[:2]; o=O[np.clip((1-(uvp[:,1]%1))*oh,0,oh-1).astype(int),np.clip((uvp[:,0]%1)*ow,0,ow-1).astype(int),0]; keep=o>110
        if g=='Eyes': col=np.where(uvp[:,0:1]>-1e9,col,col)
        if tint and g in tint:
            lum=col.mean(1,keepdims=True)/150.0; col=np.clip(np.array(tint[g],float)*lum,0,255)
        P.append(pos[keep]);N.append(nn[keep]);C.append(col[keep])
    P=np.concatenate(P);N=np.concatenate(N);C=np.concatenate(C)
    # model -> świat: x=Z (przód), y=X (lewo), z=Y; skala; środek między stopami
    q=np.stack([P[:,2],P[:,0],P[:,1]-3.0],1)*SC; nq=np.stack([N[:,2],N[:,0],N[:,1]],1)
    Rz=np.array([[ct,-st,0],[st,ct,0],[0,0,1]]); q=q@Rz.T; nq=nq@Rz.T
    return q,nq,C
PXSS=28*4
def img(pose,theta,**kw):
    W.setframe(theta); return render(cloud(pose,theta,**kw))
