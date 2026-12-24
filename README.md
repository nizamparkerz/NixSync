
# NixSync

![Version](https://img.shields.io/badge/Version-1.2-blue)
![Android](https://img.shields.io/badge/Android-12%2B-green)
![Downloads](https://img.shields.io/github/downloads/nizamparkerz/NixSync/total)

Synchronize your Magic Home RGB LED strip with music, movies, screen colours or your favourite lighting effects.

NixSync runs on Android 12 and later and sends lighting commands over your local network.

<p align="center">
  <a href="https://github.com/nizamparkerz/NixSync/releases/download/v1.2/NixSync-1.2.apk">
    <img src="https://img.shields.io/badge/DOWNLOAD%20APK-238636?style=for-the-badge&logo=android&logoColor=white" alt="Download NixSync APK" width="250">
  </a>
</p>

<p align="center">
  <b>Version 1.2 · Android 12+</b>
</p>

<p align="center">
  <img src="docs/colour.png" width="30%" alt="Magic Home RGB colour control">
  <img src="docs/music.png" width="30%" alt="Magic Home music synchronization">
  <img src="docs/screen.png" width="30%" alt="Magic Home screen and movie synchronization">
</p>

## Features

- Real-time music synchronization
- Movie and screen colour synchronization
- Internal audio capture with earphone support
- Room microphone music detection
- Custom RGB colour wheel
- 22 lighting effects
- 10 music-reactive effects
- Adjustable brightness and transition speed
- Automatic Wi-Fi controller discovery
- Manual IP connection
- Phone hotspot support
- Experimental Bluetooth controller support
- Music and screen preview without connecting a light

## First connection

1. Power the controller and close Magic Home.
2. Join the controller's Wi-Fi, or use the network or phone hotspot it already knows.
3. Keep the direct Wi-Fi connection if Android warns that it has no internet access.
4. Open **Connect strip → Find on Wi-Fi** and choose the controller.
5. If discovery fails, enter its local IP address under **Connect by IP**.
6. Connecting turns the light on in your saved colour.
7. Use **Test mint** to confirm control, then tap **Done**.

## Supported controllers

The Wi-Fi protocol targets Magic Home model `0x33`.

The four-wire RGB strip changes colour as one unit. Moving trails require an addressable strip.

The app includes experimental Bluetooth support for LEDnetWF-style controllers.

Compatibility with other controller models is not guaranteed.

## Choose a mode

| Mode | What it does |
| --- | --- |
| Colour | Drag the wheel, tap one of eight swatches or adjust brightness. **On** restores the saved colour. **Off** stops active sync. |
| Effects | Scroll through 22 effects. Adjust speed and brightness. Twelve fades can run on the controller. Keep NixSync open for phone effects such as Candle, Custom fade and Deep ocean. |
| Music | Choose **Device audio** for wired or Bluetooth earphones. Try one of ten effects, including Bass pulse and Stereo tint. Use **Room mic** for music on speakers. |
| Screen | **Dominant** follows a prominent colour while **Average** blends the scene. Choose transition speed and brightness, start sync, then share the app you want to watch. |

Music and Screen support **Start preview** before connecting a light.

Stop synchronization from the app or its notification.

## Troubleshooting

### The controller was found but won't connect

Close Magic Home and make sure the phone can still reach the light over Wi-Fi.

The app checks the model on connection and retries after a broken socket.

If the IP changes, find the strip again.

### The audio meter stays flat

Some players block Android playback capture.

Try another track or player. A room mic needs audible speakers.

### The screen turns dark

Protected video can appear black during screen sharing.

Select a different video or check that the chosen app is visible.

Android may stop sharing when the phone locks.

### A fade has no effect

Choose **Run from phone** and leave NixSync visible.

## Privacy

- Screen mode samples small frames in memory.
- Device audio uses Android playback capture.
- Room mic listens only when selected.
- Audio and screen images are never saved or uploaded.
- The strip receives lighting commands.
- Control preferences and the last working IP are stored locally on the phone.
- This build includes a controller suffix as a pairing hint.

## Build and test

Open the repository root in Android Studio.

### Requirements

- JDK 17
- Android SDK 35
- Build Tools 35.0.0
- Gradle 8.9

The repository does not include a Gradle wrapper.

Build the debug APK:

```sh
gradle :app:assembleDebug
```

The debug APK appears in:

```text
app/build/outputs/apk/debug/
```

The signed APK available through GitHub Releases uses a separate signing key.

Android requires the same signing certificate for an in-place update. The private key is kept out of this repository.

### Testing

Run the standalone tests from the project root with a JDK and a POSIX shell.

```sh
sh test/run.sh
```

These checks exercise:

- Audio filtering
- Stereo mixing
- Screen colour sampling
- Effect generation
- Packet validation
- Recovery after a simulated controller closes its socket

Android sharing prompts and controller firmware need device testing.

The screenshots above show the bundled interface with simulated controller data.

## References

- [Magic Home Wi-Fi protocol and model data](https://github.com/lightinglibs/flux_led)
- [LEDnetWF Bluetooth protocol](https://github.com/8none1/lednetwf_ble)
- [Android playback capture](https://developer.android.com/media/platform/av-capture)
- [Android media projection](https://developer.android.com/media/grow/media-projection)

## Support

If you find NixSync useful, consider giving this repository a star.

Found a bug or have a feature request?

[Report an issue](https://github.com/nizamparkerz/NixSync/issues)

## Developer

Developed by **Nizamudheen TP (Nix)**.

[GitHub Profile](https://github.com/nizamparkerz)

NixSync is an independent project and is not affiliated with Magic Home.

---

<p align="center">
  <b>NixSync · Bring your lights to life.</b>
</p>
