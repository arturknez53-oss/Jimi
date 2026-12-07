import sys; sys.path.insert(0,'/tmp/gen')
import numpy as np, math
import wojownik as W
from wojownik import sphere, capsule, cat, render
from PIL import Image
def ease(x): x=max(0.0,min(1.0,x)); return x*x*(3-2*x)
BR=(150,104,64); BRD=(120,80,48); BEL=(214,184,146); HOOF=(48,38,32); ANT=(206,196,170); WH=(240,236,226)
def vec(theta):
    W.setframe(theta); f=np.array([math.cos(theta),math.sin(theta),0.0]); r=np.array([f[1],-f[0],0.0]); Z=np.array([0,0,1.0]); return f,r,Z
def legs(P,f,Z,pos,L1,L2,anim,p,sg_list,thick,col,hoof=True,A=0.34,kb=0.55,g=0.0):
    pr=[]
    for (x,y,idx) in pos:
        a=b=0.0
        if anim=='walk':
            ph=p*2*math.pi+(0 if idx in(0,3) else math.pi)
            a=A*math.sin(ph); k=max(0.0,math.cos(ph)); b=a-k*kb
        hz=L1+L2-0.02
        if anim=='graze' and idx in(0,1):
            a=0.7*g; b=-0.5*g; hz=(L1*math.cos(a)+L2*math.cos(b))*1.0+0.0 if g>0 else hz
        hip=P(x,y,hz); knee=hip+f*math.sin(a)*L1-Z*math.cos(a)*L1; foot=knee+f*math.sin(b)*L2-Z*math.cos(b)*L2
        pr+=[capsule(hip,knee,thick*1.25,col),capsule(knee,foot,thick,col)]
        if hoof: pr.append(sphere(foot,thick*1.05,HOOF,sc=(1,1,0.8)))
    return pr
def deer(theta,anim,fr):
    f,r,Z=vec(theta); N={'idle':4,'graze':6,'walk':8}[anim]; p=fr/N
    P=lambda a,b,c: f*a+r*b+Z*c
    if anim=='graze':
        g=ease(p/0.2) if p<0.2 else (1.0 if p<0.8 else 1-ease((p-0.8)/0.2)); ch=0.012*math.sin(p*40)*(1 if 0.25<p<0.75 else 0)
    else: g=0.0; ch=0
    dz=0.16*g
    bob=0.012*abs(math.sin(p*2*math.pi)) if anim=='walk' else 0.004*math.sin(p*2*math.pi)
    pr=[]
    pr.append(sphere(P(0,0,0.72+bob-dz*0.5),0.3,BR,sc=(1.5,0.66,0.78)))
    pr.append(sphere(P(0.26,0,0.76+bob-dz),0.24,BR,sc=(1,0.82,1.05))); pr.append(sphere(P(-0.27,0,0.74+bob),0.25,BRD,sc=(1,0.8,1.05)))
    pr.append(sphere(P(0,0,0.6+bob-dz*0.5),0.26,BEL,sc=(1.4,0.55,0.4)))
    pr.append(sphere(P(-0.5,0,0.8+bob),0.075,WH,sc=(0.6,0.8,1.2)))
    pos=[(0.3,-0.1,0),(0.3,0.1,1),(-0.3,-0.1,2),(-0.3,0.1,3)]
    pr+=legs(lambda x,y,z:P(x,y,z+bob),f,Z,pos,0.33,0.33,anim,p,None,0.04,BRD,g=g)
    # szyja i głowa
    up=np.array([0.64,0,1.02+0.02*math.sin(p*2*math.pi*(1 if anim=='idle' else 2))]); dn=np.array([0.74,0,0.12])
    if anim=='walk': up=up+np.array([0.0,0,-0.08*math.sin(p*2*math.pi*2)])
    hd=up*(1-g)+dn*g; hd[0]+=ch
    base=P(0.38,0,0.82+bob-dz); H=P(hd[0],hd[1],hd[2]+0.0)
    mid=(base+H)/2+Z*0.03*(1-g)
    pr+=[capsule(base,mid,0.1,BR),capsule(mid,H,0.07,BR)]
    tilt=0.45*(1-g)+1.35*g           # kąt pyska w dół
    d=f*math.cos(tilt)-Z*math.sin(tilt)
    nose=H+d*0.19
    pr+=[capsule(H,nose,0.058,BR),sphere(nose,0.034,(40,30,28)),sphere(H,0.08,BR)]
    for s in(-1,1):
        pr.append(sphere(H-d*0.03+r*s*0.05+Z*0.07,0.045,BRD,sc=(0.5,0.9,1.5)))
        # poroże
        b0=H+Z*0.06*math.cos(tilt)+r*s*0.035; b1=b0+Z*0.16*(1-g*0.7)+r*s*0.05-f*0.03
        b2=b1+Z*0.14*(1-g*0.7)+r*s*0.03+f*0.03
        pr+=[capsule(b0,b1,0.012,ANT),capsule(b1,b2,0.01,ANT),capsule(b1,b1+f*0.1+Z*0.07,0.008,ANT),capsule(b0+Z*0.07,b0+Z*0.07+f*0.08+Z*0.04+r*s*0.01,0.008,ANT)]
    return cat(pr)
