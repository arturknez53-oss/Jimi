# budynki epoki 1 (czlowiek pierwotny): obozowiska z kosci, skor, kamieni i ogniska
import sys; sys.path.insert(0,'/tmp/gen')
import numpy as np, math, json
import bud, wojownik as W
from wojownik import sphere,capsule,cat,skirt
from PIL import Image
G=bud.G
IV=(226,214,184); ST=(128,124,118); SK=(122,84,52); SK2=(96,64,40); WD=(104,74,46); FR=(236,120,30)
def sph(g,r,col,sc=(1,1,1)): return sphere(G(*g),r,col,sc)
def cap(a,b,r,col): return capsule(G(*a),G(*b),r,col)
def rocks(cx,cy,R,n,seed,r0=0.13,z=0.0):
    rs=np.random.RandomState(seed); out=[]
    for i in range(n):
        a=2*math.pi*i/n+rs.rand()*0.3; rr=R*(0.9+0.2*rs.rand()); rad=r0*(0.8+0.5*rs.rand())
        c=tuple(np.array(ST)*(0.8+0.4*rs.rand()))
        out.append(sph((cx+rr*math.cos(a),cy+rr*math.sin(a),z+rad*0.5),rad,c,(1,1,0.6)))
    return out
def tusk(cx,cy,R,a0,span,h,col=IV,r=0.055,n=9,lean=0.0):
    out=[]; pts=[]
    for i in range(n+1):
        t=i/n; a=a0+span*t; rr=R*(1-0.25*t)
        pts.append((cx+rr*math.cos(a),cy+rr*math.sin(a),h*math.sin(math.pi*t*0.95)))
    for p,q in zip(pts,pts[1:]): out.append(cap(p,q,r*(1-0.4*(pts.index(p)/n)),col))
    return out
def hide(cx,cy,ang,w,hh,col,team=None):
    # skora na dwoch tyczkach
    dx,dy=math.cos(ang)*w/2,math.sin(ang)*w/2
    out=[cap((cx-dx,cy-dy,0),(cx-dx,cy-dy,hh+0.15),0.03,WD),cap((cx+dx,cy+dy,0),(cx+dx,cy+dy,hh+0.15),0.03,WD)]
    for k in range(7):
        t=(k+0.5)/7
        out.append(cap((cx-dx*(1-2*t),cy-dy*(1-2*t),hh*0.12),(cx-dx*(1-2*t),cy-dy*(1-2*t),hh*0.95),0.05,tuple(np.array(col)*(0.9+0.2*((k*37)%7)/7))))
    return out
def fire(cx,cy,s=1.0):
    out=[]
    for a in (0.3,1.4,2.5,3.6,4.8): out.append(cap((cx+0.2*s*math.cos(a),cy+0.2*s*math.sin(a),0.03),(cx-0.05*s*math.cos(a),cy-0.05*s*math.sin(a),0.14),0.035*s,(70,44,26)))
    out.append(sph((cx,cy,0.2*s),0.13*s,FR,(1,1,1.6))); out.append(sph((cx,cy,0.3*s),0.07*s,(255,214,80),(1,1,1.8)))
    return out
def pot(cx,cy,col=(150,92,60),s=1.0): return [sph((cx,cy,0.1*s),0.1*s,col,(1,1,1.1))]
def ground(cx,cy,R,col=(150,126,84)):
    from wojownik import disc
    return [disc(G(cx,cy,0.0),(0,0,1),R*32/32*1.0,lambda r:tuple(np.array(col)*(1-0.15*r*r)))]
def ratusz(team):
    cx=cy=1.5; o=ground(cx,cy,1.0)+rocks(cx,cy,0.45,9,1,0.1)+fire(cx,cy,1.2)
    o+=tusk(cx,cy,1.25,0.4,1.1,0.9)+tusk(cx,cy,1.25,3.3,1.1,0.9)+tusk(cx,cy,1.25,5.2,0.9,0.7)
    o+=hide(cx-0.9,cy+0.5,0.6,0.5,0.8,SK)+hide(cx+0.7,cy-0.9,2.2,0.5,0.8,SK2)
    # sztandar zespolu
    o.append(cap((cx+0.9,cy+0.9,0),(cx+0.9,cy+0.9,1.5),0.035,WD)); o+=[bud.quad(G(cx+0.9,cy+0.9,1.5),G(cx+0.9,cy+0.9,1.1),G(cx+1.3,cy+0.9,1.5),team,G(cx,cy,0)) ]
    o+=pot(cx+0.3,cy+0.7)+pot(cx-0.4,cy-0.7,(120,90,70),0.8)+rocks(cx,cy,1.15,10,4,0.12)
    o.append(sph((cx-0.9,cy-0.3,0.14),0.14,IV,(1.3,1,0.9))); o.append(sph((cx+1.0,cy+0.2,0.1),0.1,IV))
    return o
def dom(team):
    cx=cy=1.0; o=ground(cx,cy,0.75)
    o.append(skirt(G(cx,cy,0),0,1.25,0.7,0.04,SK))
    o.append(skirt(G(cx,cy,0),0,1.0,0.72,0.2,SK2,n=800))
    for a in np.linspace(0,2*math.pi,7)[:-1]: o.append(cap((cx+0.12*math.cos(a),cy+0.12*math.sin(a),1.15),(cx+0.01,cy,1.5),0.025,WD))
    o.append(sph((cx+0.55,cy+0.55,0.28),0.3,(48,34,24),(0.7,1.0,1.0)))
    o+=rocks(cx,cy,0.78,10,7,0.09)
    o.append(cap((cx+0.9,cy-0.7,0),(cx+0.9,cy-0.7,0.7),0.025,WD)); o.append(bud.quad(G(cx+0.9,cy-0.7,0.7),G(cx+0.9,cy-0.7,0.5),G(cx+1.15,cy-0.7,0.7),team,G(cx,cy,0)))
    return o
