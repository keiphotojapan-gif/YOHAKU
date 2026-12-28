"""Learn 50 palette centroids from TF Flowers without redistributing images.
python tools/learn.py flower_photos.tgz > app/src/main/java/io/github/keiphotojapan/yohaku/Palette.java
"""
import sys,tarfile,io,hashlib
import numpy as np
from PIL import Image
from sklearn.cluster import KMeans
assert hashlib.sha256(open(sys.argv[1],"rb").read()).hexdigest()=="4c54ace7911aaffe13a365c34f650e71dd5bf1be0a58b464e5a7183e3e595d9c"
rows=[]
with tarfile.open(sys.argv[1]) as tf:
    for entry in tf:
        if not entry.name.endswith('.jpg'): continue
        with Image.open(io.BytesIO(tf.extractfile(entry).read())) as im:
            px=np.asarray(im)[::5,::5].reshape(-1,3).astype(float)
        r,g,b=px.T
        lum=px @ [0.2126,0.7152,0.0722]
        rows.append([lum.mean(),lum.std(),np.ptp(px,axis=1).mean(),(r-b).mean(),
                     ((r+b)/2-g).mean(),np.percentile(lum,6),np.percentile(lum,94)])
X=np.array(rows)
assert len(X)==3670
m=X.mean(0)
std=X.std(0)
model=KMeans(n_clusters=50,n_init=15,random_state=135).fit((X-m)/std)
centers=model.cluster_centers_
# Match 10 groups of 5 by chroma, warmth and brightness, then rank by contrast.
from scipy.optimize import linear_sum_assignment
targets=np.repeat(np.array([[0,1,-2,0,0],[1,-1,-1,0,0],[.4,0,.3,2,.3],[0,0,.1,-2,0],[.4,.4,.6,0,1.5],[-.4,0,.3,0,-1.7],[-1.4,1,.4,0,0],[0,0,1.5,1,0],[1,1,.2,-1,0],[-.7,-1,0,0,0]]),5,0)
indices=linear_sum_assignment(((targets[:,None]-centers[None,:,:5])**2).sum(2))[1]
print('package io.github.keiphotojapan.yohaku;\n\n// Derived from 3,670 TF Flowers images. Rebuild with tools/learn.py.\nfinal class Palette {\n    static final int[][] RECIPES={\n        {0,0,0,0,0,0},')
seen=set()
for k,idx in enumerate(indices.reshape(-1,5)):
    for j,i in enumerate(sorted(idx,key=lambda i: centers[i,1])):
        light,contrast,sat,warm,tint,low,high=centers[i]
        v=np.rint([light*15+high*4,contrast*19+high*4,sat*23,warm*25,tint*18,9+low*12])
        v=np.clip(v,[-42,-46,-70,-68,-50,0],[42,55,54,72,52,45]).astype(int)
        if k==0: v[2:5]=[-100,0,0]
        if k==9: v[5]+=17
        seen.add(tuple(v))
        print('        {'+','.join(map(str,v))+'}, // n =',int((model.labels_==i).sum()))
assert len(seen)==50
print('    };\n}')
