"""The plants' sounds: 2 s loops that repeat every 1.9 s (SoundsSC.PERIOD), three variants of each. Needs numpy, soundfile."""
import os, glob, sys
import numpy as np, soundfile as sf
A = os.path.dirname(os.path.abspath(__file__)) + '/../src/main/resources/assets/siliconage/sounds'
def stat(n, x, sr):
    X = np.abs(np.fft.rfft(x))**2; f = np.fft.rfftfreq(len(x), 1/sr); t = X.sum()
    print('%-14s %5d Hz %.2fs rms %.3f peak %.2f | <200 %2d%% 200-1k %2d%% 1-4k %2d%% >4k %2d%%' % (n, sr, len(x)/sr, np.sqrt((x**2).mean()), abs(x).max(),
      *[round(100*X[(f>=a)&(f<b)].sum()/t) for a,b in ((0,200),(200,1000),(1000,4000),(4000,99999))]))
SR = 44100; P = 1.9; N = int(SR*P); T = np.arange(N)/SR
def sn(f): return round(f*P)/P
def tone(f, a=1, ph=0.): return a*np.sin(2*np.pi*sn(f)*T + ph)
def noise(seed, lo, hi, slope=0.):
    r = np.random.RandomState(seed); f = np.fft.rfftfreq(N, 1/SR)
    e = 1/(1+(lo/np.maximum(f,1))**6) / (1+(f/hi)**6) * np.maximum(f,20)**(-slope)
    e[0] = 0
    x = np.fft.irfft(e*np.exp(2j*np.pi*r.rand(len(f))), N); return x/np.sqrt((x**2).mean())
def lfo(k, d, ph=0.): return 1 + d*np.sin(2*np.pi*k*T/P + ph)
def put(x, s, at):
    i = int(at*SR); n = min(len(s), N-i); x[i:i+n] += s[:n]
def env(d, att=.004, p=5.):
    t = np.arange(int(d*SR))/SR; return t, np.minimum(1, t/att)*np.exp(-p*t/d)*np.minimum(1,(d-t)/.01)
def burst(r, d, lo, hi, p=5., att=.003):
    t, e = env(d, att, p); w = r.randn(len(t)); F = np.fft.rfft(w); f = np.fft.rfftfreq(len(t), 1/SR)
    F *= 1/(1+(lo/np.maximum(f,1))**4)/(1+(f/hi)**4); w = np.fft.irfft(F, len(t)); return e*w/np.sqrt((w**2).mean())
def chirp(d, a, b, p=4., att=.01):
    t, e = env(d, att, p); return e*np.sin(2*np.pi*(a*t + (b-a)*t*t/(2*d)))
def ore(v, adv):
    b = 46 if adv else 58
    x = tone(b,.2)+tone(2*b,.22,1)+tone(3*b,.18,2)+tone(5*b,.1,.5)
    x += noise(1, 50, 220)*.16
    g = noise(2, 8, 26); g = np.clip(.45+.4*g, 0, 2)
    x += noise(3, 260, 2000 if adv else 2600)*g*.5
    if adv: x += noise(4, 120, 480)*lfo(3,.35)*.3
    r = np.random.RandomState(100+v+10*adv)
    for k in range(5 if adv else 6): put(x, burst(r, r.uniform(.05,.12), 500, 2600)*r.uniform(.35,.7), r.uniform(.12,1.65))
    for at in ((.35,1.3) if adv else (.3+.5*r.rand(),)): put(x, chirp(.3, 120, 55, 5)*(.6 if adv else .4)+burst(r,.3,120,700,7)*.35, at)
    return x
def elec(v, adv):
    b = 75 if adv else 100
    x = noise(11, 160, 1300, .7)*lfo(1,.12)*.5 + noise(12, 1500, 5000)*.06
    x += tone(b,.28)+tone(2*b,.3,1)+tone(4*b,.1,2)
    x += tone(1180 if not adv else 880,.025)*lfo(4,.5)
    if adv: x += tone(6*b,.09)*lfo(2,.6,1)+tone(b/1.5,.25)
    r = np.random.RandomState(200+v+10*adv)
    for k in range(3 if adv else 2):
        a = r.choice([520,610,700]); up = r.choice([1.35,.75]); at = .15+k*.55+r.uniform(0,.2)
        put(x, chirp(.16, a, a*up, 2.5, .03)*.2, at); put(x, burst(r,.03,1800,6000,5)*.28, at+.18)
    return x
def chem(v):
    x = noise(21, 220, 1100)*np.clip(1+.3*noise(22,2,7),.2,2)*.36
    x += (tone(50,.18)+tone(100,.2,1)+tone(150,.14,2))*lfo(4,.4) + noise(23,2500,7000)*.05
    r = np.random.RandomState(300+v)
    for k in range(11):
        f = r.uniform(260,760); d = r.uniform(.05,.13); put(x, chirp(d, f, f*r.uniform(1.35,1.8), 3, .012)*r.uniform(.35,.8), r.uniform(.12,1.7))
    if v != 1:
        n = int(.55*SR); e = np.sin(np.pi*np.arange(n)/n)**1.5; h = burst(r,.55,2600,7500,0,.01); put(x, h*e*.2, r.uniform(.2,1.2))
    return x
def loop(x):
    y = np.concatenate([x, x[:int(.1*SR)]]); k = int(.1*SR); w = np.linspace(0,1,k); y[:k] *= w; y[-k:] *= w[::-1]; return y
LV = {'ore':.13,'oreadv':.14,'elec':.12,'elecadv':.13,'chem':.15}
def all5():
    for n, f in (('ore',lambda v: ore(v,0)),('oreadv',lambda v: ore(v,1)),('elec',lambda v: elec(v,0)),('elecadv',lambda v: elec(v,1)),('chem',chem)):
        xs = [f(v) for v in range(3)]; g = LV[n]/np.sqrt(np.mean([(x**2).mean() for x in xs]))
        yield n, [loop(np.tanh(x*g*1.1)/1.1) for x in xs]
def done():
    t = np.arange(int(.9*SR))/SR; y = 0*t
    for f, at in ((659.3,0),(987.8,.16)):
        u = np.maximum(t-at,0); y += (t>=at)*np.minimum(1,u/.005)*np.exp(-6*u)*(np.sin(2*np.pi*f*u)+.25*np.sin(4*np.pi*f*u)+.1*np.sin(6*np.pi*f*u))
    return y*.3*np.minimum(1,(.9-t)/.05)
d = done()
sf.write(A + '/machine/done.ogg', d, SR, format='OGG', subtype='VORBIS')
FILES = {'ore': 'factory', 'oreadv': 'factoryadv', 'elec': 'factoryelec', 'elecadv': 'factoryelecadv', 'chem': 'factorychem'}
for n, ys in all5():
    for i, y in enumerate(ys):
        sf.write(A + '/machine/%s%d.ogg' % (FILES[n], i + 1), y, SR, format='OGG', subtype='VORBIS')
    stat(n, ys[0], SR)
