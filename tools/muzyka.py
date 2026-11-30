# synteza muzyki do Osady (wlasna, bez licencji): pad + flet + bebenek, skala doryckia
import numpy as np, subprocess, sys
SR=22050
def env(n,a,r):
    e=np.ones(n); na=int(a*SR); nr=int(r*SR)
    if na>0: e[:na]=np.linspace(0,1,na)
    if nr>0: e[-nr:]=np.minimum(e[-nr:],np.linspace(1,0,nr))
    return e
def note(f,d,kind):
    n=int(d*SR); t=np.arange(n)/SR
    if kind=='pad':
        w=sum(np.sin(2*np.pi*f*(1+dt)*t) for dt in (-0.003,0,0.003))/3+0.3*np.sin(2*np.pi*f*2*t)
        return w*env(n,0.9,1.2)*0.22
    if kind=='flet':
        vib=1+0.004*np.sin(2*np.pi*5.2*t)*np.minimum(1,t/0.4)
        w=np.sin(2*np.pi*f*vib*t)+0.18*np.sin(2*np.pi*2*f*vib*t)+0.05*np.sin(2*np.pi*3*f*t)
        w+=0.02*np.random.randn(n)
        return w*env(n,0.05,0.25)*0.30
    if kind=='drum':
        return np.sin(2*np.pi*(70+60*np.exp(-t*25))*t)*np.exp(-t*7)*0.5
    if kind=='bas':
        return np.sin(2*np.pi*f*t)*env(n,0.2,0.6)*0.25
def mtof(m): return 440*2**((m-69)/12)
def utwor(seed,bpm,tonika,dlugosc):
    rs=np.random.RandomState(seed); beat=60/bpm; N=int(dlugosc*SR); out=np.zeros(N)
    D=[0,2,3,5,7,9,10]  # dorycka
    prog=[0,5,3,4] if seed%2 else [0,3,6,4]
    bar=4*beat; nb=int(dlugosc/bar)
    for b in range(nb):
        t0=b*bar; deg=prog[b%4]; root=tonika+D[deg%7]-12
        for iv in (0,2,4):
            m=tonika+D[(deg+iv)%7]+(12 if (deg+iv)>=7 else 0)
            x=note(mtof(m),bar*1.15,'pad'); i=int(t0*SR); out[i:i+len(x)]+=x[:N-i]
        x=note(mtof(root),bar,'bas'); i=int(t0*SR); out[i:i+len(x)]+=x[:N-i]
        # melodia: fraza 4 uderzenia z losowymi dlugosciami
        t=t0; pos=rs.randint(0,5)
        while t<t0+bar-0.01:
            d=rs.choice([1,1,2,0.5,0.5,1.5])*beat; d=min(d,t0+bar-t)
            if rs.rand()<0.2: t+=d; continue
            pos=int(np.clip(pos+rs.choice([-2,-1,-1,0,1,1,2]),0,9)); m=tonika+12+D[pos%7]+(12 if pos>=7 else 0)
            x=note(mtof(m),d*1.1+0.2,'flet'); i=int(t*SR); out[i:i+len(x)]+=x[:max(0,N-i)]
            t+=d
        for k in (0,2) if seed%2 else (0,1,2,3):
            x=note(0,0.4,'drum'); i=int((t0+k*beat)*SR); out[i:i+len(x)]+=x[:max(0,N-i)]*0.8
    # pogłos prosty
    for dl,g in ((0.23,0.28),(0.41,0.2),(0.67,0.12)):
        k=int(dl*SR); out[k:]+=out[:-k]*g
    out/=np.max(np.abs(out))*1.15
    f=int(2*SR); out[:f]*=np.linspace(0,1,f); out[-f:]*=np.linspace(1,0,f)
    return out
if __name__=='__main__':
    for i,(seed,bpm,ton) in enumerate(((1,72,62),(2,84,57)),1):
        y=utwor(seed,bpm,ton,96)
        np.save(f'/tmp/gen/muz{i}.npy',y)
        pcm=(y*32767).astype('<i2').tobytes()
        p=subprocess.run(['ffmpeg','-y','-loglevel','error','-f','s16le','-ar',str(SR),'-ac','1','-i','-','-c:a','libvorbis','-q:a','3',f'/home/claude/jimi/app/src/main/res/raw/osada_muz{i}.ogg'],input=pcm)
        print(i,p.returncode)
