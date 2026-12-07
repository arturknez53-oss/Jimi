import sys; sys.path.insert(0,'/tmp/gen')
import numpy as np, math
import wojownik as W
from wojownik import sphere,capsule,cat,DIRS
from PIL import Image
_H=np.load('/tmp/gen/horse.npz'); _POS=_H['pos'].astype(float); _IDX=_H['idx']; _TG=_H['tg'].astype(float)
ZC=-25.0
CFG={'sarna':dict(F=86,AX=43,AY=60,PX=34,SHX=19,SHY=6),'owca':dict(F=53,AX=26.5,AY=36,PX=31,SHX=12,SHY=4),'dzik':dict(F=69,AX=34.5,AY=47,PX=33,SHX=15,SHY=5)}
NF={'sarna':{'idle':4,'graze':6,'die':6,'walk':8},'owca':{'idle':4,'graze':6,'die':6},'dzik':{'idle':4,'graze':6}}
def setup(name):
    c=CFG[name]; W.F=c['F']; W.AX=c['AX']; W.AY=c['AY']; W.PX=c['PX']; W.SHX=c['SHX']; W.SHY=c['SHY']
def vecs(theta):
    f=np.array([math.cos(theta),math.sin(theta),0.0]); return f,np.array([f[1],-f[0],0.0]),np.array([0,0,1.0])
def smooth(x): x=np.clip(x,0,1); return x*x*(3-2*x)
def deer(theta,anim,fr):
    f,r,Z=vecs(theta); W.setframe(theta)
    HS=0.0060
    WK=anim=='walk'
    V=(_POS+_TG[0]).copy()
    V[:,2]=np.where(V[:,2]<60,60+(V[:,2]-60)*0.8,V[:,2])
    idx0=int(np.argmax(V[:,1]))
    low=V[:,1]<96
    WKp=fr/8*2*math.pi
    nod={'idle':0.06*math.sin(fr/4*2*math.pi),'graze':0.0,'die':0.0,'walk':0.0}[anim]
    if anim=='graze':
        p=fr/6; a=1.15*(math.sin(p*math.pi)**0.7)
    else: a=nod
    pz,py=25.0,120.0
    wgt=smooth((V[:,2]-20)/45.0)*(V[:,1]>95)
    dz=V[:,2]-pz; dy=V[:,1]-py; al=a*wgt
    nz=pz+dz*np.cos(al)+dy*np.sin(al); ny=py-dz*np.sin(al)+dy*np.cos(al)
    V[:,2]=nz; V[:,1]=ny
    V[:,1]-=V[:,1][V[:,1]<60].min()
    loc=np.stack([(V[:,2]-ZC)*HS,V[:,0]*HS,V[:,1]*HS],1)
    keep=(V[_IDX,1]>=96).all(1)
    tri=loc[_IDX[keep]]; e1=tri[:,1]-tri[:,0]; e2=tri[:,2]-tri[:,0]
    nn=np.cross(e1,e2); ar=np.linalg.norm(nn,axis=1)/2; nn=nn/np.maximum(np.linalg.norm(nn,axis=1),1e-9)[:,None]
    cen=tri.mean(1); ref=np.stack([np.zeros(len(cen)),np.zeros(len(cen)),np.clip(cen[:,2],0.15,0.7)],1)
    nn[((nn*(cen-ref)).sum(1)<0)]*=-1
    cnt=np.maximum(1,(ar*(W.PX*W.SS)**2*2.2).astype(int)); fi=np.repeat(np.arange(len(cnt)),cnt)
    u=np.random.rand(len(fi),2); m=u.sum(1)>1; u[m]=1-u[m]
    P=tri[fi,0]+u[:,:1]*e1[fi]+u[:,1:]*e2[fi]; N=nn[fi]
    col=np.tile(np.array((176,130,84),float),(len(P),1))
    col[P[:,2]<0.3]=(112,80,52); col[P[:,2]<0.04]=(40,32,30)
    col[(P[:,0]<-0.55)&(P[:,2]>0.45)]=(226,208,176)       # jasny zad
    belly=N[:,2]<-0.5; col[belly]=(205,176,140)
    world=lambda L: np.outer(L[:,0],f)+np.outer(L[:,1],r)+np.outer(L[:,2],Z)
    prims=[(world(P),world(N),col)]
    ht=loc[idx0]
    # poroze
    for sg in (-1,1):
        b=ht+np.array([-0.02,sg*0.04,0.03]); 
        pts=[b,b+np.array([-0.06,sg*0.1,0.2]),b+np.array([-0.04,sg*0.17,0.4])]
        for A,B in zip(pts[:-1],pts[1:]): prims.append(capsule(world(A[None])[0],world(B[None])[0],0.017,(214,196,160)))
        for t0,d in ((1,(0.12,sg*0.05,0.12)),(2,(0.1,sg*0.04,0.1))):
            S=pts[t0]; prims.append(capsule(world(S[None])[0],world((S+np.array(d))[None])[0],0.013,(214,196,160)))
    prims.append(sphere(world(np.array([[0.02,0,0.7]]))[0],0.22,(176,130,84),sc=(1.95,0.82,0.78)))
    prims.append(sphere(world(np.array([[0.02,0,0.62]]))[0],0.2,(205,176,140),sc=(1.8,0.7,0.5)))
    # nogi od nowa: pionowe, z krokiem
    yoff=0.0
    gp=anim=='graze'; g=(math.sin(fr/6*math.pi)**0.7) if gp else 0.0
    for (zh,sd,gi) in ((0.29,-1,0),(0.29,1,1),(-0.29,-1,1),(-0.29,1,0)):
        hip=np.array([zh,sd*0.085,0.585-0.03*g*(zh>0)]); L1=0.29; L2=0.30
        a1=b1=0.0
        if anim=='walk':
            ph=WKp+(0 if gi==0 else math.pi); a1=0.42*math.sin(ph); b1=a1-0.55*max(0.0,math.cos(ph))
        if gp and zh>0: a1=0.0; b1=-0.0
        k=hip+np.array([math.sin(a1)*L1,0,-math.cos(a1)*L1]); ft=k+np.array([math.sin(b1)*L2,0,-math.cos(b1)*L2])
        if gp and zh>0: ft=k+np.array([-0.05*g,0,-L2*(1-0.28*g)]); k=k+np.array([0.04*g,0,-0.06*g])
        sh=np.array([0.0,0.0,0.0])
        W_=lambda v: world(v[None])[0]
        prims.append(capsule(W_(hip),W_(k),0.042,(150,105,66))); prims.append(capsule(W_(k),W_(ft),0.03,(110,78,50)))
        prims.append(sphere(W_(ft),0.036,(40,32,30),sc=(1,1,0.8)))
        prims.append(sphere(W_(hip),0.075,(150,105,66)))
    return cat(prims)
