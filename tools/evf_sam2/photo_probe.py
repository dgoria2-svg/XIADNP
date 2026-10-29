"""Validate the complete exported pipeline on the original supplied photograph."""
from pathlib import Path
import gc, hashlib, json, time
import numpy as np
import torch
import torch.nn.functional as F
from PIL import Image, ImageOps
from transformers import XLMRobertaTokenizer
from model.evf_sam2 import EvfSam2Model
from inference import sam_preprocess, beit3_preprocess

p=Path('evf_probe')
torch.set_num_threads(2)
rgb=np.array(ImageOps.exif_transpose(Image.open(p/'input_original.jpg')).convert('RGB'))
Image.fromarray(rgb).save(p/'input_rgb.png')
h,w=rgb.shape[:2]
sam,_=sam_preprocess(rgb,model_type='sam2')
beit=beit3_preprocess(rgb,224)
sam=sam.unsqueeze(0).float();beit=beit.unsqueeze(0).half()
sam.numpy().astype('<f4').tofile(p/'image_1024.f32')
beit.numpy().astype('<f2').tofile(p/'image_224.f16')
tok=XLMRobertaTokenizer.from_pretrained('evf_checkpoint')
ids=tok('eyeglass',return_tensors='pt')['input_ids']
print('REFERENCE_LOAD',flush=True)
model=EvfSam2Model.from_pretrained('evf_checkpoint',torch_dtype=torch.float32,
                                 low_cpu_mem_usage=True).eval()
t=time.perf_counter()
with torch.inference_mode():
    # Official inference, with FP32 CPU arithmetic as the reference.
    reference=model.inference(sam,beit.float(),ids,resize_list=[None],
                              original_size_list=[(h,w)])[0].numpy()>0
print('REFERENCE_OK',time.perf_counter()-t,flush=True)
del model;gc.collect()
import onnxruntime as ort
options=ort.SessionOptions();options.intra_op_num_threads=2
options.inter_op_num_threads=1;options.log_severity_level=3
times={}
def run(name,inputs):
    t=time.perf_counter()
    session=ort.InferenceSession(str(p/name),options,providers=['CPUExecutionProvider'])
    loaded=time.perf_counter();result=session.run(None,inputs)
    times[name]={'load_s':loaded-t,'run_s':time.perf_counter()-loaded}
    assert all(np.isfinite(a).all() for a in result),name
    print('ONNX_OK',name,times[name],flush=True)
    del session;gc.collect()
    return result
features=run('encoder.onnx',{'image':sam.numpy()})
embedding=run('image_text_prompt.onnx',{'image_224':beit.numpy()})[0]
feed=dict(zip(['image_embed','high_res_0','high_res_1'],features))
feed['text_embeds']=embedding
masks,scores=run('decoder.onnx',feed)
winner=int(scores[0].argmax());low=masks[0,winner]
actual=F.interpolate(torch.from_numpy(low)[None,None],(h,w),mode='bilinear',
                     align_corners=False)[0,0].numpy()>0
agreement=float((actual==reference).mean())
intersection=int((actual&reference).sum());union=int((actual|reference).sum())
report={'model':'YxZhang/evf-sam2-multitask','prompt':'eyeglass',
 'reference':'official inference FP32 CPU','portable':'image encoder FP32; BEIT-3 FP16; decoder FP32',
 'shape':[h,w],'selected_alternative':winner+1,'scores':scores.tolist(),
 'pixel_agreement':agreement,'mask_iou':intersection/max(union,1),
 'onnx_times_host_cpu':times,'android_validated':False,'optical_validated':False}
(p/'photo_probe.json').write_text(json.dumps(report,indent=2))
print('PHOTO_COMPARISON',json.dumps(report),flush=True)
assert report['mask_iou']>=.99,'Full photo parity failed; do not package'
(low>0).astype('uint8').tofile(p/'expected_mask256.u8')
Image.fromarray((actual*255).astype('uint8')).save(p/'cpu_mask.png')
overlay=rgb.copy();overlay[actual]=(rgb[actual]*.5+np.array([50,120,220])*.5).astype('uint8')
Image.fromarray(overlay).save(p/'cpu_overlay.png')
def digest(file):
    hasher=hashlib.sha256()
    with file.open('rb') as stream:
        for b in iter(lambda:stream.read(1024*1024),b''):hasher.update(b)
    return hasher.hexdigest()
names=['encoder.onnx','decoder.onnx','image_text_prompt.onnx','image_1024.f32',
       'image_224.f16','input_rgb.png','expected_mask256.u8']
manifest={'format':'evf-sam2-native-probe-v1','prompt':'eyeglass',
 'source_commit':'9935dc52571678b806830821b3ddeacb30e7af07',
 'photo_parity':report,'files':{n:{'bytes':(p/n).stat().st_size,'sha256':digest(p/n)} for n in names}}
(p/'manifest.json').write_text(json.dumps(manifest,indent=2))
print('BUNDLE_VALIDATED_FOR_ANDROID_PROBE',flush=True)
