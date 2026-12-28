import numpy as np, math, sys
from PIL import Image, ImageDraw
from dem import lon2px, lat2px, MPP, TO
D=np.load("dem.npy")
def box(a,r):
    if r<1: return a
    k=2*r+1
    p=np.pad(a,r,mode='edge').astype(np.float64)
    c=np.cumsum(p,0); c=np.vstack([np.zeros((1,c.shape[1])),c]); p=(c[k:]-c[:-k])/k
    c=np.cumsum(p,1); c=np.hstack([np.zeros((c.shape[0],1)),c]); p=(c[:,k:]-c[:,:-k])/k
    return p
tx,ty=lon2px(TO[1]),lat2px(TO[0])
def classify(wind_from_deg, smooth_cells=4, slope_min=8, facing=70, reach_m=3000, rise=0.1):
    S=box(box(D,1),1)
    gy,gx=np.gradient(S,MPP)           # gy: +down image (south), gx: +east
    slope=np.degrees(np.arctan(np.hypot(gx,gy)))
    # downslope direction (aspect, compass deg): vector (-gx, +gy_north) ; north = -image y so d/dnorth = -gy
    dn=-gy
    aspect=(np.degrees(np.arctan2(-gx,-dn))+360)%360     # direction the slope faces
    diff=np.abs((aspect-wind_from_deg+180)%360-180)
    facing_ok=(slope>slope_min)&(diff<facing)
    # shelter: look upwind
    ux=math.sin(math.radians(wind_from_deg)); un=math.cos(math.radians(wind_from_deg))
    sh=np.zeros(D.shape,bool)
    n=int(reach_m/MPP)
    H,W=D.shape
    yy,xx=np.mgrid[0:H,0:W]
    for i in range(1,n+1):
        sx=np.clip(np.rint(xx+ux*i).astype(int),0,W-1); sy=np.clip(np.rint(yy-un*i).astype(int),0,H-1)
        sh|= S[sy,sx] > S+ i*MPP*rise
    lit=facing_ok&~sh
    # smooth the classes so no patch is narrower than about frame/60
    L=box(lit.astype(float),smooth_cells)>0.5; Sh=box(sh.astype(float),smooth_cells)>0.5
    cls=np.ones(D.shape,np.uint8)      # 1 plain
    cls[Sh]=0; cls[L&~Sh]=2
    return cls,slope
def frame(cls, west_km=8, east_km=12, half_ns_km=12.5, out_w=1080):
    x0=int(tx-west_km*1000/MPP); x1=int(tx+east_km*1000/MPP); y0=int(ty-half_ns_km*1000/MPP); y1=int(ty+half_ns_km*1000/MPP)
    sub=cls[y0:y1,x0:x1]
    tones=np.array([0,89,236],np.uint8)
    im=Image.fromarray(tones[sub]).resize((out_w,int(out_w*(y1-y0)/(x1-x0))),Image.NEAREST).convert("RGB")
    sc=out_w/(x1-x0)
    def w2p(e,n): return ((tx+e/MPP-x0)*sc,(ty-n/MPP-y0)*sc)
    return im,w2p,sub
if __name__=="__main__":
    wd=float(sys.argv[1]) if len(sys.argv)>1 else 90
    cls,slope=classify(wd)
    im,w2p,sub=frame(cls)
    print("frame share: shelter %.0f%% plain %.0f%% lit %.0f%%"%tuple(100*(sub==k).mean() for k in (0,1,2)))
    from flight import build
    def hgt(e,n): return float(D[int(ty-n/MPP),int(tx+e/MPP)])
    pts,marks,p,glide,climb=build(D,hgt)
    p=glide(p,(6000,-500,2100)); 
    pts2=pts
    d=ImageDraw.Draw(im)
    xy=[w2p(a,b) for a,b,c in pts2]
    d.line(xy,fill=(40,25,10),width=16,joint="curve"); d.line(xy,fill=(255,106,16),width=10,joint="curve")
    im.save(f"poster_{int(wd)}.png"); print(im.size)
