import numpy as np, random, glob, cv2, sys, subprocess
from PIL import Image, ImageDraw, ImageFont
from multiprocessing import Pool
H=24; WMAX=192
ALPH="0123456789.:/#"   # index+1; 0=blank
def fonts():
    out=[]
    for l in subprocess.check_output(["fc-list",":lang=en","file","family"],text=True).splitlines():
        f=l.split(":")[0]
        low=f.lower()
        if any(k in low for k in ("symbol","emoji","outline","math","dingbat","mono-boldob","chorus","heavy","black","serif","caladea","termes","pagella","bonum","schola","freeserif","icon","keys")): 
            if not ("dejavuserif.ttf" in low or "liberationserif-regular" in low): continue
        try:
            ft=ImageFont.truetype(f,40)
            ws=[ft.getmask(c).getbbox() for c in "0123456789"]
            if any(w is None for w in ws): continue
        except Exception: continue
        w=1
        if any(k in low for k in("osifont","routed","national-park/nationalpark-regular","nationalpark-thin","nationalpark-light")): w=6
        if "liberationsans-regular" in low or "arial" in low or "liberationsansnarrow-regular" in low: w=8
        out+= [f]*w
    return out
F=None
def num(r):
    k=r.random()
    if k<.25: return f"{r.randint(0,29)}{r.choice('..,')}{r.randint(0,99):02d}"
    if k<.35: return f"{r.randint(0,29)}{r.choice('..,')}{r.randint(0,999):03d}"
    if k<.55: return str(r.randint(100,19999))
    if k<.70: return str(r.randint(10,999))
    if k<.80: return f"{r.randint(1,99)}{r.choice('.,')}{r.randint(0,9)}"
    if k<.93:
        n=r.choice([1,2,5,10,20,25,50,75,100,125,200,250,500,1000])
        return f"1{r.choice([':',':',':',' : ','/'])}{n}"
    return str(r.randint(0,9))*r.randint(1,4)
W="abcdefghijkmnopqrstuvwxyzABCDEFGHJKLMNPQRSTUVWXYZäöüÄÖÜéèłśżЖДФЫИЯшщб"
def word(r): return "".join(r.choice(W) for _ in range(r.randint(1,9)))
def text(r):
    k=r.random()
    if k<.62: return num(r)
    if k<.67: return r.choice(["M ","M","Mst. ","Scale ","Skala ","Massstab "])+num(r)
    if k<.72: return num(r)+r.choice([" m"," mm","m"," cm"," m²","m2"])
    if k<.77: return r.choice("+-±Ø~=")+r.choice([""," "])+num(r)
    if k<.82: return r.choice(["DN ","DN","A","H=","BRH ","NW"])+num(r)
    if k<.95: return word(r)
    return "".join(r.choice(W+"0123456789.:/-+()") for _ in range(r.randint(2,9)))
def lab(t):
    out=[]
    for c in t:
        if c==" ": continue
        c={",":"."}.get(c,c)
        out.append(ALPH.index(c)+1 if c in ALPH[:-1] else 14)
    return out