def sheep(theta,anim,fr):
    f,r,Z=vec(theta); N={'idle':4,'graze':6,'walk':8}[anim]; p=fr/N
    P=lambda a,b,c: f*a+r*b+Z*c
    if anim=='graze':
        g=ease(p/0.2) if p<0.2 else (1.0 if p<0.8 else 1-ease((p-0.8)/0.2)); ch=0.01*math.sin(p*40)*(1 if 0.25<p<0.75 else 0)
    else: g=0.0; ch=0
    dz=0.07*g
    bob=0.01*abs(math.sin(p*2*math.pi)) if anim=='walk' else 0.003*math.sin(p*2*math.pi)
    rng=np.random.default_rng(5); pr=[]
    pr.append(sphere(P(0,0,0.5+bob-dz*0.4),0.28,(238,234,224),sc=(1.35,0.9,0.9)))
    for i in range(14):
        a=rng.random()*6.28; q=rng.random()*3.14
        xx=0.32*math.cos(a)*1.2*math.sin(q); c=P(xx,0.25*math.sin(a)*math.sin(q),0.5+bob+0.22*math.cos(q)-dz*0.4-dz*0.6*max(0,xx))
        sh=rng.integers(215,246); pr.append(sphere(c,0.1,(sh,sh-4,sh-14)))
    pos=[(0.25,-0.1,0),(0.25,0.1,1),(-0.25,-0.1,2),(-0.25,0.1,3)]
    pr+=legs(lambda x,y,z:P(x,y,z+bob),f,Z,pos,0.17,0.17,anim,p,None,0.032,(70,62,58),A=0.3,kb=0.5,g=g)
    up=np.array([0.46,0,0.6+0.015*math.sin(p*2*math.pi)]); dn=np.array([0.5,0,0.1])
    hd=up*(1-g)+dn*g; hd[0]+=ch; H=P(*hd); base=P(0.3,0,0.56+bob-dz)
    pr.append(capsule(base,H,0.07,(80,70,64)))
    tilt=0.35*(1-g)+1.2*g; d=f*math.cos(tilt)-Z*math.sin(tilt); nose=H+d*0.12
    pr+=[sphere(H,0.085,(78,68,62),sc=(1.25,0.9,1.0)),sphere(nose,0.05,(66,58,54)),sphere(H+Z*0.08+d*0.0,0.07,(236,232,222),sc=(1,1,0.6))]
    for s in(-1,1): pr.append(sphere(H-d*0.02+r*s*0.09,0.04,(70,62,56),sc=(0.5,1.3,0.6)))
    pr.append(sphere(P(-0.4,0,0.5+bob),0.07,(236,232,222)))
    return cat(pr)
CFG={'sarna':dict(fn=deer,F=86,AX=43,AY=60.2,PX=40,SHX=17,SHY=6),'owca':dict(fn=sheep,F=53,AX=26.5,AY=36.4,PX=38,SHX=11,SHY=4)}
NF={'idle':4,'graze':6,'walk':8}
def setup(name):
    c=CFG[name]; W.F=c['F']; W.AX=c['AX']; W.AY=c['AY']; W.PX=c['PX']; W.SHX=c['SHX']; W.SHY=c['SHY']; return c
def strip(name,anim,d):
    c=setup(name); F=c['F']; th=math.radians(W.DIRS[d]); np.random.seed(7)
    im=Image.new('RGBA',(F*NF[anim],F),(0,0,0,0))
    for i in range(NF[anim]): im.paste(render(c['fn'](th,anim,i)),(i*F,0))
    return im
if __name__=='__main__':
    for name in CFG:
        c=setup(name); F=c['F']
        sh=Image.new('RGBA',(F*3*8,F*3*3),(86,140,58,255))
        for j,an in enumerate(('idle','graze','walk')):
            for i,d in enumerate(('E','SE','S','SW','W','NW','N','NE')):
                s=strip(name,an,d); fr=min(2,NF[an]-1)
                sh.alpha_composite(s.crop((fr*F,0,(fr+1)*F,F)).resize((F*3,F*3),Image.LANCZOS),(i*F*3,j*F*3))
        sh.save('/tmp/an/%s.png'%name)
