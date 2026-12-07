import sys; sys.path.insert(0,'/tmp/gen')
import numpy as np, math
from wojownik import *
import wojownik as W
HAIR=(72,46,28); SKIN_D=(190,140,105); STRAW=(222,190,110)
def ease(x): x=max(0.0,min(1.0,x)); return x*x*(3-2*x)
def swingw(p):
    if p<0.45: return 0.0
    if p<0.62: return ease((p-0.45)/0.17)
    if p<0.72: return 1.0
    return 1.0-ease((p-0.72)/0.28)
def head_prims(head,f,r,Z,tc,hat):
    pr=[]
    pr.append(sphere(head,0.125,SKIN,sc=(0.95,0.9,1.1)))
    pr.append(sphere(head-f*0.05+Z*0.02,0.12,HAIR,sc=(0.85,1.0,1.0)))
    pr.append(sphere(head+Z*0.09,0.12,HAIR,sc=(1.0,1.0,0.42)))
    pr.append(sphere(head+f*0.045-Z*0.075,0.1,HAIR,sc=(0.85,0.95,0.65)))
    pr.append(sphere(head+f*0.1-Z*0.03,0.04,SKIN_D,sc=(0.8,0.9,0.9)))
    pr.append(capsule(head+f*0.11-Z*0.062-r*0.025,head+f*0.11-Z*0.062+r*0.025,0.011,(120,50,45)))
    pr.append(capsule(head+f*0.108-Z*0.045-r*0.05,head+f*0.108-Z*0.045+r*0.05,0.009,HAIR))
    for sg in (-1,1):
        pr.append(sphere(head+f*0.108+r*sg*0.046+Z*0.022,0.0185,(25,18,15)))
        pr.append(capsule(head+f*0.1+r*sg*0.07+Z*0.052,head+f*0.108+r*sg*0.026+Z*0.046,0.008,HAIR))
        pr.append(sphere(head+r*sg*0.118,0.03,SKIN_D,sc=(0.6,0.5,1.0)))
    pr.append(sphere(head+Z*0.078,0.126,tc,sc=(1.0,1.0,0.07)))   # opaska
    if hat:
        pr.append(sphere(head+Z*0.1,0.27,STRAW,sc=(1,1,0.16)))
        pr.append(sphere(head+Z*0.13,0.14,(205,170,90),sc=(1,1,0.75)))
    return pr
def fig(theta,team,lean=0.0,adv=0.0,legs=None,HL=(0.0,0.0,-0.5),HR=(0.0,0.0,-0.5),tool=None,hat=False,bob=0.0,pz=None,hipw=0.1,base=None):
    W.setframe(theta)
    tc=TEAM[team]; f=np.array([math.cos(theta),math.sin(theta),0.0]); r=np.array([f[1],-f[0],0.0]); Z=np.array([0,0,1.0])
    th=0.46; sh=0.46
    legs=legs or [(0.05,0.05,False),(-0.05,-0.05,False)]
    zs=[(th*math.cos(a) if kn else th*math.cos(a)+sh*math.cos(b)) for a,b,kn in legs]
    if pz is None: pz=max(zs)
    pelvis=f*adv+Z*(pz+bob)
    if base is not None: pelvis=pelvis+base
    pr=[]
    for sg,(a,b,kn) in zip((-1,1),legs):
        hip=pelvis+r*sg*hipw
        knee=hip+f*math.sin(a)*th-Z*math.cos(a)*th; foot=knee+f*math.sin(b)*sh-Z*math.cos(b)*sh
        pr.append(capsule(hip,knee,0.075,SKIN)); pr.append(capsule(knee,foot,0.062,SKIN))
        pr.append(sphere(foot+f*0.07+Z*0.03,0.07,DARK,sc=(1.5,0.9,0.6)))
        pr.append(capsule(hip+(knee-hip)*0.0,hip+(knee-hip)*0.66,0.098,tc))
        pr.append(sphere(hip+(knee-hip)*0.66,0.098,tc,sc=(1,1,0.35)))
    pr.append(sphere(pelvis+Z*0.02,0.2,tc,sc=(0.85,1.0,0.8)))
    pr.append(sphere(pelvis+Z*0.12,0.19,DARK,sc=(0.8,1.0,0.3)))
    ld=np.array([math.sin(lean),math.cos(lean)])
    sho=pelvis+f*ld[0]*0.56+Z*ld[1]*0.56
    chest=pelvis+f*ld[0]*0.32+Z*ld[1]*0.32
    pr.append(sphere(chest,0.21,SKIN,sc=(0.62,1.0,1.35)))
    for sg in (-1,1):
        pr.append(sphere(chest+r*sg*0.09+(f*ld[0]*0.12+Z*ld[1]*0.12)+f*0.07,0.1,(228,180,142),sc=(0.5,1.0,0.75)))
    pr.append(sphere(sho+Z*0.02,0.12,SKIN,sc=(0.8,1.3,0.55)))
    hl=lean*0.6; head=sho+f*math.sin(hl)*0.24+Z*math.cos(hl)*0.24
    pr.append(capsule(sho+Z*0.02,head-Z*0.06,0.055,SKIN))
    pr+=head_prims(head,f,r,Z,tc,hat)
    ctx=dict(f=f,r=r,Z=Z,pelvis=pelvis,sho=sho,tc=tc,head=head)
    hands=[]
    for sg,H in ((-1,HL),(1,HR)):
        S=sho+r*sg*0.21
        Hw=S+f*H[0]+r*H[1]*sg+Z*H[2]
        v=Hw-S; L=np.linalg.norm(v)
        if L>0.62: Hw=S+v*0.62/L
        E=(S+Hw)/2+r*sg*0.07-Z*0.08
        pr.append(capsule(S,E,0.055,SKIN)); pr.append(capsule(E,Hw,0.048,SKIN)); pr.append(sphere(Hw,0.05,SKIN)); pr.append(sphere(S,0.07,SKIN))
        hands.append(Hw)
    ctx['HL']=hands[0]; ctx['HR']=hands[1]
    if tool: pr+=tool(ctx)
    return cat(pr)
