# One invented example flight on the real Kerio terrain. Coordinates: metres east (x) and north (y) of take-off, z = m AMSL.
import math, numpy as np
def build(D, hgt):
    pts=[]  # (x,y,z)
    def glide(p,q,speed=10.0):
        d=math.dist(p[:2],q[:2]); n=max(2,int(d/speed))
        for i in range(n):
            f=i/n; pts.append((p[0]+(q[0]-p[0])*f,p[1]+(q[1]-p[1])*f,p[2]+(q[2]-p[2])*f))
        return q
    def climb(c,z0,z1,rate,drift=(-3.0,0.5),r=60,period=22):
        T=int((z1-z0)/rate)
        for s in range(T):
            a=2*math.pi*s/period
            pts.append((c[0]+drift[0]*s+r*math.cos(a),c[1]+drift[1]*s+r*math.sin(a),z0+rate*s))
        return (c[0]+drift[0]*T,c[1]+drift[1]*T,z1)
    marks={}
    p=(0,0,hgt(0,0)); marks['takeoff']=0
    p=glide(p,(350,300,2330)); p=glide(p,(300,1200,2380)); p=glide(p,(350,200,2420)); p=glide(p,(400,900,2450))
    p=climb(p,2450,3080,2.0)                                   # climb 1 in front of take-off
    p=glide(p,(300,3200,2700))                                 # north along the rim
    marks['moment_start']=len(pts)
    p=climb(p,2700,3150,2.4)                                   # climb 2: the 14:21 moment at 2,960 m
    marks['moment']=marks['moment_start']+int((2960-2700)/2.4)
    p=glide(p,(100,7200,2650)); p=climb(p,2650,3050,1.8)
    p=glide(p,(-200,9500,2750)); p=glide(p,(200,6000,2500)); p=climb(p,2500,2900,1.6)
    p=glide(p,(350,2500,2520)); p=climb(p,2520,3000,2.0)
    marks['leave_ridge']=len(pts)
    return pts,marks,p,glide,climb
