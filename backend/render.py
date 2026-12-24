"""Draws what the glasses would see onto a recorded video, one frame at a time, so the result is smooth.

    .venv/bin/python render.py street.mp4 out.mp4 --skill shirt --blur

Only use footage you have the right to use. The new video has no sound.
"""
import argparse
import io

import cv2
import numpy as np
from PIL import Image, ImageDraw, ImageFont

from app.age import AgeEstimator
from app.blur import FaceBlur
from app.main import STATIC, LiveView, encode
from app.people import PeopleCounter
from app.skills import SKILLS

BLUE, INK = (47, 107, 255), (17, 17, 19)


def draw(image: Image.Image, now: dict) -> Image.Image:
    unit = min(image.size) / 100
    pen = ImageDraw.Draw(image)
    font = ImageFont.truetype(str(STATIC / "HankenGrotesk.ttf"), round(unit * 3.6))
    font.set_variation_by_axes([650])
    looking = now["looking"] or {}
    for person in now["people"]:
        left, top, width, height = person["box"]
        x = (left + width / 2) * image.width
        y = top * image.height + min(height * image.height, width * image.width) * 0.5
        r = unit * 3
        if person["number"] and person["number"] == looking.get("number"):
            ring = (x - r * 1.8, y - r * 1.8, x + r * 1.8, y + r * 1.8)
            pen.ellipse(ring, outline=(40, 40, 44), width=round(unit * 0.9))
            pen.arc(ring, -90, -90 + 360 * looking["progress"], "white", round(unit * 0.9))
        pen.ellipse((x - r, y - r, x + r, y + r), BLUE, "white", round(unit * 0.5))
        pen.text((x, y), str(person["number"] or ""), "white", font, "mm")
        if person["age"]:
            half = pen.textlength(person["age"], font) / 2 + unit * 2.4
            x = min(max(x, half + unit), image.width - half - unit)
            pen.rounded_rectangle((x - half, y + unit * 4.6, x + half, y + unit * 11), unit * 3.2, "white")
            pen.text((x, y + unit * 7.8), person["age"], INK, font, "mm")
    return image


def main() -> None:
    ask = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ask.add_argument("source")
    ask.add_argument("result")
    ask.add_argument("--skill", choices=["age", *SKILLS])
    ask.add_argument("--blur", action="store_true", help="blur the faces it finds")
    choice = ask.parse_args()

    video = cv2.VideoCapture(choice.source)
    if not video.isOpened():
        raise SystemExit(f"Can't open {choice.source}")
    rate = video.get(cv2.CAP_PROP_FPS) or 30
    counter, view = PeopleCounter(), LiveView()
    skill = AgeEstimator() if choice.skill == "age" else SKILLS[choice.skill][1] if choice.skill else None
    blur = FaceBlur() if choice.blur else None
    out, frames = None, 0
    while True:
        more, frame = video.read()
        if not more:
            break
        jpeg = encode(Image.fromarray(cv2.cvtColor(frame, cv2.COLOR_BGR2RGB)))
        now = view.add(jpeg, counter, skill, blur, now=1 + frames / rate)
        picture = draw(Image.open(io.BytesIO(view.jpeg)).convert("RGB"), now)
        if out is None:
            out = cv2.VideoWriter(choice.result, cv2.VideoWriter_fourcc(*"mp4v"), rate, picture.size)
            if not out.isOpened():
                raise SystemExit(f"Can't write {choice.result}")
        out.write(cv2.cvtColor(np.asarray(picture), cv2.COLOR_RGB2BGR))
        frames += 1
        print(f"\r{frames} frames", end="", flush=True)
    video.release()
    if out is None:
        raise SystemExit(f"There are no pictures in {choice.source}")
    out.release()
    print(f"\nSaved {choice.result}")


if __name__ == "__main__":
    main()