def hand_tool(c,G,d,back,front,head):
    f,r,Z=c['f'],c['r'],c['Z']
    a=G-d*back; b=G+d*front
    pr=[capsule(a,b,0.017,WOOD)]
    if head=='hoe':
        pr.append(capsule(b-r*0.09,b+r*0.09,0.02,STEEL))
    elif head=='axe':
        perp=np.cross(r,d); perp=perp/np.linalg.norm(perp)
        pr.append(capsule(b-perp*0.1+d*0.0,b+perp*0.1,0.03,STEEL)); pr.append(capsule(b+perp*0.1,b+perp*0.14,0.012,(235,238,245)))
    elif head=='pick':
        perp=np.cross(r,d); perp=perp/np.linalg.norm(perp)       # głowica kilofa leży w płaszczyźnie zamachu, końce zakrzywione w dół
        st=(96,98,108)
        for sg in (-1,1):
            m1=b+perp*sg*0.11-d*0.025; t1=b+perp*sg*0.26-d*0.1
            pr.append(capsule(b,m1,0.03,st)); pr.append(capsule(m1,t1,0.02,st)); pr.append(capsule(t1,t1+perp*sg*0.045-d*0.035,0.009,(215,218,226)))
        pr.append(sphere(b,0.048,(70,72,80)))
    elif head=='hammer':
        pr.append(capsule(b-r*0.08,b+r*0.08,0.05,(90,92,100)))
    return pr
def two_hand(p,raise_g,strike_g,raise_phi,strike_phi,head,back=0.15,front=0.95,c_cb=None):
    w=swingw(p)
    gx=raise_g[0]+(strike_g[0]-raise_g[0])*w; gz=raise_g[1]+(strike_g[1]-raise_g[1])*w
    phi=raise_phi+(strike_phi-raise_phi)*w
    return gx,gz,phi
