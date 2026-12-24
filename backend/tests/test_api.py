import io
import threading
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

import numpy as np
import pytest
from fastapi.testclient import TestClient
from PIL import Image

from app import main
from app.age import AgeEstimator, age_range
from app.blur import cover
from app.people import PeopleCounter, same_person
from app.skills import SKILLS, skill
from app.skills.shirt import shirt
from app.tracking import CameraMotion, Gaze, Tracker

SAMPLES = Path(__file__).resolve().parents[2] / "samples"


class Fake:
    people = 0

    def find(self, jpeg):
        self.jpeg = jpeg
        return [(0.1, 0.2, 0.3, 0.4)] * self.people


class FakeAges(AgeEstimator):
    face = True

    def __init__(self):
        pass

    def read(self, picture, person):
        return np.eye(9)[4] * 0.8 + np.eye(9)[3] * 0.2 if self.face else None


class FakeBlur:
    def hide(self, picture):
        return cover(picture, [(40, 40, 60, 60)], 0.75)


@pytest.fixture
def fake(monkeypatch):
    counter = Fake()
    monkeypatch.setattr(main, "PeopleCounter", lambda: counter)
    monkeypatch.setattr(main, "AgeEstimator", FakeAges)
    monkeypatch.setattr(main, "FaceBlur", FakeBlur)
    monkeypatch.setattr(main, "live", main.LiveView())
    return counter


@pytest.fixture
def client(fake):
    with TestClient(main.app, base_url="http://127.0.0.1") as c:
        yield c


def jpeg(size=(3000, 1000), **save):
    out = io.BytesIO()
    Image.new("RGB", size, "red").save(out, "JPEG", **save)
    return out.getvalue()


def test_count_is_steady_and_keeps_the_peak(client, fake):
    def frame(people):
        fake.people = people
        return client.post("/count", files={"image": jpeg((64, 64))}).json()["count"]

    assert client.get("/state").json() == {"live": None, "peak": None}
    assert client.get("/live.jpg").status_code == 404
    assert [frame(n) for n in (4, 4, 9, 4, 4)] == [4, 4, 4, 4, 4]  # one bad frame changes nothing
    assert [frame(n) for n in (6, 6, 6)][-1] == 6
    assert [frame(n) for n in (2, 2, 2)][-1] == 2
    state = client.get("/state").json()
    assert (state["live"]["count"], len(state["live"]["people"]), state["peak"]["count"]) == (2, 2, 6)
    assert client.get("/live.jpg").headers["content-type"] == "image/jpeg"

    main.live.now["time"] -= 10
    assert client.get("/state").json()["live"] is None
    assert frame(9) == 9  # starts afresh after a gap
    assert client.get("/state").json()["peak"]["count"] == 6  # but one frame is not a peak


def test_frame_is_shrunk_and_loses_metadata(client, fake):
    exif = Image.Exif()
    exif[0x010F] = "SECRET"
    client.post("/count", files={"image": jpeg(exif=exif)})
    seen = Image.open(io.BytesIO(fake.jpeg))
    assert max(seen.size) == 1280 and not seen.getexif()


def test_bad_image_and_foreign_hosts(client):
    assert client.post("/count", files={"image": b"nope"}).status_code == 400
    assert client.get("/state", headers={"host": "evil.example"}).status_code == 400


def test_other_websites_cannot_post_frames(client):
    sent = client.post("/count", files={"image": jpeg((64, 64))}, headers={"origin": "https://evil.example"})
    assert sent.status_code == 403 and client.get("/state").json()["live"] is None
    assert client.post("/choose", data={"blur": "false"}, headers={"origin": "null"}).status_code == 403


def test_the_live_page_can_post_webcam_frames(client):
    own = {"origin": str(client.base_url)}
    assert client.post("/count", files={"image": jpeg((64, 64))}, headers=own).status_code == 200
    assert client.post("/choose", data={"skill": "shirt"}, headers=own).status_code == 200


def test_big_screen_does_not_wait_for_the_detector(client, fake, monkeypatch):
    client.post("/count", files={"image": jpeg((64, 64))})
    busy, finish = threading.Event(), threading.Event()
    monkeypatch.setattr(fake, "find", lambda jpeg: busy.set() or finish.wait(10) and [])
    sender = threading.Thread(target=client.post, args=("/count",), kwargs={"files": {"image": jpeg((64, 64))}})
    sender.start()
    try:
        assert busy.wait(5)
        reader = ThreadPoolExecutor(1)
        assert reader.submit(client.get, "/state").result(3).json()["live"]["count"] == 0
        assert reader.submit(client.get, "/live.jpg").result(3).status_code == 200
    finally:
        finish.set()
        sender.join()


def test_same_person():
    person = (0.1, 0.1, 0.2, 0.6)
    assert same_person(person, (0.11, 0.1, 0.2, 0.6), 0.7)
    assert not same_person(person, (0.2, 0.1, 0.2, 0.6), 0.7)  # shoulder to shoulder
    assert not same_person(person, (0.15, 0.2, 0.05, 0.1), 0.7)  # a child in front


