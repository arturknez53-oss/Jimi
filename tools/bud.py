import sys; sys.path.insert(0,'/tmp/gen')
import numpy as np, math, json
import wojownik as W
from wojownik import sphere,capsule,cat,skirt
from PIL import Image
W.PX=32.0; W.EL=math.radians(30); W.CAM=np.array([0,-math.cos(W.EL),math.sin(W.EL)])
W.F=320; W.AX=160.0; W.AY=220.0; W.SS=4
W.setframe(0.0)
def G(gx,gy,z=0.0): return np.array([gx-gy,-(gx+gy),z],float)
rnd=np.random.rand
def jit(p,amt=0.18):
    pts,n,c=p; k=1+(np.random.rand(len(c))-0.5)*2*amt; return pts,n,np.clip(c*k[:,None],0,255)
def quad(P0,P1,P3,col,ref,colf=None):
    P0,P1,P3=map(np.array,(P0,P1,P3)); a=P1-P0; b=P3-P0
    area=np.linalg.norm(np.cross(a,b)); n=max(20,int(area*(W.PX*W.SS)**2*1.6))
    s=rnd(n); t=rnd(n); p=P0+np.outer(s,a)+np.outer(t,b)
    nn=np.cross(a,b); nn/=np.linalg.norm(nn); c0=P0+0.5*a+0.5*b
    if (nn@(c0-np.array(ref)))<0: nn=-nn
    NN=np.tile(nn,(n,1))
    cols=np.tile(np.array(col,float),(n,1)) if colf is None else np.array([colf(si,ti) for si,ti in zip(s,t)],float)
    return p,NN,cols
def tri(A,B,C,col,ref):
    A,B,C=map(np.array,(A,B,C)); a=B-A; b=C-A; area=np.linalg.norm(np.cross(a,b))/2; n=max(20,int(area*(W.PX*W.SS)**2*1.6))
    u=rnd((n,2)); m=u.sum(1)>1; u[m]=1-u[m]; p=A+u[:,:1]*a+u[:,1:]*b
    nn=np.cross(a,b); nn/=np.linalg.norm(nn)
    if nn@((A+B+C)/3-np.array(ref))<0: nn=-nn
    return p,np.tile(nn,(n,1)),np.tile(np.array(col,float),(n,1))
def box(x0,y0,x1,y1,z0,z1,colf,top=None):
    ref=G((x0+x1)/2,(y0+y1)/2,(z0+z1)/2); out=[]
    cs=lambda x,y,z:G(x,y,z)
    for (a,b,c,d) in [((x0,y0),(x1,y0),(x0,y0),None),((x0,y1),(x1,y1),(x0,y1),None)]:
        out.append(quad(cs(a[0],a[1],z0),cs(b[0],b[1],z0),cs(a[0],a[1],z1),None,ref,colf))
    for xx in (x0,x1):
        out.append(quad(cs(xx,y0,z0),cs(xx,y1,z0),cs(xx,y0,z1),None,ref,colf))
    if top: out.append(quad(cs(x0,y0,z1),cs(x1,y0,z1),cs(x0,y1,z1),top,ref))
    return out
def logs(base,n=7,gap=0.12):
    def f(s,t):
        k=(t*n)%1; v=1-0.35*abs(k-0.5)*2*(1 if k>gap else 0.2)
        return tuple(np.array(base)*(0.78+0.3*v)*(0.92+0.16*rnd()))
    return f
