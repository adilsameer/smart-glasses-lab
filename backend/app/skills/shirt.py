"""An example skill: names the colour of someone's top. No model needed."""
import cv2
import numpy as np

from . import skill

# Where each hue starts, on OpenCV's 0 to 179 scale.
HUES = [(0, "red"), (9, "orange"), (22, "yellow"), (36, "green"), (86, "blue"), (130, "purple"), (150, "pink"), (171, "red")]


@skill("Shirt colour")
def shirt(person: np.ndarray) -> str | None:
    height, width = person.shape[:2]
    # The chest: below the head, clear of the arms. A box can be head and shoulders only, so go by width.
    top = int(min(height * 0.55, width * 0.9))
    chest = person[top:top + max(int(width * 0.3), 1), int(width * 0.35):int(width * 0.65)]
    if min(chest.shape[:2]) < 8:
        return None
    hue, strength, light = np.median(cv2.cvtColor(chest, cv2.COLOR_RGB2HSV).reshape(-1, 3), axis=0)
    if light < 50:
        return "wearing black"
    if strength < 45:
        return "wearing white" if light > 165 else "wearing grey"
    return "wearing " + [name for start, name in HUES if hue >= start][-1]
