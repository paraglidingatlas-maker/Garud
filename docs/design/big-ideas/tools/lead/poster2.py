import numpy as np, math, sys
from PIL import Image
import poster
def run(tdir,x0t,y0t,nt,lat,lon,wd,name,west_km,east_km,half_ns):
    rows=[]
    for y in range(y0t,y0t+nt):
        row=[]
        for x in range(x0t,x0t+nt):
            a=np.asarray(Image.open(f"{tdir}/12_{x}_{y}.png").convert("RGB")).astype(np.float64)
            row.append(a[:,:,0]*256+a[:,:,1]+a[:,:,2]/256-32768)
        rows.append(np.hstack(row))
    D=np.vstack(rows)
    mpp=40075016.686*math.cos(math.radians(lat))/4096/256
    poster.D=D; poster.MPP=mpp
    poster.tx=((lon+180)/360*4096-x0t)*256
    poster.ty=((1-math.asinh(math.tan(math.radians(lat)))/math.pi)/2*4096-y0t)*256
    cls,_=poster.classify(wd)
    im,w2p,sub=poster.frame(cls,west_km,east_km,half_ns)
    print(name,"shelter %.0f%% plain %.0f%% lit %.0f%%"%tuple(100*(sub==k).mean() for k in (0,1,2)),"height range",int(D.min()),int(D.max()))
    im.save(name)
x0,y0,lat,lon=open("bir_origin.txt").read().split()
run("tiles_bir",int(x0),int(y0),5,float(lat),float(lon),200,"poster_bir_200.png",10,10,12.5)
run("tiles",2450,2037,7,0.6568,35.5112,270,"poster_kerio_270.png",8,12,12.5)
run("tiles",2450,2037,7,0.6568,35.5112,90,"poster_kerio_tight.png",3,7,6.25)
