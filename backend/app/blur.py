"""Blurs every face it can find. It can miss some, so check a picture before you share it."""
import cv2
import numpy as np

from .age import AgeEstimator
from .models import fetch


class FaceBlur:
    # Low on purpose: blurring something that is not a face costs little, missing a face costs more.
    MIN_CONFIDENCE = 0.4
    MARGIN = 0.75

    def __init__(self) -> None:
        path = fetch("face-yunet.onnx", AgeEstimator.FACE_URL, AgeEstimator.FACE_SHA256)
        self.faces = cv2.FaceDetectorYN.create(path, "", (320, 320), self.MIN_CONFIDENCE)

    def hide(self, picture: np.ndarray) -> np.ndarray:
        self.faces.setInputSize((picture.shape[1], picture.shape[0]))
        _, faces = self.faces.detect(cv2.cvtColor(picture, cv2.COLOR_RGB2BGR))
        return cover(picture, [] if faces is None else [face[:4] for face in faces], self.MARGIN)


def cover(picture: np.ndarray, faces: list, margin: float) -> np.ndarray:
    """Replaces an oval round each face with a few flat blocks, so nothing of it can be recovered."""
    picture = picture.copy()
    height, width = picture.shape[:2]
    for x, y, w, h in faces:
        middle = int(x + w / 2), int(y + h / 2)
        reach = max(int(w * margin), 2), max(int(h * margin), 2)
        left, top = max(middle[0] - reach[0], 0), max(middle[1] - reach[1], 0)
        right, bottom = min(middle[0] + reach[0], width), min(middle[1] + reach[1], height)
        if right <= left or bottom <= top:
            continue
        spot = picture[top:bottom, left:right]
        flat = cv2.resize(cv2.resize(spot, (5, 5), interpolation=cv2.INTER_AREA), spot.shape[1::-1], interpolation=cv2.INTER_CUBIC)
        oval = np.zeros(spot.shape[:2], np.uint8)
        cv2.ellipse(oval, (middle[0] - left, middle[1] - top), reach, 0, 0, 360, 255, -1)
        spot[oval > 0] = flat[oval > 0]
    return picture
