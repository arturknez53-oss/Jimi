import sys; sys.path.insert(0,'/tmp/gen'); sys.path.insert(0,'/tmp/fbx')
from skin import *
import skin as SK
import wies, wojownik as W
U=195.0   # jednostek modelu na metr (wzrost 1.9 m = 370 j.)
def unit(v): return v/(np.linalg.norm(v)+1e-9)
def aim(a,b):
    a=unit(a);b=unit(b); v=np.cross(a,b); s=np.linalg.norm(v); c=float(a@b)
    if s<1e-8: return np.eye(3) if c>0 else -np.eye(3)*0+np.diag([1,-1,-1])
    k=v/s; K=np.array([[0,-k[2],k[1]],[k[2],0,-k[0]],[-k[1],k[0],0]])
    return np.eye(3)+K*s+K@K*(1-c)
def J(n): return bones[byname[n]]['TL'][:3,3]
LEN={'th':np.linalg.norm(J('LeftLeg')-J('LeftUpLeg')),'sh':np.linalg.norm(J('LeftFoot')-J('LeftLeg')),
     'ua':np.linalg.norm(J('LeftForeArm')-J('LeftArm')),'fa':np.linalg.norm(J('LeftHand')-J('LeftForeArm'))}
ANK=J('LeftFoot')[1]-3.0
depth_of=lambda b:(lambda f:f(f,b))(lambda f,b:0 if b not in par else 1+f(f,par[b]))
ORDER=sorted(bones,key=depth_of)
def solve(spec):
    """spec: {'rot':{nazwa:3x3 (świat)}, 'arm':{'Left':(cel,hint),'Right':...}} -> macierze D"""
    D={}; pend={}
    for b in ORDER:
        nm=short[b]; p=par.get(b); Dp=D[p] if p in D else np.eye(4)
        j=bones[b]['TL'][:3,3]; jp=(Dp@np.append(j,1))[:3]
        R=pend.pop(b,None)
        if R is None: R=spec['rot'].get(nm,np.eye(3))
        if nm in('LeftArm','RightArm') and nm[:-3] in spec.get('arm',{}):
            side=nm[:-3]; tgt,hint=spec['arm'][side]
            fo=byname[side+'ForeArm']; ha=byname[side+'Hand']
            S=jp; E1=(Dp@np.append(bones[fo]['TL'][:3,3],1))[:3]
            L1,L2=LEN['ua'],LEN['fa']; d=np.linalg.norm(tgt-S); d=min(d,(L1+L2)*0.985); d=max(d,abs(L1-L2)+1e-3)
            u=unit(tgt-S); pp=hint-(hint@u)*u; pp=unit(pp)
            cA=(L1*L1+d*d-L2*L2)/(2*L1*d); sA=math.sqrt(max(0,1-cA*cA))
            Ee=S+L1*(cA*u+sA*pp)
            R=aim(E1-S,Ee-S)
            Tm=np.eye(4); Tm[:3,:3]=R; Tm[:3,3]=jp-R@jp; Da=Tm@Dp
            Hh=(Da@np.append(bones[ha]['TL'][:3,3],1))[:3]; Ef=(Da@np.append(bones[fo]['TL'][:3,3],1))[:3]
            pend[fo]=aim(Hh-Ef,tgt-Ee) if False else aim(Hh-Ef,(S+u*d)-Ee)
        T=np.eye(4); T[:3,:3]=R; T[:3,3]=jp-R@jp
        D[b]=T@Dp
    return D
