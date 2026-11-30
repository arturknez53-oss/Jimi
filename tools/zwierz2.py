import sys; sys.path.insert(0,'/tmp/gen')
import numpy as np, math
import zwierz as Z
import wojownik as W
from wojownik import sphere,capsule,cat,DIRS
from gltfskin import Model
from PIL import Image
vecs=Z.vecs; smooth=Z.smooth
_M={}
def mdl(n):
    if n not in _M: _M[n]=Model(n)
    return _M[n]
def srgb(c): c=np.clip(c,0,1); return np.where(c<=0.0031308,12.92*c,1.055*c**(1/2.4)-0.055)*255
def axrot(ax,a):
    c,s=math.cos(a),math.sin(a)
    if ax=='x': return np.array([[1,0,0],[0,c,-s],[0,s,c]])
    if ax=='y': return np.array([[c,0,s],[0,1,0],[-s,0,c]])
    return np.array([[c,-s,0],[s,c,0],[0,0,1]])
def mesh_prims(mname,aname,t,extra,scale,cols,theta,mod=None):
    m=mdl(mname); f,r,Zv=vecs(theta)
    Pp,Nn=m.pose(aname,t,extra)
    if mod: Pp=mod(Pp)
    Pp=Pp.copy(); Pp[:,1]-=Pp[:,1].min()
    loc=np.stack([Pp[:,2],-Pp[:,0],Pp[:,1]],1)*scale
    tri=loc[m.I]; e1=tri[:,1]-tri[:,0]; e2=tri[:,2]-tri[:,0]
    nn=np.cross(e1,e2); ln=np.linalg.norm(nn,axis=1); ar=ln/2; nn=nn/np.maximum(ln,1e-9)[:,None]
    vn=np.stack([Nn[:,2],-Nn[:,0],Nn[:,1]],1)[m.I].mean(1)
    nn[(nn*vn).sum(1)<0]*=-1
    cnt=np.maximum(1,(ar*(W.PX*W.SS)**2*2.2).astype(int)); fi=np.repeat(np.arange(len(cnt)),cnt)
    u=np.random.rand(len(fi),2); mk=u.sum(1)>1; u[mk]=1-u[mk]
    P=tri[fi,0]+u[:,:1]*e1[fi]+u[:,1:]*e2[fi]; N=nn[fi]
    pc=m.PRIM[m.I[:,0]][fi]
    col=np.array(cols,float)[pc]
    world=lambda L: np.outer(L[:,0],f)+np.outer(L[:,1],r)+np.outer(L[:,2],Zv)
    return world,[(world(P),world(N),col)],Pp*scale,m
def owca(theta,anim,fr):
    ex={}; t=0.0; aname='Idle'
    if anim=='idle': t=fr/4*6.25
    elif anim=='graze':
        a=-1.0*(math.sin(fr/6*math.pi)**0.7); ex={'Neck':axrot('x',a*0.9),'Head':axrot('x',a*0.5)}
    elif anim=='die': aname='Death'; t=fr/5*1.0833
    world,prims,loc,m=mesh_prims('Sheep',aname,t,ex,0.155,[(240,238,228),(58,50,46)],theta)
    return cat(prims)
def dzik(theta,anim,fr):
    ex={}; t=0.0
    if anim=='idle': t=fr/4*6.25
    elif anim=='graze':
        a=-1.0*(math.sin(fr/6*math.pi)**0.7); ex={'Neck':axrot('x',a*0.9),'Head':axrot('x',a*0.5)}
    def mod(P):
        P=P.copy(); k=smooth((P[:,2]+1.0)/3.0)   # wyzszy przod, "lopatka"
        P[:,1]*=1+0.18*k; return P
    SC=0.105
    world,prims,Pp,m=mesh_prims('Pig','Idle',t,ex,SC,[(84,68,56),(40,33,30)],theta,mod)
    G=lambda x,y,z: world(np.array([[z,-x,y]])*SC)[0]
    # po modzie i przesunieciu Pp jest w jednostkach loc (juz razy SC); policz w glTF-owych
    V=Pp/SC
    tip=V[np.argmax(V[:,2]+0.6*V[:,1])]
    zt,yt=tip[2],tip[1]
    for sg in (-1,1):
        a=G(sg*0.55,yt-0.25,zt-0.55); b=G(sg*0.75,yt+0.4,zt-0.15)
        prims.append(capsule(a,b,0.014,(236,230,215)))
    # grzywa: szczeciniaste kepki wzdluz grzbietu
    for zs in np.linspace(-2.6,2.6,13):
        sel=(np.abs(V[:,0])<0.5)&(np.abs(V[:,2]-zs)<0.35)&(V[:,1]>2.0)
        if not sel.any(): continue
        y=V[sel,1].max()
        prims.append(capsule(G(0,y-0.15,zs),G(0,y+0.45,zs-0.25),0.012,(34,28,24)))
    return cat(prims)
def frame(name,dname,anim,fr):
    Z.setup(name); th=math.radians(DIRS[dname]); np.random.seed(21)
    return W.render(Z.BUILD[name](th,anim,fr))
Z.frame=frame
Z.BUILD['owca']=owca; Z.BUILD['dzik']=dzik
if __name__=='__main__':
    items=[('owca','SE','idle',0),('owca','E','graze',3),('owca','W','die',5),('owca','S','idle',0),('owca','NE','idle',2),
           ('dzik','SE','idle',0),('dzik','E','graze',3),('dzik','W','idle',1),('dzik','S','idle',0),('dzik','NE','idle',2)]
    sheet=Image.new('RGBA',(5*90*4,2*90*4),(86,140,58,255))
    for k,(n,d,an,fr) in enumerate(items):
        im=Z.frame(n,d,an,fr); sheet.alpha_composite(im.resize((im.width*4,im.height*4),Image.LANCZOS),((k%5)*90*4,(k//5)*90*4))
    sheet.save('/tmp/gen/z3.png')
