import sys; sys.path.insert(0,'/tmp/gen')
import numpy as np, math
import wojownik as W
from wojownik import sphere,capsule,disc,cat,TEAM,DIRS,BRONZE,STEEL,WOOD,DARK
import wies
from wies import fig,ease
from PIL import Image
W.F=96; W.AX=48; W.AY=78; W.SHX=24; W.SHY=7
HORSE=(166,170,180); MANE=(206,208,214); HOOF=(36,33,35)
NF={'idle':4,'walk':8,'attack':6,'die':6}

_H=np.load('/tmp/gen/horse.npz'); _POS=_H['pos'].astype(float); _IDX=_H['idx']; _TG=_H['tg'].astype(float)
HS=0.0092; ZC=-25.0
def horse_mesh(f,r,Z,fi,tc,coat=(150,154,164),legc=(44,46,54)):
    V=_POS+_TG[fi]; V=V.copy(); V[:,1]-=V[:,1].min()
    loc=np.stack([(V[:,2]-ZC)*HS,V[:,0]*HS,V[:,1]*HS],1)       # fw, rt, up
    tri=loc[_IDX]; e1=tri[:,1]-tri[:,0]; e2=tri[:,2]-tri[:,0]
    nn=np.cross(e1,e2); ar=np.linalg.norm(nn,axis=1)/2; nn=nn/np.maximum(np.linalg.norm(nn,axis=1),1e-9)[:,None]
    cen=tri.mean(1); ref=np.stack([np.zeros(len(cen)),np.zeros(len(cen)),np.clip(cen[:,2],0.2,1.0)],1)
    out=(cen-ref)[:,:]; flip=((nn*out).sum(1)<0); nn[flip]*=-1
    cnt=np.maximum(1,(ar*(PX_*SS_)**2*2.2).astype(int))
    fi_=np.repeat(np.arange(len(cnt)),cnt)
    u=np.random.rand(len(fi_),2); m=u.sum(1)>1; u[m]=1-u[m]
    P=tri[fi_,0]+u[:,:1]*e1[fi_]+u[:,1:]*e2[fi_]; N=nn[fi_]
    col=np.tile(np.array(coat,float),(len(P),1))
    low=P[:,2]<0.42; col[low]=legc
    col[(P[:,2]<0.07)]=(34,31,33)
    world=lambda L: np.outer(L[:,0],f)+np.outer(L[:,1],r)+np.outer(L[:,2],Z)
    cb=V[(abs(V[:,2]-ZC)<30)&(abs(V[:,0])<15)][:,1].max()*HS
    return (world(P),world(N),col),cb
PX_=28.0; SS_=4