def one(seed):
    global F
    if F is None: F=fonts()
    r=random.Random(seed); n=np.random.RandomState(seed%2**32)
    while True:
        t=text(r); f=r.choice(F); S=r.randint(36,56)
        ft=ImageFont.truetype(f,S)
        sup=None
        if r.random()<.08 and t[-1].isdigit() and ":" not in t: sup=r.choice("5505"); 
        tr=r.uniform(-.02,.12)*S if r.random()<.5 else 0
        im=Image.new("L",(int(S*.9*len(t)+S*3),S*3),0); d=ImageDraw.Draw(im); x=S
        sw=r.choice([0,0,0,1]) 
        for c in t:
            d.text((x,S*2),c,font=ft,fill=255,anchor="ls",stroke_width=sw); x+=ft.getlength(c)+tr
        if sup:
            f2=ImageFont.truetype(f,int(S*.6)); d.text((x,S*2-S*.32),sup,font=f2,fill=255,anchor="ls"); t+=sup
        a=np.asarray(im,np.float32)/255
        ys,xs=np.where(a>.4)
        if len(ys)==0: continue
        y0,y1,x0,x1=ys.min(),ys.max()+1,xs.min(),xs.max()+1
        # text line height as the segmenter sees it: tallest component
        if y1-y0< S*.3: continue
        break
    h=y1-y0
    # scenery: dimension line below/above, slash
    if r.random()<.5:
        yy=int(y1+h*r.uniform(.12,.6)); th=r.randint(1,4); a[yy:yy+th,:]=1
    if r.random()<.1:
        yy=int(y0-h*r.uniform(.15,.6)); a[max(yy,0):yy+2,:]=1
    if r.random()<.12:
        xx=int(x1+h*r.uniform(.2,.6)) if r.random()<.5 else int(x0-h*r.uniform(.2,.6)); xx=min(max(xx,0),a.shape[1]-3); a[:,xx:xx+2]=1
    m=.17*h
    # real pixel height
    ph=r.choice([r.uniform(8,16),r.uniform(12,30)])
    s=ph/h
    ang=n.uniform(-3,3) if r.random()<.6 else 0; sh=n.uniform(-.08,.08); ar=r.uniform(.85,1.18)
    c=np.array([(x0+x1)/2,(y0+y1)/2])
    R=np.array([[np.cos(np.radians(ang))*ar,np.sin(np.radians(ang))+sh],[-np.sin(np.radians(ang))*ar,np.cos(np.radians(ang))]])*s
    wp=(x1-x0+2*m)*s*ar; hp=h*s+2*m*s
    ow,oh=int(wp+6),int(hp+6); o=np.array([ow/2+r.uniform(-.5,.5),oh/2+r.uniform(-.5,.5)])
    M=np.c_[R,o-R@c]
    b=cv2.warpAffine(cv2.GaussianBlur(a,(0,0),max(.35/s,.3)),M,(ow,oh))
    if r.random()<.6: b=cv2.GaussianBlur(b,(0,0),r.uniform(.3,.075*ph if ph>8 else .5))
    if r.random()<.15:
        k=r.randint(2,3); K=np.eye(k)/k if r.random()<.5 else np.ones((1,k))/k; b=cv2.filter2D(b,-1,K.astype(np.float32))
    ink=r.uniform(.35,1); bg=r.uniform(.5,1); g=bg*(1-ink*b)
    g=g+n.randn(oh,ow)*r.uniform(0,.05)+np.linspace(0,r.uniform(-.12,.12),ow)[None]
    u=(np.clip(g,0,1)*255).astype(np.uint8)
    if r.random()<.5: u=cv2.imdecode(cv2.imencode(".jpg",u,[1,r.randint(45,95)])[1],0)
    # segmenter crop: tight box of rotated text with 17% margins, jittered
    pts=(R@np.array([[x0,x1,x0,x1],[y0,y0,y1,y1]])).T+(o-R@c)
    bx0,by0=pts.min(0); bx1,by1=pts.max(0); bh=by1-by0
    j=lambda:r.uniform(-.06,.06)*bh
    mg=.17*bh
    bx0-=mg+j(); bx1+=mg+j(); by0-=mg+j(); by1+=mg+j()
    k=H/(by1-by0); w=int(round((bx1-bx0)*k))
    if w<8 or w>WMAX: return one(seed+7919)
    A=np.array([[k,0,-bx0*k],[0,k,-by0*k]])
    # area-ish: blur before minify, like the app
    uu=u.astype(np.float32)
    if k<1: uu=cv2.GaussianBlur(uu,(0,0),.45/k)
    v=cv2.warpAffine(uu,A,(w,H),flags=cv2.INTER_LINEAR,borderMode=cv2.BORDER_REPLICATE)
    lo,hi=np.percentile(v,2),np.percentile(v,90)
    v=np.clip((hi-v)/max(hi-lo,12),-.5,1.2)
    L=lab(t)
    if len(L)*2>w//2: return one(seed+7919)
    z=np.zeros((H,WMAX),np.float32); z[:,:w]=v
    return z,w,L
if __name__=="__main__":
    N=int(sys.argv[1]); base=int(sys.argv[2]); out=sys.argv[3]
    with Pool(4) as p: R=p.map(one,range(base,base+N),chunksize=256)
    X=np.stack([(np.clip(q[0],-.5,1.2)+.5)/1.7*255 for q in R]).astype(np.uint8)
    np.savez(out,X=X,w=np.array([q[1] for q in R]),y=np.array([q[2]+[0]*(24-len(q[2])) for q in R if True],dtype=np.int8) if all(len(q[2])<=24 for q in R) else 0,l=np.array([len(q[2]) for q in R]))