def gable(x0,y0,x1,y1,z0,z1,col,along='y',over=0.18,colf=None):
    """dach dwuspadowy; kalenica wzdluz osi 'y' (gy) lub 'x'"""
    ref=G((x0+x1)/2,(y0+y1)/2,z0-0.5); out=[]
    cs=G
    if along=='y':
        xm=(x0+x1)/2; xa,xb=x0-over,x1+over; ya,yb=y0-over,y1+over
        out.append(quad(cs(xa,ya,z0),cs(xa,yb,z0),cs(xm,ya,z1),col,ref,colf))
        out.append(quad(cs(xb,ya,z0),cs(xb,yb,z0),cs(xm,ya,z1),col,ref,colf))
        out.append(tri(cs(x0,y0,z0),cs(x1,y0,z0),cs(xm,y0,z1-0.05),(150,118,80),ref))
        out.append(tri(cs(x0,y1,z0),cs(x1,y1,z0),cs(xm,y1,z1-0.05),(150,118,80),ref))
    else:
        ym=(y0+y1)/2; xa,xb=x0-over,x1+over; ya,yb=y0-over,y1+over
        out.append(quad(cs(xa,ya,z0),cs(xb,ya,z0),cs(xa,ym,z1),col,ref,colf))
        out.append(quad(cs(xa,yb,z0),cs(xb,yb,z0),cs(xa,ym,z1),col,ref,colf))
        out.append(tri(cs(x0,y0,z0),cs(x0,y1,z0),cs(x0,ym,z1-0.05),(150,118,80),ref))
        out.append(tri(cs(x1,y0,z0),cs(x1,y1,z0),cs(x1,ym,z1-0.05),(150,118,80),ref))
    return out
def straw(base=(190,160,84)):
    def f(s,t):
        k=0.82+0.3*rnd()+0.08*math.sin(s*60); return tuple(np.array(base)*k)
    return f
def banner(gx,gy,team,h=2.6):
    c=(48,92,205) if team==0 else (205,52,48); b=G(gx,gy,0); t=G(gx,gy,h)
    pr=[capsule(b,t,0.035,(110,78,46))]
    a=t+np.array([0.0,0.0,-0.02]); p0=t; p1=t+np.array([0.62,0,-0.1]); p3=t+np.array([0.0,0,-0.5])
    pr.append(quad(p0,p1,p3,c,p0+np.array([0,-3.,0])));pr.append(quad(p0,p1,p3,c,p0+np.array([0,3.,0])))
    return pr
def blobs(cx,cy,rx,ry,hz,rb,n,cols,z0=0.0,seed=1):
    rs=np.random.RandomState(seed); out=[]
    for i in range(n):
        u=rs.rand(); v=rs.rand(); ph=2*math.pi*u; ct=v**0.7*0.98   # wiecej przy brzegu
        s=math.sqrt(1-ct*ct); p=G(0,0,0)
        pos=np.array([cx+rx*s*math.cos(ph),cy+ry*s*math.sin(ph),z0+hz*ct])
        out.append(sphere(pos,rb*(0.8+0.4*rs.rand()),cols[rs.randint(len(cols))],sc=(1,1,0.8)))
    return out
BR=[(86,120,52),(104,134,58),(72,104,46),(128,142,70),(150,134,70)]
DRY=[(176,150,84),(196,170,98),(160,134,72),(182,156,90)]
WOODC=(118,82,48); DARKC=(30,22,18); HIDE=(206,182,142)
def door(c,w=0.34,h=0.6): return sphere(c,w,DARKC,sc=(0.35,1.0,1.0)) if False else sphere(c,w,DARKC,sc=(1.0,0.35,1.25))
def stick(a,b,r=0.04,c=WOODC): return capsule(a,b,r,c)
# ---------- epoka 0: krzaki / chaty ----------
def dom_a0(team):
    cx,cy=G(1,1)[:2]; pr=[]
    pr+=blobs(cx,cy,1.18,1.18,1.25,0.34,95,BR,seed=3)
    pr+=blobs(cx,cy,1.0,1.0,1.1,0.26,30,DRY,z0=0.1,seed=4)
    for i in range(7):
        a=2*math.pi*i/7; pr.append(stick(np.array([cx,cy,1.15]),np.array([cx+0.28*math.cos(a),cy+0.28*math.sin(a),1.75]),0.035))
    pr.append(door(np.array([cx,cy-1.12,0.28]),0.3))
    pr+=banner(2.15,0.25,team,2.4); return pr