def person(centre, width=0.2, height=0.5):
    return (centre - width / 2, 0.3, width, height)


def numbers(tracks):
    return [t.number for t in tracks]


def test_numbers_follow_people_and_are_not_reused():
    tracker = Tracker()
    assert numbers(tracker.update([person(0.2), person(0.5), person(0.8)], 0)) == [None] * 3  # one frame proves nothing
    first = numbers(tracker.update([person(0.2), person(0.5), person(0.8)], 0.3))
    assert sorted(first) == [1, 2, 3]
    assert numbers(tracker.update([person(0.82), person(0.22), person(0.52)], 0.6)) == [first[2], first[0], first[1]]
    # A quick head turn moves everyone by more than their own width.
    assert numbers(tracker.update([person(0.22), person(0.52)], 0.9, moved=(-0.3, 0))) == [first[1], first[2]]
    tracker.update([], 5)
    tracker.update([person(0.5)], 5.3)
    assert numbers(tracker.update([person(0.5)], 5.6)) == [4]
    tracker.last_number = 99  # labels stay short: after 99 comes the first one not in use
    tracker.update([person(0.5), person(0.2)], 5.9)
    assert numbers(tracker.update([person(0.5), person(0.2)], 6.2)) == [4, 1]


def test_numbers_start_again_once_the_view_has_been_empty():
    tracker = Tracker()
    for now in (0, 0.3, 11, 11.3):
        tracks = tracker.update([person(0.5)], now)
        tracker.update([], now + 0.1) if now == 0.3 else None
    assert numbers(tracks) == [1]


def test_a_crowd_can_use_up_the_short_numbers():
    tracker = Tracker()
    crowd = [(i / 120, 0.3, 0.005, 0.2) for i in range(110)]
    tracker.update(crowd, 0)
    assert sorted(numbers(tracker.update(crowd, 0.3))) == list(range(1, 111))


def test_ages_are_dropped_when_people_cross():
    tracker = Tracker()
    for step in range(2):
        a, b = tracker.update([person(0.3), person(0.7)], step * 0.3)
    a.age, b.age = "20 to 39", "over 60"
    for step, x in enumerate((0.36, 0.42, 0.48), 2):
        tracker.update([person(x), person(1 - x)], step * 0.3)
    tracker.update([person(0.5)], 1.5)
    assert a.age is None and b.age is None


def test_gaze_picks_only_a_clear_middle_person():
    def looked_at(*boxes):
        tracker, gaze = Tracker(), Gaze()
        tracker.update(list(boxes), 0)
        tracks = tracker.update(list(boxes), 0.3)
        found = gaze.update(tracks, 0.3)
        return tracks.index(found) if found else None

    assert looked_at(person(0.2), person(0.52), person(0.8)) == 1
    assert looked_at(person(0.2), person(0.8)) is None
    assert looked_at(person(0.42), person(0.58)) is None  # equally close
    assert looked_at(person(0.52, 0.1, 0.2), person(0.46, 0.3, 0.6)) == 1  # the one in front


def test_camera_motion_sees_a_head_turn():
    room = np.random.default_rng(1).integers(0, 255, (128, 200, 3), np.uint8).repeat(10, 0).repeat(10, 1)
    motion = CameraMotion()
    assert motion.update(room[:, 0:720]) == (0, 0)
    x, y = motion.update(room[:, 144:864])
    assert abs(x + 0.2) < 0.02 and abs(y) < 0.02


def test_age_is_off_until_asked_then_answers_after_a_steady_look(client, fake, monkeypatch):
    clock = [1000.0]
    monkeypatch.setattr(main.time, "time", lambda: clock[0])
    monkeypatch.setattr(fake, "find", lambda jpeg: [person(0.15), person(0.5), person(0.85)])

    def watch(seconds, **data):
        for _ in range(round(seconds / 0.3)):
            clock[0] += 0.3
            body = client.post("/count", files={"image": jpeg((90, 160))}, data=data).json()
        return body

    body = watch(4)
    assert body["looking"] is None and body["answer"] is None and [p["age"] for p in body["people"]] == [None] * 3
    body = watch(1.5, age="true")
    middle = body["people"][1]["number"]
    assert body["looking"]["number"] == middle and 0 < body["looking"]["progress"] < 1 and body["answer"] is None
    body = watch(1.2, age="true")
    assert body["answer"]["text"] == f"Person {middle}, about 20 to 39"
    assert [p["age"] for p in body["people"]] == [None, "20 to 39", None]
    said = body["answer"]["time"]
    assert watch(3, age="true")["answer"]["time"] == said  # says it once
    assert watch(4, age="true")["answer"] is None
    assert [p["age"] for p in watch(0.3)["people"]] == [None] * 3  # switching off forgets

    main.app.state.ages.face = False
    assert watch(2.7, age="true")["answer"]["text"] == f"Person {middle}, not sure"


