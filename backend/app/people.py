"""Counts people in a picture. It finds figures, not faces, and cannot tell who anyone is."""
import io

import numpy as np
from PIL import Image

from .models import fetch

Box = tuple[float, float, float, float]
"""Left, top, width and height, as fractions of the picture."""


class PeopleCounter:
    """D-FINE detector (Objects365, then COCO) running on this machine."""

    URL = "https://huggingface.co/onnx-community/dfine_m_obj2coco-ONNX/resolve/a2e1133c83887da7d5a000a025594b9d69fef5c2/onnx/model.onnx"
    SHA256 = "347f2faba93248c2e7500c9e604317fb391706c58a04802dd908573376dc1323"
    PERSON = 0
    # Chosen on 156 COCO photos: at this value it over- and undercounts about equally.
    MIN_CONFIDENCE = 0.4
    SAME_PERSON = 0.7

    def __init__(self) -> None:
        import onnxruntime

        path = fetch("dfine-m-people.onnx", self.URL, self.SHA256)
        self.session = onnxruntime.InferenceSession(path, providers=["CPUExecutionProvider"])

    def find(self, jpeg: bytes) -> list[Box]:
        image = Image.open(io.BytesIO(jpeg)).convert("RGB").resize((640, 640), Image.BILINEAR)
        pixels = (np.asarray(image, dtype=np.float32) / 255).transpose(2, 0, 1)[None]
        logits, boxes = (out[0] for out in self.session.run(["logits", "pred_boxes"], {"pixel_values": pixels}))
        scores = 1 / (1 + np.exp(-logits[:, self.PERSON]))
        people: list[Box] = []
        for i in scores.argsort()[::-1]:
            if scores[i] < self.MIN_CONFIDENCE:
                break
            x, y, w, h = (float(v) for v in boxes[i])
            left, top = max(x - w / 2, 0.0), max(y - h / 2, 0.0)
            box = (left, top, min(x + w / 2, 1.0) - left, min(y + h / 2, 1.0) - top)
            if not any(same_person(box, other, self.SAME_PERSON) for other in people):
                people.append(box)
        return [tuple(round(v, 4) for v in box) for box in people]


def same_person(a: Box, b: Box, threshold: float) -> bool:
    """True when two boxes overlap so much, or one sits so fully in the other, that they are one figure."""
    width = min(a[0] + a[2], b[0] + b[2]) - max(a[0], b[0])
    height = min(a[1] + a[3], b[1] + b[3]) - max(a[1], b[1])
    if width <= 0 or height <= 0:
        return False
    shared, small, large = width * height, *sorted((a[2] * a[3], b[2] * b[3]))
    return shared / (small + large - shared) > threshold or (shared / small > 0.85 and large / small < 4)