def build_anim(theta,anim,fr,team):
    N={'idle':4,'walk':8,'walk_berry':8,'gather_berry':8,'farm':8,'build':8,'chop':8,'mine':8,'hunt':8}[anim]
    p=fr/N; ph=p*2*math.pi
    if anim=='idle':
        return fig(theta,team,lean=0.03,HL=(0.04,0.0,-0.55),HR=(0.04,0.0,-0.55),bob=0.006*math.sin(ph))
    if anim in('walk','walk_berry'):
        A=0.55; legs=[]
        for sg in (-1,1):
            pp=ph+(0 if sg<0 else math.pi); a=A*math.sin(pp); k=max(0,math.cos(pp))
            legs.append((a,a-k*0.9,False))
        sw=0.12*math.sin(ph); bob=0.012*abs(math.sin(ph))
        if anim=='walk_berry':
            def tool(c):
                f,r,Z=c['f'],c['r'],c['Z']; G=c['HR']
                pr=[sphere(G-Z*0.1,0.12,(150,104,52),sc=(1,1,0.7)),sphere(G-Z*0.03,0.1,(214,36,70),sc=(0.9,0.9,0.4))]
                return pr
            return fig(theta,team,lean=0.06,legs=legs,HL=(-sw,0.0,-0.55),HR=(0.1,0.12,-0.45),tool=tool,bob=bob)
        return fig(theta,team,lean=0.05,legs=legs,HL=(sw,0.0,-0.52),HR=(-sw,0.0,-0.52),bob=bob)
    if anim=='gather_berry':
        s=0.5-0.5*math.cos(ph)
        legs=[(0.1,-1.5,True),(1.2,0.15,False)]   # lewa klęczy, prawa wykrok
        lean=0.95
        def tool(c):
            f,r,Z=c['f'],c['r'],c['Z']; G=c['HL']
            return [sphere(G-Z*0.04,0.1,(150,104,52),sc=(1,1,0.55)),sphere(G+Z*0.0,0.085,(214,36,70),sc=(0.9,0.9,0.35))]
        return fig(theta,team,lean=lean,adv=0.1,legs=legs,HL=(0.28,0.2,-0.5),HR=(0.5-0.25*s,0.0,-0.55+0.1*s),tool=tool)
    if anim=='hunt':
        w=ease(p/0.6) if p<0.6 else 1-ease((p-0.6)/0.4)*0.0 if p<0.8 else 1-ease((p-0.8)/0.2)
        if p<0.4: w=-0.6*ease(p/0.4)
        elif p<0.6: w=-0.6+1.6*ease((p-0.4)/0.2)
        elif p<0.8: w=1.0
        else: w=1.0-ease((p-0.8)/0.2)
        legs=[(0.45,0.2,False),(-0.4,-0.4,False)]
        def tool(c):
            f,r,Z=c['f'],c['r'],c['Z']; G=c['HR']
            ang=0.35-0.5*max(0,-w)
            d=f*math.cos(ang)+Z*math.sin(ang)
            pr=hand_tool(c,G,d,0.5,0.55,None)
            tip=G+d*0.55
            pr+=[capsule(tip,tip+d*0.2,0.03,STEEL),sphere(tip+d*0.12,0.045,STEEL)]
            return pr
        return fig(theta,team,lean=0.12+0.2*max(0,w),adv=0.05*w,legs=legs,HL=(0.35,0.0,-0.3+0.1*w),HR=(0.1+0.3*w,0.0,0.1-0.25*max(0,w)),tool=tool)
    if anim in('farm','chop','mine'):
        w=swingw(p)
        if anim=='farm': cfg=((0.05,0.3),(0.45,-0.35),math.radians(150),math.radians(-45),'hoe',0.2,0.95,0.5,True,[(0.35,0.1,False),(-0.3,-0.3,False)])
        elif anim=='chop': cfg=((0.0,0.35),(0.35,-0.25),math.radians(160),math.radians(-20),'axe',0.15,0.75,0.25,False,[(0.3,0.05,False),(-0.25,-0.25,False)])
        else: cfg=((0.0,0.4),(0.4,-0.3),math.radians(165),math.radians(-30),'pick',0.15,0.8,0.3,False,[(0.3,0.05,False),(-0.25,-0.25,False)])
        rg,sg_,rphi,sphi,head,back,front,lean0,hat,legs=cfg
        gx=rg[0]+(sg_[0]-rg[0])*w; gz=rg[1]+(sg_[1]-rg[1])*w; phi=rphi+(sphi-rphi)*w
        lean=lean0+0.35*w
        def tool(c,phi=phi,head=head,back=back,front=front):
            f,r,Z=c['f'],c['r'],c['Z']; G=(c['HL']+c['HR'])/2
            d=f*math.cos(phi)+Z*math.sin(phi)
            return hand_tool(c,G,d,back,front,head)
        return fig(theta,team,lean=lean,adv=0.08*w,legs=legs,HL=(gx,0.0,gz-0.02),HR=(gx+0.0,0.0,gz-0.12),tool=tool,hat=hat)
    if anim=='build':
        w=swingw(p)
        legs=[(0.1,-1.5,True),(1.15,0.15,False)]
        def tool(c):
            f,r,Z=c['f'],c['r'],c['Z']; G=c['HR']
            phi=math.radians(100)+(math.radians(-10)-math.radians(100))*w
            d=f*math.cos(phi)+Z*math.sin(phi)
            return hand_tool(c,G,d,0.05,0.38,'hammer')
        gx=0.15+0.2*w; gz=0.1-0.5*w
        return fig(theta,team,lean=0.45,adv=0.1,legs=legs,HL=(0.45,0.15,-0.4),HR=(gx,0.05,gz),tool=tool)
NF={'idle':4,'walk':8,'walk_berry':8,'gather_berry':8,'farm':8,'build':8,'chop':8,'mine':8,'hunt':8}
def frame(dname,anim,fr,team):
    th=math.radians(DIRS[dname]); np.random.seed(11)
    return render(build_anim(th,anim,fr,team))
def strip(dname,anim,team):
    im=Image.new('RGBA',(F*NF[anim],F),(0,0,0,0))
    for i in range(NF[anim]): im.paste(frame(dname,anim,i,team),(i*F,0))
    return im
if __name__=='__main__':
    anims=['idle','walk','walk_berry','gather_berry','farm','build','chop','mine','hunt']
    sheet=Image.new('RGBA',(F*3*5,F*3*len(anims)),(86,140,58,255))
    for j,an in enumerate(anims):
        for i,(d,fr) in enumerate([('SE',1),('SE',3),('SE',5),('E',3),('S',3)]):
            sheet.alpha_composite(frame(d,an,fr,0).resize((F*3,F*3),Image.LANCZOS),(i*F*3,j*F*3))
    sheet.crop((0,0,F*15,F*3*5)).save('/tmp/gen/w1.png'); sheet.crop((0,F*3*5,F*15,F*3*9)).save('/tmp/gen/w2.png')

