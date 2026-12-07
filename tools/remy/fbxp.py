import struct, zlib, numpy as np, sys
def parse(path):
    d=open(path,'rb').read(); ver=struct.unpack('<I',d[23:27])[0]; big=ver>=7500
    pos=27
    def node(pos):
        if big: end,nprop,plen,nl=struct.unpack('<QQQB',d[pos:pos+25]); h=25
        else: end,nprop,plen,nl=struct.unpack('<IIIB',d[pos:pos+13]); h=13
        if end==0: return None,pos+h
        name=d[pos+h:pos+h+nl].decode('latin1'); p=pos+h+nl; props=[]
        for _ in range(nprop):
            t=chr(d[p]); p+=1
            if t in 'YFDCIL':
                f={'Y':'<h','F':'<f','D':'<d','C':'<?','I':'<i','L':'<q'}[t]; props.append(struct.unpack(f,d[p:p+struct.calcsize(f)])[0]); p+=struct.calcsize(f)
            elif t in 'fdilb':
                n,enc,cl=struct.unpack('<III',d[p:p+12]); p+=12; raw=d[p:p+cl]; p+=cl
                if enc: raw=zlib.decompress(raw)
                props.append(np.frombuffer(raw,{'f':'<f4','d':'<f8','i':'<i4','l':'<i8','b':'u1'}[t]))
            elif t in 'SR':
                n=struct.unpack('<I',d[p:p+4])[0]; p+=4; props.append(d[p:p+n]); p+=n
        ch=[]
        while p<end:
            c,p=node(p)
            if c is None: break
            ch.append(c)
        return (name,props,ch),end
    out=[]
    while True:
        n,pos=node(pos)
        if n is None or pos>=len(d)-200: 
            if n: out.append(n)
            break
        out.append(n)
    return ver,out
def walk(nodes,depth=0,maxd=3,pre=''):
    for name,props,ch in nodes:
        s=[ (p.decode('latin1')[:40] if isinstance(p,bytes) else (('arr%d'%len(p)) if isinstance(p,np.ndarray) else p)) for p in props[:3]]
        print('  '*depth+name,s)
        if depth<maxd: walk(ch,depth+1,maxd)
if __name__=='__main__':
    v,n=parse(sys.argv[1]); print(v); 
    for name,props,ch in n:
        if name=='Objects':
            from collections import Counter
            print(Counter((c[0],(c[1][2].decode() if len(c[1])>2 and isinstance(c[1][2],bytes) else '')) for c in ch))
            for c in ch:
                if c[0] in('Geometry','Model','Material','Texture','Deformer','AnimationStack'): print(c[0],[p.decode('latin1') if isinstance(p,bytes) else p for p in c[1] if not isinstance(p,np.ndarray)], [(x[0], len(x[1][0]) if x[1] and isinstance(x[1][0],np.ndarray) else '') for x in c[2] if x[0] in('Vertices','PolygonVertexIndex')])
