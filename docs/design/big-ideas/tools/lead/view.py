import numpy as np, math, sys
from PIL import Image, ImageDraw
from dem import lon2px, lat2px, MPP, TO
from flight import build
D=np.load("dem.npy"); tx,ty=lon2px(TO[1]),lat2px(TO[0])
def hgt(e,n): return float(D[int(round(ty-n/MPP)),int(round(tx+e/MPP))])
pts,marks,p,glide,climb=build(D,hgt)
LAND=(5600,-400); lz=hgt(*LAND)
p=glide(p,(LAND[0]-300,LAND[1]+200,lz+1250))          # out from the ridge, 8:1
i_near=len(pts)
T=int(1150/2.5)
for s in range(T):                                    # height lost in wide turns near the field
    a=2*math.pi*s/45; pts.append((LAND[0]-350+220*math.cos(a),LAND[1]+250+220*math.sin(a),lz+1250-2.5*s))
p=pts[-1]; p=glide(p,(LAND[0]-250,LAND[1]-200,lz+60)); p=glide(p,(LAND[0],LAND[1],lz))
P=np.array(pts); n=len(P)
print("airtime min",round(n/60,1),"landing ground",lz,"take-off",hgt(0,0))
def render(name,cam_en,yaw_west_deg,pitch,hfov,W=1080,H=1350,clip_m=1000,lw=12):
    cam=np.array([cam_en[0],cam_en[1],hgt(*cam_en)+1.6])
    f=(W/2)/math.tan(math.radians(hfov/2))
    yaw=math.radians(yaw_west_deg); pit=math.radians(pitch)
    fwd=np.array([-math.cos(yaw),math.sin(yaw),0]); right=np.array([math.sin(yaw),math.cos(yaw),0]); up=np.array([0,0,1.])
    f2=fwd*math.cos(pit)+up*math.sin(pit); u2=-fwd*math.sin(pit)+up*math.cos(pit)
    def proj(Q):
        d=Q-cam; zc=d@f2; return W/2+f*(d@right)/zc, H/2-f*(d@u2)/zc, zc
    im=Image.new("RGB",(W,H),(168,196,222)); dr=ImageDraw.Draw(im)
    # terrain silhouettes by distance band, far to near
    bands=[(9000,16000,(150,150,150)),(6500,9000,(125,125,125)),(4500,6500,(100,100,100)),(2500,4500,(75,75,75)),(600,2500,(50,50,50)),(30,600,(30,30,30))]
    cols=np.arange(0,W,2)
    info={}
    for lo,hi,col in bands:
        top=np.full(len(cols),H+50.0)
        for k,u in enumerate(cols):
            # ray direction in the horizontal plane for this column
            dirh=fwd*f+right*(u-W/2); dirh=dirh/np.linalg.norm(dirh)
            r=np.arange(lo,hi,40.0)
            e=cam[0]+dirh[0]*r; nn=cam[1]+dirh[1]*r
            xi=np.clip(np.rint(tx+e/MPP).astype(int),0,D.shape[1]-1); yi=np.clip(np.rint(ty-nn/MPP).astype(int),0,D.shape[0]-1)
            Q=np.stack([e,nn,D[yi,xi]],1); uu,vv,zc=proj(Q)
            top[k]=vv.min()
        poly=[(float(c),float(t)) for c,t in zip(cols,top)]+[(W,H),(0,H)]
        dr.polygon(poly,fill=col); info[(lo,hi)]=(float(top.min()),float(np.median(top)))
    u,v,zc=proj(P)
    dist=np.hypot(P[:,0]-cam[0],P[:,1]-cam[1])
    show=(zc>1)&(dist>clip_m)
    inside=show&(u>=0)&(u<W)&(v>=0)&(v<H)
    for colr,wd in (((35,22,10),lw+6),((255,106,16),lw)):
        for i in range(n-1):
            if show[i] and show[i+1] and abs(u[i])<4*W and abs(v[i])<4*H: dr.line([u[i],v[i],u[i+1],v[i+1]],fill=colr,width=wd)
    def pt(i): return (round(float(u[i])),round(float(v[i])),round(float(dist[i])))
    print(name,"in frame %.0f%% of flight; of the part beyond %d m: %.0f%%"%(100*inside.mean(),clip_m,100*inside[dist>clip_m].mean()))
    print("  take-off px",pt(0)," moment px",pt(marks['moment'])," leave ridge px",pt(marks['leave_ridge']))
    far=np.where(show)[0]; last=far[far>marks['leave_ridge']]
    if len(last): print("  line ends (comes within clip) at px",pt(last[-1]),"alt",round(P[last[-1],2]))
    ins=np.where(inside)[0]; print("  bbox of drawn line: u",int(u[ins].min()),int(u[ins].max()),"v",int(v[ins].min()),int(v[ins].max()))
    # skyline at take-off column and horizon
    hz=H/2+f*math.tan(pit); print("  horizon y (level) about",round(hz),"bands (min top, median top):",{k:(round(a),round(b)) for k,(a,b) in info.items()})
    # climb 1 extent
    c1=np.arange(0,marks['moment_start']); print("  climb 1 top px v",int(v[c1].min()),"moment stack u range",int(u[marks['moment_start']:marks['moment_start']+187].min()),int(u[marks['moment_start']:marks['moment_start']+187].max()),"v",int(v[marks['moment_start']:marks['moment_start']+187].min()),int(v[marks['moment_start']:marks['moment_start']+187].max()))
    im.save(name)
cam=(LAND[0]+150,LAND[1]-120)
print("camera to take-off km",round(math.hypot(cam[0],cam[1])/1000,2))
render("lookup_1x.png",cam,8,8,53)
render("lookup_2x.png",cam,14,9,28)
print("---- from the launch, looking east")
render("launch_1x.png",(-25,-10),180,4,53,clip_m=0)
render("launch_wide.png",(-25,-10),172,6,75,clip_m=0)