def ratusz_a0(team):
    cx,cy=G(1.5,1.5)[:2]; pr=[]
    pr+=blobs(cx,cy,1.85,1.85,1.7,0.42,150,BR,seed=5)
    pr+=blobs(cx,cy,1.6,1.6,1.5,0.3,50,DRY,z0=0.15,seed=6)
    pr.append(door(np.array([cx,cy-1.82,0.4]),0.45))
    pr.append(stick(np.array([cx,cy,1.5]),np.array([cx,cy,3.1]),0.07))
    for sg in (-1,1): pr.append(stick(np.array([cx,cy,2.7]),np.array([cx+sg*0.5,cy,3.0]),0.05))
    pr.append(sphere(np.array([cx,cy,3.2]),0.16,(228,222,205),sc=(1,1,1.1)))
    for i in range(14):
        a=math.radians(200+140*i/13); x=cx+2.15*math.cos(a); y=cy+2.15*math.sin(a)
        pr.append(stick(np.array([x,y,0]),np.array([x*1.0+0.1*math.cos(a),y+0.1*math.sin(a),0.95]),0.045))
    pr+=banner(0.2,2.6,team,3.0); return pr
def spichlerz_a0(team):
    cx,cy=G(1,1)[:2]; pr=[]
    for sx in (-0.65,0.65):
        for sy in (-0.65,0.65): pr.append(stick(np.array([cx+sx,cy+sy,0]),np.array([cx+sx,cy+sy,0.85]),0.06))
    pr.append(box(0,0,1,1,0,1,lambda s,t:(0,0,0))[0] if False else quad(np.array([cx-0.8,cy-0.8,0.85]),np.array([cx+0.8,cy-0.8,0.85]),np.array([cx-0.8,cy+0.8,0.85]),(128,92,56),np.array([cx,cy,0.0])))
    pr.append(skirt(np.array([cx,cy,0]),0.85,1.0,0.95,0.95,(150,112,70)))
    pr.append(skirt(np.array([cx,cy,0]),1.0,2.3,1.25,0.04,(196,168,92)))
    pr=[jit(p,0.12) for p in pr[:-1]]+[jit(skirt(np.array([cx,cy,0]),1.0,2.3,1.25,0.04,(196,168,92)),0.2)]
    for (dx,dy) in ((-0.9,-1.0),(-0.5,-1.15),(0.8,-1.05)): pr.append(sphere(np.array([cx+dx,cy+dy,0.2]),0.22,(170,132,84),sc=(1,1,1.1)))
    pr+=banner(1.9,0.2,team,2.2); return pr
def koszary_a0(team):
    cx,cy=G(1,1)[:2]; pr=[]
    t=skirt(np.array([cx,cy,0]),0,1.9,1.2,0.05,HIDE)
    pr.append(jit(t,0.16))
    for i in range(6):
        a=2*math.pi*i/6+0.3; pr.append(stick(np.array([cx+1.2*math.cos(a),cy+1.2*math.sin(a),0.0]),np.array([cx+0.04*math.cos(a),cy+0.04*math.sin(a),1.9]),0.03,(100,70,44)))
    for sg in (-1,1): pr.append(stick(np.array([cx,cy,1.8]),np.array([cx+sg*0.28,cy,2.35]),0.04))
    pr.append(door(np.array([cx,cy-1.1,0.3]),0.34))
    for k in range(4): 
        x=cx+1.0+0.12*k; pr.append(stick(np.array([x,cy-0.9,0.0]),np.array([x-0.18,cy-0.85,1.5]),0.025,(120,88,52))); pr.append(sphere(np.array([x-0.18,cy-0.85,1.53]),0.05,(190,195,200)))
    pr+=banner(0.1,1.3,team,2.5); return pr
