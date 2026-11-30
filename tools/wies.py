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
        pr.append(capsule(b-r*0.28+d*0.0,b+r*0.28,0.024,(90,92,100)))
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