def sheep(theta,anim,fr):
    f,r,Z=vecs(theta); W.setframe(theta)
    WOOL=(236,232,220); DARKF=(62,52,48); LEG=(70,60,56)
    P=lambda a,b,c: f*a+r*b+Z*c
    hd={'idle':0.08*math.sin(fr/4*2*math.pi),'graze':math.sin(fr/6*math.pi)**0.6,'die':0.0}[anim]
    pr=[]
    for a,b,c,rad in [(0,0,.52,.27),(.2,0,.5,.25),(-.2,0,.5,.25),(0,.13,.6,.22),(0,-.13,.6,.22),(.18,.1,.56,.2),(.18,-.1,.56,.2),(-.2,.1,.55,.2),(-.2,-.1,.55,.2),(0,0,.66,.2),(-.3,0,.5,.18)]:
        pr.append(sphere(P(a,b,c),rad,WOOL,sc=(1,1,0.95)))
    nb=P(.36,0,.58); hp=P(.52+0.06*hd,0,.66-0.4*hd)
    pr.append(capsule(nb,hp,0.09,WOOL)); pr.append(sphere(hp+P(.07,0,-.01),0.11,DARKF,sc=(1.35,0.8,1.0)))
    pr.append(sphere(hp+P(.0,0,.08),0.1,WOOL,sc=(1,1,0.7)))   # czub weły
    for sg in (-1,1):
        pr.append(capsule(hp+P(0,sg*.07,.03),hp+P(-.07,sg*.17,.0),0.025,DARKF))
        pr.append(sphere(hp+P(.1,sg*.05,.03),0.014,(15,12,10)))
    for fo in (.26,-.26):
        for sg in (-.11,.11):
            pr.append(capsule(P(fo,sg,.34),P(fo,sg,.04),0.028,LEG)); pr.append(sphere(P(fo,sg,.02),0.035,(30,26,24),sc=(1.2,1,.7)))
    pr.append(sphere(P(-.42,0,.5),0.06,WOOL))
    return cat(pr)