# ---------------------------------------------------------------- poprawione, naturalne animacje (grudzień 2026)
_build_anim_stary=build_anim
NF.update({'fish':8,'walk_farm':8})
def _kosz(c):
    f,r,Z=c['f'],c['r'],c['Z']; m=(c['HL']+c['HR'])/2
    return [sphere(m-Z*0.07+f*0.05,0.14,(150,104,52),sc=(1,1,0.62)),sphere(m-Z*0.0+f*0.05,0.115,(214,36,70),sc=(0.9,0.9,0.4))]
def build_anim(theta,anim,fr,team):
    N=NF[anim]; p=fr/N; ph=p*2*math.pi
    if anim=='idle':
        return fig(theta,team,lean=0.03,HL=(0.04,0.0,-0.55),HR=(0.04,0.0,-0.55),bob=0.006*math.sin(ph))
    if anim=='walk':
        A=0.5; legs=[]
        for sg in (-1,1):
            pp=ph+(0 if sg<0 else math.pi); a=A*math.sin(pp); k=max(0,math.cos(pp))
            legs.append((a,a-k*0.8,False))
        s=math.sin(ph); lift=lambda x:0.05*max(0.0,x)
        return fig(theta,team,lean=0.05,legs=legs,HL=(0.24*s,0.0,-0.5+lift(s)),HR=(-0.24*s,0.0,-0.5+lift(-s)),bob=0.014*abs(math.sin(ph)))
    if anim in('walk_berry','walk_farm'):
        A=0.45; legs=[]
        for sg in (-1,1):
            pp=ph+(0 if sg<0 else math.pi); a=A*math.sin(pp); k=max(0,math.cos(pp))
            legs.append((a,a-k*0.75,False))
        return fig(theta,team,lean=0.08,legs=legs,HL=(0.3,-0.16,-0.4),HR=(0.3,-0.16,-0.4),tool=_kosz,bob=0.012*abs(math.sin(ph)))
    if anim=='gather_berry':
        # stoi, pochylony nad krzakiem; prawa ręka sięga i zrywa, lewa trzyma kosz
        if p<0.35: w=ease(p/0.35); g=0.0          # sięga do krzaka
        elif p<0.55: w=1.0; g=ease((p-0.35)/0.2)  # zrywa (ściąga rękę w dół)
        elif p<0.85: w=1.0-ease((p-0.55)/0.3); g=1.0-ease((p-0.55)/0.3)*0.6   # niesie do kosza
        else: w=0.0; g=0.4*(1-ease((p-0.85)/0.15))
        legs=[(0.3,-0.28,False),(0.12,-0.1,False)]
        lean=0.55
        hx=0.30+0.28*(1-g)*w+0.0; hz=-0.02-0.3*g
        def tool(c):
            f,r,Z=c['f'],c['r'],c['Z']; G=c['HL']
            pr=[sphere(G-Z*0.07,0.13,(150,104,52),sc=(1,1,0.6)),sphere(G-Z*0.0,0.108,(214,36,70),sc=(0.9,0.9,0.4))]
            if g<0.99: pr.append(sphere(c['HR']+Z*0.01,0.032,(214,36,70)))
            return pr
        return fig(theta,team,lean=lean,adv=0.1,legs=legs,HL=(0.22,0.0,-0.42),HR=(hx+0.2*w,0.0,hz+0.05),tool=tool)
    if anim=='fish':
        pull=1.0 if 0.72<p<0.86 else 0.0
        legs=[(0.12,-0.05,False),(-0.1,-0.05,False)]
        def tool(c,pull=pull):
            f,r,Z=c['f'],c['r'],c['Z']; G=c['HR']
            ang=0.75+0.18*pull; d=f*math.cos(ang)+Z*math.sin(ang)
            a=G-d*0.35; b=G+d*1.15
            pr=[capsule(a,b,0.014,WOOD)]
            fl=G+f*1.6-Z*0.78
            pr.append(capsule(b,fl+Z*0.05,0.005,(230,230,235)))
            pr.append(sphere(fl,0.035,(220,40,40))); pr.append(sphere(fl+Z*0.035,0.025,(245,245,245)))
            return pr
        return fig(theta,team,lean=0.1,legs=legs,HL=(0.3,0.1,-0.3),HR=(0.36,0.0,-0.22),tool=tool,bob=0.004*math.sin(ph))
    if anim=='build':
        w=swingw(p)
        legs=[(0.25,-0.2,False),(-0.2,-0.15,False)]
        def tool(c):
            f,r,Z=c['f'],c['r'],c['Z']; G=c['HR']
            phi=math.radians(105)+(math.radians(-25)-math.radians(105))*w
            d=f*math.cos(phi)+Z*math.sin(phi)
            return hand_tool(c,G,d,0.05,0.38,'hammer')
        return fig(theta,team,lean=0.4,adv=0.08,legs=legs,HL=(0.4,0.1,-0.35),HR=(0.2+0.28*w,0.05,0.05-0.5*w),tool=tool)
    return _build_anim_stary(theta,anim,fr,team)

