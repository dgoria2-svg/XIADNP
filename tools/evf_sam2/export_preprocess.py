"""Official EVF-SAM2 preprocessing as a small dynamic RGB-uint8 ONNX graph."""
from pathlib import Path
import json
import numpy as np
import torch
import torch.nn.functional as F
from PIL import Image
import onnxruntime as ort

class Preprocess(torch.nn.Module):
    def forward(self, rgb):
        x=rgb.permute(2,0,1).unsqueeze(0)
        # Explicit byte rounding avoids ONNX Resize uint8 truncation.
        horizontal=F.interpolate(x.float(),(x.shape[-2],1024),mode='bilinear',align_corners=False)
        horizontal=torch.floor(horizontal+.5).clamp(0,255)
        sam=F.interpolate(horizontal,(1024,1024),mode='bilinear',align_corners=False)
        sam=torch.floor(sam+.5).clamp(0,255)
        mean=torch.tensor([123.675,116.28,103.53]).view(1,3,1,1)
        std=torch.tensor([58.395,57.12,57.375]).view(1,3,1,1)
        sam=(sam-mean)/std
        beit=F.interpolate(x.float()/255.,(224,224),mode='bicubic',align_corners=False)
        return sam,((beit-.5)/.5).half()

p=Path('evf_pipeline_change/app/src/main/assets/evf_sam2/preprocess.onnx')
torch.set_num_threads(2)
rgb=np.array(Image.open('evf_probe/input_rgb.png').convert('RGB'))
x=torch.from_numpy(rgb.copy())
model=Preprocess().eval()
torch.onnx.export(model,(x,),str(p),opset_version=17,input_names=['rgb'],
    output_names=['image','image_224'],dynamic_axes={'rgb':{0:'height',1:'width'}},
    do_constant_folding=True)
o=ort.SessionOptions();o.intra_op_num_threads=2
s=ort.InferenceSession(str(p),o,providers=['CPUExecutionProvider'])
a,b=s.run(None,{'rgb':rgb})
ref_a=np.fromfile('evf_probe/image_1024.f32',dtype='<f4').reshape(1,3,1024,1024)
ref_b=np.fromfile('evf_probe/image_224.f16',dtype='<f2').reshape(1,3,224,224)
r={'sam_max_abs':float(np.abs(a-ref_a).max()),'sam_mean_abs':float(np.abs(a-ref_a).mean()),
   'beit_max_abs':float(np.abs(b.astype('float32')-ref_b.astype('float32')).max()),
   'beit_mean_abs':float(np.abs(b.astype('float32')-ref_b.astype('float32')).mean())}
np.savez('evf_probe/fresh_preprocess.npz',image=a,image_224=b)
Path('evf_probe/preprocess_probe.json').write_text(json.dumps(r,indent=2))
print(r,flush=True)
