# noszone przedmioty (kosze, kloody, mieso, kamien) - rendery 3D w stylu postaci
import sys; sys.path.insert(0,'/tmp/gen')
import numpy as np, math, json
import wojownik as W
from wojownik import sphere,capsule,cat,skirt
from PIL import Image
W.PX=48.0; W.EL=math.radians(30); W.CAM=np.array([0,-math.cos(W.EL),math.sin(W.EL)]); W.F=320; W.AX=160.0; W.AY=220.0; W.SS=4; W.setframe(0.0)
def ring(c,R,r,col,n=18,z=0.0):
    o=[]
    for i in range(n):
        a=2*math.pi*i/n; b=2*math.pi*(i+1)/n
        o.append(capsule((c[0]+R*math.cos(a),c[1]+R*math.sin(a),z),(c[0]+R*math.cos(b),c[1]+R*math.sin(b),z),r,col))
    return o
def basket(fill):
    o=[]; c=(0,0)
    cols=[(176,128,66),(140,98,46)]
    for k in range(6):
        z0=k*0.045; o.append(skirt((0,0,0),z0,z0+0.05,0.15+0.012*k,0.15+0.012*(k+1),cols[k%2]))
    o.append(skirt((0,0,0),0,0.01,0.0,0.15,(120,84,40)))
    o+=ring(c,0.222,0.016,(112,76,34),z=0.285)
    # raczka
    for s in (-1,1):
        o.append(capsule((s*0.2,0,0.28),(s*0.1,0,0.46),0.014,(112,76,34)))
    o.append(capsule((-0.1,0,0.46),(0.1,0,0.46),0.014,(112,76,34)))
    o+=fill(); return o
def fish():
    o=[]
    for i,(x,y,a) in enumerate(((-0.08,-0.04,0.3),(0.07,0.02,-0.5),(0.0,0.09,0.9))):
        o.append(sphere((x,y,0.31),0.055,(188,208,226),(2.0,0.7,0.6))); o.append(sphere((x+0.1*math.cos(a),y+0.1*math.sin(a),0.31),0.03,(140,170,200),(1,0.3,1.2)))
        o.append(sphere((x-0.05,y-0.03,0.335),0.012,(20,20,30)))
    return o
def berries():
    rs=np.random.RandomState(2); o=[]
    for i in range(14):
        a=rs.rand()*6.28; r=0.16*math.sqrt(rs.rand()); o.append(sphere((r*math.cos(a),r*math.sin(a),0.3+0.03*rs.rand()),0.042,(200,30,52)))
    return o
def gold():
    rs=np.random.RandomState(4); o=[]
    for i in range(9):
        a=rs.rand()*6.28; r=0.15*math.sqrt(rs.rand()); o.append(sphere((r*math.cos(a),r*math.sin(a),0.3+0.04*rs.rand()),0.055,(244,194,40),(1,1,0.85)))
    return o
def logs():
    o=[]; cols=[(112,76,40),(122,84,46),(104,70,36)]
    pos=[(0,-0.09,0.08),(0,0.09,0.08),(0,0.0,0.22)]
    for (x,y,z),c in zip(pos,cols):
        o.append(capsule((x-0.3,y,z),(x+0.3,y,z),0.085,c)); o.append(sphere((x+0.3,y,z),0.075,(222,186,128),(0.3,1,1)))
    for xx in (-0.12,0.12): o.append(capsule((xx,-0.2,0.0),(xx,0.2,0.0),0.0001,(0,0,0)) ) if False else None
    for xx in (-0.1,0.12): o+=ring((xx,0.0),0.0,0.0,(0,0,0),n=1) if False else []
    o.append(capsule((0.02,-0.12,0.0),(0.02,-0.12,0.3),0.014,(190,160,90)));o.append(capsule((0.02,0.12,0.0),(0.02,0.12,0.3),0.014,(190,160,90)))
    return o
def mieso():
    o=[sphere((0,0,0.1),0.2,(150,78,44),(1.55,0.95,0.42)),sphere((0,-0.01,0.145),0.17,(196,108,62),(1.45,0.85,0.3)),sphere((-0.05,-0.03,0.17),0.1,(222,150,100),(1.5,0.8,0.3))]
    o.append(sphere((0.12,0.04,0.15),0.07,(236,206,170),(1.4,0.9,0.3)))
    o.append(capsule((0.27,0.0,0.12),(0.42,0.0,0.14),0.022,(240,230,208))); o.append(sphere((0.44,0.02,0.15),0.035,(240,230,208))); o.append(sphere((0.44,-0.025,0.13),0.035,(240,230,208)))
    return o
def kamien():
    return [sphere((0,0,0.14),0.17,(128,128,126),(1.2,1,0.85)),sphere((-0.06,-0.04,0.2),0.09,(176,176,172),(1,0.8,0.7)),sphere((0.12,0.06,0.07),0.09,(104,104,102),(1,1,0.8))]
SET={'n_ryby':lambda:basket(fish),'n_jagody':lambda:basket(berries),'n_zloto':lambda:basket(gold),'n_drewno':logs,'n_mieso':mieso,'n_kamien':kamien}
def render(fn):
    np.random.seed(3); p,n,c=cat(fn()); img=W.render((p,n,c),shadow=False)
    a=np.array(img)[:,:,3]; ys,xs=np.where(a>8); x0,x1,y0,y1=xs.min()-1,xs.max()+2,ys.min()-1,ys.max()+2
    return img.crop((x0,y0,x1,y1)),(W.AX-x0,W.AY-y0)
if __name__=='__main__':
    o='/home/claude/jimi/app/src/main/assets/osada/'; m=json.load(open(o+'meta.json')); ims=[]
    for k,f in SET.items():
        im,(ax,ay)=render(f); im.save(o+f't/{k}.webp',quality=92,method=6)
        m['t'][k]={'ax':float(im.width/2),'ay':float(im.height/2)}; ims.append(im)
    json.dump(m,open(o+'meta.json','w'),ensure_ascii=False)
    Wd=sum(i.width+10 for i in ims); H=max(i.height for i in ims); sh=Image.new('RGBA',(Wd,H),(120,150,80,255)); x=0
    for i in ims: sh.alpha_composite(i,(x,0)); x+=i.width+10
    sh.resize((sh.width*3,sh.height*3),Image.LANCZOS).save('/tmp/gen/nosz.png'); print([i.size for i in ims])
