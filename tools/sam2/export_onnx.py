"""Export official SAM2.1 tiny for the Android image-only evidence experiment.

Run with the official sam2 checkout installed, torch 2.5.1, onnx 1.17 and
onnxruntime 1.24.2. Outputs FP32 encoder/decoder and a validation manifest.
"""
import argparse
import hashlib
import json
import time
from pathlib import Path

import numpy as np
import torch
from sam2.build_sam import build_sam2


class Encoder(torch.nn.Module):
    def __init__(self, model):
        super().__init__()
        self.model = model

    def forward(self, image):
        out = self.model.forward_image(image)
        _, features, _, _ = self.model._prepare_backbone_features(out)
        features[-1] = features[-1] + self.model.no_mem_embed
        feats = [f.permute(1, 2, 0).reshape(1, -1, h, w)
                 for f, (h, w) in zip(features, [(256, 256), (128, 128), (64, 64)])]
        return feats[2], feats[0], feats[1]


class Decoder(torch.nn.Module):
    def __init__(self, model):
        super().__init__()
        self.prompt_encoder = model.sam_prompt_encoder
        self.mask_decoder = model.sam_mask_decoder

    def forward(self, image_embed, high_res_0, high_res_1, point_coords, point_labels):
        sparse, dense = self.prompt_encoder(points=(point_coords, point_labels), boxes=None, masks=None)
        masks, quality, _, _ = self.mask_decoder(
            image_embeddings=image_embed, image_pe=self.prompt_encoder.get_dense_pe(),
            sparse_prompt_embeddings=sparse, dense_prompt_embeddings=dense,
            multimask_output=True, repeat_image=False, high_res_features=[high_res_0, high_res_1])
        return masks, quality


def digest(path):
    h = hashlib.sha256()
    with open(path, 'rb') as f:
        for block in iter(lambda: f.read(1024*1024), b''):
            h.update(block)
    return h.hexdigest()


def main(args):
    import onnx
    import onnxruntime as ort

    torch.set_num_threads(4)
    torch.manual_seed(3250)
    output = Path(args.output)
    output.mkdir(parents=True, exist_ok=True)
    model = build_sam2('configs/sam2.1/sam2.1_hiera_t.yaml', args.checkpoint,
                       device='cpu', apply_postprocessing=False)
    encoder, decoder = Encoder(model).eval(), Decoder(model).eval()
    image = torch.rand(1, 3, 1024, 1024)
    with torch.inference_mode():
        features = encoder(image)
    print('Encoder shapes', [list(x.shape) for x in features], flush=True)
    encpath, decpath = output/'encoder.onnx', output/'decoder.onnx'
    if not args.validate_only:
      torch.onnx.export(encoder, (image,), str(encpath), opset_version=17,
        input_names=['image'], output_names=['image_embed', 'high_res_0', 'high_res_1'],
        do_constant_folding=True)
    coords = torch.tensor([[[512., 512.]]])
    labels = torch.tensor([[1]], dtype=torch.int64)
    if not args.validate_only:
      torch.onnx.export(decoder, (*features, coords, labels), str(decpath), opset_version=17,
        input_names=['image_embed','high_res_0','high_res_1','point_coords','point_labels'],
        output_names=['low_res_masks','quality'],
        dynamic_axes={'point_coords':{1:'num_points'},'point_labels':{1:'num_points'}},
        do_constant_folding=True)
    # Validate against an independently loaded reference, outside exporter tracing.
    del encoder, decoder, model, features
    model = build_sam2('configs/sam2.1/sam2.1_hiera_t.yaml', args.checkpoint,
                       device='cpu', apply_postprocessing=False)
    encoder, decoder = Encoder(model).eval(), Decoder(model).eval()
    with torch.inference_mode():
        features = encoder(image)
    opts = ort.SessionOptions()
    opts.intra_op_num_threads = 4
    opts.inter_op_num_threads = 1
    enc = ort.InferenceSession(str(encpath), sess_options=opts, providers=['CPUExecutionProvider'])
    dec = ort.InferenceSession(str(decpath), sess_options=opts, providers=['CPUExecutionProvider'])
    with torch.inference_mode():
        actual_features = enc.run(None, {'image': image.numpy()})
        encoder_errors = [float(np.max(np.abs(t.numpy()-a))) for t,a in zip(features,actual_features)]
        checks = []
        for xy, lab in [(coords, labels),
                        (torch.tensor([[[200.,200.],[800.,800.],[512.,512.]]]),torch.tensor([[2,3,1]]))]:
            native = decoder(*features, xy, lab)
            feed = dict(zip(['image_embed','high_res_0','high_res_1'], actual_features))
            feed.update(point_coords=xy.numpy(), point_labels=lab.numpy())
            predictions = dec.run(None, feed)
            mask_agreement = float(np.mean((native[0].numpy()>0) == (predictions[0]>0)))
            max_quality_error = float(np.max(np.abs(native[1].numpy()-predictions[1])))
            if mask_agreement < .999 or max_quality_error > .002:
                raise RuntimeError(f'ONNX parity failed: {mask_agreement=} {max_quality_error=}')
            checks.append({'num_points':int(xy.shape[1]), 'mask_sign_agreement':mask_agreement,
                           'max_quality_abs_error':max_quality_error})
    for path in [encpath,decpath]:
        onnx.checker.check_model(str(path))
    manifest = {'format':'dnpxia-sam2-image-v1', 'model':'sam2.1_hiera_tiny',
        'source_repository':'https://github.com/facebookresearch/sam2',
        'source_commit':'2b90b9f5ceec907a1c18123530e92e794ad901a4',
        'checkpoint_sha256':digest(args.checkpoint), 'opset':17,
        'image_input':[1,3,1024,1024], 'mean':[.485,.456,.406], 'std':[.229,.224,.225],
        'point_coords':'ROI coordinates scaled independently to 1024 in X/Y',
        'point_labels':{'negative':0,'positive':1,'box_top_left':2,'box_bottom_right':3},
        'mask_threshold':0.,'multimask':3,'postprocessing':False,'dtype':'float32',
        'onnxruntime_validation_version':ort.__version__,
        'encoder_max_abs_errors':encoder_errors,'decoder_checks':checks,
        'files':{p.name:{'sha256':digest(p),'bytes':p.stat().st_size} for p in [encpath,decpath]},
        'optical_validation':False}
    (output/'manifest.json').write_text(json.dumps(manifest,indent=2))
    print(json.dumps(manifest,indent=2),flush=True)


if __name__ == '__main__':
    p=argparse.ArgumentParser()
    p.add_argument('--checkpoint',required=True)
    p.add_argument('--output',required=True)
    p.add_argument('--validate-only', action='store_true', help='Validate existing exported graphs')
    main(p.parse_args())
