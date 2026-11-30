import sys; sys.path.insert(0,'/tmp/gen')
import json,struct,numpy as np,math
import wojownik as W, bud
from wojownik import cat
from PIL import Image
K='/home/claude/ext/ke/assets/kenney_nature-pack/'
CT={5120:np.int8,5121:np.uint8,5122:np.int16,5123:np.uint16,5125:np.uint32,5126:np.float32}
NC={'SCALAR':1,'VEC2':2,'VEC3':3,'VEC4':4}
PAL={'leafsGreen':(78,132,52),'leafsDark':(40,88,50),'leafsFall':(205,130,44),'woodBark':(104,78,52),'woodBarkDark':(80,58,42),'woodBirch':(222,214,196),'woodInner':(200,170,120),
     'grass':(104,152,62),'colorRed':(206,62,60),'colorYellow':(244,204,64),'colorPurple':(164,122,222),'stone':(132,132,124),'dirt':(150,112,80),'_defaultMat':(232,226,212)}
def qm(q):
    x,y,z,w=q; return np.array([[1-2*(y*y+z*z),2*(x*y-z*w),2*(x*z+y*w)],[2*(x*y+z*w),1-2*(x*x+z*z),2*(y*z-x*w)],[2*(x*z-y*w),2*(y*z+x*w),1-2*(x*x+y*y)]])
def load(name,pal):
    b=open(K+name+'.glb','rb').read(); l=struct.unpack('<I',b[12:16])[0]; g=json.loads(b[20:20+l]); off=20+l
    bl=struct.unpack('<I',b[off:off+4])[0]; BIN=b[off+8:off+8+bl]
    def acc(i):
        a=g['accessors'][i]; bv=g['bufferViews'][a['bufferView']]; n=NC[a['type']]; dt=CT[a['componentType']]
        o=bv.get('byteOffset',0)+a.get('byteOffset',0); st=bv.get('byteStride')
        if st and st!=n*np.dtype(dt).itemsize:
            raw=np.frombuffer(BIN,np.uint8,count=a['count']*st,offset=o).reshape(a['count'],st)[:,:n*np.dtype(dt).itemsize].copy(); d=raw.view(dt)
        else: d=np.frombuffer(BIN,dt,count=a['count']*n,offset=o)
        return d.reshape(a['count'],n) if n>1 else d
    P=[];I=[];C=[];off=0
    def walk(ni,M):
        nonlocal off
        n=g['nodes'][ni]; L=np.eye(4)
        if 'matrix' in n: L=np.array(n['matrix']).reshape(4,4).T
        else:
            if 'scale' in n: L[:3,:3]=np.diag(n['scale'])
            if 'rotation' in n: L[:3,:3]=qm(n['rotation'])@L[:3,:3]
            if 'translation' in n: L[:3,3]=n['translation']
        M=M@L
        if 'mesh' in n:
            for p in g['meshes'][n['mesh']]['primitives']:
                v=acc(p['attributes']['POSITION']).astype(float); v=v@M[:3,:3].T+M[:3,3]
                idx=acc(p['indices']).astype(int).reshape(-1,3)+off; off+=len(v)
                mn=g['materials'][p.get('material',0)].get('name','_defaultMat'); col=np.array(pal.get(mn,PAL.get(mn,(200,200,200))),float)
                P.append(v); I.append(idx); C.append(np.tile(col,(len(idx),1)))
        for c in n.get('children',[]): walk(c,M)
    for r in g['scenes'][0]['nodes']: walk(r,np.eye(4))
    return np.vstack(P),np.vstack(I),np.vstack(C)
