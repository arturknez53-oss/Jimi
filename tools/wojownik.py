import numpy as np, math, sys
from PIL import Image, ImageDraw
SHX=15; SHY=5; SS=4; F=76; PX=28.0; AX=38.0; AY=63.3; EL=math.radians(35)
CAM=np.array([0,-math.cos(EL),math.sin(EL)]); LIGHT=np.array([-0.45,-0.45,0.8]); LIGHT/=np.linalg.norm(LIGHT)
def nrm(v): v=np.asarray(v,float); return v/ (np.linalg.norm(v)+1e-9)
def fib(n):
    i=np.arange(n)+0.5; phi=math.pi*(1+5**0.5)*i; c=1-2*i/n; s=np.sqrt(1-c*c)
    return np.stack([s*np.cos(phi),s*np.sin(phi),c],1)
CUR=None
def setframe(theta):
    global CUR
    f=np.array([math.cos(theta),math.sin(theta),0.0]); CUR=(f,np.array([f[1],-f[0],0.0]),np.array([0,0,1.0]))
def sphere(c,r,col,sc=(1,1,1),n=None):
    sc=np.array(sc,float); n=n or int(4*math.pi*(r*PX*SS)**2*1.6)
    u=fib(max(n,30))
    if CUR is None:
        p=np.array(c)+u*r*sc; nn=u/sc
    else:
        f,rr,Z=CUR
        p=np.array(c)+r*(np.outer(u[:,0]*sc[0],f)+np.outer(u[:,1]*sc[1],rr)+np.outer(u[:,2]*sc[2],Z))
        nn=np.outer(u[:,0]/sc[0],f)+np.outer(u[:,1]/sc[1],rr)+np.outer(u[:,2]/sc[2],Z)
    nn/=np.linalg.norm(nn,axis=1)[:,None]
    return p,nn,np.tile(np.array(col,float),(len(p),1))
def basis(ax):
    ax=nrm(ax); t=np.array([0,0,1.0]) if abs(ax[2])<0.9 else np.array([1.0,0,0]); u=nrm(np.cross(ax,t)); v=np.cross(ax,u); return ax,u,v
def capsule(a,b,r,col,n=None):
    a=np.array(a,float); b=np.array(b,float); L=np.linalg.norm(b-a); ax,u,v=basis(b-a+1e-9)
    n=n or int(2*math.pi*r*L*(PX*SS)**2*1.6)+20
    t=np.random.rand(n); ang=np.random.rand(n)*2*math.pi
    d=np.cos(ang)[:,None]*u+np.sin(ang)[:,None]*v
    p=a+np.outer(t,b-a)+d*r; out=[(p,d,np.tile(np.array(col,float),(n,1)))]
    for e in (a,b):
        s=sphere(e,r,col,n=int(2*math.pi*r*r*(PX*SS)**2*1.6)+10)
        keep=(s[1]@ax*(1 if e is b else -1))>0
        out.append((s[0][keep],s[1][keep],s[2][keep]))
    return cat(out)
def disc(c,nv,r,colf,n=None):
    nv,u,v=basis(nv); n=n or int(math.pi*r*r*(PX*SS)**2*1.7)+20
    rr=np.sqrt(np.random.rand(n))*r; ang=np.random.rand(n)*2*math.pi
    p=np.array(c)+np.outer(rr*np.cos(ang),u)+np.outer(rr*np.sin(ang),v)
    # lekka kopula
    k=0.35; nn=nv[None,:]+ (np.outer(rr*np.cos(ang),u)+np.outer(rr*np.sin(ang),v))*(k/r)
    nn/=np.linalg.norm(nn,axis=1)[:,None]; p=p+nv*(0.04*(1-(rr/r)**2))[:,None]
    cols=np.array([colf(x/r) for x in rr],float)
    both=[(p,nn,cols),(p-nv*0.015,-nn,cols*0.6)]
    return cat(both)