def spichlerz(team):
    cx=cy=1.0; o=ground(cx,cy,0.9)
    for sx in (-0.7,0.7):
        o.append(cap((cx+sx,cy,0),(cx+sx,cy,1.0),0.04,WD)); o.append(cap((cx+sx,cy,0.7),(cx+sx-0.15,cy+0.1,1.05),0.03,WD))
    o.append(cap((cx-0.75,cy,0.95),(cx+0.75,cy,0.95),0.04,WD))
    for i,x in enumerate(np.linspace(-0.55,0.55,5)):
        c=(176,84,70) if i%2==0 else SK
        o.append(cap((cx+x,cy,0.95),(cx+x,cy,0.5+0.1*(i%2)),0.08,c))
    o+=pot(cx-0.4,cy+0.6)+pot(cx+0.1,cy+0.7,(130,100,70))+pot(cx+0.5,cy+0.5)
    o.append(sph((cx+0.5,cy-0.6,0.2),0.28,(170,140,90),(1,1,0.8)))
    o+=rocks(cx,cy,0.9,11,3,0.1)
    o.append(cap((cx-0.9,cy-0.8,0),(cx-0.9,cy-0.8,0.6),0.025,WD)); o.append(bud.quad(G(cx-0.9,cy-0.8,0.6),G(cx-0.9,cy-0.8,0.4),G(cx-0.65,cy-0.8,0.6),team,G(cx,cy,0)))
    return o
def koszary(team):
    cx=cy=1.0; o=ground(cx,cy,0.9)+rocks(cx,cy,0.7,12,5,0.14)
    o.append(cap((cx,cy,0),(cx,cy,1.0),0.06,WD)); o.append(sph((cx,cy,1.08),0.11,IV,(1,1.1,0.9)))
    for i,a in enumerate((0.5,1.3,2.3,3.4,4.4,5.5)):
        o.append(cap((cx+0.8*math.cos(a),cy+0.8*math.sin(a),0),(cx+0.35*math.cos(a),cy+0.35*math.sin(a),1.05),0.02,WD)); o.append(sph((cx+0.35*math.cos(a),cy+0.35*math.sin(a),1.07),0.035,ST,(1,1,1.6)))
    o+=hide(cx-0.2,cy+0.9,0.2,0.45,0.55,SK2)
    o+=tusk(cx,cy,0.95,3.5,1.0,0.5,r=0.04)
    o.append(cap((cx-0.9,cy+0.5,0),(cx-0.9,cy+0.5,0.9),0.025,WD)); o.append(bud.quad(G(cx-0.9,cy+0.5,0.9),G(cx-0.9,cy+0.5,0.7),G(cx-0.65,cy+0.5,0.9),team,G(cx,cy,0)))
    return o
def wieza(team):
    cx=cy=1.0; o=ground(cx,cy,0.75)
    o.append(skirt(G(cx,cy,0),0,0.55,0.62,0.3,ST))
    for i in range(14):
        a=i*2.4; r=0.35*math.sqrt(i/14)+0.08; o.append(sph((cx+r*math.cos(a),cy+r*math.sin(a),0.5+0.05*(i%3)),0.16,tuple(np.array(ST)*(0.8+0.05*(i%5))),(1,1,0.8)))
    o.append(cap((cx,cy,0.4),(cx,cy,2.7),0.07,WD))
    for z in (1.5,2.2): o.append(cap((cx-0.35,cy,z),(cx+0.35,cy,z),0.04,WD))
    o.append(sph((cx,cy,2.8),0.14,IV,(1,1.1,1))); o+=tusk(cx,cy-0.2,0.0001,0,0,0)
    for s in (-1,1): o.append(cap((cx,cy,2.55),(cx+0.3*s,cy,2.85),0.03,IV))
    o.append(cap((cx,cy,2.2),(cx,cy+0.45,2.1),0.03,WD)); o.append(bud.quad(G(cx,cy+0.45,2.1),G(cx,cy+0.45,1.75),G(cx+0.3,cy+0.45,2.1),team,G(cx,cy,0)))
    return o
TYP={'dom':ratusz.__name__ and dom,'ratusz':ratusz,'spichlerz':spichlerz,'koszary':koszary,'wieza':wieza}
def sprite(fn,team):
    np.random.seed(5); prims=fn(team); p,n,c=cat(prims)
    img=W.render((p,n,c),shadow=False)
    a=np.array(img)[:,:,3]; ys,xs=np.where(a>8); x0,x1,y0,y1=max(xs.min()-2,0),xs.max()+3,max(ys.min()-2,0),ys.max()+3
    return img.crop((x0,y0,x1,y1)),W.AX-x0,W.AY-y0
if __name__=='__main__':
    ims=[sprite(f,(50,90,210))[0] for f in TYP.values()]
    Wd=sum(i.width+10 for i in ims); H=max(i.height for i in ims)
    sh=Image.new('RGBA',(Wd,H),(150,130,80,255)); x=0
    for i in ims: sh.alpha_composite(i,(x,H-i.height)); x+=i.width+10
    sh.save('/tmp/gen/pierw.png'); print(sh.size)
