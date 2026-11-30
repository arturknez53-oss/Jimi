# budynki epok 2-4 w stylu AoE: kamienna podmurowka, kolumny, niebieski fryz, czerwony dach z dachowki
import sys; sys.path.insert(0,'/tmp/gen')
import numpy as np, math, json
import bud, wojownik as W
from wojownik import cat
from PIL import Image
G=bud.G; q=bud.quad; rnd=np.random.rand
def brick(base,rows=9,cols=7):
    def f(s,t):
        r=int(t*rows); off=0.5 if r%2 else 0; c=((s*cols+off)%1); m=1-0.28*(c<0.08 or (t*rows)%1<0.1)
        return tuple(np.array(base)*m*(0.92+0.16*rnd()))
    return f
def tiles(base,n=14):
    def f(s,t):
        k=(t*n)%1; m=0.78+0.3*k; st=0.9 if (s*n*0.6)%1<0.07 else 1.0
        return tuple(np.array(base)*m*st*(0.94+0.12*rnd()))
    return f
def solid(c): return lambda s,t: tuple(np.array(c)*(0.94+0.12*rnd()))
def wall(x0,y0,x1,y1,z0,z1,colf):
    return bud.box(x0,y0,x1,y1,z0,z1,colf)
def hip(x0,y0,x1,y1,z0,z1,colf,over=0.2,ridge=0.35,edge=(60,80,170)):
    ref=G((x0+x1)/2,(y0+y1)/2,z0-0.5); xa,xb,ya,yb=x0-over,x1+over,y0-over,y1+over
    xm=(x0+x1)/2; ym=(y0+y1)/2; dx=(x1-x0)/2*ridge; dy=(y1-y0)/2*ridge
    if (x1-x0)>=(y1-y0): r0=(xm-(x1-x0)/2*(1-ridge)*1.0,ym); r1=(xm+(x1-x0)/2*(1-ridge)*1.0,ym)
    else: r0=(xm,ym-(y1-y0)/2*(1-ridge)); r1=(xm,ym+(y1-y0)/2*(1-ridge))
    o=[]; cs=G
    A=cs(xa,ya,z0);B=cs(xb,ya,z0);C=cs(xb,yb,z0);D=cs(xa,yb,z0);R0=cs(r0[0],r0[1],z1);R1=cs(r1[0],r1[1],z1)
    # cztery spadki (trapezy/trojkaty) jako quady z degeneracja
    o.append(q(A,B,R0,None,ref,colf)); o.append(q(B,C,R1,None,ref,colf)) if False else None
    return o
def roof(x0,y0,x1,y1,z0,z1,colf,over=0.22,trim=(60,84,176)):
    """dach czterospadowy z kalenica; cztery plaszczyzny"""
    ref=G((x0+x1)/2,(y0+y1)/2,z0-0.6); xa,xb,ya,yb=x0-over,x1+over,y0-over,y1+over
    xm=(x0+x1)/2; ym=(y0+y1)/2; cs=G; o=[]
    if (x1-x0)>=(y1-y0):
        k=(y1-y0)/2; r0=(x0+k*0.8,ym); r1=(x1-k*0.8,ym)
    else:
        k=(x1-x0)/2; r0=(xm,y0+k*0.8); r1=(xm,y1-k*0.8)
    R0=cs(r0[0],r0[1],z1); R1=cs(r1[0],r1[1],z1)
    A=cs(xa,ya,z0);B=cs(xb,ya,z0);C=cs(xb,yb,z0);D=cs(xa,yb,z0)
    def tri3(P,Q,R): return bud.tri(P,Q,R,(150,70,50),ref)
    def tq(P,Q,R,S):  # czworokat PQRS (P,Q dolna krawedz; R,S gorna) jako 2 trojkaty z kolorem
        return [q(P,Q,S,None,ref,colf),q(Q,R,S,None,ref,colf)] if False else [bud.tri(P,Q,R,(0,0,0),ref),bud.tri(P,R,S,(0,0,0),ref)]
    return A,B,C,D,R0,R1,ref
def dach(x0,y0,x1,y1,z0,z1,colf,over=0.22):
    A,B,C,D,R0,R1,ref=roof(x0,y0,x1,y1,z0,z1,colf,over)
    o=[]
    def face(P,Q,R,S):
        # powierzchnia P-Q (podstawa), S nad P, R nad Q (rownolegloboczna lub trapez przez 2 trojkaty z probkowaniem kolorow)
        P,Q,R,S=map(np.array,(P,Q,R,S)); out=[]
        for (a,b,c) in ((P,Q,R),(P,R,S)):
            ar=np.linalg.norm(np.cross(b-a,c-a))/2
            if ar<1e-6: continue
            n=max(20,int(ar*(W.PX*W.SS)**2*1.6))
            u=rnd(n,2); m=u.sum(1)>1; u[m]=1-u[m]; p=a+u[:,:1]*(b-a)+u[:,1:]*(c-a)
            nn=np.cross(b-a,c-a); nn/=np.linalg.norm(nn)
            if nn@((a+b+c)/3-ref)<0: nn=-nn
            h=(p[:,2]-z0)/max(z1-z0,1e-6); cols=np.array([colf(0.5,min(1,max(0,hh))) for hh in h],float)
            out.append((p,np.tile(nn,(n,1)),cols))
        return out
    o+=face(A,B,R1,R0)  # przod (y0)
    o+=face(C,D,R0,R1)  # tyl (y1)
    o+=face(D,A,R0,R0)  # bok x0 (trojkat)
    o+=face(B,C,R1,R1)  # bok x1
    return o
def kolumny(x0,x1,y,z1,n,col=(214,204,182),r=0.06):
    o=[]
    for x in np.linspace(x0,x1,n): o.append(bud.box(x-r,y-r,x+r,y+r,0.0,z1,solid(col))) 
    return sum(o,[])