def test_a_skill_answers_after_a_steady_look(client, fake, monkeypatch):
    clock = [1000.0]
    monkeypatch.setattr(main.time, "time", lambda: clock[0])
    monkeypatch.setattr(fake, "find", lambda jpeg: [person(0.5)])

    def watch(seconds, skill):
        for _ in range(round(seconds / 0.3)):
            clock[0] += 0.3
            body = client.post("/count", files={"image": jpeg((400, 600))}, data={"skill": skill}).json()
        return body

    assert client.get("/skills").json()["all"]["shirt"] == "Shirt colour"
    assert client.post("/count", files={"image": jpeg()}, data={"skill": "name"}).status_code == 400
    assert watch(3, "shirt")["answer"]["text"] == "Person 1, wearing red"
    body = watch(0.3, "age")  # changing skill starts the wait again
    assert body["answer"] is None and body["people"][0]["age"] is None
    assert watch(3, "age")["answer"]["text"] == "Person 1, about 20 to 39"


def test_glasses_video_uses_the_skill_chosen_on_the_page(client, fake, monkeypatch):
    clock = [1000.0]
    monkeypatch.setattr(main.time, "time", lambda: clock[0])
    monkeypatch.setattr(fake, "find", lambda jpeg: [person(0.5)])
    assert client.post("/choose", data={"skill": "name"}).status_code == 400
    assert client.post("/choose", data={"skill": "shirt"}).status_code == 200
    assert client.get("/skills").json()["chosen"] == "shirt"
    for _ in range(10):
        clock[0] += 0.3
        body = client.post("/count", files={"image": jpeg((400, 600))}, data={"age": "false"}).json()
    assert body["answer"]["text"] == "Person 1, wearing red"


def test_skill_names_are_not_reused():
    with pytest.raises(ValueError):
        skill("Again")(SKILLS["shirt"][1])


@pytest.mark.parametrize("colour,words", [
    ((200, 30, 30), "red"), ((30, 60, 200), "blue"), ((30, 160, 60), "green"), ((20, 20, 20), "black"),
    ((245, 245, 245), "white"), ((120, 120, 120), "grey"), ((240, 210, 40), "yellow")])
def test_shirt_colours(colour, words):
    assert shirt(np.full((600, 200, 3), colour, np.uint8)) == f"wearing {words}"
    assert shirt(np.full((10, 10, 3), colour, np.uint8)) is None


def test_blur_covers_faces_in_the_shown_picture(client, fake):
    noise = np.random.default_rng(1).integers(0, 255, (200, 200, 3), np.uint8)
    covered = cover(noise, [(40, 40, 60, 60), (190, 190, 40, 40), (500, 500, 9, 9)], 0.75)
    assert covered[60:80, 60:80].std() < noise[60:80, 60:80].std() / 3
    assert (covered[150:180, 20:60] == noise[150:180, 20:60]).all()
    out = io.BytesIO()
    Image.fromarray(noise).save(out, "JPEG", quality=95)
    client.post("/count", files={"image": out.getvalue()}, data={"blur": "true"})
    shown = np.asarray(Image.open(io.BytesIO(client.get("/live.jpg").content)))
    assert shown[60:80, 60:80].std() < noise[60:80, 60:80].std() / 3


@pytest.mark.parametrize("best,next_best,words", [
    (0, 1, "under 10"), (2, 1, "3 to 19"), (4, 5, "30 to 49"), (7, 6, "50 to 69"), (8, 7, "over 60")])
def test_age_range_words(best, next_best, words):
    assert age_range([np.eye(9)[best] * 0.6 + np.eye(9)[next_best] * 0.4]) == words


@pytest.fixture(scope="module")
def counter():
    return PeopleCounter()


def test_counts_real_photos(counter):
    crowd = counter.find((SAMPLES / "classroom.jpg").read_bytes())
    assert 27 <= len(crowd) <= 33  # 32 by eye, four of them mostly hidden
    for left, top, width, height in crowd:
        assert 0 <= left < left + width <= 1.001 and 0 <= top < top + height <= 1.001
    assert counter.find((SAMPLES / "cat.jpg").read_bytes()) == []
    assert counter.find(jpeg()) == []


def test_estimates_age_of_real_faces(counter):
    ages = AgeEstimator()
    picture = np.asarray(Image.open(SAMPLES / "classroom.jpg").convert("RGB"))
    boxes = counter.find((SAMPLES / "classroom.jpg").read_bytes())
    faces = [ages._face(picture, box) for box in boxes]
    assert None not in faces and len({(round(x), round(y)) for x, y, _ in faces}) == len(boxes)  # each their own
    ranges = [age_range([ages.read(picture, box)]) for box in boxes]
    assert sum(r in ("3 to 19", "10 to 29") for r in ranges) >= 20  # 27 schoolboys and a teacher
    cat = np.asarray(Image.open(SAMPLES / "cat.jpg").convert("RGB"))
    assert ages.read(cat, (0.0, 0.0, 1.0, 1.0)) is None
