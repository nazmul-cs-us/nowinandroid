"""Build a local passage index. No user data or source passages leave the machine."""

import json
from pathlib import Path

import torch
import torch.nn.functional as F
from train import digest, rows
from transformers import AutoModel, AutoTokenizer

ROOT = Path("build/recommendation-v4")
INDEX = ROOT / "semantic"
MODEL = ROOT / "minilm"
REV = "1110a243fdf4706b3f48f1d95db1a4f5529b4d41"


def corpus():
    hashes = {}
    data = list(
        rows(
            ROOT / "sources",
            json.loads(Path("app/src/main/assets/manifest.json").read_text()),
            hashes,
        )
    )
    return data, hashes


class Encoder:
    def __init__(self):
        self.device = "mps" if torch.backends.mps.is_available() else "cpu"
        self.tokenizer = AutoTokenizer.from_pretrained(MODEL, local_files_only=True)
        self.model = (
            AutoModel.from_pretrained(
                MODEL, local_files_only=True, use_safetensors=True
            )
            .eval()
            .to(self.device)
        )
        if self.device == "mps":
            self.model.half()

    @torch.inference_mode()
    def encode(self, texts):
        encoded = self.tokenizer(
            texts,
            padding=False,
            truncation=True,
            max_length=192,
            stride=32,
            return_overflowing_tokens=True,
            return_attention_mask=False,
            return_token_type_ids=False,
        )
        chunks = encoded["input_ids"]
        owners = torch.tensor(encoded["overflow_to_sample_mapping"])
        out = torch.empty(len(chunks), self.model.config.hidden_size)
        order = sorted(range(len(chunks)), key=lambda i: len(chunks[i]))
        for start in range(0, len(chunks), 128):
            ids = order[start : start + 128]
            width = ((len(chunks[ids[-1]]) + 31) // 32) * 32
            tokens = torch.tensor(
                [
                    chunks[i] + [self.tokenizer.pad_token_id] * (width - len(chunks[i]))
                    for i in ids
                ],
                device=self.device,
            )
            mask = tokens.ne(self.tokenizer.pad_token_id).long()
            states = self.model(
                input_ids=tokens, attention_mask=mask
            ).last_hidden_state.float()
            out[ids] = F.normalize((states * mask.unsqueeze(-1)).sum(1)).cpu()
            if start % 6400 == 0:
                print(self.device, start, len(chunks), flush=True)
        if not torch.isfinite(out).all():
            raise ValueError("Nonfinite embedding")
        return out, owners


def main():
    INDEX.mkdir(exist_ok=True)
    records, hashes = corpus()
    vectors, owners = Encoder().encode([t for _, _, t in records])
    path = INDEX / "passages.pt"
    torch.save({"vectors": vectors.half(), "owners": owners}, path)
    (INDEX / "index.json").write_text(
        json.dumps(
            {
                "revision": REV,
                "sha256": digest(path),
                "model": digest(MODEL / "model.safetensors"),
                "sources": hashes,
                "records": len(records),
                "chunks": len(owners),
                "dimension": vectors.shape[1],
            },
            indent=2,
        )
    )


if __name__ == "__main__":
    main()
