"""Gives each person in view a temporary number, and works out who the wearer is looking at.

People are followed by position only. Someone who leaves and returns gets a new number.
"""
from dataclasses import dataclass
from itertools import count

import cv2
import numpy as np

from .people import Box


@dataclass
class Track:
    box: Box
    seen: float
    hits: int = 1
    number: int | None = None
    age: str | None = None


def overlap(a: Box, b: Box) -> float:
    width = min(a[0] + a[2], b[0] + b[2]) - max(a[0], b[0])
    height = min(a[1] + a[3], b[1] + b[3]) - max(a[1], b[1])
    if width <= 0 or height <= 0:
        return 0.0
    shared = width * height
    return shared / (a[2] * a[3] + b[2] * b[3] - shared)


class CameraMotion:
    """How far the whole picture moved since the last frame, because the wearer turned their head."""

    SIZE = (144, 256)

    def __init__(self) -> None:
        self.last: np.ndarray | None = None
        self.window = cv2.createHanningWindow(self.SIZE, cv2.CV_32F)

    def update(self, picture: np.ndarray) -> tuple[float, float]:
        grey = cv2.resize(cv2.cvtColor(picture, cv2.COLOR_RGB2GRAY), self.SIZE, interpolation=cv2.INTER_AREA).astype(np.float32)
        last, self.last = self.last, grey
        if last is None:
            return 0.0, 0.0
        (x, y), certainty = cv2.phaseCorrelate(last, grey, self.window)
        return (x / self.SIZE[0], y / self.SIZE[1]) if certainty > 0.1 else (0.0, 0.0)


class Tracker:
    KEEP = 1.5
    MATCH = 0.2
    MIXED_UP = 0.35
    EMPTY = 10.0
    HIGHEST = 99

    def __init__(self) -> None:
        self.tracks: list[Track] = []
        self.last_number = 0
        self.occupied = 0.0

    def update(self, boxes: list[Box], now: float, moved: tuple[float, float] = (0.0, 0.0)) -> list[Track]:
        """Returns one track for each box, in the same order."""
        if boxes:
            if now - self.occupied > self.EMPTY:
                self.last_number = 0
            self.occupied = now
        for track in self.tracks:
            x, y, w, h = track.box
            track.box = (x + moved[0], y + moved[1], w, h)
        scores = [[overlap(track.box, box) for box in boxes] for track in self.tracks]
        pairs = sorted(((s, t, b) for t, row in enumerate(scores) for b, s in enumerate(row) if s >= self.MATCH), reverse=True)
        found: dict[int, Track] = {}
        used: set[int] = set()
        for score, t, b in pairs:
            if t in used:
                continue
            if b in found:
                # Two people on one spot: from here either could be the other, so neither keeps an age.
                if score > self.MIXED_UP:
                    self.tracks[t].age = found[b].age = None
                continue
            track = self.tracks[t]
            track.box, track.seen, track.hits = boxes[b], now, track.hits + 1
            if track.number is None:
                track.number = self._new_number()
            found[b] = track
            used.add(t)
        for b, box in enumerate(boxes):
            if b not in found:
                found[b] = Track(box, now)
                self.tracks.append(found[b])
        self.tracks = [t for t in self.tracks if now - t.seen <= (self.KEEP if t.number else 0)]
        return [found[b] for b in range(len(boxes))]

    def _new_number(self) -> int:
        """Counts up to 99, then starts again. It also starts again once nobody has been in view for 10 seconds."""
        taken = {t.number for t in self.tracks}
        for _ in range(self.HIGHEST):
            self.last_number = self.last_number % self.HIGHEST + 1
            if self.last_number not in taken:
                return self.last_number
        # A crowd has every short number in use.
        return next(n for n in count(self.HIGHEST + 1) if n not in taken)


class Gaze:
    """Picks the person in the middle of the view once the wearer has kept them there for a moment."""

    DWELL = 2.0
    SLIP = 0.7
    TOO_CLOSE = 0.08
    IN_FRONT = 1.8

    def __init__(self) -> None:
        self.target: Track | None = None
        self.since = self.seen = 0.0
        self.answered = False

    def update(self, tracks: list[Track], now: float) -> Track | None:
        """Returns whoever is being looked at now, if anyone."""
        middle = self._middle([t for t in tracks if t.number])
        if middle is None and self.target and now - self.seen <= self.SLIP:
            return None  # one missed frame does not restart the wait
        if middle is not self.target:
            self.target, self.since, self.answered = middle, now, False
        self.seen = now
        return middle

    def progress(self, now: float) -> float:
        return min((now - self.since) / self.DWELL, 1.0) if self.target else 0.0

    def _middle(self, tracks: list[Track]) -> Track | None:
        inside = [t for t in tracks if t.box[0] + t.box[2] * 0.1 < 0.5 < t.box[0] + t.box[2] * 0.9]
        area = lambda t: t.box[2] * t.box[3]
        # Someone much smaller on the same spot is standing behind.
        front = [t for t in inside if not any(area(o) > area(t) * self.IN_FRONT for o in inside)]
        front.sort(key=self._off_centre)
        if len(front) > 1 and self._off_centre(front[1]) - self._off_centre(front[0]) < self.TOO_CLOSE:
            return None
        return front[0] if front else None

    @staticmethod
    def _off_centre(track: Track) -> float:
        return abs(track.box[0] + track.box[2] / 2 - 0.5)