def wieza_a0(team):
    cx,cy=G(1,1)[:2]; pr=[]; h=3.0
    for sx in (-1,1):
        for sy in (-1,1): pr.append(stick(np.array([cx+0.78*sx,cy+0.78*sy,0]),np.array([cx+0.5*sx,cy+0.5*sy,h]),0.07))
    for z in (0.9,1.8):
        k=0.78-0.28*z/h
        for (a,b) in (((-1,-1),(1,-1)),((1,-1),(1,1)),((1,1),(-1,1)),((-1,1),(-1,-1))): pr.append(stick(np.array([cx+a[0]*k,cy+a[1]*k,z]),np.array([cx+b[0]*k,cy+b[1]*k,z]),0.04))
    pr.append(quad(np.array([cx-0.62,cy-0.62,h-0.2]),np.array([cx+0.62,cy-0.62,h-0.2]),np.array([cx-0.62,cy+0.62,h-0.2]),(130,94,56),np.array([cx,cy,0.0])))
    pr.append(jit(skirt(np.array([cx,cy,0]),h+0.9,h+1.55,0.12,0.12,(100,70,40)),0.1) if False else stick(np.array([cx,cy,h-0.2]),np.array([cx,cy,h+1.5]),0.05))
    pr.append(jit(skirt(np.array([cx,cy,0]),h+0.55,h+1.45,0.95,0.04,(190,160,84)),0.2))
    for sx in (-1,1):
        for sy in (-1,1): pr.append(stick(np.array([cx+0.55*sx,cy+0.55*sy,h-0.2]),np.array([cx+0.55*sx,cy+0.55*sy,h+0.55]),0.04))
    pr.append(stick(np.array([cx+0.5,cy-0.78,0]),np.array([cx+0.3,cy-0.5,h-0.1]),0.04))
    pr+=banner(1.95,0.15,team,2.0); return pr
# ---------- epoka 1: drewno + strzecha ----------
def dom_a1(team):
    pr=[]; LW=logs(WOODC)
    pr+=box(0.35,0.35,1.65,1.65,0,1.0,LW)
    pr+=gable(0.35,0.35,1.65,1.65,0.95,2.1,(196,166,92),'y',0.22,straw())
    pr.append(quad(G(0.9,0.349,0),G(1.25,0.349,0),G(0.9,0.349,0.75),(36,26,20),G(1,0,0.3)+np.array([0,-3,0])))
    pr.append(quad(G(1.652,0.7,0.4),G(1.652,1.0,0.4),G(1.652,0.7,0.8),(70,100,120),G(3,1,0.5)))
    pr+=banner(1.9,0.15,team,2.5); return pr
def ratusz_a1(team):
    pr=[]; LW=logs(WOODC,9)
    pr+=box(0.4,0.4,2.6,2.6,0,1.3,LW)
    pr+=gable(0.4,0.4,2.6,2.6,1.25,2.6,(196,166,92),'y',0.25,straw())
    pr+=gable(0.4,0.9,2.6,2.1,1.25,2.35,(186,156,86),'x',0.2,straw())
    pr.append(quad(G(1.2,0.399,0),G(1.8,0.399,0),G(1.2,0.399,1.0),(34,24,18),G(1.5,0,0.4)+np.array([0,-3,0])))
    pr.append(stick(G(1.5,0.1,0),G(1.5,0.1,3.1),0.06)); 
    for sg in (-1,1): pr.append(stick(G(1.5,0.1,2.6),G(1.5+sg*0.45,0.1-0.45*0,2.9),0.045))
    pr+=banner(2.85,0.1,team,3.2); pr+=banner(0.1,2.85,team,2.7)
    pr+=[stick(G(0.1+0.2*i,3.0,0),G(0.1+0.2*i,3.0,0.7),0.04) for i in range(5)]
    return pr
def spichlerz_a1(team):
    pr=[]
    for x in (0.45,1.55):
        for y in (0.45,1.55): pr.append(stick(G(x,y,0),G(x,y,0.6),0.07))
    pr+=box(0.3,0.3,1.7,1.7,0.6,1.5,logs(WOODC,6))
    pr+=gable(0.3,0.3,1.7,1.7,1.45,2.35,(196,166,92),'y',0.22,straw())
    pr.append(quad(G(0.95,0.299,0.6),G(1.3,0.299,0.6),G(0.95,0.299,1.3),(34,24,18),G(1,0,1)+np.array([0,-3,0])))
    for (x,y) in ((0.3,2.0),(0.7,2.15),(1.95,0.9)): pr.append(sphere(G(x,y,0.2),0.24,(170,132,84),sc=(1,1,1.1)))
    pr+=banner(1.9,0.1,team,2.5); return pr