# ---------------------------------------------------------------- ciało v2: bardziej organiczne (grudzień 2026)
SK2=(206,154,116); SK3=(222,174,136)
def tap(a,b,r0,r1,col,k=4):
    a=np.array(a,float); b=np.array(b,float); out=[]
    for i in range(k):
        t0=i/k; t1=(i+1)/k
        out.append(capsule(a+(b-a)*t0,a+(b-a)*t1,r0+(r1-r0)*(t0+t1)/2,col))
    return out
def fig(theta,team,lean=0.0,adv=0.0,legs=None,HL=(0.0,0.0,-0.5),HR=(0.0,0.0,-0.5),tool=None,hat=False,bob=0.0,pz=None,hipw=0.1,base=None):
    W.setframe(theta)
    tc=TEAM[team]; f=np.array([math.cos(theta),math.sin(theta),0.0]); r=np.array([f[1],-f[0],0.0]); Z=np.array([0,0,1.0])
    th=0.46; sh=0.46
    legs=legs or [(0.05,0.05,False),(-0.05,-0.05,False)]
    zs=[(th*math.cos(a) if kn else th*math.cos(a)+sh*math.cos(b)) for a,b,kn in legs]
    if pz is None: pz=max(zs)
    pelvis=f*adv+Z*(pz+bob)
    if base is not None: pelvis=pelvis+base
    pr=[]
    for sg,(a,b,kn) in zip((-1,1),legs):
        hip=pelvis+r*sg*hipw
        knee=hip+f*math.sin(a)*th-Z*math.cos(a)*th; foot=knee+f*math.sin(b)*sh-Z*math.cos(b)*sh
        pr+=tap(hip,knee,0.092,0.066,SKIN,3)                      # udo
        pr.append(sphere(knee,0.064,SKIN))                          # kolano
        pr+=tap(knee,foot,0.062,0.043,SKIN,3)                       # łydka -> kostka
        cv=knee+(foot-knee)*0.28-f*0.025
        pr.append(sphere(cv,0.062,SK2,sc=(1,1,1.5)))                # łydka (mięsień)
        pr.append(sphere(foot+f*0.075+Z*0.028,0.062,DARK,sc=(1.55,0.9,0.55)))   # bosa stopa/sandał
        pr.append(sphere(foot+f*0.05+Z*0.045,0.04,SK3,sc=(1.3,0.9,0.6)))
        # przepaska: dolna spódniczka
        pr+=tap(hip+(knee-hip)*0.0,hip+(knee-hip)*0.52,0.11,0.1,tc,2)
        pr.append(sphere(hip+(knee-hip)*0.52,0.1,tc,sc=(1,1,0.4)))
    pr.append(sphere(pelvis+Z*0.01,0.2,tc,sc=(0.85,1.05,0.85)))     # przepaska/biodra
    pr.append(sphere(pelvis-f*0.1-Z*0.02,0.12,tc,sc=(0.7,1.2,0.9)))  # pośladki pod tkaniną
    pr.append(sphere(pelvis+f*0.15-Z*0.06,0.12,tc,sc=(0.35,1.0,1.1)))  # przedni fałd
    pr.append(sphere(pelvis+Z*0.12,0.195,DARK,sc=(0.85,1.05,0.28)))  # pas
    ld=np.array([math.sin(lean),math.cos(lean)])
    A=lambda s:pelvis+f*ld[0]*s+Z*ld[1]*s
    sho=A(0.58); chest=A(0.38); belly=A(0.2)
    pr.append(sphere(belly,0.17,SKIN,sc=(0.68,1.05,1.0)))                 # brzuch
    pr.append(sphere(belly+f*0.06,0.1,SK3,sc=(0.4,1.0,1.0)))
    pr.append(sphere(chest,0.215,SKIN,sc=(0.66,1.12,1.25)))               # klatka (szersza)
    for sg in (-1,1):
        pr.append(sphere(A(0.4)+r*sg*0.095+f*0.095,0.1,SK3,sc=(0.55,1.0,0.8)))   # pierś
        pr.append(sphere(A(0.35)+r*sg*0.2-f*0.01,0.08,SK2,sc=(0.6,0.9,1.4)))     # żebra/bok
        pr.append(sphere(A(0.56)+r*sg*0.13,0.085,SK2,sc=(0.8,1.3,0.8)))         # kapturowy
    pr.append(sphere(A(0.45)-f*0.075,0.19,SK2,sc=(0.45,1.1,1.1)))          # plecy
    pr.append(sphere(sho+Z*0.0,0.125,SKIN,sc=(0.8,1.5,0.55)))             # linia barków
    hl=lean*0.6; neck=sho+f*math.sin(hl)*0.1+Z*math.cos(hl)*0.1
    head=sho+f*math.sin(hl)*0.25+Z*math.cos(hl)*0.25
    pr+=tap(sho+Z*0.0,head-Z*0.07,0.07,0.052,SKIN,2)                       # szyja
    pr+=head_prims(head,f,r,Z,tc,hat)
    ctx=dict(f=f,r=r,Z=Z,pelvis=pelvis,sho=sho,tc=tc,head=head)
    hands=[]
    for sg,H in ((-1,HL),(1,HR)):
        S=sho+r*sg*0.225-Z*0.01
        Hw=S+f*H[0]+r*H[1]*sg+Z*H[2]
        v=Hw-S; L=np.linalg.norm(v)
        if L>0.64: Hw=S+v*0.64/L
        E=(S+Hw)/2+r*sg*0.05-Z*0.06
        pr.append(sphere(S+Z*0.0,0.088,SKIN,sc=(0.9,0.95,1.0)))            # naramiennik
        pr+=tap(S,E,0.066,0.052,SKIN,3)                                    # ramię
        pr.append(sphere(S+(E-S)*0.45+f*0.012,0.06,SK3,sc=(1,1,1.2)))      # biceps
        pr.append(sphere(E,0.05,SKIN))                                     # łokieć
        pr+=tap(E,Hw,0.053,0.036,SKIN,3)                                   # przedramię
        pr.append(sphere(E+(Hw-E)*0.25,0.052,SK2,sc=(1,1,1.3)))
        d=(Hw-E); d=d/(np.linalg.norm(d)+1e-9)
        pr.append(sphere(Hw+d*0.03,0.04,SKIN,sc=(1.2,0.8,1.0)))            # dłoń
        pr.append(capsule(Hw+d*0.045,Hw+d*0.095+r*sg*0.005,0.014,SKIN))    # palce
        pr.append(capsule(Hw+d*0.01+f*0.03,Hw+d*0.06+f*0.04,0.011,SKIN))   # kciuk
        hands.append(Hw)
    ctx['HL']=hands[0]; ctx['HR']=hands[1]
    if tool: pr+=tool(ctx)
    return cat(pr)

