# Osada: muzyka ludowa, modalna (dorycka / eolska): drony, szarpane struny, flet, bebenek ramowy. Wlasna kompozycja, bez licencji.
import numpy as np, subprocess
from scipy.signal import fftconvolve, butter, sosfilt
import muzyka as M
SR=M.SR; mtof=M.mtof; nuta=M.nuta; dodaj=M.dodaj
def pizz(f,d):
    n=int(d*SR); t=np.arange(n)/SR; w=np.zeros(n)
    for k,(a,dec) in enumerate(((1,6),(0.45,9),(0.2,13),(0.08,18)),1):
        w+=a*np.sin(2*np.pi*f*k*t)*np.exp(-t*dec)
    return w*np.minimum(1,t/0.003)*0.38
def flet2(f,d):
    n=int(d*SR)+int(0.3*SR); t=np.arange(n)/SR
    vib=1+0.004*np.sin(2*np.pi*4.8*t)*np.minimum(1,t/0.6)
    ph=2*np.pi*np.cumsum(f*vib)/SR
    w=np.sin(ph)+0.10*np.sin(2*ph)+0.02*np.sin(3*ph)
    rs=np.random.RandomState(int(f)%1000); sos=butter(2,[1800/(SR/2),5500/(SR/2)],'band',output='sos')
    w+=0.06*sosfilt(sos,rs.randn(n))*np.minimum(1,t/0.05)
    return w*M.env(n,0.07,0.28)*0.27
def bar_(t0,beat,k,x,out):  # bebenek ramowy
    pass
def tum(t):
    n=int(0.5*SR); tt=np.arange(n)/SR
    return np.sin(2*np.pi*(95*np.exp(-tt*9)+52)*tt)*np.exp(-tt*9)*0.55
def tap(t):
    n=int(0.12*SR); tt=np.arange(n)/SR; rs=np.random.RandomState(5)
    sos=butter(2,[500/(SR/2),2500/(SR/2)],'band',output='sos')
    return sosfilt(sos,rs.randn(n))*np.exp(-tt*38)*0.22
def utwor(bpm,akordy,melodia,drony,runda=4):
    beat=60/bpm; bar=4*beat; nb=len(akordy); total=nb*runda*bar+3.5; N=int(total*SR)
    sr=np.zeros(N)
    for r in range(runda):
        for b in range(nb):
            t0=(r*nb+b)*bar; root,typ=akordy[b]; m=nuta(root+'3')
            tony=[m,m+(4 if typ=='M' else 3),m+7]
            if r<3:
                for x in drony: dodaj(sr,M.pad(mtof(x),bar*1.25),t0)
            dodaj(sr,M.bas(mtof(m-12),bar*0.9),t0)
            ext=tony+[tony[0]+12]
            sek=[0,2,1,2,3,2,1,2] if r%2==0 else [0,1,2,3,2,1,2,1]
            for k in range(8):
                v=1.0 if k%2==0 else 0.7
                dodaj(sr,pizz(mtof(ext[sek[k]]+12),0.9)*v,t0+k*beat/2)
            if r in (1,2):
                for tk in (0,2): dodaj(sr,tum(0),t0+tk*beat)
                for tk in (1.5,3.5): dodaj(sr,tap(0),t0+tk*beat)
                if r==2:
                    for tk in (1,3): dodaj(sr,tap(0)*0.7,t0+tk*beat)
        if r in (1,2):
            for b in range(nb):
                t=(r*nb+b)*bar
                for (nt,d) in melodia[b]:
                    if nt: dodaj(sr,flet2(mtof(nuta(nt)),d*beat),t)
                    t+=d*beat
    rs=np.random.RandomState(11); il=int(2.0*SR); tt=np.arange(il)/SR; outs=[]
    for ch in (0,1):
        ir=rs.randn(il)*np.exp(-tt*3.0); ir[0]=0
        outs.append(sr*0.82+fftconvolve(sr,ir*0.035)[:N])
    d=int(0.011*SR); outs[1]=np.concatenate([np.zeros(d),outs[1]])[:N]
    y=np.stack(outs,1); y/=np.max(np.abs(y))*1.2
    f=int(2.5*SR); y[:f]*=np.linspace(0,1,f)[:,None]; y[-f:]*=np.linspace(1,0,f)[:,None]
    return y
D_AK=[('D','m'),('C','M'),('D','m'),('A','m'),('D','m'),('G','M'),('C','M'),('D','m')]
D_ME=[[('A4',1.5),('F4',.5),('G4',1),('A4',1)],[('C5',2),('G4',1),('E4',1)],[('D5',1.5),('C5',.5),('A4',1),('F4',1)],[('E4',2),('A4',2)],
      [('A4',1),('C5',1),('D5',1),('E5',1)],[('D5',1.5),('B4',.5),('G4',2)],[('E5',1),('D5',1),('C5',1),('G4',1)],[('D5',4)]]
E_AK=[('A','m'),('G','M'),('F','M'),('G','M'),('A','m'),('F','M'),('G','M'),('A','m')]
E_ME=[[('E5',1.5),('D5',.5),('C5',1),('A4',1)],[('B4',2),('D5',1),('G4',1)],[('A4',1.5),('C5',.5),('F5',2)],[('D5',1),('B4',1),('G4',2)],
      [('C5',1),('E5',1),('A5',1),('G5',1)],[('F5',1.5),('E5',.5),('C5',2)],[('D5',1),('E5',1),('D5',1),('B4',1)],[('A4',4)]]
if __name__=='__main__':
    for i,(bpm,ak,me,dr) in enumerate(((92,D_AK,D_ME,(38,45)),(104,E_AK,E_ME,(33,40))),1):
        y=utwor(bpm,ak,me,dr)
        pcm=(y*32767).astype('<i2').tobytes()
        p=subprocess.run(['ffmpeg','-y','-loglevel','error','-f','s16le','-ar',str(SR),'-ac','2','-i','-','-c:a','libvorbis','-q:a','4',f'/home/claude/jimi/app/src/main/res/raw/osada_muz{i}.ogg'],input=pcm)
        print(i,len(y)/SR,p.returncode)
