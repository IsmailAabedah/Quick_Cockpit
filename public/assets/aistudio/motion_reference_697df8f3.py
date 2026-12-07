#!/usr/bin/env python3
"""Frame-schedule for rotating the car so that NO frame hangs on screen.
Run it to see the dwell time (ms) of every frame for the three strategies."""
import math
STEP = 7.5
def spring_dwell(delta_deg, omega=9.0, dt=1/60, snap=0.5):
    """critically damped spring (what many AIs implement) -> asymptotic ending"""
    y, v, t = 0.0, 0.0, 0.0; frames=[0]; times=[0.0]
    while abs(delta_deg - y) > snap and t < 10:
        a = -2*omega*v - omega*omega*(y - delta_deg); v += a*dt; y += v*dt; t += dt
        f = round(y/STEP)
        if f != frames[-1]: frames.append(f); times.append(t*1000)
    times.append(t*1000); return [times[i+1]-times[i] for i in range(len(times)-1)]
def cubic_dwell(delta_deg, T=1.0, dt=1/240):
    t=0; last=0; marks=[0.0]
    while t<=T:
        e=1-(1-t/T)**3; f=round(delta_deg*e/STEP)
        if f!=last: last=f; marks.append(t*1000)
        t+=dt
    marks.append(T*1000); return [marks[i+1]-marks[i] for i in range(len(marks)-1)]
def schedule(n_frames, fast_ms=16.0, slow_ms=70.0, decel_fraction=0.35):
    """RECOMMENDED: explicit per-frame durations. Constant fast cadence, then a short smooth slow-down in which
    the last frame is held at most `slow_ms`. No asymptote, no frame is ever skipped or held longer than slow_ms."""
    out=[]; n_dec=max(2,int(n_frames*decel_fraction))
    for i in range(n_frames):
        r=max(0.0,(i-(n_frames-n_dec))/max(1,n_dec-1))     # 0..1 inside the deceleration zone
        s=r*r*(3-2*r)                                         # smoothstep
        out.append(fast_ms+(slow_ms-fast_ms)*s)
    return out
if __name__=='__main__':
    for deg in (180,90,45):
        n=int(deg/STEP); sp=spring_dwell(deg); cu=cubic_dwell(deg); sc=schedule(n)
        print(f'rotate {deg:3d} deg ({n} frames): longest dwell  spring={max(sp):6.0f} ms (last 3: {[round(x) for x in sp[-3:]]})'
              f'   cubic ease-out={max(cu):6.0f} ms   recommended={max(sc):4.0f} ms (total {sum(sc)/1000:.2f} s)')
