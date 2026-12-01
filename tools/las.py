# Osada: odglosy lasu (petla ~48 s): szum lisci + ptaki. Synteza wlasna, bez licencji.
import numpy as np, subprocess
from scipy.signal import butter, sosfilt
SR=32000; T=48; N=SR*T
rs=np.random.RandomState(21)
def pasmo(x,lo,hi): return sosfilt(butter(2,[lo/(SR/2),hi/(SR/2)],'band',output='sos'),x)
t=np.arange(N)/SR
L=[];R=[]
for ch in (0,1):
    w=rs.randn(N)
    liscie=pasmo(w,700,3800)
    szum=pasmo(rs.randn(N),120,450)
    mod=0.55+0.25*np.sin(2*np.pi*t*(3/T)+ch)+0.15*np.sin(2*np.pi*t*(7/T)+2*ch)+0.08*np.sin(2*np.pi*t*(13/T))
    mod=np.clip(mod,0.1,1)
    x=liscie*mod*0.16+szum*mod*0.12
    (L if ch==0 else R).append(x)
L=L[0]; R=R[0]
def dodaj(sig,i,x,pan):
    n=len(x); idx=(np.arange(n)+i)%N
    for ch,g in ((0,np.sqrt(1-pan)),(1,np.sqrt(pan))):
        (L if ch==0 else R)[idx]+=x*g
def sweep(f0,f1,d,a=0.2):
    n=int(d*SR); tt=np.arange(n)/SR; f=f0+(f1-f0)*tt/d
    ph=2*np.pi*np.cumsum(f)/SR
    return (np.sin(ph)+0.15*np.sin(2*ph))*np.sin(np.pi*tt/d)**1.5*a
def tweet():
    parts=[]
    f=rs.uniform(3200,5200); k=rs.randint(2,5)
    for j in range(k):
        parts.append(sweep(f*rs.uniform(.9,1.1),f*rs.uniform(1.15,1.4),0.07)); parts.append(np.zeros(int(0.06*SR)))
    return np.concatenate(parts)
def trel():
    d=rs.uniform(0.5,0.9); n=int(d*SR); tt=np.arange(n)/SR; f=rs.uniform(3000,4200)
    fm=f+700*np.sin(2*np.pi*rs.uniform(22,34)*tt)
    return np.sin(2*np.pi*np.cumsum(fm)/SR)*np.sin(np.pi*tt/d)*0.14
def zawolanie():
    return np.concatenate([sweep(780,640,0.22,0.16),np.zeros(int(0.1*SR)),sweep(700,560,0.3,0.16)])
def opad():
    return sweep(5200,3000,0.16,0.15)
typy=[tweet,tweet,trel,opad,tweet,trel]
tm=1.0
while tm<T-2:
    kind=typy[rs.randint(len(typy))]; x=kind()
    dodaj(None,int(tm*SR),x*rs.uniform(0.5,1.0),rs.uniform(0.1,0.9))
    if rs.rand()<0.5:  # odpowiedz drugiego ptaka
        dodaj(None,int((tm+rs.uniform(0.4,1.1))*SR),kind()*rs.uniform(0.3,0.7),rs.uniform(0.1,0.9))
    tm+=rs.uniform(1.8,5.5)
for tz in (13.0,36.5): dodaj(None,int(tz*SR),zawolanie(),0.35)
y=np.stack([L,R],1); y/=np.max(np.abs(y))*1.15
pcm=(y*32767).astype('<i2').tobytes()
p=subprocess.run(['ffmpeg','-y','-loglevel','error','-f','s16le','-ar',str(SR),'-ac','2','-i','-','-c:a','libvorbis','-q:a','3','/home/claude/jimi/app/src/main/res/raw/osada_las.ogg'],input=pcm)
print(p.returncode)
