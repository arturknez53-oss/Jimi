# synteza muzyki do Osady (wlasna, bez licencji): harfa + flet + miekki pad, spokojne progresje akordow (dur), bez losowosci
import numpy as np, subprocess
from scipy.signal import fftconvolve
SR=32000
def mtof(m): return 440*2**((m-69)/12)
def env(n,a,r):
    e=np.ones(n); na=max(1,int(a*SR)); nr=max(1,int(r*SR))
    e[:na]=np.linspace(0,1,na); e[-nr:]=np.minimum(e[-nr:],np.linspace(1,0,nr)); return e
def harfa(f,d):
    n=int(d*SR); t=np.arange(n)/SR; w=np.zeros(n)
    for k,(a,dec) in enumerate(((1,2.2),(0.5,3.5),(0.28,5),(0.14,7),(0.07,9)),1):
        w+=a*np.sin(2*np.pi*f*k*(1+0.0004*k*k)*t)*np.exp(-t*dec)
    w*=np.minimum(1,t/0.004)
    return w*0.42
def flet(f,d):
    n=int(d*SR)+int(0.25*SR); t=np.arange(n)/SR
    vib=1+0.0035*np.sin(2*np.pi*5*t)*np.minimum(1,t/0.5)
    ph=2*np.pi*np.cumsum(f*vib)/SR
    w=np.sin(ph)+0.12*np.sin(2*ph)+0.03*np.sin(3*ph)
    w+=0.012*np.random.RandomState(3).randn(n)
    return w*env(n,0.06,0.22)*0.26
def pad(f,d):
    n=int(d*SR); t=np.arange(n)/SR
    w=sum(np.sin(2*np.pi*f*(1+dt)*t) for dt in (-0.002,0,0.002))/3+0.15*np.sin(2*np.pi*2*f*t)
    return w*env(n,1.0,1.4)*0.12
def bas(f,d):
    n=int(d*SR); t=np.arange(n)/SR
    return np.sin(2*np.pi*f*t)*env(n,0.15,0.9)*0.16
def dodaj(out,x,t):
    i=int(t*SR)
    if i>=len(out): return
    x=x[:len(out)-i]; out[i:i+len(x)]+=x
NN={'C':0,'D':2,'E':4,'F':5,'G':7,'A':9,'B':11}
def nuta(s):  # np. 'E5', 'F#5'
    n=NN[s[0]]; o=int(s[-1]); k=1 if '#' in s else 0
    return 12*(o+1)+n+k
def utwor(bpm,akordy,melodia,dlugosc_rund=4):
    beat=60/bpm; bar=4*beat; nb=len(akordy); rund=dlugosc_rund
    total=(nb*rund*bar)+3.0; N=int(total*SR); L=np.zeros(N); R=np.zeros(N); sr=np.zeros(N)
    for r in range(rund):
        for b in range(nb):
            t0=(r*nb+b)*bar; root,typ=akordy[b]; m=nuta(root+'3')
            tony=[m,m+(4 if typ=='M' else 3),m+7]
            for x in tony: dodaj(sr,pad(mtof(x),bar*1.2),t0)
            dodaj(sr,bas(mtof(m-12),bar),t0)
            wz=[0,1,2,1,2,1,2,1] if r%2==0 else [0,2,1,2,0,2,1,2]   # arpeggio harfy
            ext=tony+[tony[0]+12]
            for k in range(8):
                x=ext[[0,1,2,1,2,3,2,1][k]] if r%2==0 else ext[[0,2,1,2,3,2,1,2][k]]
                dodaj(sr,harfa(mtof(x+12),1.6),t0+k*beat/2)
        if r in (1,2):
            for b in range(nb):
                t=(r*nb+b)*bar
                for (nt,d) in melodia[b]:
                    if nt: dodaj(sr,flet(mtof(nuta(nt)+(12 if r==2 and False else 0)),d*beat),t)
                    t+=d*beat
    # poglos stereo: sucha + dlugi ogon (syntetyczna odpowiedz)
    rs=np.random.RandomState(7); ir_len=int(2.2*SR); tt=np.arange(ir_len)/SR
    outs=[]
    for ch in (0,1):
        ir=rs.randn(ir_len)*np.exp(-tt*2.6); ir[0]=0
        wet=fftconvolve(sr,ir*0.04)[:N]
        dry=sr
        outs.append(dry*0.8+wet*1.0)
    # lekkie rozsuniecie stereo
    d=int(0.012*SR); outs[1]=np.concatenate([np.zeros(d),outs[1]])[:N]
    y=np.stack(outs,1); y/=np.max(np.abs(y))*1.2
    f=int(2.5*SR); y[:f]*=np.linspace(0,1,f)[:,None]; y[-f:]*=np.linspace(1,0,f)[:,None]
    return y
A_AK=[('C','M'),('G','M'),('A','m'),('F','M'),('C','M'),('G','M'),('F','M'),('C','M')]
A_ME=[[('E5',2),('G5',1),('E5',1)],[('D5',2),('B4',1),('D5',1)],[('C5',2),('E5',1),('A4',1)],[('A4',2),('C5',1),('A4',1)],
      [('E5',1.5),('G5',.5),('A5',1),('G5',1)],[('G5',2),('D5',2)],[('A5',1),('G5',1),('E5',1),('C5',1)],[('C5',4)]]
B_AK=[('G','M'),('D','M'),('E','m'),('C','M'),('G','M'),('D','M'),('C','M'),('G','M')]
B_ME=[[('B4',2),('D5',1),('B4',1)],[('A4',2),('D5',2)],[('E5',2),('G5',1),('E5',1)],[('E5',1.5),('D5',.5),('C5',2)],
      [('D5',1),('G5',1),('B5',1),('G5',1)],[('A5',2),('F#5',1),('D5',1)],[('G5',1),('E5',1),('C5',2)],[('D5',4)]]
if __name__=='__main__':
    for i,(bpm,ak,me) in enumerate(((72,A_AK,A_ME),(88,B_AK,B_ME)),1):
        y=utwor(bpm,ak,me)
        np.save(f'/tmp/gen/muz{i}.npy',y)
        pcm=(y*32767).astype('<i2').tobytes()
        p=subprocess.run(['ffmpeg','-y','-loglevel','error','-f','s16le','-ar',str(SR),'-ac','2','-i','-','-c:a','libvorbis','-q:a','4',f'/home/claude/jimi/app/src/main/res/raw/osada_muz{i+2}.ogg'],input=pcm)
        print(i,len(y)/SR,p.returncode)
