import numpy as np,cv2,random,json,sys
from PIL import Image,ImageDraw,ImageFont
from multiprocessing import Pool
FN={"osi":"/usr/share/fonts/truetype/osifont/osifont.ttf","lib":"/usr/share/fonts/truetype/liberation/LiberationSans-Regular.ttf","nar":"/usr/share/fonts/truetype/routed-gothic/routed-gothic-narrow.ttf","rou":"/usr/share/fonts/truetype/routed-gothic/routed-gothic.ttf","dej":"/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf","ita":"/usr/share/fonts/truetype/osifont/osifont-italic.ttf"}
SH={"A4":(297,210),"A3":(420,297),"A2":(594,420),"A1":(841,594)}
def make(seed,mode=None):
    r=random.Random(seed); n=np.random.RandomState(seed)
    size=r.choice(["A4","A3","A3","A2"]); W,H=SH[size]
    ratio=r.choice([50,50,100,100,20,25,200]) ; px=12.0 if size in("A4","A3") else 9.0  # px per mm
    shrink=r.choice([1,1,.707,.5]) # nominal plan was larger, printed smaller
    real=ratio/shrink   # real mm per paper mm
    im=Image.new("L",(int(W*px),int(H*px)),r.randint(235,255)); d=ImageDraw.Draw(im)
    f=r.choice(list(FN)); th=r.uniform(2.0,3.2); font=ImageFont.truetype(FN[f],int(th*px/.72)); big=ImageFont.truetype(FN[f],int(4*px))
    ink=r.randint(0,70); lw=max(1,int(px*r.uniform(.13,.25))); unit=r.choice(["m","m","mm","cm"]); mark=r.choice(["slash","slash","arrow","dot"]); comma=r.random()<.4
    P=lambda x,y:(x*px,y*px)
    def line(a,b,w=lw): d.line([P(*a),P(*b)],fill=ink,width=w)
    def fmt(mm):
        if unit=="mm": return str(int(round(mm)))
        if unit=="cm": return str(int(round(mm/10)))
        if mm<995 and r.random()<.8: return str(int(round(mm/10)))
        s=f"{mm/1000:.2f}"; return s.replace(".",",") if comma else s
    def text(x,y,s,rot=False,ft=None):
        ft=ft or font; b=d.textbbox((0,0),s,font=ft); w,h=b[2]-b[0]+8,b[3]-b[1]+8
        t=Image.new("L",(w,h),0); ImageDraw.Draw(t).text((4-b[0],4-b[1]),s,font=ft,fill=255)
        if rot: t=t.rotate(90,expand=True)
        X,Y=P(x,y); im.paste(ink,(int(X-t.width/2),int(Y-t.height/2)),t)
    count=[0]; pos=[]
    def dim(a,b,at,vert=False,ext=None):
        # a,b paper mm along the axis
        L=(b-a)*real
        p=(lambda t,q:(q,t)) if vert else (lambda t,q:(t,q))
        line(p(a,at),p(b,at))
        for t in (a,b):
            line(p(t,at-1.8),p(t,at+1.8 if ext is None else ext))
            X,Y=p(t,at)
            if mark=="slash": line((X-1.1,Y+1.1),(X+1.1,Y-1.1),lw+1)
            elif mark=="dot": d.ellipse([*P(X-.6,Y-.6),*P(X+.6,Y+.6)],fill=ink)
            else:
                s=1 if t==a else -1
                d.polygon([P(X,Y),P(*(np.array(p(t+2.5*s,at-.42)))),P(*(np.array(p(t+2.5*s,at+.42))))],fill=ink)
        s=fmt(L); o=th*.5+r.uniform(.7,1.2)
        if d.textlength(s,font=font)/px<(b-a)*.97:
            text(*(p((a+b)/2,at-o)),s,vert); count[0]+=1; pos.append([p(a,at),p(b,at)])
    # module so that real lengths are round to 10mm
    q=10/real
    x0,y0=W*.2,H*.22; bw,bh=W*r.uniform(.5,.62),H*r.uniform(.48,.58)
    def cuts(o,l,k):
        c=sorted(set([0]+[round(r.uniform(.08,.92)*l/q)*q for _ in range(k)]+[round(l/q)*q])); 
        out=[c[0]]
        for v in c[1:]:
            if v-out[-1]>5: out.append(v)
        return [o+v for v in out]
    xs,ys=cuts(x0,bw,r.randint(2,6)),cuts(y0,bh,r.randint(1,4))
    ww=max(lw*2,int(px*r.uniform(.5,300/real if 300/real>.5 else .6)))
    for x in xs: line((x,ys[0]),(x,ys[-1]),ww)
    for y in ys: line((xs[0],y),(xs[-1],y),ww)
    t=W*.05 if False else 9
    for a,b in zip(xs,xs[1:]): dim(a,b,ys[0]-t)
    dim(xs[0],xs[-1],ys[0]-2*t)
    for a,b in zip(ys,ys[1:]): dim(a,b,xs[0]-t,True)
    dim(ys[0],ys[-1],xs[0]-2*t,True)
    for _ in range(r.randint(0,5)):
        i=r.randrange(len(xs)-1); y=r.uniform(ys[0]+8,ys[-1]-8); dim(xs[i],xs[i+1],y)
    for i in range(len(xs)-1):
        for j in range(len(ys)-1):
            if xs[i+1]-xs[i]>22 and ys[j+1]-ys[j]>16:
                cx,cy=(xs[i]+xs[i+1])/2,(ys[j]+ys[j+1])/2
                text(cx,cy-3,r.choice(["Wohnen","Küche","Bad","Zimmer 1","Büro","Kuchnia","WC"])); text(cx,cy+2,f"{(xs[i+1]-xs[i])*(ys[j+1]-ys[j])*real*real/1e6:.2f} m²")
                if r.random()<.5: text(cx,cy+7,f"+{r.randint(0,9)}.{r.randint(10,99)}")
    for k in range(r.randint(3,12)): # pipes and stairs
        y=ys[0]+k*.9+3; line((xs[0]+3,y),(xs[0]+10,y))
    line((5,5),(W-5,5)); line((W-5,5),(W-5,H-5)); line((W-5,H-5),(5,H-5)); line((5,H-5),(5,5))
    bx=W-95 if W>250 else W-85
    for k in range(4): line((bx,H-5-8*k),(W-5,H-5-8*k))
    line((bx,H-29),(bx,H-5)); 
    if r.random()<.8: text(bx+20,H-9,r.choice(["M ","","Mst. "])+f"1:{ratio}"); 
    text(bx+55,H-9,f"{r.randint(1,28):02d}.{r.randint(1,12):02d}.2026"); text(bx+40,H-17,"Grundriss EG",ft=big); text(bx+25,H-25,f"Plan Nr. {r.randint(100,9999)}")
    A=np.asarray(im)
    # camera
    close=(mode or r.choice(["sheet","sheet","close","lowcontrast"]))
    PW,PH=(4000,3000); fpx=r.uniform(2900,3300); tilt=np.radians(r.uniform(0,28)); az=r.uniform(0,2*np.pi); roll=np.radians(r.uniform(-6,6)+(90 if r.random()<.12 else 0))
    ax=np.array([np.cos(az),np.sin(az),0])*tilt; R=cv2.Rodrigues(ax)[0]@cv2.Rodrigues(np.array([0,0,roll]))[0]
    zoom=r.uniform(1.12,1.35) if close!="close" else r.uniform(.45,.7)
    wv,hv=(W,H) if abs(np.degrees(roll))<45 else (H,W)
    Z=max(wv/PW,hv/PH)*fpx*zoom/ (np.cos(tilt)**.5)
    cx,cy=(W/2,H/2) if close!="close" else (x0+bw*r.uniform(.25,.4),y0+bh*r.uniform(.2,.35))
    K=np.array([[fpx,0,PW/2],[0,fpx,PH/2],[0,0,1]])
    T=np.array([0,0,Z]); M=K@np.c_[R[:,0],R[:,1],T-R[:,0]*cx-R[:,1]*cy]   # paper mm -> photo px
    Hm=M@np.diag([1/px,1/px,1])
    base={"sheet":r.randint(40,120),"close":r.randint(60,200),"lowcontrast":r.randint(205,235)}[close]
    noise=cv2.resize(n.rand(60,80).astype(np.float32),(PW,PH),interpolation=cv2.INTER_CUBIC)*18
    bg=(base+noise)
    img=cv2.warpPerspective(cv2.GaussianBlur(A,(0,0),px*Z/fpx*.45 if px*Z/fpx>1 else .3),Hm,(PW,PH),flags=cv2.INTER_LINEAR).astype(np.float32); m=cv2.warpPerspective(np.full_like(A,255),Hm,(PW,PH)).astype(np.float32)/255
    g=img*m+bg*(1-m)
    yy,xx=np.mgrid[0:PH,0:PW].astype(np.float32); s=1-r.uniform(0,.45)*((xx/PW)*np.cos(az)+(yy/PH)*np.sin(az)+.5)*.6
    if r.random()<.3: s=s*np.where(cv2.GaussianBlur(((xx*np.sin(az)+yy*np.cos(az))>r.uniform(500,2500)).astype(np.float32),(0,0),25)>0,1,1)*(1-.3*cv2.GaussianBlur(((xx+yy)>r.uniform(2500,5000)).astype(np.float32),(0,0),30))
    g=g*s; k1=r.uniform(-.012,.012)
    if True: # lens distortion
        u=(xx-PW/2)/2500;v=(yy-PH/2)/2500;q2=u*u+v*v; g=cv2.remap(g,(xx-PW/2)*(1+k1*q2)+PW/2,(yy-PH/2)*(1+k1*q2)+PH/2,cv2.INTER_LINEAR,borderMode=cv2.BORDER_REPLICATE)
    g=cv2.GaussianBlur(g,(0,0),r.uniform(.5,1.4))+n.randn(PH,PW)*r.uniform(1,6)
    u8=np.clip(g,0,255).astype(np.uint8)
    vis=0
    for q in pos:
        o=[M@np.array([*z,1]) for z in q]; vis+=all(20<c[0]/c[2]<PW-20 and 20<c[1]/c[2]<PH-20 for c in o)
    name=f"p{seed}"; cv2.imwrite(f"{name}.jpg",u8,[1,r.randint(75,95)])
    json.dump(dict(H=M.tolist(),real=real,size=size,unit=unit,mark=mark,font=f,mode=close,dims=vis,ratio=ratio,shrink=shrink,textpx=th*fpx/Z,tilt=float(np.degrees(tilt)),W=W,Hh=H),open(f"{name}.json","w"))
if __name__=="__main__":
    a,b=int(sys.argv[1]),int(sys.argv[2])
    with Pool(3) as p: p.map(make,range(a,b),chunksize=1)