def boar(theta,anim,fr):
    f,r,Z=vecs(theta); W.setframe(theta)
    FUR=(86,70,58); DARK=(48,40,36); BEL=(118,98,80); SKIN=(150,118,112); IV=(236,230,215)
    P=lambda a,b,c: f*a+r*b+Z*c
    hd={'idle':0.1*math.sin(fr/4*2*math.pi),'graze':math.sin(fr/6*math.pi)**0.6}[anim]
    pr=[]
    pr.append(sphere(P(0,0,.52),0.45,FUR,sc=(1.0,0.55,0.6)))
    pr.append(sphere(P(0,0,.38),0.35,BEL,sc=(0.9,0.6,0.35)))
    pr.append(sphere(P(.3,0,.6),0.3,FUR,sc=(0.85,0.85,1.0)))
    pr.append(sphere(P(-.32,0,.52),0.28,FUR,sc=(0.85,0.85,0.95)))
    for a,b in [(.4,.86),(.25,.9),(.08,.88),(-.1,.84),(-.28,.78)]:
        pr.append(capsule(P(a,0,b),P(a-.12,0,b-.04),0.03,DARK))
    hp=P(.56+0.08*hd,0,.5-0.2*hd)
    pr.append(sphere(hp,0.18,FUR,sc=(1.15,0.8,0.9)))
    sn=hp+P(.2+0.03*hd,0,-.04-0.05*hd)
    pr.append(capsule(hp+P(.05,0,-.01),sn,0.085,FUR)); pr.append(sphere(sn+P(.02,0,0),0.07,SKIN,sc=(0.8,1.0,0.9)))
    for sg in (-1,1):
        pr.append(sphere(sn+P(.02,sg*.035,0.0),0.02,DARK))
        pr.append(capsule(sn+P(-.05,sg*.065,-.04),sn+P(-.02,sg*.08,.07),0.014,IV))      # kly
        pr.append(capsule(hp+P(-.03,sg*.09,.1),hp+P(-.05,sg*.12,.24),0.035,DARK))       # uszy
        pr.append(sphere(hp+P(.1,sg*.1,.06),0.016,(12,10,8)))
    for fo in (.3,-.3):
        for sg in (-.15,.15):
            pr.append(capsule(P(fo,sg,.34),P(fo,sg,.05),0.055,DARK)); pr.append(sphere(P(fo,sg,.03),0.058,(26,22,20),sc=(1.1,1,.7)))
    pr.append(capsule(P(-.5,0,.5),P(-.58,0,.34),0.02,DARK))
    return cat(pr)
def tilt_side(pts,theta,ang):
    p,n,c=pts; f,r,Z=vecs(theta); g=r if r[0]>=0 else -r; ca,sa=math.cos(ang),math.sin(ang)
    def rot(v):
        a=v@g; b=v@Z; rest=v-np.outer(a,g)-np.outer(b,Z)
        return rest+np.outer(a*ca+b*sa,g)+np.outer(-a*sa+b*ca,Z)
    return rot(p),rot(n),c
BUILD={'sarna':deer,'owca':sheep,'dzik':boar}
def frame(name,dname,anim,fr):
    setup(name); th=math.radians(DIRS[dname]); np.random.seed(21)
    if anim=='die':
        pts=BUILD[name](th,'idle',0); ang=[0,0.25,0.6,1.0,1.4,1.5708][fr]
        return W.render(tilt_side(pts,th,ang))
    return W.render(BUILD[name](th,anim,fr))
def strip(name,dname,anim):
    n=NF[name][anim]; F=CFG[name]['F']; im=Image.new('RGBA',(F*n,F),(0,0,0,0))
    for i in range(n): im.paste(frame(name,dname,anim,i),(i*F,0))
    return im
if __name__=='__main__':
    items=[('sarna','SE','idle',0),('sarna','E','graze',3),('sarna','W','die',4),('owca','SE','idle',0),('owca','E','graze',3),('owca','S','idle',0),('dzik','SE','idle',0),('dzik','W','graze',3),('dzik','NE','idle',0)]
    sheet=Image.new('RGBA',(5*90*4,2*90*4),(86,140,58,255))
    for k,(n,d,an,fr) in enumerate(items):
        im=frame(n,d,an,fr); sheet.alpha_composite(im.resize((im.width*4,im.height*4),Image.LANCZOS),((k%5)*90*4,(k//5)*90*4))
    sheet.save('/tmp/gen/z1.png')
