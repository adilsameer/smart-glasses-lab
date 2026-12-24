"""Guesses an age range from how a face looks. It is an estimate, not the person's age, and says nothing of who they are."""
import cv2
import numpy as np

from .models import fetch
from .people import Box

STARTS = [0, 3, 10, 20, 30, 40, 50, 60, 70]


class AgeEstimator:
    FACE_URL = "https://huggingface.co/opencv/face_detection_yunet/resolve/3cc26e7f1014a5ee5d74a42acee58bafc9d0a310/face_detection_yunet_2023mar.onnx"
    FACE_SHA256 = "8f2383e4dd3cfbb4553ea8718107fc0423210dc964f9f4280604804ed2552fa4"
    AGE_URL = "https://huggingface.co/tinylens/age-classifier-small/resolve/38c205158782aedb60f43fe3c914c914e1541707/onnx/model.onnx"
    AGE_SHA256 = "b95a484ce6cc54408671c9de8d2ee2ea238032a238fc1da22b1001b535fec559"
    # Below this the ranges measured noticeably worse on FairFace.
    MIN_FACE = 30
    # The age model was trained on faces that nearly fill the picture. 1.6 cost 5 points of accuracy.
    MARGIN = 1.1
    MEAN = np.array([0.485, 0.456, 0.406], np.float32)
    SPREAD = np.array([0.229, 0.224, 0.225], np.float32)

    def __init__(self) -> None:
        import onnxruntime

        self.faces = cv2.FaceDetectorYN.create(fetch("face-yunet.onnx", self.FACE_URL, self.FACE_SHA256), "", (320, 320), 0.75)
        self.session = onnxruntime.InferenceSession(
            fetch("age-small.onnx", self.AGE_URL, self.AGE_SHA256), providers=["CPUExecutionProvider"])

    def read(self, picture: np.ndarray, person: Box) -> np.ndarray | None:
        """How likely each age group is, or None without a clear face."""
        face = self._face(picture, person)
        if face is None:
            return None
        x, y, size = face
        crop = cv2.getRectSubPix(picture, (size, size), (x, y))
        pixels = cv2.resize(crop, (224, 224), interpolation=cv2.INTER_CUBIC).astype(np.float32) / 255
        pixels = ((pixels - self.MEAN) / self.SPREAD).transpose(2, 0, 1)[None]
        scores = self.session.run(None, {self.session.get_inputs()[0].name: pixels})[0][0]
        likely = np.exp(scores - scores.max())
        return likely / likely.sum()

    def _face(self, picture: np.ndarray, person: Box) -> tuple[float, float, int] | None:
        """Centre and side of a square round the person's face, with the margin the age model expects."""
        height, width = picture.shape[:2]
        left, top = int(person[0] * width), int(person[1] * height)
        right, bottom = int((person[0] + person[2]) * width), int((person[1] + person[3]) * height)
        # Heads are at the top; skipping the rest avoids faces of people sitting in front.
        bottom = min(bottom, top + int((right - left) * 1.5))
        crop = picture[top:bottom, left:right]
        if min(crop.shape[:2]) < self.MIN_FACE:
            return None
        zoom = 320 / max(crop.shape[:2])
        crop = cv2.cvtColor(cv2.resize(crop, None, fx=zoom, fy=zoom), cv2.COLOR_RGB2BGR)
        self.faces.setInputSize((crop.shape[1], crop.shape[0]))
        _, faces = self.faces.detect(crop)
        if faces is None:
            return None
        # Their own face is centred just under the top of the box. Others in the crop sit lower or to one side.
        middle = crop.shape[1] / 2
        x, y, w, h = min(faces, key=lambda f: abs(f[0] + f[2] / 2 - middle) + abs(f[1] - f[3] * 0.25))[:4] / zoom
        if min(w, h) < self.MIN_FACE * 0.8 or max(w, h) < self.MIN_FACE:
            return None
        return left + x + w / 2, top + y + h / 2, int(max(w, h) * self.MARGIN)


def age_range(readings: list[np.ndarray]) -> str:
    """The likeliest group and its likelier neighbour. Right for 87% of FairFace, against 59% for one group."""
    likely = np.mean(readings, axis=0)
    best = int(likely.argmax())
    before = likely[best - 1] if best else -1.0
    after = likely[best + 1] if best + 1 < len(likely) else -1.0
    low, high = (best - 1, best) if before > after else (best, best + 1)
    if high == len(STARTS) - 1:
        return f"over {STARTS[low]}"
    if low == 0:
        return f"under {STARTS[high + 1]}"
    return f"{STARTS[low]} to {STARTS[high + 1] - 1}"
