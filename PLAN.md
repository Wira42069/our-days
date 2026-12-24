# Our Days (working name): plan

A private Android app that shows her from albums you choose, in a way that feels different every day, with a home screen widget.

For: Samsung Galaxy, used in Indonesia. Installed from an APK on GitHub.

## The main idea: a new "edition" every day

Open the app and Today is already laid out. The format changes daily, never the same one two days running.

| Edition | What you see |
|---|---|
| **Story** | Full-screen cards, tap to move on, slow zoom, videos play muted. |
| **Scrapbook** | Polaroids scattered on a page. Drag them around, tap one to open it. |
| **That day** | One date or outing retold from first photo to last. |
| **Then and now** | Two photos from far apart, with a slider between them. |
| **Guess when** | A photo with the date hidden. Guess the month, then reveal it. |
| **Scratch card** | Rub the screen to uncover a memory. |
| **Montage** | Short clips and photos playing as a reel. |

What keeps it fresh:
- **No early repeats.** The app remembers what you have seen and picks unseen photos first.
- **New additions first.** Anything you add to the album gets featured soon.
- **Colours follow the photo.** The app takes its accent colours from today's main picture.
- **Special days.** Her birthday and your anniversary get their own edition.
- **On this day.** Past years are used when there is a match, or "X months ago" when there is not.
- **Shuffle button.** Gives you another edition whenever you want one.

An edition that needs more than the album has is skipped (for example, "Then and now" needs photos from different months).

## Also in the app

| Feature | What it does |
|---|---|
| **Albums** | You pick one or more gallery folders. Nothing outside them is shown. |
| **Timeline** | All photos and videos grouped by month. |
| **Favourite / Hide** | Hide bad shots, or let the widget use only favourites. |
| **Notification** | One a day at a time you set, naming today's edition. |

## Widget

- Resizable, photos only.
- Changes every three hours. Its frame style (polaroid, full picture, caption card, photo strip) changes daily.
- Tap to open that memory in the app.
- Anyone who sees your home screen sees it. "Favourites only" controls which photos those are.

## How it is built

- Kotlin and Jetpack Compose. Android 11 and newer.
- **MediaStore** reads the gallery. **Coil** loads images, **Media3** plays video.
- The widget and daily alarm use plain Android parts, with no extra libraries. The widget is drawn as one picture, so its frame can be a tilted print, a photo strip or a card.
- A small local database stores albums, favourites, hidden items and viewing history.
- **No internet permission.** The app cannot upload anything.

Dates: photos received through WhatsApp and similar apps often lose their original date. The app reads the camera date first, then a date in the filename (`IMG-20240312-WA0001`), then the file date.

## How it gets built

GitHub compiles and tests every push. Nothing is installed on this PC.

- **Every push:** runs the tests, builds the app, checks the signature, and fails if the app ever gains internet permission.
- **"Run workflow" on the Actions page:** also walks through the app on an emulator with drawn sample pictures and saves screenshots.
- **A version tag such as `v1.0`:** publishes the APK on the Releases page.

## GitHub

- The repository is public, so anyone can see the code and download the app.
- Photos never go into the repository.
- The signing key is in the `signing` folder on this PC and is never uploaded with the code (GitHub holds an encrypted copy for building). Back that folder up. Without it, an update means uninstalling first and losing favourites.

## Things you will have to do yourself

**On the Samsung phone**
- Auto Blocker (Settings > Security and privacy) may block the install. Turn it off to install, then back on.
- Set the app's battery use to **Unrestricted**, or One UI may stop the daily update.
- Allow access to **all** photos and videos, not "selected only".

**Google developer verification**
- Today in Indonesia it checks installs from seven app stores, so an APK downloaded from GitHub is not affected.
- Google says it will cover all apps during 2027. Before then, register a free limited distribution account (up to 50 devices, no government ID): https://developer.android.com/developer-verification/guides/limited-distribution
- The app's package name is registered there, so settle it before registering.

## Later ideas

Notes you write on a photo that resurface months later, monthly recap with your own song, face recognition to find her across the whole gallery.