def joint(D,n): return (D[byname[n]]@np.append(J(n),1))[:3]
def rx(a): return rotm('x',a)
def figV(theta,team,lean=0.0,adv=0.0,legs=None,HL=(0.0,0.0,-0.5),HR=(0.0,0.0,-0.5),tool=None,hat=False,bob=0.0,pz=None,hipw=0.09,base=None):
    W.setframe(theta)
    legs=legs or [(0.05,0.05,False),(-0.05,-0.05,False)]
    th,sh=LEN['th'],LEN['sh']; rot={}
    zs=[]
    for sg,(a,b,kn) in zip(('Left','Right'),legs):
        # udo: dół -> kierunek (0,-cos a, sin a); piszczel absolutnie (0,-cos b, sin b)
        d1=np.array([0,-math.cos(a),math.sin(a)]); d2=np.array([0,-math.cos(b),math.sin(b)])
        R1=aim(np.array([0,-1,0.0]),d1); rot[sg+'UpLeg']=R1
        # piszczel: bind dir ~ (0,-1,0) po obrocie uda; potrzebny obrót świat = aim(d1,d2)
        rot[sg+'Leg']=aim(d1,d2)
        rot[sg+'Foot']=aim(d2,np.array([0,-1,0.0])) if not kn else np.eye(3)
        zs.append(th*math.cos(a)+sh*math.cos(b)+(0 if kn else ANK))
    pelvH=max(zs)+ (J('LeftUpLeg')[1]-J('LeftUpLeg')[1])
    # kręgosłup
    for nm,fr in (('Spine',0.3),('Spine1',0.35),('Spine2',0.35)): rot[nm]=rx(lean*fr*1.0)
    rot['Neck']=rx(-lean*0.35); rot['Head']=rx(-lean*0.2)
    spec={'rot':rot}
    D0=solve(spec)
    # ramiona (cele względem barku)
    arm={}
    for sg,H,s in (('Left',HL,1.0),('Right',HR,-1.0)):
        Sj=joint(D0,sg+'Arm')
        tgt=Sj+np.array([s*H[1]*U*(1.0), H[2]*U, H[0]*U])
        tgt=Sj+np.array([s*H[1]*U,H[2]*U,H[0]*U])
        arm[sg]=(tgt,np.array([s*0.5,-1.0,-0.6]))
    spec['arm']=arm
    D=solve(spec)
    # przesunięcie: biodra na wysokość, przód/tył
    hipj=J('LeftUpLeg'); y_hip_bind=hipj[1]
    target_y=3.0+pelvH+bob*U
    shift=np.array([0,target_y-(D[byname['LeftUpLeg']]@np.append(hipj,1))[1],0])+np.array([0,0,adv*U])
    if base is not None: shift=shift+np.array([base[1],base[2],base[0]])*U*0
    for b in D: D[b]=np.block([[np.eye(3),shift[:,None]],[np.zeros((1,3)),np.ones((1,1))]])@D[b]
    # chmura punktów
    parts=('Body','Hair','Eyes','Tops','Bottoms')
    tint={'Bottoms':TEAM[team],'Tops':(208,146,106)}
    q,nq,C=cloud_D(D,theta,parts,tint)
    ct,st=math.cos(theta),math.sin(theta)
    f=np.array([ct,st,0.0]); r=np.array([st,-ct,0.0]); Z=np.array([0,0,1.0])
    def wld(p): 
        v=np.array([p[2],p[0],p[1]-3.0])*SC*1.0
        Rz=np.array([[ct,-st,0],[st,ct,0],[0,0,1]]); return Rz@v
    hl=wld(joint(D,'LeftHand')); hr=wld(joint(D,'RightHand')); head=wld(joint(D,'Head'))+Z*0.1
    pr=[(q,nq,C)]
    if hat:
        pr.append(W.sphere(head+Z*0.04,0.27,wies.STRAW,sc=(1,1,0.16))); pr.append(W.sphere(head+Z*0.1,0.14,(205,170,90),sc=(1,1,0.75)))
    ctx=dict(f=f,r=r,Z=Z,pelvis=None,sho=None,tc=TEAM[team],head=head,HL=hl,HR=hr)
    if tool: pr+=tool(ctx)
    return W.cat(pr)
