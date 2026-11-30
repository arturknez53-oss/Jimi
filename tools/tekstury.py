import numpy as np, math
from PIL import Image
N=1024
src=Image.open('/home/claude/ext/th/examples/textures/terrain/grasslight-big.jpg').convert('RGB').resize((N,N),Image.LANCZOS)
g=np.asarray(src,float)
yy,xx=np.mgrid[0:N,0:N]/N
rs=np.random.RandomState(11)
def pnoise(freqs,seed):
    r=np.random.RandomState(seed); out=np.zeros((N,N))
    for f,a in freqs:
        for _ in range(3):
            kx,ky=r.randint(-f,f+1),r.randint(-f,f+1)
            if kx==0 and ky==0: kx=1
            out+=a*np.sin(2*math.pi*(kx*xx+ky*yy)+r.rand()*6.28)
    return out/np.abs(out).max()
lum=g.mean(2)/255; lum=(lum-lum.mean())/lum.std()*0.5   # szczegol o srednim 0
lowA=pnoise([(2,1),(3,0.8),(5,0.5)],1); lowB=pnoise([(4,1),(7,0.6),(11,0.4)],2)
def save(a,name): Image.fromarray(np.clip(a,0,255).astype(np.uint8)).save('/home/claude/jimi/app/src/main/assets/osada/g/'+name+'.jpg',quality=82)
# trawa: oryginal + plamy zoltawe/ciemne
t=np.clip((lowA-0.15)*1.8,0,1)[...,None]            # zoltawe plamy
d=np.clip((-lowB-0.25)*1.6,0,1)[...,None]           # ciemniejsze
gr=g*(1-0.35*t)+np.array([205,190,70])*0.35*t
gr=gr*(1-0.22*d)
gr=gr*np.array([1.0,0.98,0.9])      # lekko cieplej
save(gr,'trawa')
# piasek
sb=np.array([214,192,138]); sand=sb*(1+0.22*lum[...,None]) + 7*lowB[...,None]
sand+=rs.randn(N,N,1)*4; save(sand,'piasek')
# ziemia
db=np.array([150,118,78]); dirt=db*(1+0.30*lum[...,None])+10*lowA[...,None]; dirt+=rs.randn(N,N,1)*4; save(dirt,'ziemia')
# kamienne podloze
kb=np.array([118,118,106]); st=kb*(1+0.35*lum[...,None])+8*lowB[...,None]; save(st,'kamien')
# ciemny las
save(gr*np.array([0.52,0.62,0.5]),'las')
# woda: pierscienie i blyski (okresowe)
w=pnoise([(3,1),(6,0.7),(10,0.5)],3); r2=pnoise([(8,1),(14,0.7),(20,0.5)],4)
base=np.array([46,108,152])
wat=base+np.array([20,28,30])*(w[...,None])
hi=np.clip(r2-0.62,0,1)*2.2
wat=wat+np.array([140,150,140])*hi[...,None]
save(wat,'woda')
print('ok')