def horse(f,r,Z,ph,anim,fr,tc):
    pr=[]; bz=1.02
    bob=0.02*math.sin(ph*2) if anim=='walk' else 0.01*math.sin(ph)
    c=Z*(bz+bob)
    LEG=(46,48,56); BELLY=(190,192,198); MUZ=(118,116,124)
    pr.append(sphere(c,0.5,HORSE,sc=(1.22,0.46,0.62)))                       # gleboka beczka
    pr.append(sphere(c-Z*0.16,0.4,BELLY,sc=(1.0,0.6,0.35)))
    pr.append(sphere(c+f*0.4+Z*0.0,0.34,HORSE,sc=(0.75,0.82,1.2)))           # klatka
    pr.append(sphere(c+f*0.42+Z*0.3,0.2,HORSE,sc=(0.9,0.85,0.7)))            # kłąb
    for sg in (-1,1): pr.append(sphere(c-f*0.44+r*sg*0.12-Z*0.02,0.3,HORSE,sc=(0.95,0.72,1.05)))  # mięśnie zadu
    pr.append(sphere(c-f*0.5+Z*0.12,0.26,HORSE,sc=(0.8,0.9,0.85)))
    for sg in (-1,1): pr.append(sphere(c+f*0.36+r*sg*0.13-Z*0.18,0.15,HORSE,sc=(0.8,0.7,1.2)))     # lopatki
    sh=c+f*0.5+Z*0.22
    p1=sh+f*0.1+Z*0.3; p2=p1+f*0.1+Z*0.28
    hd=p2+f*0.1+Z*0.02+(Z*0.03*math.sin(ph) if anim=='walk' else 0)
    pr.append(capsule(sh,p1,0.175,HORSE)); pr.append(capsule(p1,p2,0.13,HORSE)); pr.append(capsule(p2,hd,0.095,HORSE))
    dirh=f*0.52-Z*0.85; dirh=dirh/np.linalg.norm(dirh)
    mid=hd+dirh*0.3; m2=hd+dirh*0.44; tip=hd+dirh*0.55
    pr.append(capsule(hd,mid,0.105,HORSE))                                   # czaszka, plaskie czolo
    pr.append(sphere(hd+dirh*0.1-Z*0.0+f*0.01,0.13,HORSE,sc=(0.75,0.85,1.05)))  # policzek
    pr.append(capsule(mid,m2,0.075,HORSE)); pr.append(capsule(m2,tip,0.058,MUZ))  # nos zwezajacy sie
    pr.append(sphere(tip,0.062,MUZ,sc=(0.9,0.95,0.9)))
    pr.append(capsule(mid-f*0.02-Z*0.04,m2-Z*0.04,0.05,HORSE))                # zuchwa
    for sg in (-1,1):
        pr.append(sphere(tip+r*sg*0.035+f*0.01,0.02,(36,26,24)))
        pr.append(sphere(hd+dirh*0.08+r*sg*0.09+Z*0.06,0.024,(18,12,10)))
        pr.append(capsule(hd+r*sg*0.06+Z*0.06,hd+r*sg*0.075+Z*0.26-f*0.03,0.03,HORSE))
    # grzywa: dluzsza, opadajaca na bok szyi
    pts=[sh+Z*0.12,p1+Z*0.14,p2+Z*0.12,hd+Z*0.1]
    for a_,b_ in zip(pts[:-1],pts[1:]):
        pr.append(capsule(a_,b_,0.034,MANE)); pr.append(capsule(a_+r*0.03,a_+r*0.06-Z*0.12,0.022,MANE))
    sw=0.06*math.sin(ph) if anim=='walk' else 0.0
    t0=c-f*0.68+Z*0.14; t1=t0-f*0.1-Z*0.22+r*sw; t2=t1-f*0.03-Z*0.4+r*sw*1.6
    pr.append(capsule(t0,t1,0.045,MANE)); pr.append(capsule(t1,t2,0.052,MANE)); pr.append(sphere(t2-Z*0.04,0.045,MANE,sc=(0.8,0.8,1.2)))
    for fo,rt,off in ((0.42,-1,0),(0.42,1,math.pi),(-0.42,-1,math.pi),(-0.42,1,0)):
        hip=Z*0.8+f*fo+r*rt*0.12
        if anim=='walk':
            p_=ph+off; a=0.5*math.sin(p_); k=0.9*max(0,math.cos(p_))
        elif anim=='attack': a=0.15*(1 if fo>0 else -1); k=0.0
        else: a=0.04*(1 if fo>0 else -1); k=0
        knee=hip+f*math.sin(a)*0.4-Z*math.cos(a)*0.4; foot=knee+f*math.sin(a-k)*0.4-Z*math.cos(a-k)*0.4
        pr.append(capsule(hip,knee,0.08,HORSE)); pr.append(sphere(knee,0.055,LEG))
        pr.append(capsule(knee,foot,0.038,LEG)); pr.append(sphere(foot+Z*0.05,0.046,LEG)); pr.append(sphere(foot,0.054,HOOF,sc=(1.1,1,0.7)))
    pr.append(sphere(c+Z*0.3,0.3,tc,sc=(0.8,0.95,0.09)))
    pr.append(sphere(c+Z*0.32,0.24,(44,38,36),sc=(0.9,0.75,0.2)))              # siodlo
    return pr
