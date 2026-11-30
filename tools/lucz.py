import sys; sys.path.insert(0,'/tmp/gen')
from wies import *
import wies, wojownik as W
LEATHER=(112,80,50)
def quiver_cap(c,extra):
    f,r,Z=c['f'],c['r'],c['Z']; s=c['sho']
    base=s-f*0.17-r*0.06-Z*0.3; top=s-f*0.1+r*0.02+Z*0.1
    pr=[capsule(base,top,0.055,LEATHER)]
    for k in range(3):
        o=r*(0.02*(k-1)); pr.append(capsule(top+o,top+o+Z*0.13+f*0.02,0.009,WOOD)); pr.append(sphere(top+o+Z*0.14,0.022,(235,235,235),sc=(0.6,0.6,1.2)))
    pr.append(capsule(s+r*0.2-Z*0.02,base+r*0.0+Z*0.1,0.014,DARK))   # pas
    pr.append(sphere(c['head']+Z*0.065,0.135,LEATHER,sc=(1,1,0.55)))
    return pr+extra
def bow(G,f,Z,r,tc,pull=0.0,arrow=False,idle=False):
    pr=[]; L=0.46
    pts=[G+Z*L*t+f*0.13*(1-t*t) for t in np.linspace(-1,1,9)]
    for a,b in zip(pts[:-1],pts[1:]): pr.append(capsule(a,b,0.017,WOOD))
    top,bot=pts[-1],pts[0]; nock=G-f*pull*0.5+f*0.02
    pr.append(capsule(top,nock,0.004,(235,235,225),n=40)); pr.append(capsule(nock,bot,0.004,(235,235,225),n=40))
    if arrow:
        tip=nock+f*0.7; pr.append(capsule(nock-f*0.05,tip,0.008,WOOD)); pr.append(capsule(tip,tip+f*0.07,0.014,STEEL))
    return pr
NF={'idle':4,'walk':8,'shoot':8,'die':6}
def make(theta,anim,fr,team):
    tc=TEAM[team]; N=NF[anim]; p=fr/N; ph=p*2*math.pi
    f=np.array([math.cos(theta),math.sin(theta),0.0]); r=np.array([f[1],-f[0],0.0]); Z=np.array([0,0,1.0])
    if anim in('idle','die','walk'):
        legs=None; sw=0; bob=0; lean=0.03
        if anim=='walk':
            legs=[]; A=0.55
            for sg in (-1,1):
                pp=ph+(0 if sg<0 else math.pi); a=A*math.sin(pp); k=max(0,math.cos(pp)); legs.append((a,a-k*0.9,False))
            sw=0.12*math.sin(ph); bob=0.012*abs(math.sin(ph)); lean=0.06
        elif anim=='idle': bob=0.006*math.sin(ph)
        def tool(c): 
            G=c['HL']+Z*0.0; return quiver_cap(c,bow(G+f*0.0-Z*0.0,f,Z,r,tc))
        return fig(theta,team,lean=lean,legs=legs,HL=(0.18+sw,0.0,-0.35),HR=(-sw,0.0,-0.52),tool=tool,bob=bob)
    # shoot
    if p<0.5: pull=ease(p/0.5)
    elif p<0.66: pull=1.0
    elif p<0.76: pull=1.0-ease((p-0.66)/0.1)
    else: pull=0.0
    arrow=p<0.7
    legs=[(0.18,0.15,False),(-0.15,-0.15,False)]
    def tool(c):
        G=c['HL']; return quiver_cap(c,bow(G,f,Z,r,tc,pull=pull*0.55,arrow=arrow))
    return fig(theta,team,lean=0.04,adv=0.0,legs=legs,HL=(0.52,0.0,-0.02),HR=(0.5-0.42*pull,-0.04,0.0),tool=tool)
def frame(dname,anim,fr,team):
    th=math.radians(DIRS[dname]); np.random.seed(5)
    if anim=='die':
        pts=make(th,'idle',0,team); ang=[0,0.25,0.7,1.2,1.5,1.5708][fr]
        return render(W.tilt(pts,th,ang))
    return render(make(th,anim,fr,team))
def strip(dname,anim,team):
    im=Image.new('RGBA',(F*NF[anim],F),(0,0,0,0))
    for i in range(NF[anim]): im.paste(frame(dname,anim,i,team),(i*F,0))
    return im
if __name__=='__main__':
    sheet=Image.new('RGBA',(F*3*6,F*3*3),(86,140,58,255))
    for j,(an,frs) in enumerate([('idle',[0]),('walk',[1,3]),('shoot',[1,3,5])]):
        pass
    row=0
    for an,fr_ in [('shoot',[0,3,5]),('walk',[2]),('idle',[0]),('die',[3])]:
        for d,i2 in [('E',0),('SE',1),('S',2),('SW',3),('N',4),('NE',5)]:
            pass
    items=[('shoot',3,'E'),('shoot',3,'SE'),('shoot',3,'S'),('shoot',3,'SW'),('shoot',6,'W'),('shoot',3,'NE'),
           ('walk',2,'E'),('walk',2,'SE'),('idle',0,'S'),('idle',0,'SW'),('die',3,'E'),('die',4,'SE'),
           ('shoot',0,'SE'),('shoot',5,'SE'),('shoot',7,'SE'),('walk',5,'S'),('idle',0,'N'),('walk',2,'NW')]
    for k,(an,fr,d) in enumerate(items):
        sheet.alpha_composite(frame(d,an,fr,k%2).resize((F*3,F*3),Image.LANCZOS),((k%6)*F*3,(k//6)*F*3))
    sheet.save('/tmp/gen/l1.png')