def koszary_a1(team):
    pr=[]
    pr+=box(0.3,0.5,1.7,1.7,0,1.0,logs((110,76,44),7))
    pr+=gable(0.3,0.5,1.7,1.7,0.95,1.9,(120,92,60),'x',0.2,lambda s,t:tuple(np.array((130,100,64))*(0.85+0.25*rnd())))
    pr.append(quad(G(0.8,0.499,0),G(1.2,0.499,0),G(0.8,0.499,0.8),(32,22,18),G(1,0,0.4)+np.array([0,-3,0])))
    for k in range(6): 
        x=0.35+0.28*k; pr.append(stick(G(x,0.12,0),G(x,0.12,0.9),0.05,(140,100,56)))
    pr+=[stick(G(1.85,0.8+0.18*k,0),G(1.7,0.8+0.18*k,1.5),0.025,(120,88,52)) for k in range(3)]
    pr+=banner(0.1,0.2,team,2.4); return pr
def wieza_a1(team):
    pr=[]; h=2.4
    pr+=box(0.55,0.55,1.45,1.45,0,h,logs((112,78,46),12))
    pr+=box(0.4,0.4,1.6,1.6,h,h+0.12,lambda s,t:(138,100,60),top=(150,112,68))
    for (x,y) in ((0.42,0.42),(1.58,0.42),(1.58,1.58),(0.42,1.58)): pr.append(stick(G(x,y,h),G(x,y,h+0.7),0.045))
    for (a,b) in (((0.42,0.42),(1.58,0.42)),((1.58,0.42),(1.58,1.58)),((1.58,1.58),(0.42,1.58)),((0.42,1.58),(0.42,0.42))): pr.append(stick(G(a[0],a[1],h+0.6),G(b[0],b[1],h+0.6),0.035))
    cx,cy=G(1,1)[:2]
    pr.append(jit(skirt(np.array([cx,cy,0]),h+0.5,h+1.35,1.0,0.05,(150,118,76)),0.18))
    pr.append(quad(G(0.9,0.549,0),G(1.1,0.549,0),G(0.9,0.549,0.7),(32,22,18),G(1,0,0.3)+np.array([0,-3,0])))
    pr+=banner(1.9,0.15,team,2.0); return pr
BUILD={'dom':(dom_a0,dom_a1),'ratusz':(ratusz_a0,ratusz_a1),'spichlerz':(spichlerz_a0,spichlerz_a1),'koszary':(koszary_a0,koszary_a1),'wieza':(wieza_a0,wieza_a1)}
def sprite(fn,team,seed=7):
    np.random.seed(seed)
    pr=[]
    for p in fn(team):
        if isinstance(p,list): pr+=p
        else: pr.append(p)
    img=W.render(cat(pr),shadow=False)
    a=np.array(img)[:,:,3]; ys,xs=np.where(a>8); x0,x1,y0,y1=max(xs.min()-3,0),xs.max()+4,max(ys.min()-3,0),ys.max()+4
    return img.crop((x0,y0,x1,y1)),W.AX-x0,W.AY-y0
if __name__=='__main__':
    names=[(n,e) for n in BUILD for e in (0,1)]
    ims=[sprite(BUILD[n][e],0)[0] for n,e in names]
    Wd=sum(i.width for i in ims)+10*len(ims); H=max(i.height for i in ims)
    sh=Image.new('RGBA',(Wd,H*1),(86,140,58,255)); x=0
    for i in ims: sh.alpha_composite(i,(x,H-i.height)); x+=i.width+10
    sh.save('/tmp/gen/b1.png'); print(sh.size)
