import json,struct,numpy as np,math
D='/home/claude/gfxfundamentals/threejsfundamentals/threejs/resources/models/animals/'
CT={5120:np.int8,5121:np.uint8,5122:np.int16,5123:np.uint16,5125:np.uint32,5126:np.float32}
NC={'SCALAR':1,'VEC2':2,'VEC3':3,'VEC4':4,'MAT4':16}
def qmat(q):
    x,y,z,w=q; n=math.sqrt(x*x+y*y+z*z+w*w); x,y,z,w=x/n,y/n,z/n,w/n
    return np.array([[1-2*(y*y+z*z),2*(x*y-z*w),2*(x*z+y*w)],[2*(x*y+z*w),1-2*(x*x+z*z),2*(y*z-x*w)],[2*(x*z-y*w),2*(y*z+x*w),1-2*(x*x+y*y)]])
def slerp(a,b,t):
    a=np.array(a,float);b=np.array(b,float); d=a@b
    if d<0: b=-b; d=-d
    if d>0.9995: r=a+t*(b-a); return r/np.linalg.norm(r)
    th=math.acos(d); return (math.sin((1-t)*th)*a+math.sin(t*th)*b)/math.sin(th)
class Model:
    def __init__(s,name):
        g=s.g=json.load(open(D+name+'.gltf')); s.buf=open(D+name+'.bin','rb').read()
        s.nodes=g['nodes']; s.names=[n.get('name','') for n in s.nodes]
        s.parent={}
        for i,n in enumerate(s.nodes):
            for c in n.get('children',[]): s.parent[c]=i
        sk=g['skins'][0]; s.joints=sk['joints']; s.ibm=s.acc(sk['inverseBindMatrices']).reshape(-1,4,4).transpose(0,2,1)
        pr=g['meshes'][0]['primitives']; MC=[];P=[];N=[];C=[];J=[];Wt=[];I=[];off=0
        for p in pr:
            a=p['attributes']; v=s.acc(a['POSITION']).astype(float); P.append(v); MC.append(np.tile(np.array(s.g['materials'][p.get('material',0)]['pbrMetallicRoughness']['baseColorFactor'][:3]),(len(v),1))); N.append(s.acc(a['NORMAL']).astype(float))
            c=s.acc(a['COLOR_0']).astype(float); 
            if g['accessors'][a['COLOR_0']]['componentType']!=5126: c=c/(255.0 if g['accessors'][a['COLOR_0']]['componentType']==5121 else 65535.0)
            C.append(c[:,:3]); J.append(s.acc(a['JOINTS_0']).astype(int)); Wt.append(s.acc(a['WEIGHTS_0']).astype(float))
            I.append(s.acc(p['indices']).astype(int).reshape(-1,3)+off); off+=len(v)
        s.P=np.vstack(P);s.N=np.vstack(N);s.C=np.vstack(C);s.J=np.vstack(J);s.W=np.vstack(Wt);s.I=np.vstack(I)
        s.W/=s.W.sum(1,keepdims=True); s.MC=np.vstack(MC); s.PRIM=np.concatenate([np.full(len(x),i) for i,x in enumerate(P)])
    def acc(s,i):
        a=s.g['accessors'][i]; bv=s.g['bufferViews'][a['bufferView']]
        n=NC[a['type']]; dt=CT[a['componentType']]; o=bv.get('byteOffset',0)+a.get('byteOffset',0)
        st=bv.get('byteStride')
        if st and st!=n*np.dtype(dt).itemsize:
            raw=np.frombuffer(s.buf,np.uint8,count=a['count']*st,offset=o).reshape(a['count'],st)[:,:n*np.dtype(dt).itemsize].copy()
            return raw.view(dt).reshape(a['count'],n) if n>1 else raw.view(dt).reshape(-1)
        d=np.frombuffer(s.buf,dt,count=a['count']*n,offset=o); return d.reshape(a['count'],n) if n>1 else d
    def anim(s,name):
        a=[x for x in s.g['animations'] if x['name']==name][0]; out={}
        dur=0
        for ch in a['channels']:
            sm=a['samplers'][ch['sampler']]; t=s.acc(sm['input']); v=s.acc(sm['output']); dur=max(dur,t[-1])
            out[(ch['target']['node'],ch['target']['path'])]=(t,v)
        return out,dur
    def sample(s,tr,t):
        ts,v=tr; 
        if t<=ts[0]: return v[0]
        if t>=ts[-1]: return v[-1]
        k=np.searchsorted(ts,t)-1; u=(t-ts[k])/(ts[k+1]-ts[k]); return (v[k],v[k+1],u)
    def pose(s,aname,t,extra=None):
        """extra: {node_name: 3x3 rotation matrix applied after local rotation}"""
        an,dur=s.anim(aname); t=t%dur if dur>0 else 0
        loc={}
        for i,n in enumerate(s.nodes):
            T=np.array(n.get('translation',[0,0,0]),float); R=np.array(n.get('rotation',[0,0,0,1]),float); S=np.array(n.get('scale',[1,1,1]),float)
            for path in ('translation','rotation','scale'):
                if (i,path) in an:
                    r=s.sample(an[(i,path)],t)
                    if isinstance(r,tuple):
                        a,b,u=r; val=slerp(a,b,u) if path=='rotation' else (1-u)*np.array(a)+u*np.array(b)
                    else: val=np.array(r,float)
                    if path=='translation':T=val
                    elif path=='rotation':R=val
                    else:S=val
            M=np.eye(4); Rm=qmat(R)
            if extra and s.names[i] in extra: Rm=Rm@extra[s.names[i]]
            M[:3,:3]=Rm*S; M[:3,3]=T; loc[i]=M
        G={}
        def glob(i):
            if i in G: return G[i]
            G[i]=(glob(s.parent[i])@loc[i]) if i in s.parent else loc[i]; return G[i]
        SM=np.array([glob(j)@s.ibm[k] for k,j in enumerate(s.joints)])
        M=np.einsum('vk,vkij->vij',s.W,SM[s.J])
        Pp=np.einsum('vij,vj->vi',M[:,:3,:3],s.P)+M[:,:3,3]
        Nn=np.einsum('vij,vj->vi',M[:,:3,:3],s.N); Nn/=np.maximum(np.linalg.norm(Nn,axis=1,keepdims=True),1e-9)
        return Pp,Nn
if __name__=='__main__':
    for n in ('Sheep','Pig'):
        m=Model(n); print(n,[ (i,x) for i,x in enumerate(m.names)]); 
        print(' joints',[m.names[j] for j in m.joints])
        for a in m.g['animations']: print('  ',a['name'],m.anim(a['name'])[1])
        P,N=m.pose('Idle',0); print(' bbox',P.min(0),P.max(0)); print(' colors uniq',np.unique((m.C*255).round(),axis=0)[:8],len(m.P))
