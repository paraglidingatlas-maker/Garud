import math, io, json, urllib.request, numpy as np
from PIL import Image, ImageFilter
Z=12; n=2**Z
def xt(lon): return (lon+180)/360*n
def yt(lat): return (1-math.asinh(math.tan(math.radians(lat)))/math.pi)/2*n
def lon_of(x): return x/n*360-180
def lat_of(y): return math.degrees(math.atan(math.sinh(math.pi*(1-2*y/n))))
x0,x1=int(xt(7.56)),int(xt(8.13)); y0,y1=int(yt(46.86)),int(yt(46.54))
W=(x1-x0+1)*256; H=(y1-y0+1)*256
dem=np.zeros((H,W),dtype=np.float32)
import os
opener=urllib.request.build_opener()
for x in range(x0,x1+1):
    for y in range(y0,y1+1):
        u=f"https://s3.amazonaws.com/elevation-tiles-prod/terrarium/{Z}/{x}/{y}.png"
        a=np.asarray(Image.open(io.BytesIO(urllib.request.urlopen(u,timeout=30).read())).convert("RGB"),dtype=np.float32)
        dem[(y-y0)*256:(y-y0+1)*256,(x-x0)*256:(x-x0+1)*256]=a[:,:,0]*256+a[:,:,1]+a[:,:,2]/256-32768
plon,plat,palt=7.842,46.7155,2180.0
px=(xt(plon)-x0)*256; py=(yt(plat)-y0)*256
mpp=40075016.7*math.cos(math.radians(plat))/n/256
print("size",W,H,"m/px",round(mpp,1),"ground at pilot",dem[int(py),int(px)])
GLIDE=8.0; V=38.0; WIND=14.0; WFROM=290.0; MARGIN=100.0
spare=np.full((H,W),-9999,dtype=np.float32)
R=int(24000/mpp)
for ai in range(0,1440):
    th=math.radians(ai/4); dx=math.sin(th); dy=-math.cos(th)
    rel=math.radians(ai/4-((WFROM+180)%360))       # angle between track and where the wind blows to
    cross=WIND*math.sin(rel)
    gs=math.sqrt(max(V*V-cross*cross,1))+WIND*math.cos(rel)
    g=GLIDE*gs/V
    blocked=False
    for r in range(1,R):
        X=px+dx*r; Y=py+dy*r
        if not (0<=X<W and 0<=Y<H): break
        h=palt-r*mpp/g
        gnd=dem[int(Y),int(X)]
        if h<gnd+30: blocked=True
        if blocked: break
        spare[int(Y),int(X)]=max(spare[int(Y),int(X)],h-gnd)
# fill pinholes between rays
sp=Image.fromarray(spare).filter(ImageFilter.MaxFilter(5)); spare=np.asarray(sp)
S=3
sp=Image.fromarray(np.clip(spare,-400,3000).astype(np.float32),mode='F').resize((W*S,H*S),Image.BILINEAR)
sp=np.asarray(sp)
np.save("sp.npy",sp)
json.dump({"coords":[[lon_of(x0),lat_of(y0)],[lon_of(x1+1),lat_of(y0)],[lon_of(x1+1),lat_of(y1+1)],[lon_of(x0),lat_of(y1+1)]],"pilot":[plon,plat]},open("reach.json","w"))
