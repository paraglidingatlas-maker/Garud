import numpy as np, math, re
from PIL import Image, ImageDraw
d="M54,30 C55.6,32.5 56.6,35.5 56.8,39 C60,40.5 63,41 67,40 C73,38.5 79,36 85,32 C83,38 79,43.5 73,47.5 C68,51 62,53.5 58.5,57 L62,67 L58,65 L54,69 L50,65 L46,67 L49.5,57 C46,53.5 40,51 35,47.5 C29,43.5 25,38 23,32 C29,36 35,38.5 41,40 C45,41 48,40.5 51.2,39 C51.4,35.5 52.4,32.5 54,30 Z"
tok=re.findall(r"[MCLZ]|-?\d+\.?\d*",d)
pts=[];segs=[];i=0;cur=None
def bez(p0,p1,p2,p3,n=24):
    t=np.linspace(0,1,n)[:,None]
    return (1-t)**3*p0+3*(1-t)**2*t*p1+3*(1-t)*t**2*p2+t**3*p3
poly=[]
while i<len(tok):
    c=tok[i]
    if c=='M': cur=np.array([float(tok[i+1]),float(tok[i+2])]); poly.append(cur); i+=3
    elif c=='C':
        i+=1
        while i<len(tok) and tok[i] not in 'MCLZ':
            p=[np.array([float(tok[i+2*k]),float(tok[i+2*k+1])]) for k in range(3)]
            poly.extend(list(bez(cur,p[0],p[1],p[2]))[1:]); cur=p[2]; i+=6
    elif c=='L':
        i+=1
        while i<len(tok) and tok[i] not in 'MCLZ':
            cur=np.array([float(tok[i]),float(tok[i+1])]); poly.append(cur); i+=2
    else: i+=1
P=np.array(poly)
E=P[:,0].max()-P[:,0].min(); Hh=P[:,1].max()-P[:,1].min()
print("span E",E,"height",Hh,Hh/E)
# right wing = points with x>=56.8 and between the neck point (56.8,39) and the root (58.5,57) along the outline
i0=np.argmin(np.hypot(P[:,0]-56.8,P[:,1]-39)); i1=np.argmin(np.hypot(P[:,0]-58.5,P[:,1]-57))
wingR=P[i0:i1+1]; pivot=np.array([57.6,48.0])
def posture(deg,scale=1.0):
    a=math.radians(deg)  # positive = sweep back (tips move towards the tail, i.e. +y on screen), right wing rotates clockwise on screen
    R=np.array([[math.cos(a),-math.sin(a)],[math.sin(a),math.cos(a)]])
    w=(wingR-pivot)*scale@R.T+pivot
    Q=P.copy(); Q=np.vstack([P[:i0],w,P[i1+1:]])
    # mirror for the left wing: rebuild from right half
    half=np.vstack([P[:i0],w,P[i1+1:]])
    right=half[half[:,0]>=54-1e-6] if False else None
    # build left by mirroring the right-wing points
    j0=np.argmin(np.hypot(P[:,0]-49.5,P[:,1]-57)); j1=np.argmin(np.hypot(P[:,0]-51.2,P[:,1]-39))
    wl=w[::-1].copy(); wl[:,0]=108-wl[:,0]
    Q=np.vstack([P[:i0],w,P[i1+1:j0],wl,P[j1+1:]])
    return Q
for name,deg,sc in [("icon",0,1),("fwd8",-8,1),("back30",30,1),("back60",60,1),("back85",85,1),("back60x0.75",60,0.75),("back55x0.7",55,0.7),("back30x1",30,1.0)]:
    Q=posture(deg,sc); w=Q[:,0].max()-Q[:,0].min(); h=Q[:,1].max()-Q[:,1].min()
    tip=Q[np.argmax(Q[:,0])]
    print(f"{name:14s} width {w/E:.2f} E  height {h/E:.2f} E  tip y {tip[1]:.1f} (head 30, shoulder 48, tail 69)")
# still sheet
S=6
im=Image.new("RGB",(4*108*S//1+40,108*S//1+60),(0,0,0)); dr=ImageDraw.Draw(im)
for k,(name,deg,sc) in enumerate([("LEVEL (icon)",0,1),("OPEN 30 back",30,1),("DRAWN 60 back x0.75",60,0.75),("85 back",85,1)]):
    Q=posture(deg,sc); ox=k*108*S*0.98
    dr.polygon([(ox+x*S,y*S) for x,y in Q],fill=(255,106,16))
    # reference ticks at the LEVEL wingtips
    for tx in (23,85): dr.rectangle([ox+tx*S-3,26*S,ox+tx*S+3,29*S],fill=(255,255,255))
    dr.text((ox+20*S,90*S),name,fill=(255,255,255))
im.save("eagle_postures.png"); print(im.size)
