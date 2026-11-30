import numpy as np, subprocess
SR=22050; rs=np.random.RandomState(1)
def lp(x,a):
    y=np.zeros_like(x); s=0
    for i,v in enumerate(x): s+=a*(v-s); y[i]=s
    return y
def T(d): return np.arange(int(d*SR))/SR
def thock(f,d,nz,dec):
    t=T(d); return (np.sin(2*np.pi*f*t)*np.exp(-t*dec)+nz*lp(rs.randn(len(t)),0.3)*np.exp(-t*dec*1.6))
def clink():
    t=T(0.3); return (np.sin(2*np.pi*2100*t)+0.6*np.sin(2*np.pi*3300*t)+0.4*np.sin(2*np.pi*4700*t))*np.exp(-t*22)*0.5+0.15*rs.randn(len(t))*np.exp(-t*60)
def rustle():
    t=T(0.35); n=rs.randn(len(t)); n=n-lp(n,0.08); return n*np.hanning(len(t))*(0.6+0.4*np.sin(2*np.pi*14*t))*0.6
def splash():
    t=T(0.45); n=lp(rs.randn(len(t)),0.35); return n*np.exp(-t*6)*1.4
def scrape():
    t=T(0.3); n=lp(rs.randn(len(t)),0.2); return n*np.hanning(len(t))*(0.7+0.3*np.sin(2*np.pi*20*t))
def hammer():
    return thock(520,0.22,0.6,28)+0.5*thock(1300,0.22,0,40)
def whoosh_thud():
    t=T(0.3); n=lp(rs.randn(len(t)),0.15)*np.hanning(len(t))*0.5; th=np.zeros(len(t)); k=int(0.12*SR); th[k:]=np.sin(2*np.pi*90*t[:len(t)-k])*np.exp(-t[:len(t)-k]*18)
    return n+th*1.2
SET={'chop':thock(170,0.2,0.9,20),'mine':clink(),'build':hammer(),'berry':rustle(),'fish':splash(),'farm':scrape(),'hunt':whoosh_thud()}
for k,y in SET.items():
    y=y/np.max(np.abs(y))*0.9; pcm=(y*32767).astype('<i2').tobytes()
    subprocess.run(['ffmpeg','-y','-loglevel','error','-f','s16le','-ar',str(SR),'-ac','1','-i','-','-c:a','libvorbis','-q:a','3',f'/home/claude/jimi/app/src/main/res/raw/osada_s_{k}.ogg'],input=pcm)
print('ok')