def skirt(c,z0,z1,r0,r1,col,n=None):
    n=n or int(2*math.pi*(r0+r1)/2*abs(z1-z0)*(PX*SS)**2*1.6)
    t=np.random.rand(n); ang=np.random.rand(n)*2*math.pi; z=c[2]+z0+(z1-z0)*t; r=r0+(r1-r0)*t
    p=np.stack([c[0]+r*np.cos(ang),c[1]+r*np.sin(ang),z],1)
    nn=np.stack([np.cos(ang),np.sin(ang),np.full(n,0.25)],1); nn/=np.linalg.norm(nn,axis=1)[:,None]
    return p,nn,np.tile(np.array(col,float),(n,1))
def cat(l): return np.concatenate([x[0] for x in l]),np.concatenate([x[1] for x in l]),np.concatenate([x[2] for x in l])
SKIN=(214,166,128); BRONZE=(190,140,60); DARK=(95,62,36); STEEL=(205,210,220); WOOD=(125,84,44)
TEAM={0:(48,92,205),1:(205,52,48)}
def dirv(a): return np.array([math.sin(a),0,-math.cos(a)])  # (fw,up) pomocniczo
def build(theta,anim,fr,team):
    setframe(theta)
    tc=TEAM[team]; f=np.array([math.cos(theta),math.sin(theta),0.0]); r=np.array([f[1],-f[0],0.0]); Z=np.array([0,0,1.0])
    def P(fw,rt,up,base=np.zeros(3)): return base+fw*f+rt*r+up*Z
    th=0.46; sh=0.46
    attack=anim=='attack'; walk=anim=='walk'
    ph=0.0; lean=0.0; adv=0.0; la=0.0; ra=0.0
    if walk:
        ph=fr/8*2*math.pi; A=0.55; K=1.0
    elif attack:
        pp=fr/6.0; la=0.0
        thrust=0.0 if pp<0.34 else (1.0 if pp<0.68 else 0.45)
        wind=1.0 if pp<0.34 else 0.0
        adv=0.18*thrust; lean=0.12*thrust
    legs=[]
    for sgn in (-1,1):  # -1 lewa, +1 prawa
        if walk:
            p=ph+(0 if sgn<0 else math.pi); a=A*math.sin(p); k=K*max(0,math.cos(p))
        elif attack:
            a=0.4*(-sgn) if True else 0; a=0.38*(1 if sgn<0 else -1)*(0.4+0.6*(1 if pp>=0.34 else 0)); k=0.1
        else:
            a=0.05*(-sgn); k=0.0
        b=a-k*0.9 if walk else a*0.6
        legs.append((sgn,a,b))
    zs=[th*math.cos(a)+sh*math.cos(b) for _,a,b in legs]; pz=max(zs)
    if anim=='idle': pz-=0.0
    body=P(adv,0,pz)
    prims=[]
    sw=0.0
    if anim=='idle': sw=0.008*math.sin(fr/4*2*math.pi)
    bob=0.012*abs(math.sin(ph)) if walk else 0
    pelvis=body+Z*(bob+sw)
    for (sgn,a,b) in legs:
        hip=pelvis+r*sgn*0.1
        knee=hip+f*math.sin(a)*th-Z*math.cos(a)*th; foot=knee+f*math.sin(b)*sh-Z*math.cos(b)*sh
        prims.append(capsule(hip,knee,0.075,SKIN)); prims.append(capsule(knee,foot,0.062,SKIN))
        prims.append(sphere(foot+f*0.07+Z*0.03,0.07,DARK,sc=(1.5,0.9,0.6)))
        prims.append(capsule(foot+Z*0.05,foot+Z*0.14,0.075,DARK))  # sandal pasek
        prims.append(capsule(hip,hip+(knee-hip)*0.66,0.098,tc)); prims.append(sphere(hip+(knee-hip)*0.66,0.098,tc,sc=(1,1,0.35)))
    prims.append(sphere(pelvis+Z*0.02,0.2,tc,sc=(0.85,1.0,0.8)))
    prims.append(sphere(pelvis+Z*0.12,0.19,DARK,sc=(0.8,1.0,0.3)))
    lf=lean
    sho=pelvis+Z*0.58+f*lf
    chest=pelvis+Z*0.34+f*lf*0.5
    prims.append(sphere(chest,0.21,SKIN,sc=(0.62,1.0,1.35)))
    for sg in (-1,1):
        prims.append(sphere(chest+r*sg*0.09+Z*0.12+f*0.075,0.1,(236,188,150),sc=(0.5,1.0,0.75)))   # piers
        prims.append(sphere(chest+r*sg*0.05+Z*0.0+f*0.08,0.075,(232,184,146),sc=(0.45,1.0,0.8)))   # brzuch gorny
        prims.append(sphere(chest+r*sg*0.05-Z*0.09+f*0.07,0.07,(230,181,143),sc=(0.45,1.0,0.8)))
    prims.append(capsule(chest+Z*0.2+f*0.1,chest-Z*0.12+f*0.1,0.007,(165,115,85)))                    # linia srodkowa
    # pas na piersi (skorzany)
    prims.append(capsule(sho-r*0.17+Z*0.05+f*0.0,pelvis+r*0.17+Z*0.05+f*0.02,0.028,DARK))
    prims.append(sphere(sho+Z*0.02,0.12,SKIN,sc=(0.8,1.3,0.55)))
    head=sho+Z*0.22+f*lf*0.3
    prims.append(capsule(sho+Z*0.04,head-Z*0.07,0.055,SKIN))
    HR=0.125
    prims.append(sphere(head,HR,SKIN,sc=(0.95,0.9,1.1)))
    HAIR=(72,46,28); SKIN_D=(190,140,105)
    # wlosy z tylu i broda
    prims.append(sphere(head-f*0.05-Z*0.01,0.118,HAIR,sc=(0.85,1.0,1.0)))
    prims.append(sphere(head+f*0.045-Z*0.075,0.1,HAIR,sc=(0.85,0.95,0.65)))
    prims.append(sphere(head+f*0.1-Z*0.03,0.04,SKIN_D,sc=(0.8,0.9,0.9)))          # nos
    prims.append(capsule(head+f*0.11-Z*0.062-r*0.025,head+f*0.11-Z*0.062+r*0.025,0.011,(120,50,45)))  # usta
    prims.append(capsule(head+f*0.108-Z*0.045-r*0.05,head+f*0.108-Z*0.045+r*0.05,0.012,HAIR))         # wasy
    for sg in (-1,1):
        prims.append(sphere(head+f*0.108+r*sg*0.046+Z*0.022,0.0185,(25,18,15)))                         # oko
        prims.append(capsule(head+f*0.1+r*sg*0.07+Z*0.052,head+f*0.108+r*sg*0.026+Z*0.046,0.012,HAIR))  # brew
        prims.append(sphere(head+r*sg*0.118,0.03,SKIN_D,sc=(0.6,0.5,1.0)))                              # ucho
    # helm: kopula wyzej, nosal, policzki
    prims.append(sphere(head+Z*0.065,0.138,BRONZE,sc=(1.0,0.97,0.8)))
    prims.append(capsule(head+f*0.1+Z*0.075,head+f*0.115-Z*0.03,0.014,BRONZE))
    for sg in (-1,1):
        prims.append(sphere(head+r*sg*0.105-Z*0.02+f*0.01,0.045,BRONZE,sc=(0.8,0.5,1.2)))
    prims.append(capsule(head-f*0.12+Z*0.0,head-f*0.1-Z*0.1,0.03,BRONZE))
    crest=[head+Z*0.17+f*0.1,head+Z*0.23+f*0.02,head+Z*0.22-f*0.07,head+Z*0.14-f*0.15]
    for i in range(3): prims.append(capsule(crest[i],crest[i+1],0.036,tc))
    # lewa reka z tarcza
    S_l=sho-r*0.21; E_l=S_l+f*0.14+Z*(-0.2)-r*0.04; H_l=E_l+f*0.16+Z*0.12-r*0.03
    S_r=sho+r*0.21
    if walk: H_r=S_r+f*(0.12+0.1*math.sin(ph))+Z*-0.34+r*0.03
    elif attack:
        pp=fr/6.0
        if pp<0.34: H_r=S_r+f*(-0.18)+Z*(-0.18)+r*0.02
        elif pp<0.68: H_r=S_r+f*0.46+Z*(-0.12)+r*0.02
        else: H_r=S_r+f*0.22+Z*(-0.16)+r*0.02
    else: H_r=S_r+f*0.1+Z*-0.34+r*0.04
    E_r=(S_r+H_r)/2+r*0.07-Z*0.07
    for S,E,H in ((S_l,E_l,H_l),(S_r,E_r,H_r)):
        prims.append(capsule(S,E,0.055,SKIN)); prims.append(capsule(E,H,0.048,SKIN)); prims.append(sphere(H,0.05,SKIN))
    prims.append(sphere(S_l,0.07,SKIN)); prims.append(sphere(S_r,0.07,SKIN))
    # tarcza
    sc_=H_l+f*0.08-r*0.12
    nv=nrm(0.55*f-0.85*r+0.0*Z)
    def col(x): return (60,40,25) if x>0.93 else (tc if x>0.66 else (BRONZE if x>0.14 else (235,205,120)))
    prims.append(disc(sc_,nv,0.30,col))
    # wlocznia
    if attack:
        d=nrm(f+Z*0.05)
        base=H_r-d*0.95; tip=H_r+d*0.85
    else:
        d=nrm(f*0.06+Z); base=H_r-d*0.8-f*0.0; tip=H_r+d*1.0
    prims.append(capsule(base,tip,0.016,WOOD))
    prims.append(capsule(tip,tip+d*0.2,0.03,STEEL)); prims.append(sphere(tip+d*0.12,0.045,STEEL,sc=(1,1,1)))
    pts=cat(prims)
    return pts,pelvis