# ---------------------------------------------------------------- ciało v3: smukłe proporcje, spódnica do kolan
HAIR=(112,62,36)
def head_prims(head,f,r,Z,tc,hat):
    pr=[]
    pr.append(sphere(head,0.13,SKIN,sc=(0.92,0.86,1.12)))
    pr.append(sphere(head-f*0.045+Z*0.03,0.125,HAIR,sc=(0.82,0.98,0.95)))
    pr.append(sphere(head+Z*0.095,0.122,HAIR,sc=(0.98,1.0,0.4)))
    pr.append(sphere(head-f*0.02-Z*0.06,0.1,HAIR,sc=(0.7,0.95,0.7)))
    pr.append(sphere(head+f*0.108-Z*0.02,0.03,SK2,sc=(0.8,0.8,1.1)))          # nos
    pr.append(capsule(head+f*0.112-Z*0.068-r*0.02,head+f*0.112-Z*0.068+r*0.02,0.008,(150,70,60)))
    pr.append(sphere(head+f*0.095-Z*0.1,0.05,(150,90,60),sc=(0.8,0.9,0.6)))    # zarost
    for sg in (-1,1):
        pr.append(sphere(head+f*0.108+r*sg*0.046+Z*0.022,0.011,(30,22,18)))
        pr.append(capsule(head+f*0.104+r*sg*0.07+Z*0.045,head+f*0.108+r*sg*0.026+Z*0.042,0.005,HAIR))
        pr.append(sphere(head+r*sg*0.12,0.028,SK2,sc=(0.6,0.5,1.0)))
    if hat:
        pr.append(sphere(head+Z*0.1,0.27,STRAW,sc=(1,1,0.16)))
        pr.append(sphere(head+Z*0.13,0.14,(205,170,90),sc=(1,1,0.75)))
    return pr
