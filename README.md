<p align="center">
  <a href="docs/smart-glasses-intro.mp4"><img src="docs/intro.gif" alt="A 15-second simulation with an AI-made woman. Someone in Meta glasses looks at her, and a made-up name, job and town appear, then get blacked out. It ends with: Is your face out there? unface.tech" width="800"></a>
</p>

<h1 align="center">Smart Glasses Lab</h1>

<p align="center">
  <b>What if someone's glasses could find your name?</b><br>
  Today, almost anyone can build that. So I stopped one step before it, and built a way to fight back.
</p>

<p align="center">
  <img src="docs/intro.jpg" alt="A simulation of the view through Meta glasses. A red outline follows an AI-made woman's face, and labels show a made-up name, a job and 6 public photos. The text says: What if glasses could find your name?" width="800"><br>
  <sub>A simulation with an AI-made face and a made-up name. This project has no name search: it only guesses an age range or a shirt colour.</sub>
</p>

<p align="center">
  <a href="#this-can-already-happen">What can happen</a> ·
  <a href="#is-your-face-out-there">Protect yourself</a> ·
  <a href="#try-it-in-your-browser">Try the project</a> ·
  <a href="#write-your-own-skill">Write a skill</a>
</p>

## This can already happen

In 2024, two students [connected Meta's smart glasses to a face search site](https://www.404media.co/someone-put-facial-recognition-tech-onto-metas-smart-glasses-to-instantly-dox-strangers). Looking at a stranger could be enough to bring up their name, home address and phone number. They [tested it around campus](https://lil.law.harvard.edu/events/i-xray-lunch) and [never released it](https://docs.google.com/document/d/1iWCqmaOUKhKjcKSktIwC3NNANoFP7vPsRvcbOIup_BA/mobilebasic).

1. The glasses see your face.
2. A face search site finds other photos of you.
3. The pages around those photos say who you are.

Nobody asks you first, and you might never know.

**It's easier today.** Back then, the video had to go through an Instagram live stream. Now Meta offers an official toolkit for building glasses apps, and this project runs on it.

## So I stopped one step before it

This project does everything up to that point: it sees people through the glasses, follows them, and notices who you look at. Then, instead of looking them up, it does something harmless.

| | What could be built | This project |
| --- | --- | --- |
| Sees people through the glasses | Yes | Yes |
| Notices who you look at for 2 seconds | Yes | Yes |
| Searches for their face online | Yes | **No** |
| Shows their name | Yes | **No** |
| What you get instead | | An age guess like "30 to 49", or a shirt colour |

**There's no name search in this code, and I won't release one.** A name in the wrong hands can get someone hurt. Pull requests that add face search, name lookup or a face database will be closed. [Meta's developer policy](https://wearables.developer.meta.com/acceptable-use-policy/) doesn't allow identifying people by their face either.

## Is your face out there?

If you think it is, start here:

1. **Ask for the photos to be taken down.** That's what I built [Unface](https://www.unface.tech/?from=github) for. It writes the removal email to the website, based on the law where you live. It's free, with no account.
2. **Opt out of face search sites.** PimEyes, FaceCheck.ID, Lenso.ai and Clearview AI each have their own way out. [Here's how to do each one](https://www.unface.tech/guides/opt-out-of-face-search-sites/?from=github).
3. **Lock down your profile photos.** Limit who can see them, and don't use the same photo on every site. One match can link all your accounts.
4. **Know the light.** Meta's glasses have a capture light on the front of the frame. If you see it and you're not comfortable, ask the wearer to stop.

Is it more serious than that? These guides list free, official help by country:
[fake or AI nudes](https://www.unface.tech/guides/fake-nudes-of-me/) ·
[blackmail](https://www.unface.tech/guides/blackmailed-with-photos/) ·
[fake profiles](https://www.unface.tech/guides/fake-profile-using-my-photos/) ·
[bullying](https://www.unface.tech/guides/cyberbullying-photos-and-posts/) ·
[scam websites](https://www.unface.tech/guides/fake-website-has-my-photo/)

---

# Build with it

**Test on your webcam, write a new skill in 5 lines of Python, then run it on live video from Meta Ray-Ban glasses.** You don't need to own a pair.

<p align="center">
  <img src="docs/demo.gif" alt="Numbered dots follow people in view, a ring fills around one of them, and an answer appears" width="400"><br>
  <sub>The real thing, on a public NASA photo with the faces blurred.</sub>
</p>

> [!IMPORTANT]
> Only guess the age of someone who has agreed to it, and tell people in the room that a camera is running. Never cover the capture light on your glasses. An age guess is how old someone *looks*: never use it to decide anything about a person.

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

Sample photos: the cat is CC0, from scikit-image. The classroom (England, 1920s) and the Apollo 11 crew (NASA) are in the public domain, from Wikimedia Commons. The face in the top picture is [AI-made](https://commons.wikimedia.org/wiki/File:This_Person_Does_Not_Exist_example.jpg), from thispersondoesnotexist.com, and marked public domain on Wikimedia Commons. The font is Hanken Grotesk, under the SIL Open Font License.

---

<p align="center">
  Built by <a href="https://github.com/adilsameer">Mohd Adil Sameer</a>.<br>
  <b>If you think smart glasses should be built in the open, with limits, star the repo ⭐</b>
</p>
