"""Receives video frames from the glasses app, counts the people, and shows the count live.

If asked, also runs one skill, such as guessing an age range, on the person the wearer keeps looking at,
and blurs faces in the picture it shows.
"""
import io
import threading
import time
from collections import deque
from contextlib import asynccontextmanager
from pathlib import Path

import numpy as np
from fastapi import Depends, FastAPI, File, Form, Header, HTTPException, UploadFile
from fastapi.middleware.trustedhost import TrustedHostMiddleware
from fastapi.responses import FileResponse, Response
from PIL import Image, ImageOps, UnidentifiedImageError

from .age import AgeEstimator, age_range
from .blur import FaceBlur
from .people import PeopleCounter
from .skills import SKILLS, Skill
from .tracking import CameraMotion, Gaze, Track, Tracker

MAX_UPLOAD = 15 * 1024 * 1024
MAX_SIDE = 1280
STATIC = Path(__file__).parent / "static"


class LiveView:
    """The count now. It is the middle value of the last 5 frames, so one bad frame changes nothing."""

    GAP = 3.0
    ANSWER_SHOWN = 5.0

    def __init__(self) -> None:
        self.peak: dict | None = None
        self.clear()

    def clear(self) -> None:
        self.counts: deque[int] = deque(maxlen=5)
        self.now: dict | None = None
        self.jpeg = b""
        self.motion = CameraMotion()
        self.tracker = Tracker()
        self.asked: object = None
        self.stop_skill()

    def stop_skill(self) -> None:
        self.gaze = Gaze()
        self.readings: list[np.ndarray] = []
        self.looks = 0
        self.answer: dict | None = None
        for track in self.tracker.tracks:
            track.age = None

    def add(self, jpeg: bytes, counter: PeopleCounter, skill: AgeEstimator | Skill | None = None,
            blur: FaceBlur | None = None, now: float | None = None) -> dict:
        """One frame. `now` is only given for recorded video, whose clock is not the real one."""
        started = time.perf_counter()
        if self.now is None or (now or time.time()) - self.now["time"] > self.GAP:
            self.clear()
        picture = np.asarray(Image.open(io.BytesIO(jpeg)).convert("RGB"))
        boxes = counter.find(jpeg)
        now = now or time.time()
        tracks = self.tracker.update(boxes, now, self.motion.update(picture))
        if skill is not self.asked:
            self.asked = skill
            self.stop_skill()
        if skill:
            self.look(tracks, picture, skill, now)

        self.counts.append(len(boxes))
        count = sorted(self.counts)[len(self.counts) // 2]
        target = self.gaze.target
        # Before the count, so whoever sees the count can get its picture.
        self.jpeg = encode(Image.fromarray(blur.hide(picture))) if blur else jpeg
        self.now = {
            "count": count,
            "people": [{"box": t.box, "number": t.number, "age": t.age} for t in tracks],
            "looking": {"number": target.number, "progress": round(self.gaze.progress(now), 2)}
            if target and not self.gaze.answered and not target.age else None,
            "answer": self.answer,
            "time": now,
            "ms": round((time.perf_counter() - started) * 1000),
        }
        # A peak needs a full window: the first frames after a gap are not steady yet.
        if len(self.counts) == self.counts.maxlen and count > (self.peak or {"count": 0})["count"]:
            self.peak = {"count": count, "time": now}
        return self.now

    def look(self, tracks: list, picture: np.ndarray, skill: AgeEstimator | Skill, now: float) -> None:
        if self.answer and now - self.answer["time"] > self.ANSWER_SHOWN:
            self.answer = None
        before = self.gaze.target
        person = self.gaze.update(tracks, now)
        if self.gaze.target is not before:
            self.readings, self.looks = [], 0
        if person is None or self.gaze.answered or person.age:
            return
        if not isinstance(skill, AgeEstimator):
            if self.gaze.progress(now) == 1:
                self.say(person, skill(cut_out(picture, person.box)), now)
            return
        self.looks += 1
        reading = skill.read(picture, person.box)
        if reading is not None:
            self.readings.append(reading)
        if self.gaze.progress(now) < 1:
            return
        # A face in fewer than half the frames means it was turned away or unclear.
        clear = len(self.readings) >= max(2, self.looks / 2)
        person.age = age_range(self.readings) if clear else None
        self.say(person, f"about {person.age}" if clear else None, now)

    def say(self, person: Track, words: str | None, now: float) -> None:
        self.gaze.answered = True
        # Shown beside the person. The Android app knows this field as "age".
        person.age = person.age or words
        self.answer = {"text": f"Person {person.number}, {words or 'not sure'}", "time": now}

    def current(self) -> dict | None:
        now = self.now  # read once: another thread may replace it
        return now if now and time.time() - now["time"] <= self.GAP else None


def cut_out(picture: np.ndarray, box: tuple) -> np.ndarray:
    height, width = picture.shape[:2]
    left, top = int(box[0] * width), int(box[1] * height)
    return picture[top:max(int((box[1] + box[3]) * height), top + 1), left:max(int((box[0] + box[2]) * width), left + 1)]


def encode(image: Image.Image) -> bytes:
    out = io.BytesIO()
    image.save(out, "JPEG", quality=85)
    return out.getvalue()


live = LiveView()
# Held while a frame is counted. Reading needs no lock: each count replaces the last one whole, so the
# big screen never waits for the detector.
lock = threading.Lock()


@asynccontextmanager
async def lifespan(app: FastAPI):
    app.state.counter = PeopleCounter()
    app.state.ages = AgeEstimator()
    app.state.blur = FaceBlur()
    app.state.chosen = "", False
    yield


app = FastAPI(title="Smart Glasses Lab", lifespan=lifespan)
app.add_middleware(TrustedHostMiddleware, allowed_hosts=["127.0.0.1", "localhost"])


def normalise(data: bytes) -> bytes:
    """Upright, at most MAX_SIDE, and re-encoded so EXIF and GPS are dropped."""
    try:
        image = ImageOps.exif_transpose(Image.open(io.BytesIO(data))).convert("RGB")
    except (UnidentifiedImageError, OSError, ValueError, Image.DecompressionBombError) as e:
        raise HTTPException(400, "That file is not a readable image") from e
    image.thumbnail((MAX_SIDE, MAX_SIDE))
    return encode(image)


def own_page(host: str = Header(), origin: str | None = Header(None)) -> None:
    """Browsers send Origin with a post and the Android app does not. Any other website is refused."""
    if origin is not None and origin != f"http://{host}":
        raise HTTPException(403, "Only the app and this page may post here")


@app.post("/count", dependencies=[Depends(own_page)])
def count(image: UploadFile = File(...), age: bool = Form(False), skill: str | None = Form(None),
          blur: bool | None = Form(None)) -> dict:
    """Counts one video frame. Only the newest frame is kept, in memory. No skill runs unless asked for.

    The glasses app names no skill, so its frames get whatever was chosen on the live page.
    """
    chosen, hide = app.state.chosen
    skill = known(chosen if skill is None else skill)
    blur = hide if blur is None else blur
    data = image.file.read(MAX_UPLOAD + 1)
    if len(data) > MAX_UPLOAD:
        raise HTTPException(413, "Image is larger than 15 MB")
    jpeg = normalise(data)
    with lock:
        return live.add(jpeg, app.state.counter, find_skill(skill or ("age" if age else "")), app.state.blur if blur else None)


def known(skill: str) -> str:
    if skill and skill != "age" and skill not in SKILLS:
        raise HTTPException(400, f"There is no skill called {skill}")
    return skill


def find_skill(name: str) -> AgeEstimator | Skill | None:
    if name == "age":
        return app.state.ages
    return SKILLS[name][1] if name else None


@app.get("/skills")
def skills() -> dict:
    chosen, blur = app.state.chosen
    return {"all": {"age": "Age range", **{name: label for name, (label, _) in SKILLS.items()}}, "chosen": chosen, "blur": blur}


@app.post("/choose", dependencies=[Depends(own_page)])
def choose(skill: str = Form(""), blur: bool = Form(False)) -> None:
    app.state.chosen = known(skill), blur


@app.get("/state")
def state() -> dict:
    return {"live": live.current(), "peak": live.peak}


@app.get("/live.jpg")
def live_frame() -> Response:
    jpeg = live.jpeg
    if not jpeg or live.current() is None:
        raise HTTPException(404, "No live view")
    # The second header stops other websites from showing the picture.
    return Response(jpeg, media_type="image/jpeg", headers={"Cache-Control": "no-store", "Cross-Origin-Resource-Policy": "same-origin"})


@app.get("/")
def page() -> FileResponse:
    return FileResponse(STATIC / "index.html", headers={"Cache-Control": "no-cache"})


@app.get("/font.ttf")
def font() -> FileResponse:
    return FileResponse(STATIC / "HankenGrotesk.ttf", media_type="font/ttf")