def fig(theta,team,lean=0.0,adv=0.0,legs=None,HL=(0.0,0.0,-0.5),HR=(0.0,0.0,-0.5),tool=None,hat=False,bob=0.0,pz=None,hipw=0.09,base=None):
    W.setframe(theta)
    tc=TEAM[team]; f=np.array([math.cos(theta),math.sin(theta),0.0]); r=np.array([f[1],-f[0],0.0]); Z=np.array([0,0,1.0])
    th=0.5; sh=0.5
    legs=legs or [(0.05,0.05,False),(-0.05,-0.05,False)]
    zs=[(th*math.cos(a) if kn else th*math.cos(a)+sh*math.cos(b)) for a,b,kn in legs]
    if pz is None: pz=max(zs)
    pelvis=f*adv+Z*(pz+bob)
    if base is not None: pelvis=pelvis+base
    pr=[]; sw=0
    for sg,(a,b,kn) in zip((-1,1),legs):
        hip=pelvis+r*sg*hipw
        knee=hip+f*math.sin(a)*th-Z*math.cos(a)*th; foot=knee+f*math.sin(b)*sh-Z*math.cos(b)*sh
        sw+=math.sin(a)/2
        pr+=tap(hip,knee,0.07,0.05,SKIN,4)
        pr.append(sphere(hip+(knee-hip)*0.4+f*0.012,0.062,SK3,sc=(1,1,1.5)))      # udo – mięsień
        pr.append(sphere(knee,0.05,SKIN))
        pr+=tap(knee,foot,0.05,0.03,SKIN,4)
        pr.append(sphere(knee+(foot-knee)*0.25-f*0.02,0.05,SK2,sc=(1,1,1.6)))      # łydka
        pr.append(sphere(foot+f*0.06+Z*0.022,0.045,SK2,sc=(1.7,0.85,0.5)))         # stopa
        pr.append(sphere(foot+f*0.1+Z*0.014,0.026,SK3,sc=(1.2,1.0,0.6)))
    # spódnica do kolan (przepaska z tkaniny)
    for i in range(7):
        t=i/6.0; zc=0.1-0.062*i
        pr.append(sphere(pelvis+Z*zc+f*(sw*0.12*t),0.19+0.02*t,tc,sc=(0.72+0.05*t,1.0+0.03*t,0.11)))
    pr.append(sphere(pelvis+f*0.15-Z*0.18,0.08,tc,sc=(0.3,0.9,2.0)))              # przedni fałd
    pr.append(sphere(pelvis+Z*0.115,0.19,DARK,sc=(0.78,1.0,0.16)))                 # pas
    pr.append(capsule(pelvis+f*0.15+r*0.05+Z*0.11,pelvis+f*0.16+r*0.06-Z*0.1,0.011,DARK))  # sznur
    ld=np.array([math.sin(lean),math.cos(lean)])
    A=lambda s:pelvis+f*ld[0]*s+Z*ld[1]*s
    sho=A(0.6); chest=A(0.4); waist=A(0.2)
    pr.append(sphere(waist,0.14,SKIN,sc=(0.62,1.0,1.1)))                           # talia
    pr.append(sphere(A(0.27)+f*0.06,0.09,SK3,sc=(0.35,1.0,1.1)))  # brzuch (kaloryfer)
    pr.append(sphere(chest,0.2,SKIN,sc=(0.58,1.13,1.15)))                          # klatka
    for sg in (-1,1):
        pr.append(sphere(A(0.43)+r*sg*0.085+f*0.085,0.085,SK3,sc=(0.5,1.0,0.75)))
        pr.append(sphere(A(0.52)+r*sg*0.14,0.075,SK2,sc=(0.8,1.2,0.8)))
    pr.append(sphere(A(0.46)-f*0.06,0.17,SK2,sc=(0.45,1.1,1.1)))
    pr.append(sphere(sho,0.12,SKIN,sc=(0.7,1.62,0.5)))
    hl=lean*0.6
    head=sho+f*math.sin(hl)*0.26+Z*math.cos(hl)*0.26
    pr+=tap(sho,head-Z*0.07,0.055,0.045,SKIN,2)
    pr+=head_prims(head,f,r,Z,tc,hat)
    ctx=dict(f=f,r=r,Z=Z,pelvis=pelvis,sho=sho,tc=tc,head=head)
    hands=[]
    for sg,H in ((-1,HL),(1,HR)):
        S=sho+r*sg*0.235-Z*0.015
        Hw=S+f*H[0]+r*H[1]*sg+Z*H[2]
        v=Hw-S; L=np.linalg.norm(v)
        if L>0.66: Hw=S+v*0.66/L
        E=(S+Hw)/2+r*sg*0.035-Z*0.05
        pr.append(sphere(S,0.072,SKIN,sc=(0.95,0.95,1.1)))
        pr+=tap(S,E,0.045,0.036,SKIN,3)
        pr.append(sphere(S+(E-S)*0.4+f*0.01,0.048,SK3,sc=(1,1,1.3)))
        pr.append(sphere(E,0.037,SKIN))
        pr+=tap(E,Hw,0.04,0.026,SKIN,3)
        pr.append(sphere(E+(Hw-E)*0.25,0.042,SK2,sc=(1,1,1.4)))
        d=(Hw-E); d=d/(np.linalg.norm(d)+1e-9)
        pr.append(sphere(Hw+d*0.025,0.032,SKIN,sc=(1.2,0.8,1.0)))
        pr.append(capsule(Hw+d*0.04,Hw+d*0.085,0.011,SKIN))
        pr.append(capsule(Hw+d*0.01+f*0.025,Hw+d*0.05+f*0.035,0.009,SKIN))
        hands.append(Hw)
    ctx['HL']=hands[0]; ctx['HR']=hands[1]
    if tool: pr+=tool(ctx)
    return cat(pr)

