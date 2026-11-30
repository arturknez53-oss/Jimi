import sys; sys.path.insert(0,'/tmp/gen'); sys.path.insert(0,'/home/claude/jimi/tools')
import numpy as np, math, json
import bud, wojownik as W, aoe
from wojownik import sphere,capsule,cat,skirt
from PIL import Image
G=bud.G; rnd=np.random.rand
def pole(era,team):
    gr=[None,(110,150,60),(150,168,64),(206,174,70)][era] if era else None
    def f(s,t):
        k=(t*9)%1; fur=k<0.38; base=np.array((86,56,32) if fur else (146,102,58))
        if gr is not None and not fur:
            mix=[0,0.45,0.75,0.85][era]; base=base*(1-mix)+np.array(gr)*mix*(0.9+0.2*((s*40)%1))
        return tuple(base*(0.92+0.16*rnd()))
    return f
def farma(era,team):
    o=[]
    o.append(bud.quad(G(0.1,0.1,0.0),G(2.9,0.1,0.0),G(0.1,2.9,0.0),None,G(1.5,1.5,-1),pole(era,team)))
    # obrzeze z kamyczkow
    # chata kryta strzecha w rogu
    o+=bud.box(0.15,0.1,0.95,0.8,0.0,0.45,aoe.solid((112,84,54)))
    o+=aoe.dach(0.15,0.1,0.95,0.8,0.45,0.85,aoe.tiles((196,166,92)),0.12)
    o+=bud.box(0.5,0.78,0.75,0.82,0.0,0.3,aoe.solid((60,42,28)))
    # gliniane dzbany
    for i,(x,y) in enumerate(((1.1,0.25),(1.25,0.4),(1.05,0.5))):
        o.append(sphere(G(x,y,0.09),0.08,team,(1,1,1.2)))
    o.append(sphere(G(1.2,0.18,0.07),0.06,(166,106,66),(1,1,1.1)))
    if era>=2:
        for x in (2.6,2.75): o.append(sphere(G(x,2.7,0.08),0.08,(176,132,60),(1,1,0.9)))
    return o
def sprite(era,team):
    np.random.seed(9); p,n,c=cat(farma(era,team)); img=W.render((p,n,c),shadow=False)
    a=np.array(img)[:,:,3]; ys,xs=np.where(a>8); x0,x1,y0,y1=max(xs.min()-2,0),xs.max()+3,max(ys.min()-2,0),ys.max()+3
    return img.crop((x0,y0,x1,y1)),W.AX-x0,W.AY-y0
if __name__=='__main__':
    o='/home/claude/jimi/app/src/main/assets/osada/'; m=json.load(open(o+'meta.json')); ims=[]
    for era in range(4):
        for suf,team in (('',(50,90,210)),('_r',(205,55,45))):
            im,ax,ay=sprite(era,team); im.save(f'{o}b/farma_e{era}{suf}.webp',quality=92,method=6)
            if suf=='': m['b'][f'farma_e{era}'].update({'ax':float(ax),'ay':float(ay)}); ims.append(im)
    json.dump(m,open(o+'meta.json','w'),ensure_ascii=False)
    Wd=sum(i.width+8 for i in ims); H=max(i.height for i in ims); sh=Image.new('RGBA',(Wd,H),(110,150,70,255)); x=0
    for i in ims: sh.alpha_composite(i,(x,H-i.height)); x+=i.width+8
    sh.resize((sh.width*2,sh.height*2),Image.LANCZOS).save('/tmp/gen/farma.png')
