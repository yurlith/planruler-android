import torch,struct,sys,numpy as np
from train import Net
m=Net(); m.load_state_dict(torch.load("m.pt")); m.eval()
L=[m.c1,m.c2,m.c3,m.c4,m.c5,m.c6]
with open(sys.argv[1],"wb") as f:
    f.write(struct.pack(">i",6))
    for i,c in enumerate(L):
        w=c.weight.detach().clone(); b=c.bias.detach().clone()
        if i<5:
            n=m.b[i]; k=n.weight/torch.sqrt(n.running_var+n.eps); b=(b-n.running_mean)*k+n.bias; w=w*k[:,None,None,None]
        o,ins,h,q=w.shape; f.write(struct.pack(">4i",o,ins,h,q))
        for j in range(o):
            s=float(w[j].abs().max())/127; f.write(struct.pack(">ff",float(b[j]),s)); f.write(np.round(w[j].detach().numpy()/s).astype(np.int8).tobytes())
