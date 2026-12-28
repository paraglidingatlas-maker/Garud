import numpy as np, math
from PIL import Image
Z=12; X0,X1=2450,2456; Y0,Y1=2037,2043
def load():
    rows=[]
    for y in range(Y0,Y1+1):
        row=[]
        for x in range(X0,X1+1):
            a=np.asarray(Image.open(f"tiles/{Z}_{x}_{y}.png").convert("RGB")).astype(np.float64)
            row.append(a[:,:,0]*256+a[:,:,1]+a[:,:,2]/256-32768)
        rows.append(np.hstack(row))
    return np.vstack(rows)
N=2**Z
def lon2px(lon): return ((lon+180)/360*N - X0)*256
def lat2px(lat): 
    r=math.radians(lat); return ((1-math.asinh(math.tan(r))/math.pi)/2*N - Y0)*256
MPP=40075016.686/N/256  # metres per pixel at equator (lat ~0.66 so cos ~1)
TO=(0.6568,35.5112)
if __name__=="__main__":
    D=load(); print(D.shape, D.min(), D.max(), "m/px", MPP)
    px,py=lon2px(TO[1]),lat2px(TO[0]); print("takeoff px",px,py,"height",D[int(py),int(px)])
    # east-west profile through take-off, every 1 km out to 40 km east and 8 km west
    for km in list(range(-8,0,2))+[0,0.25,0.5,1,1.5,2,3,4,5,6,8,10,12,15,18,20,25,30,35,40]:
        x=int(px+km*1000/MPP)
        if 0<=x<D.shape[1]: print(km, round(D[int(py),x]))
    np.save("dem.npy",D)
