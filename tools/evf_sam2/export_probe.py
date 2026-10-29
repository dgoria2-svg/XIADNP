"""Diagnostic probe only: fixed eyeglass prompt, official EVF-SAM2 checkpoint.

This is not an Android-ready model package. Export one component and compare
its output against PyTorch before attempting the remaining components.
"""
import argparse
import gc
import copy
import json
import time
from pathlib import Path

import numpy as np
import torch
from transformers import XLMRobertaTokenizer
from model.evf_sam2 import EvfSam2Model


class LanguageImagePrompt(torch.nn.Module):
    def __init__(self, model, ids):
        super().__init__()
        self.beit3 = model.mm_extractor.beit3
        self.projection = model.text_hidden_fcs[0]
        self.register_buffer("ids", ids)

    def forward(self, image_224):
        output = self.beit3(
            visual_tokens=image_224,
            textual_tokens=self.ids,
            text_padding_position=torch.zeros_like(self.ids),
        )
        return self.projection(output["encoder_out"][:, :1, ...])


class ImageEncoder(torch.nn.Module):
    def __init__(self, model):
        super().__init__()
        self.visual = model.visual_model

    def forward(self, image):
        out = self.visual.forward_image(image)
        _, features, _, _ = self.visual._prepare_backbone_features(out)
        if self.visual.directly_add_no_mem_embed:
            features[-1] = features[-1] + self.visual.no_mem_embed
        feats = [f.permute(1, 2, 0).reshape(1, -1, h, w)
                 for f, (h, w) in zip(features, [(256,256),(128,128),(64,64)])]
        return feats[2], feats[0], feats[1]


class TextDecoder(torch.nn.Module):
    def __init__(self, model):
        super().__init__()
        # Keep the small decoder in FP32 on CPU. This avoids mixed FP32 positional/dense
        # prompt intermediates encountered when running the half model on CPU.
        self.prompt = copy.deepcopy(model.visual_model.sam_prompt_encoder).float()
        self.decoder = copy.deepcopy(model.visual_model.sam_mask_decoder).float()

    def forward(self, image_embed, high_res_0, high_res_1, text_embeds):
        image_embed = image_embed.float()
        high_res_0, high_res_1 = high_res_0.float(), high_res_1.float()
        text_embeds = text_embeds.float()
        sparse, dense = self.prompt(points=None, boxes=None, masks=None,
                                    text_embeds=text_embeds)
        masks, scores, _, _ = self.decoder(
            image_embeddings=image_embed, image_pe=self.prompt.get_dense_pe(),
            sparse_prompt_embeddings=sparse.to(text_embeds.dtype),
            dense_prompt_embeddings=dense, multimask_output=True,
            repeat_image=True, high_res_features=[high_res_0, high_res_1])
        return masks, scores


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--checkpoint", required=True)
    parser.add_argument("--output", required=True)
    parser.add_argument("--component", choices=["prompt", "sam"], default="prompt")
    args = parser.parse_args()
    out = Path(args.output)
    out.mkdir(parents=True, exist_ok=True)
    torch.set_num_threads(2)
    torch.manual_seed(3250)
    tok = XLMRobertaTokenizer.from_pretrained(args.checkpoint)
    ids = tok("eyeglass", return_tensors="pt")["input_ids"]
    print("PROMPT_IDS", ids.tolist(), flush=True)
    model = EvfSam2Model.from_pretrained(
        args.checkpoint, torch_dtype=torch.float16, low_cpu_mem_usage=True
    ).eval()
    if args.component == "sam":
        # The FP16 image export produced NaN on ORT CPU despite a finite PyTorch
        # reference. Use FP32 for the image branch in this diagnostic baseline.
        encoder = ImageEncoder(model).float().eval()
        decoder = TextDecoder(model).eval()
        image = torch.rand(1,3,1024,1024,dtype=torch.float32)
        embedding = torch.from_numpy(np.load(out/'prompt_reference.npz')['embedding']).half()
        with torch.inference_mode():
            features = encoder(image)
            masks, scores = decoder(*features, embedding)
        assert all(torch.isfinite(f).all() for f in features)
        assert torch.isfinite(masks).all() and torch.isfinite(scores).all()
        np.savez(out/'sam_reference.npz', image=image.numpy(),
                 image_embed=features[0].numpy(), high_res_0=features[1].numpy(),
                 high_res_1=features[2].numpy(), text_embeds=embedding.numpy(),
                 masks=masks.numpy(), scores=scores.numpy())
        print('SAM_REFERENCE', [list(f.shape) for f in features], flush=True)
        torch.onnx.export(decoder, (*features,embedding), str(out/'decoder.onnx'),
            opset_version=17, input_names=['image_embed','high_res_0','high_res_1','text_embeds'],
            output_names=['low_res_masks','quality'], do_constant_folding=True)
        print('DECODER_EXPORTED', flush=True)
        del decoder, features, masks, scores, model
        gc.collect()
        torch.onnx.export(encoder, (image,), str(out/'encoder.onnx'), opset_version=17,
            input_names=['image'], output_names=['image_embed','high_res_0','high_res_1'],
            do_constant_folding=True)
        print('ENCODER_EXPORTED', flush=True)
        return
    wrapper = LanguageImagePrompt(model, ids).eval()
    del model
    gc.collect()
    image = torch.rand(1, 3, 224, 224, dtype=torch.float16) * 2 - 1
    started = time.perf_counter()
    with torch.inference_mode():
        ref = wrapper(image).float().numpy()
    print("PYTORCH_OK", ref.shape, "seconds", time.perf_counter()-started,
          "finite", bool(np.isfinite(ref).all()), flush=True)
    np.savez(out / "prompt_reference.npz", image=image.numpy(), embedding=ref)
    path = out / "image_text_prompt.onnx"
    torch.onnx.export(
        wrapper, (image,), str(path), opset_version=17,
        input_names=["image_224"], output_names=["text_embeds"],
        do_constant_folding=True,
    )
    print("EXPORTED", path.stat().st_size, flush=True)
    del wrapper
    gc.collect()
    import onnxruntime as ort
    options = ort.SessionOptions()
    options.intra_op_num_threads = 2
    options.inter_op_num_threads = 1
    session = ort.InferenceSession(str(path), options,
                                   providers=["CPUExecutionProvider"])
    actual = session.run(None, {"image_224": image.numpy()})[0].astype(np.float32)
    report = dict(component="EVF_IMAGE_TEXT_PROMPT", prompt="eyeglass",
                  token_ids=ids.tolist(), dtype="float16", opset=17,
                  ort_version=ort.__version__, shape=list(actual.shape),
                  max_abs_error=float(np.abs(actual-ref).max()),
                  mean_abs_error=float(np.abs(actual-ref).mean()),
                  finite=bool(np.isfinite(actual).all()),
                  android_validated=False, full_mask_validated=False)
    (out / "prompt_probe.json").write_text(json.dumps(report, indent=2))
    print(json.dumps(report), flush=True)


if __name__ == "__main__":
    main()