def tilt(pts,theta,ang):
    p,n,c=pts; f=np.array([math.cos(theta),math.sin(theta),0.0]); Z=np.array([0,0,1.0])
    g=-f if abs(f[0])>0.3 else np.array([-1.0,0,0])
    ca,sa=math.cos(ang),math.sin(ang)
    def rot(v):
        a=v@g; b=v@Z; rest=v-np.outer(a,g)-np.outer(b,Z)
        return rest+np.outer(a*ca+b*sa,g)+np.outer(-a*sa+b*ca,Z)
    q=rot(p)-g*0.85*sa
    return q,rot(n),c
def render(pts,shadow=True,lift=0.0):
    p,n,c=pts
    W=F*SS
    sx=(p[:,0]*PX*SS+AX*SS); sy=(AY*SS-(p[:,1]*math.sin(EL)+p[:,2]*math.cos(EL))*PX*SS)
    depth=p@CAM
    lam=np.clip(n@LIGHT,0,1); rim=np.clip(n@CAM,0,1)
    sh=0.42+0.62*lam
    col=np.clip(c*sh[:,None],0,255)
    ix=np.round(sx).astype(int); iy=np.round(sy).astype(int)
    ok=(ix>=0)&(ix<W)&(iy>=0)&(iy<W); ix,iy,depth,col=ix[ok],iy[ok],depth[ok],col[ok]
    idx=iy*W+ix; zb=np.full(W*W,-1e9); np.maximum.at(zb,idx,depth)
    win=depth>=zb[idx]-0.012
    img=np.zeros((W*W,3)); cnt=np.zeros(W*W)
    np.add.at(img,idx[win],col[win]); np.add.at(cnt,idx[win],1)
    a=(cnt>0).astype(float); rgb=img/np.maximum(cnt,1)[:,None]
    rgb=rgb.reshape(W,W,3); a=a.reshape(W,W)
    # domknij dziury (dylatacja 3x3 majoryt)
    from numpy.lib.stride_tricks import sliding_window_view
    pad=np.pad(a,1); nb=sliding_window_view(pad,(3,3)).sum((2,3))
    fill=(a==0)&(nb>=5)
    if fill.any():
        for ch in range(3):
            pc=np.pad(rgb[:,:,ch]*a,1); sm=sliding_window_view(pc,(3,3)).sum((2,3)); rgb[:,:,ch]=np.where(fill,sm/np.maximum(nb,1),rgb[:,:,ch])
        a=np.where(fill,1.0,a)
    # cien
    base=np.zeros((F,F,4))
    if shadow:
        im=Image.new('L',(F*SS,F*SS),0); d=ImageDraw.Draw(im)
        cx=(AX+3)*SS; cy=(AY+0.5)*SS; d.ellipse([cx-SHX*SS,cy-SHY*SS,cx+SHX*SS,cy+SHY*SS],fill=95)
        sh=np.array(im.resize((F,F),Image.BOX),float)
        base[:,:,3]=sh/255.0
    prem=rgb*a[:,:,None]
    prem=prem.reshape(F,SS,F,SS,3).mean((1,3)); aa=a.reshape(F,SS,F,SS).mean((1,3))
    rgbo=prem/np.maximum(aa,1e-6)[:,:,None]
    # kompozycja na cieniu
    sa=base[:,:,3]; outa=aa+sa*(1-aa)
    outc=(rgbo*aa[:,:,None])/np.maximum(outa,1e-6)[:,:,None]
    outc=np.where((aa>0)[:,:,None],outc,0)
    res=np.zeros((F,F,4),np.uint8); res[:,:,:3]=np.clip(outc,0,255); res[:,:,3]=np.clip(outa*255,0,255)
    return Image.fromarray(res,'RGBA')
