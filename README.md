> [!IMPORTANT]
> **This project does not identify people, and it never will.** It has no face search, no name lookup and no face database. [Meta's developer policy](https://wearables.developer.meta.com/acceptable-use-policy/) doesn't allow identifying people by their face either.
>
> Only guess the age of someone who has agreed to it, and tell people in the room that a camera is running. Never cover the capture light on your glasses. An age guess is how old someone *looks*: never use it to decide anything about a person.

<h1 align="center">Smart Glasses Lab</h1>

<p align="center">
  <b>Build AI for smart glasses. No glasses needed.</b><br>
  Test on your webcam, write a new skill in 5 lines of Python, then run it on live video from Meta Ray-Ban glasses.
</p>

<p align="center">
  <img src="docs/demo.gif" alt="Numbered dots follow people in view, a ring fills around one of them, and an answer appears" width="400">
</p>

<p align="center">
  <a href="#try-it-in-your-browser">Try it</a> ·
  <a href="#write-your-own-skill">Write a skill</a> ·
  <a href="#how-it-works">How it works</a> ·
  <a href="#how-to-protect-yourself">Protect yourself</a>
</p>

> [!NOTE]
> **Status:** built with Meta's official glasses simulator and a webcam. I don't own the glasses, so this hasn't been tested on real ones yet. If you have a pair, [tell me how it goes](https://github.com/adilsameer/smart-glasses-lab/issues).

## Try it in your browser

```bash
git clone https://github.com/adilsameer/smart-glasses-lab.git
cd smart-glasses-lab
./demo.sh
```

Open http://127.0.0.1:8000 and press **Use my webcam**. You need Python 3.12 or newer, on a Mac or Linux. The first run downloads about 95 MB of models, and after that it works offline.

## Write your own skill

A skill answers one question about whoever you've looked at for 2 seconds. Save this as `backend/app/skills/height.py`, restart, and it appears in the menu:

```python
from . import skill

@skill("Picture height")
def height(person):                       # an RGB picture of that person, as a numpy array
    return f"{person.shape[0]} pixels tall"   # spoken aloud; None means "not sure"
```

Finding people, following them, the 2-second look, speech and video from the glasses are already done for you. [Shirt colour](backend/app/skills/shirt.py) is a complete example.

## What's included

- **Live glasses video** through an Android app, using Meta's Device Access Toolkit
- **People counting and tracking**, with a temporary number for each person in view
- **The 2-second look:** keep someone in the middle of your view and the skill runs. It follows your head, not your eyes
- **Two skills:** shirt colour and age range
- **Face blur** for the picture on the live page. It can miss faces, so check before you share anything
- **A video renderer** that draws all of this onto footage you already have
- **No cloud service.** Frames never leave your computer

## What it will never do

- Identify a person
- Search for a face online
- Look up names or profiles
- Build a face database

Pull requests that add any of these will be closed.

## Run it on the glasses

### Simulated glasses

This runs the full Android app against Meta's simulator. You need a Mac with Apple silicon, Python 3.12, JDK 21 (`brew install openjdk@21`) and the Android SDK.

```bash
./run.sh            # simulated glasses
./run.sh --webcam   # the same, using your Mac's camera
```

To run a skill on the glasses video, choose it on the live page. The answer is spoken by the phone, or through the glasses when they're connected. Face blur only changes the live page: the phone still shows the original picture.

### With real glasses

1. Get your Meta developer account [verified](https://wearables.developer.meta.com/docs/develop/verification/).
2. Pair the glasses with the Meta AI app on an Android phone (Android 12 or newer), and turn on Developer Mode there.
3. Plug the phone into your Mac over USB and run `./run.sh`.
4. In the app's settings, turn off **Simulated glasses** and tap the two setup buttons.

The phone has to stay plugged in, because the backend only accepts connections from the same computer. It has no login, so don't expose it to a network without adding one, plus HTTPS.

## Draw it onto a video

```bash
cd backend
.venv/bin/python render.py street.mp4 out.mp4 --skill shirt --blur
```

Only use footage you have the right to use.

## How it works

```mermaid
flowchart LR
    A[Ray-Ban glasses] -->|live video| B[Android app]
    B -->|frames| C[FastAPI backend]
    C --> D[Find people]
    D --> E[Number and follow them]
    E --> F{Same person centred<br>for 2 seconds?}
    F -->|yes| G[Run the skill]
    E -->|count| B
    G -->|answer| B
    B -->|speech| A
```

| Part | Built with |
| --- | --- |
| Android app | Kotlin, Jetpack Compose, Meta Device Access Toolkit 1.2.0 |
| Backend | Python, FastAPI, ONNX Runtime, running on the CPU |
| Finding people | D-FINE |
| Following people | Position only, corrected for head movement. No face or appearance matching |
| Finding faces, for age and blur | OpenCV YuNet |
| Guessing age | [age-classifier-small](https://huggingface.co/tinylens/age-classifier-small) |

A few details that make it feel steady:

- The count is the middle value of the last 5 frames, so one bad frame changes nothing.
- If two people are equally close to the middle, it waits instead of guessing.
- If two people cross paths, both ages are cleared in case the numbers got swapped.
- If a face is turned away or unclear, it says "not sure".

## How accurate is it?

| Test | Result |
| --- | --- |
| Count exactly right, 156 photos of 1 to 14 people | About half |
| Count within one person, same photos | 78% |
| Age range right, 697 test faces | 87% |

Crowds are harder than small groups, and people who are hidden, far away or in the dark get missed. People on posters and screens can be counted.

Age ranges are about 20 years wide because a single decade was right only 59% of the time. It's weaker for people in their 40s and over 70, and can take teenagers for adults. The model's authors also report that its accuracy varies by race, and was lowest for Black faces in their tests.

## Privacy

- **Pictures:** only the newest frame is kept, in memory. No picture is saved.
- **Log:** the phone stores times and counts. It never stores ages.
- **Numbers:** someone who leaves and comes back gets a new number. The app can't tell it has seen them before.
- **Faces:** counting looks at figures, not faces. Only the age guess and face blur look for faces, and both are off until you turn them on.

Rules on filming and biometric data differ by place, so check yours first.

## How to protect yourself

Smart glasses can be turned into a name finder. Two students [showed it in 2024](https://www.404media.co/someone-put-facial-recognition-tech-onto-metas-smart-glasses-to-instantly-dox-strangers) by matching faces to photos that were already online. So the fix is mostly about your photos:

1. **Opt out of face search engines.** PimEyes, FaceCheck.ID, Lenso.ai and Clearview AI each have their own way out. [Here's how to do each one](https://www.unface.tech/guides/opt-out-of-face-search-sites/).
2. **Remove the original photos.** An opt-out only hides a search result. [Unface](https://www.unface.tech/) writes the removal email to the website for you. It's free, with no account, and it's another project of mine.
3. **Lock down your profile photos.** Limit who can see them, and don't use the same photo on every site. One match can link all your accounts.
4. **Know the light.** Meta's glasses have a capture light on the front of the frame. If you see it and you're not comfortable, ask the wearer to stop.

## Tests

```bash
(cd backend && .venv/bin/python -m pytest)
(cd android && ./gradlew testDebugUnitTest)
(cd android && ./gradlew connectedDebugAndroidTest)   # whole flow; keep ./run.sh running
```

## Contributing

Three things would help most:

1. **A new skill.** One small file is enough for a first pull request.
2. **Test results on real glasses.**
3. **A skill menu and face blur in the Android app.**

## FAQ

**Can it tell me who someone is?**<br>
No. Pull requests that add this will be closed.

**Is this made by Meta?**<br>
No. This is an independent project, not affiliated with or endorsed by Meta or Ray-Ban.

## Credits and license

[MIT](LICENSE) for the code in this repo.

The models are downloaded on first run and keep their own licences: [D-FINE](https://huggingface.co/ustc-community/dfine-medium-obj2coco) and [age-classifier-small](https://huggingface.co/tinylens/age-classifier-small) are Apache 2.0, and [YuNet](https://huggingface.co/opencv/face_detection_yunet) is MIT.

Sample photos: the cat is CC0, from scikit-image. The classroom (England, 1920s) and the Apollo 11 crew (NASA) are in the public domain, from Wikimedia Commons. The font is Hanken Grotesk, under the SIL Open Font License.

---

<p align="center">
  Built by <a href="https://github.com/adilsameer">Mohd Adil Sameer</a>.<br>
  <b>If you think smart glasses should be built in the open, with limits, star the repo ⭐</b>
</p>