def make(theta,anim,fr,team):
    tc=TEAM[team]; N=NF[anim]; p=fr/N; ph=p*2*math.pi
    f=np.array([math.cos(theta),math.sin(theta),0.0]); r=np.array([f[1],-f[0],0.0]); Z=np.array([0,0,1.0])
    W.setframe(theta)
    fi=(int(round(fr*15/8))%15) if anim=='walk' else 6
    mesh,cb=horse_mesh(f,r,Z,fi,tc)
    hp=[mesh,sphere(Z*(cb-0.02),0.3,tc,sc=(0.8,0.95,0.09)),sphere(Z*(cb+0.0),0.24,(44,38,36),sc=(0.9,0.75,0.2))]
    bob=cb-1.3
    legsr=[(0.85,0.15,False),(0.85,0.15,False)]
    if anim=='attack':
        if p<0.34: Hr=(-0.15,0.02,-0.2)
        elif p<0.68: Hr=(0.46,0.02,-0.12)
        else: Hr=(0.2,0.02,-0.16)
    else: Hr=(0.12,0.04,-0.34)
    thr=anim=='attack'
    def tool(c):
        f_,r_,Z_=c['f'],c['r'],c['Z']; pr=[]
        head=c['head']
        pr.append(sphere(head+Z_*0.065,0.138,BRONZE,sc=(1.0,0.97,0.8)))
        pr.append(capsule(head+f_*0.1+Z_*0.075,head+f_*0.115-Z_*0.03,0.014,BRONZE))
        for sg in (-1,1): pr.append(sphere(head+r_*sg*0.105-Z_*0.02+f_*0.01,0.045,BRONZE,sc=(0.8,0.5,1.2)))
        cr=[head+Z_*0.17+f_*0.1,head+Z_*0.23+f_*0.02,head+Z_*0.22-f_*0.07,head+Z_*0.14-f_*0.15]
        for i in range(3): pr.append(capsule(cr[i],cr[i+1],0.036,tc))
        G=c['HR']
        d=(f_+Z_*0.05) if thr else (f_*0.06+Z_)
        d=d/np.linalg.norm(d)
        a=G-d*(0.9 if thr else 0.8); b=G+d*(0.85 if thr else 1.0)
        pr.append(capsule(a,b,0.016,WOOD)); pr.append(capsule(b,b+d*0.2,0.03,STEEL)); pr.append(sphere(b+d*0.12,0.045,STEEL))
        HL=c['HL']; nv=W.nrm(0.55*f_-0.85*r_)
        def col(x): return (60,40,25) if x>0.93 else (tc if x>0.66 else (BRONZE if x>0.14 else (235,205,120)))
        pr.append(disc(HL+f_*0.08-r_*0.12,nv,0.28,col))
        return pr
    rider=fig(theta,team,lean=0.04,legs=legsr,HL=(0.18,0.0,-0.42),HR=Hr,tool=tool,pz=1.42+bob,hipw=0.24)
    return cat([cat(hp),rider])
def tilt_side(pts,theta,ang):
    p,n,c=pts; f=np.array([math.cos(theta),math.sin(theta),0.0]); r=np.array([f[1],-f[0],0.0]); Z=np.array([0,0,1.0])
    g=r if r[0]>=0 else -r
    ca,sa=math.cos(ang),math.sin(ang)
    def rot(v):
        a=v@g; b=v@Z; rest=v-np.outer(a,g)-np.outer(b,Z)
        return rest+np.outer(a*ca+b*sa,g)+np.outer(-a*sa+b*ca,Z)
    q=rot(p)-g*0.0
    return q,rot(n),c
def frame(dname,anim,fr,team):
    th=math.radians(DIRS[dname]); np.random.seed(3)
    if anim=='die':
        pts=make(th,'idle',0,team); ang=[0,0.2,0.55,0.95,1.3,1.5708][fr]
        q=tilt_side(pts,th,ang); q=(q[0]+np.array([0,0,0.0]),q[1],q[2])
        return W.render(q)
    return W.render(make(th,anim,fr,team))
def strip(dname,anim,team):
    im=Image.new('RGBA',(W.F*NF[anim],W.F),(0,0,0,0))
    for i in range(NF[anim]): im.paste(frame(dname,anim,i,team),(i*W.F,0))
    return im
if __name__=='__main__':
    items=[('walk',2,'E',0),('walk',5,'SE',1),('idle',0,'S',0),('attack',3,'SE',1),('attack',3,'W',0),('walk',3,'NE',0),('die',3,'E',0),('die',5,'SE',1)]
    sheet=Image.new('RGBA',(96*3*4,96*3*2),(86,140,58,255))
    for k,(an,fr,d,t) in enumerate(items):
        sheet.alpha_composite(frame(d,an,fr,t).resize((96*3,96*3),Image.LANCZOS),((k%4)*96*3,(k//4)*96*3))
    sheet.save('/tmp/gen/k1.png')
