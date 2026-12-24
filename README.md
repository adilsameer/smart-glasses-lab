<h1 align="center">Smart Glasses Lab</h1>

<p align="center">
  <b>In 2024, two students made glasses that could find a stranger's name.<br>
  I tested how easy that is today. It's easy, so I'm not releasing it.</b><br>
  This is the simple version: the same architecture, with the face search taken out.
</p>

<p align="center">
  <a href="docs/smart-glasses-intro.mp4"><img src="docs/intro.webp" alt="A 15-second simulation. Someone in Meta glasses looks at an AI-made woman in a parked car. A made-up name, job and town appear, then get blacked out. It ends with: Is your face out there? unface.tech" width="800"></a><br>
  <sub>A simulation with an AI-made woman and a made-up name. Nobody was looked up to make this.</sub>
</p>

<p align="center">
  <a href="#what-i-built">What I built</a> ·
  <a href="#why-im-not-releasing-it">Why it stays private</a> ·
  <a href="#is-your-face-out-there">Protect yourself</a> ·
  <a href="#try-it-in-your-browser">Try the simple version</a>
</p>

## What I built

In 2024, two students [connected Meta's glasses to a face search site](https://www.404media.co/someone-put-facial-recognition-tech-onto-metas-smart-glasses-to-instantly-dox-strangers) and found strangers' names, addresses and phone numbers. They [kept their code private](https://docs.google.com/document/d/1iWCqmaOUKhKjcKSktIwC3NNANoFP7vPsRvcbOIup_BA/mobilebasic).

I wanted to know how hard it would be now, so I built my own version. You look at someone for 2 seconds. The software picks them out of the scene, takes their face, searches for it online, and works out who they are.

I tested it on faces with nothing more than a webcam. It worked, and that's exactly the problem.

```mermaid
flowchart LR
    A[Camera] --> B[Find people]
    B --> C[Follow each person]
    C --> D{Looked at<br>for 2 seconds?}
    D -->|in this repo| E[Guess an age range<br>or shirt colour]
    E --> H[Say it out loud]
    D -.->|not released| F[Search for<br>the face online]
    F -.-> G[Work out<br>who it is]
    classDef locked fill:#ffe3e0,stroke:#d1242f,color:#82071e,stroke-dasharray:5 4
    class F,G locked
```

| | Full version | This repo |
| --- | --- | --- |
| Finds and follows people in live video | Yes | Yes |
| Notices who you look at for 2 seconds | Yes | Yes |
| Searches for their face online | Yes | **Taken out** |
| Tells you who they are | Yes | **Taken out** |
| Guesses an age range or shirt colour | | Yes |
| Available | **No** | Yes, MIT licence |

## Why I'm not releasing it

- **It would hurt people.** A stalker, an angry ex or a scammer would only have to look at you. You'd never know it happened.
- **It can't be taken back.** Once code like this is public, nobody can delete every copy.
- **It's too easy already.** The parts exist, and Meta now has an official toolkit for building glasses apps. I don't want to save anyone the last bit of work.
- **It's against the rules.** [Meta's policy for glasses apps](https://wearables.developer.meta.com/acceptable-use-policy/) bans identifying people by their face, and many countries have laws about it too.

**Please don't ask me for the full version.** Issues that ask for it, and pull requests that add face search, name lookup or a face database, will be closed.

So I did two things instead. I released this simple version, so people can see how it works and build useful things with it. And I built a way to fight back.

## Is your face out there?

If you think it is, start here:

1. **Ask for the photos to be taken down.** That's what [Unface](https://www.unface.tech/?from=github) is for, and it's the other half of this project. It writes the removal email to the website, based on the law where you live. It's free, with no account.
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
No. The full version could, and I'm [not releasing it](#why-im-not-releasing-it). Pull requests that add it will be closed.

**Is this made by Meta?**<br>
No. This is an independent project, not affiliated with or endorsed by Meta or Ray-Ban.

## Credits and license

[MIT](LICENSE) for the code in this repo.

The models are downloaded on first run and keep their own licences: [D-FINE](https://huggingface.co/ustc-community/dfine-medium-obj2coco) and [age-classifier-small](https://huggingface.co/tinylens/age-classifier-small) are Apache 2.0, and [YuNet](https://huggingface.co/opencv/face_detection_yunet) is MIT.

Sample photos: the cat is CC0, from scikit-image. The classroom (England, 1920s) and the Apollo 11 crew (NASA) are in the public domain, from Wikimedia Commons. The clip in the intro video is an AI-made sample from the [Open-Sora](https://github.com/hpcaitech/Open-Sora-Demo) project; I added the labels and captions. The font is Hanken Grotesk, under the SIL Open Font License.

---

<p align="center">
  Built by <a href="https://github.com/adilsameer">Mohd Adil Sameer</a>.<br>
  <b>If you think smart glasses should be built in the open, with limits, star the repo ⭐</b>
</p>
