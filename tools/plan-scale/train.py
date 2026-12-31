import torch,torch.nn as nn,torch.nn.functional as F,numpy as np,threading,subprocess,sys,time,os
torch.set_num_threads(4)
class Net(nn.Module):
    def __init__(s):
        super().__init__()
        s.c1=nn.Conv2d(1,12,3,padding=1); s.c2=nn.Conv2d(12,24,3,padding=1); s.c3=nn.Conv2d(24,40,3,padding=1)
        s.c4=nn.Conv2d(40,64,(3,3),padding=(0,1)); s.c5=nn.Conv2d(64,64,(1,5),padding=(0,2)); s.c6=nn.Conv2d(64,15,1)
        s.b=nn.ModuleList([nn.BatchNorm2d(k) for k in(12,24,40,64,64)])
    def forward(s,x):
        x=F.max_pool2d(F.relu(s.b[0](s.c1(x))),2)
        x=F.max_pool2d(F.relu(s.b[1](s.c2(x))),(2,1))
        x=F.max_pool2d(F.relu(s.b[2](s.c3(x))),(2,1))
        x=F.relu(s.b[3](s.c4(x)))
        x=F.relu(s.b[4](s.c5(x)))
        return s.c6(x)[:,:,0].permute(2,0,1)
def load(f):
    d=np.load(f); return [torch.from_numpy(d[k].astype(t)) for k,t in(("X",np.uint8),("w",np.int64),("y",np.int64),("l",np.int64))]
def dec(o,w):
    p=o.argmax(2).T; R=[]
    for q,n in zip(p,w):
        q=q[:n//2].tolist(); R.append([a for i,a in enumerate(q) if a and (i==0 or q[i-1]!=a)])
    return R
def ev(m,D):
    m.eval(); X,w,y,l=D
    with torch.no_grad(): o=torch.cat([m(X[i:i+500,None].float()/255*1.7-.5) for i in range(0,len(X),500)],1)
    R=dec(o,w); T=[a[:n].tolist() for a,n in zip(y,l)]; m.train()
    num=[i for i,t in enumerate(T) if 14 not in t]; oth=[i for i,t in enumerate(T) if 14 in t]
    return np.mean([R[i]==T[i] for i in num]),np.mean([14 in R[i] for i in oth])
if __name__=="__main__":
    m=Net(); 
    if os.path.exists("m.pt"): m.load_state_dict(torch.load("m.pt"))
    files=sys.argv[2:]; EP=int(sys.argv[1]); V=load("val.npz"); tr=[load(f) for f in files]
    D=[torch.cat([t[k] for t in tr]) for k in range(4)]; N=len(D[0]); B=128
    opt=torch.optim.AdamW(m.parameters(),3e-3,weight_decay=1e-3); T=EP*(N//B); sch=torch.optim.lr_scheduler.OneCycleLR(opt,4e-3,T); t0=time.time()
    for e in range(EP):
        order=torch.randperm(N)
        # bucket by width for speed
        idx=[c[torch.argsort(D[1][c])] for c in order.split(B*50)]
        bs=[b for c in idx for b in c.split(B) if len(b)==B]
        for i in torch.randperm(len(bs)).tolist():
            b=bs[i]; w=D[1][b]; W=int(w.max()+1)//2*2
            o=m(D[0][b][:,None,:,:W].float()/255*1.7-.5).log_softmax(2)
            loss=F.ctc_loss(o,D[2][b],w//2,D[3][b],zero_infinity=True)
            opt.zero_grad(); loss.backward(); nn.utils.clip_grad_norm_(m.parameters(),5); opt.step()
            if sch.last_epoch<T-1: sch.step()
        print(e,loss.item(),ev(m,V),int(time.time()-t0),flush=True); torch.save(m.state_dict(),"m.pt")
