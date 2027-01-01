import numpy as np
from PIL import Image, ImageFilter
sp=np.load("sp.npy"); reach=sp>=100
m=np.asarray(Image.fromarray((reach*255).astype(np.uint8)).filter(ImageFilter.GaussianBlur(1.5))).astype(np.float32)/255
edge=np.clip(1-np.abs(m-0.5)*2.6,0,1)**1.5
def make(name, veil, edgecol, glow=(235,150,60), glowa=95, bands=None, edgea=235):
    out=np.zeros(sp.shape+(4,),dtype=np.uint8)
    out[~reach]=veil
    if bands:
        for lo,hi,col in bands:
            k=reach&(sp>=lo)&(sp<hi); out[k]=col
        for lo,_,_ in bands[1:]:
            line=np.abs(sp-lo)<6; out[line&reach]=(255,255,255,120)
    else:
        t=np.clip((380-sp)/280,0,1)*reach
        for c in range(3): out[:,:,c]=np.where(reach,glow[c],out[:,:,c])
        out[:,:,3]=np.where(reach,(t*glowa).astype(np.uint8),out[:,:,3])
    for c in range(3): out[:,:,c]=(out[:,:,c]*(1-edge)+edgecol[c]*edge).astype(np.uint8)
    out[:,:,3]=np.maximum(out[:,:,3],(edge*edgea).astype(np.uint8))
    Image.fromarray(out,"RGBA").save(name+".png")
make("o_night",(6,8,11,170),(207,233,138))
make("o_paper",(246,245,241,185),(32,36,42),glow=(230,140,40),glowa=80)
make("o_bands",(16,19,23,175),(240,244,230),bands=[(100,350,(238,140,50,120)),(350,650,(240,205,80,95)),(650,1000,(150,205,120,70))])