# ---------------------------------------------------------------- v3b: mocniejsze kończyny, opalenizna, dłuższa spódnica
SKIN=(198,142,102); SK2=(178,124,88); SK3=(214,160,120)
import types
_src_fig=fig
def fig(theta,team,lean=0.0,adv=0.0,legs=None,HL=(0.0,0.0,-0.5),HR=(0.0,0.0,-0.5),tool=None,hat=False,bob=0.0,pz=None,hipw=0.09,base=None):
    W.setframe(theta)
    tc=TEAM[team]; f=np.array([math.cos(theta),math.sin(theta),0.0]); r=np.array([f[1],-f[0],0.0]); Z=np.array([0,0,1.0])
    th=0.5; sh=0.5
    legs=legs or [(0.05,0.05,False),(-0.05,-0.05,False)]
    zs=[(th*math.cos(a) if kn else th*math.cos(a)+sh*math.cos(b)) for a,b,kn in legs]
    if pz is None: pz=max(zs)
    pelvis=f*adv+Z*(pz+bob)
    if base is not None: pelvis=pelvis+base
    pr=[]; sw=0
    for sg,(a,b,kn) in zip((-1,1),legs):
        hip=pelvis+r*sg*hipw
        knee=hip+f*math.sin(a)*th-Z*math.cos(a)*th; foot=knee+f*math.sin(b)*sh-Z*math.cos(b)*sh
        sw+=math.sin(a)/2
        pr+=tap(hip,knee,0.085,0.058,SKIN,4)
        pr.append(sphere(hip+(knee-hip)*0.4+f*0.015,0.075,SK3,sc=(1,1,1.5)))
        pr.append(sphere(knee,0.058,SKIN))
        pr+=tap(knee,foot,0.058,0.036,SKIN,4)
        pr.append(sphere(knee+(foot-knee)*0.25-f*0.025,0.06,SK2,sc=(1,1,1.6)))
        pr.append(sphere(foot+f*0.06+Z*0.024,0.05,SK2,sc=(1.7,0.85,0.5)))
        pr.append(sphere(foot+f*0.105+Z*0.016,0.028,SK3,sc=(1.2,1.0,0.6)))
    for i in range(9):
        t=i/8.0; zc=0.1-0.052*i
        pr.append(sphere(pelvis+Z*zc+f*(sw*0.1*t),0.2+0.02*t,tc,sc=(0.76+0.06*t,1.0+0.04*t,0.3)))
    pr.append(sphere(pelvis+f*0.16-Z*0.2,0.08,tc,sc=(0.3,0.9,2.3)))
    pr.append(sphere(pelvis+Z*0.115,0.195,DARK,sc=(0.8,1.0,0.2)))
    pr.append(capsule(pelvis+f*0.15+r*0.05+Z*0.11,pelvis+f*0.165+r*0.06-Z*0.14,0.011,DARK))
    ld=np.array([math.sin(lean),math.cos(lean)])
    A=lambda s:pelvis+f*ld[0]*s+Z*ld[1]*s
    sho=A(0.6); chest=A(0.4); waist=A(0.2)
    pr.append(sphere(waist,0.15,SKIN,sc=(0.62,1.0,1.1)))
    pr.append(sphere(A(0.27)+f*0.06,0.09,SK3,sc=(0.35,1.0,1.1)))
    pr.append(sphere(chest,0.215,SKIN,sc=(0.58,1.15,1.15)))
    for sg in (-1,1):
        pr.append(sphere(A(0.43)+r*sg*0.09+f*0.09,0.09,SK3,sc=(0.5,1.0,0.75)))
        pr.append(sphere(A(0.52)+r*sg*0.14,0.08,SK2,sc=(0.8,1.2,0.8)))
    pr.append(sphere(A(0.46)-f*0.06,0.18,SK2,sc=(0.45,1.1,1.1)))
    pr.append(sphere(sho,0.125,SKIN,sc=(0.7,1.65,0.5)))
    hl=lean*0.6
    head=sho+f*math.sin(hl)*0.26+Z*math.cos(hl)*0.26
    pr+=tap(sho,head-Z*0.07,0.06,0.05,SKIN,2)
    pr+=head_prims(head,f,r,Z,tc,hat)
    ctx=dict(f=f,r=r,Z=Z,pelvis=pelvis,sho=sho,tc=tc,head=head)
    hands=[]
    for sg,H in ((-1,HL),(1,HR)):
        S=sho+r*sg*0.24-Z*0.015
        Hw=S+f*H[0]+r*H[1]*sg+Z*H[2]
        v=Hw-S; L=np.linalg.norm(v)
        if L>0.66: Hw=S+v*0.66/L
        E=(S+Hw)/2+r*sg*0.035-Z*0.05
        pr.append(sphere(S,0.082,SKIN,sc=(0.95,0.95,1.1)))
        pr+=tap(S,E,0.056,0.042,SKIN,3)
        pr.append(sphere(S+(E-S)*0.4+f*0.012,0.058,SK3,sc=(1,1,1.3)))
        pr.append(sphere(E,0.043,SKIN))
        pr+=tap(E,Hw,0.047,0.03,SKIN,3)
        pr.append(sphere(E+(Hw-E)*0.25,0.05,SK2,sc=(1,1,1.4)))
        d=(Hw-E); d=d/(np.linalg.norm(d)+1e-9)
        pr.append(sphere(Hw+d*0.027,0.036,SKIN,sc=(1.2,0.8,1.0)))
        pr.append(capsule(Hw+d*0.045,Hw+d*0.09,0.012,SKIN))
        pr.append(capsule(Hw+d*0.01+f*0.027,Hw+d*0.052+f*0.038,0.01,SKIN))
        hands.append(Hw)
    ctx['HL']=hands[0]; ctx['HR']=hands[1]
    if tool: pr+=tool(ctx)
    return cat(pr)