DIRS={'E':0,'SE':-45,'S':-90,'SW':-135,'W':180,'NW':135,'N':90,'NE':45}
NF={'idle':4,'walk':8,'attack':6,'die':6}
def frame(dname,anim,fr,team):
    th=math.radians(DIRS[dname]); np.random.seed(7)
    if anim=='die':
        pts,_=build(th,'idle',0,team); ang=[0,0.25,0.7,1.2,1.5,1.5708][fr]
        return render(tilt(pts,th,ang))
    pts,_=build(th,anim,fr,team); return render(pts)
def strip(dname,anim,team):
    im=Image.new('RGBA',(F*NF[anim],F),(0,0,0,0))
    for i in range(NF[anim]): im.paste(frame(dname,anim,i,team),(i*F,0))
    return im
if __name__=='__main__':
    out=sys.argv[1] if len(sys.argv)>1 else '/tmp/gen/prev.png'
    rows=[]
    sheet=Image.new('RGBA',(F*8*2,F*4*2),(86,140,58,255))
    for j,anim in enumerate(['idle','walk','attack','die']):
        for i,dn in enumerate(['E','SE','S','SW','W','NW','N','NE']):
            fr=2 if anim in('attack','walk') else (4 if anim=='die' else 0)
            f_=frame(dn,anim,fr,0).resize((F*2,F*2),Image.NEAREST)
            sheet.alpha_composite(f_,(i*F*2 if False else (i*F*2)//1,j*F*2)) if False else None
    sheet=Image.new('RGBA',(F*8*2,F*4*2),(86,140,58,255))
    for j,anim in enumerate(['idle','walk','attack','die']):
        for i,dn in enumerate(['E','SE','S','SW','W','NW','N','NE']):
            fr=2 if anim in('attack','walk') else (4 if anim=='die' else 0)
            f_=frame(dn,anim,fr,0 if i%2==0 else 1).resize((F*2,F*2),Image.NEAREST)
            sheet.alpha_composite(f_,(i*F*2,j*F*2))
    sheet.save(out)