def dom(era,team):
    w=h=2; o=[]
    if era==1: base=(150,116,76); cw=solid(base); rc=tiles((196,168,92)); trim=team
    elif era==2: cw=brick((156,150,138)); rc=tiles((176,70,48)); trim=team
    else: cw=brick((196,190,176)); rc=tiles((186,62,44)); trim=team
    o+=wall(0.25,0.25,1.75,1.75,0.0,0.85,cw)
    o+=wall(0.22,0.22,1.78,1.78,0.85,0.93,solid(trim))
    o+=kolumny(0.4,1.6,0.15,0.85,4)+kolumny(0.4,1.6,1.85,0.85,4)
    o+=dach(0.25,0.25,1.75,1.75,0.93,1.4 if era>1 else 1.25,rc,0.14)
    o+=wall(1.2,1.76,1.5,1.78,0.0,0.45,solid((66,46,30)))
    if era==3: o+=wall(0.6,0.6,1.4,1.4,1.4,1.7,cw)+dach(0.6,0.6,1.4,1.4,1.7,2.0,rc,0.1)
    return o
def spichlerz(era,team):
    o=[]; cw=solid((150,116,76)) if era==1 else brick((160,152,138) if era==2 else (200,192,176)); rc=tiles((196,168,92) if era==1 else ((176,70,48) if era==2 else (186,62,44)))
    o+=wall(0.1,0.3,1.9,1.7,0.0,0.9,cw)+wall(0.07,0.27,1.93,1.73,0.9,0.98,solid(team))
    o+=dach(0.1,0.3,1.9,1.7,0.98,1.4,rc,0.12)
    o+=wall(0.8,1.7,1.2,1.72,0.0,0.5,solid((70,50,34)))
    for i in range(3): o+=bud.box(1.55,0.38+i*0.28,1.75,0.58+i*0.28,0.0,0.18+0.1*(i%2),solid((170,130,80)))[:0]
    return o
def koszary(era,team):
    o=[]; cw=solid((140,106,70)) if era==1 else brick((150,146,136) if era==2 else (196,190,176)); rc=tiles((196,168,92) if era==1 else ((170,64,46) if era==2 else (182,58,42)))
    o+=wall(0.15,0.15,1.85,1.85,0.0,1.0,cw)+wall(0.12,0.12,1.88,1.88,1.0,1.1,solid(team))
    o+=dach(0.15,0.15,1.85,1.85,1.1,1.6,rc,0.14)
    o+=wall(0.8,1.84,1.2,1.86,0.0,0.52,solid((60,42,28)))
    o+=bud.box(1.9,1.1,1.96,1.16,0.0,0.9,solid((100,70,44)))[:0]
    return o
def wieza(era,team):
    o=[]; cw=brick((130,124,114) if era<3 else (170,164,150)); 
    o+=wall(0.5,0.5,1.5,1.5,0.0,1.9,cw)+wall(0.42,0.42,1.58,1.58,1.9,2.05,solid(team))
    o+=wall(0.42,0.42,1.58,1.58,2.05,2.3,brick((150,146,136)))
    o+=dach(0.42,0.42,1.58,1.58,2.3,3.0,tiles((176,70,48)),0.15)
    o+=wall(0.88,1.5,1.12,1.52,0.0,0.45,solid((50,36,26)))
    return o
def ratusz(era,team):
    o=[]; cw=solid((150,116,76)) if era==1 else brick((158,152,140) if era==2 else (204,196,180)); rc=tiles((196,168,92) if era==1 else ((176,70,48) if era==2 else (190,62,46)))
    o+=wall(0.2,0.2,2.8,2.8,0.0,1.1,cw)+wall(0.16,0.16,2.84,2.84,1.1,1.2,solid(team))
    o+=kolumny(0.45,2.55,0.1,1.1,6)+kolumny(0.45,2.55,2.9,1.1,6)
    o+=dach(0.2,0.2,2.8,2.8,1.2,1.95,rc,0.16)
    o+=wall(1.0,2.8,2.0,2.82,0.0,0.7,solid((60,42,28)))
    o+=wall(1.0,1.0,2.0,2.0,1.7,2.2,cw)+dach(1.0,1.0,2.0,2.0,2.2,2.75,rc,0.12)
    return o
TYP={'dom':dom,'spichlerz':spichlerz,'koszary':koszary,'wieza':wieza,'ratusz':ratusz}
def sprite(fn,era,team):
    np.random.seed(7); prims=fn(era,team); p,n,c=cat(prims)
    img=W.render((p,n,c),shadow=False)
    a=np.array(img)[:,:,3]; ys,xs=np.where(a>8); x0,x1,y0,y1=max(xs.min()-2,0),xs.max()+3,max(ys.min()-2,0),ys.max()+3
    return img.crop((x0,y0,x1,y1)),W.AX-x0,W.AY-y0
if __name__=='__main__':
    rows=[]
    for era in (1,2,3): rows.append([sprite(f,era,(50,90,210))[0] for f in TYP.values()])
    Wd=max(sum(i.width+8 for i in r) for r in rows); Hs=[max(i.height for i in r) for r in rows]
    sh=Image.new('RGBA',(Wd,sum(Hs)+8*3),(120,150,70,255)); y=0
    for r,hh in zip(rows,Hs):
        x=0
        for i in r: sh.alpha_composite(i,(x,y+hh-i.height)); x+=i.width+8
        y+=hh+8
    sh.save('/tmp/gen/aoe.png'); sh.resize((sh.width*2,sh.height*2),Image.LANCZOS).save('/tmp/gen/aoe2.png'); print(sh.size)