W.PX=32.0; W.EL=math.radians(30); W.CAM=np.array([0,-math.cos(W.EL),math.sin(W.EL)]); W.F=200; W.AX=100.0; W.AY=160.0; W.SS=4
W.LIGHT=np.array([-0.45,-0.45,0.8]); W.LIGHT/=np.linalg.norm(W.LIGHT)
def sprite(name,hpx,pal={},yaw=0.0,seed=3,grad=True):
    np.random.seed(seed)
    P,I,C=load(name,pal)
    c=math.cos(yaw); s=math.sin(yaw); R=np.array([[c,0,s],[0,1,0],[-s,0,c]]); P=P@R.T
    P[:,1]-=P[:,1].min(); P[:,0]-=(P[:,0].max()+P[:,0].min())/2; P[:,2]-=(P[:,2].max()+P[:,2].min())/2
    S=hpx/(math.cos(W.EL)*W.PX*P[:,1].max()); P*=S
    V=np.stack([P[:,0],-P[:,2],P[:,1]],1)       # swiat: x, y(w glab), z(gora)
    tri=V[I]; e1=tri[:,1]-tri[:,0]; e2=tri[:,2]-tri[:,0]
    nn=np.cross(e1,e2); ln=np.linalg.norm(nn,axis=1); ar=ln/2; nn=nn/np.maximum(ln,1e-9)[:,None]
    cen=tri.mean(1); ctr=np.array([0,0,V[:,2].max()*0.45])
    out=((cen-ctr)*nn).sum(1)<0
    # wypukle drzewa: normalne na zewnatrz
    nn[out]*=-1
    cnt=np.maximum(1,(ar*(W.PX*W.SS)**2*1.9).astype(int)); fi=np.repeat(np.arange(len(cnt)),cnt)
    u=np.random.rand(len(fi),2); m=u.sum(1)>1; u[m]=1-u[m]
    Pp=tri[fi,0]+u[:,:1]*e1[fi]+u[:,1:]*e2[fi]; Cc=C[fi].copy()
    if grad:
        h=Pp[:,2]/max(Pp[:,2].max(),1e-6); Cc*= (0.82+0.30*h)[:,None]
    Cc*=(0.93+0.14*np.random.rand(len(Cc)))[:,None]
    img=W.render((Pp,nn[fi],np.clip(Cc,0,255)),shadow=False)
    a=np.array(img)[:,:,3]; ys,xs=np.where(a>8); x0,x1,y0,y1=max(xs.min()-2,0),xs.max()+3,max(ys.min()-2,0),ys.max()+3
    return img.crop((x0,y0,x1,y1)),float(W.AX-x0),float(W.AY-y0)
TREES=[ # nazwa_sprite, model, wysokosc_px, paleta, yaw
 ('d_dab','tree_oak',84,{'leafsGreen':(72,128,50)},0.3),
 ('d_dab_j','tree_oak_fall',84,{'leafsFall':(196,150,50),'woodBirch':(120,92,64)},1.1),
 ('d_buk','tree_default',92,{'leafsGreen':(86,138,56)},0.7),
 ('d_buk_j','tree_default_fall',92,{'leafsFall':(214,124,40),'woodBirch':(212,204,186)},2.0),
 ('d_gruby','tree_fat',74,{'leafsGreen':(64,118,48)},0.2),
 ('d_gruby_j','tree_fat_fall',74,{'leafsFall':(176,84,44),'woodBirch':(110,84,58)},1.4),
 ('d_sosna','tree_pineTallA',112,{},0.5),
 ('d_sosna2','tree_pineTallB',104,{},1.7),
 ('d_swierk','tree_pineRoundA',88,{},0.9),
 ('d_mlody','tree_default',56,{'leafsGreen':(104,152,60)},2.6),
 ('d_palma','tree_palmTall',104,{},0.4),
 ('d_palma2','tree_palmBend',84,{},2.2),
]
DEK=[
 ('k_trawa1','grass',16,{},0.1),('k_trawa2','grass_large',22,{},0.9),('k_trawa3','grass_leafs',18,{},1.7),('k_trawa4','grass_leafsLarge',24,{},2.5),
 ('k_kw_cz','flower_redA',14,{},0.3),('k_kw_zo','flower_yellowA',14,{},1.2),('k_kw_fi','flower_purpleA',14,{},2.1),('k_kw_zo2','flower_yellowC',16,{},0.7),
 ('k_krzak1','plant_bush',34,{'grass':(86,136,54)},0.2),('k_krzak2','plant_bushLarge',46,{'grass':(76,128,50)},1.3),('k_krzak3','plant_bushSmall',24,{'grass':(100,148,60)},2.2),('k_krzak4','plant_bushDetailed',40,{'grass':(92,140,56)},0.8),
 ('k_kam1','stone_smallA',14,{},0.4),('k_kam2','stone_smallC',12,{},1.5),('k_kam3','stone_largeA',24,{},2.4),('k_grzyb','mushroom_redGroup',14,{},0.0),('k_pien','stump_round',18,{},0.6),('k_kloda','log',16,{},1.9),
]
if __name__=='__main__':
    items=TREES+DEK; ims=[(n,)+sprite(m,h,p,y) for n,m,h,p,y in items]
    cols=10; rows=[ims[i:i+cols] for i in range(0,len(ims),cols)]
    Wd=max(sum(i[1].width+10 for i in r) for r in rows); Hs=[max(i[1].height for i in r) for r in rows]
    sh=Image.new('RGBA',(Wd,sum(Hs)+10*len(rows)),(98,142,60,255)); y=0
    for r,hh in zip(rows,Hs):
        x=0
        for n,im,ax,ay in r: sh.alpha_composite(im,(x,y+hh-im.height)); x+=im.width+10
        y+=hh+10
    sh.save('/tmp/gen/k1.png'); print(sh.size)
