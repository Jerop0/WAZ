"""Calm notification tones made from pure sine partials: original, no samples, no licence needed."""
import numpy as np, soundfile as sf
R=44100
def bell(f,sec,decay,parts=((1,1),(2.0,.18),(3.01,.05)),attack=.02,gain=1):
    t=np.arange(int(R*sec))/R
    x=sum(a*np.sin(2*np.pi*f*k*t)*np.exp(-decay*k**.7*t) for k,a in parts)
    return gain*x*np.clip(t/attack,0,1)**2
def mix(sec,notes):
    y=np.zeros(int(R*sec))
    for at,x in notes:
        i=int(at*R); n=min(len(x),len(y)-i); y[i:i+n]+=x[:n]
    fade=int(.25*R); y[-fade:]*=np.linspace(1,0,fade)**2
    return y
soft=((1,1),(2,.08))
T={
 'hudoo': mix(1.8,[(0,bell(523.25,1.8,3.2,soft,.03)),(.34,bell(392.0,1.46,3.0,soft,.03,.8))]),            # two low notes going down
 'qatra': mix(1.3,[(0,bell(659.25,1.3,6.5,((1,1),(2.76,.10)),.008)),]),                                      # one drop
 'naseem':mix(2.2,[(0,bell(293.66,2.2,1.9,soft,.18,.9)),(.12,bell(440,2.08,2.1,soft,.2,.5))]),                # a breath: slow start
 'noor':  mix(2.0,[(0,bell(440,2,2.8,soft,.03)),(.22,bell(554.37,1.78,2.8,soft,.03,.75)),(.44,bell(659.25,1.56,2.8,soft,.03,.6))]), # three soft notes up
}
for k,x in T.items(): sf.write(f'{k}.wav',.5*x/np.abs(x).max(),R)