def cloud_D(D,theta,parts,tint,dens=2.0,seed=3):
    # kopia SK.cloud z gotowymi macierzami
    rng=np.random.default_rng(seed); P=[];N=[];Cc=[]
    for g in parts:
        mm=m[g]; vp,Mv=skin_mesh(g,D); t=mm['t']; tu=mm['tuv']
        if g=='Tops':
            kp=np.abs(mm['v'][t][:,:,0]).max(1)<44; t=t[kp]; tu=tu[kp]
        vn,area=normals(vp,t)
        a=area*SC*SC; x=a*(PXSS**2)*dens; cnt=x.astype(int)+(rng.random(len(a))<(x%1)).astype(int)
        tri=np.repeat(np.arange(len(t)),cnt)
        r1=rng.random(len(tri)); r2=rng.random(len(tri)); fl=r1+r2>1; r1=np.where(fl,1-r1,r1); r2=np.where(fl,1-r2,r2); w0=1-r1-r2
        pos=w0[:,None]*vp[t[tri,0]]+r1[:,None]*vp[t[tri,1]]+r2[:,None]*vp[t[tri,2]]
        nn=w0[:,None]*vn[t[tri,0]]+r1[:,None]*vn[t[tri,1]]+r2[:,None]*vn[t[tri,2]]
        uv=mm['uv']; ui=tu[tri]
        uvp=w0[:,None]*uv[ui[:,0]]+r1[:,None]*uv[ui[:,1]]+r2[:,None]*uv[ui[:,2]]
        T=TEXS[tex_for(g)]; h,w_=T.shape[:2]
        px=np.clip((uvp[:,0]%1)*w_,0,w_-1).astype(int); py=np.clip((1-(uvp[:,1]%1))*h,0,h-1).astype(int)
        col=T[py,px,:3].astype(float); keep=np.ones(len(col),bool)
        if g=='Hair':
            O=TEXS['Remy_Hair_Opacity']; oh,ow=O.shape[:2]; o=O[np.clip((1-(uvp[:,1]%1))*oh,0,oh-1).astype(int),np.clip((uvp[:,0]%1)*ow,0,ow-1).astype(int),0]; keep=o>110
        if g in('Body','Eyes'): col=col*np.array([0.95,0.84,0.74])
        if tint and g in tint:
            lum=col.mean(1,keepdims=True)/max(col.mean(),1); col=np.clip(np.array(tint[g],float)*np.clip(lum,0.65,1.4),0,255)
        P.append(pos[keep]);N.append(nn[keep]);Cc.append(col[keep])
    P=np.concatenate(P);N=np.concatenate(N);Cc=np.concatenate(Cc)
    ct,st=math.cos(theta),math.sin(theta)
    q=np.stack([P[:,2],P[:,0],P[:,1]-3.0],1)*SC; nq=np.stack([N[:,2],N[:,0],N[:,1]],1)
    Rz=np.array([[ct,-st,0],[st,ct,0],[0,0,1]]); return q@Rz.T,nq@Rz.T,Cc
# ciaśniejszy tułów (koszulka Remy jest luźna): zwężamy w bindzie
_v0=m['Tops']['v'].copy(); c0=np.array([0,0,-7.0])
m['Tops']['v']=np.where((np.abs(_v0[:,0])<44)[:,None],(_v0-c0)*np.array([0.9,1.0,0.88])+c0,_v0)
wies.fig=figV
if __name__=='__main__':
    from PIL import Image
    F=76
    anims=['idle','walk','walk_berry','gather_berry','fish','build']
    sheet=Image.new('RGBA',(F*3*8,F*3*len(anims)),(86,140,58,255))
    for j,an in enumerate(anims):
        for i,(d,fr) in enumerate([('SE',0),('SE',2),('SE',4),('SE',6),('E',3),('S',3),('NE',3),('W',3)]):
            sheet.alpha_composite(wies.frame(d,an,fr%wies.NF[an],0).resize((F*3,F*3),Image.LANCZOS),(i*F*3,j*F*3))
    sheet.crop((0,0,F*3*8,F*3*3)).save('/tmp/fbx/r1.png'); sheet.crop((0,F*3*3,F*3*8,F*3*6)).save('/tmp/fbx/r2.png')
