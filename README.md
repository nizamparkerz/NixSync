
# NixSync

![Version](https://img.shields.io/badge/Version-3.1-blue)
![Android](https://img.shields.io/badge/Android-12%2B-green)
![Downloads](https://img.shields.io/github/downloads/nizamparkerz/NixSync/total)

Sync up to **eight RGB lights** with music, movies or a colour you choose. Mix Wi-Fi and Bluetooth controllers in one group.

NixSync runs on Android 12 and later. It sends lighting commands directly to your devices over your local network or Bluetooth.

<p align="center">
  <a href="https://github.com/nizamparkerz/NixSync/releases/download/v3.1/NixSync-3.1.apk">
    <img src="https://img.shields.io/badge/DOWNLOAD%20APK-238636?style=for-the-badge&logo=android&logoColor=white" alt="Download NixSync APK" width="250">
  </a>
</p>

<p align="center">
  <a href="https://github.com/nizamparkerz/NixSync/releases"><strong>Releases</strong></a> &nbsp;·&nbsp;
  <a href="CHANGELOG.md"><strong>Changelog</strong></a>
</p>

**Updating from v3.0 or earlier?** v3.1 uses a new signing key. Uninstall the old version first, then connect your lights again.

<p align="center">
  <img src="https://raw.githubusercontent.com/nizamparkerz/NixSync/v3.0/docs/colour.png" width="23%" alt="Colour wheel and brightness controls">
  <img src="https://raw.githubusercontent.com/nizamparkerz/NixSync/v3.0/docs/lights.png" width="23%" alt="Magic Home, WLED and ELK-BLEDOM in one group">
  <img src="https://raw.githubusercontent.com/nizamparkerz/NixSync/v3.0/docs/music.png" width="23%" alt="Music sync with earphones">
  <img src="https://raw.githubusercontent.com/nizamparkerz/NixSync/v3.0/docs/screen.png" width="23%" alt="Screen sync">
</p>

## Say “Hey Google, turn off light”

For a Magic Home light, link the light itself to Google Home. NixSync is not involved, and menu names may differ in your version.

1. In Magic Home Pro, add the light to your 2.4 GHz home Wi-Fi. The light’s own Wi-Fi has no internet, so Google cannot reach it there. A phone hotspot with mobile data can work while it is on.
2. Sign in to an account in Magic Home Pro. In Google Home, choose **Add → Link app or service**, search for **Magic Home WiFi** and sign in with the same account.
3. In Gemini, turn on **Google Home** under Connected Apps.
4. In NixSync, find the light again under **Connect lights** and save the voice group again, because its address will have changed.

## One-step Google commands in v3.1

Use these when the light is not linked to Google Home.

1. [Connect your lights](#first-connection), tap **Done**, then choose **Voice → Set up voice**.
2. Unlock your phone and say **“Hey Google, open Glow Off.”** Use **Glow On**, **Glow Dim** and **Glow Bright** the same way. NixSync stays closed and its mic stays off.
3. To say **“turn off light”** instead, open Google Home and choose **Automations → Add → Personal**. Use the starter **When I say to my assistant** with “turn off light”, then add the custom action “open Glow Off”. Routine support varies by region and assistant.

## Speech prompt

1. [Connect your lights](#first-connection), tap **Done**, then choose **Voice → Set up voice**. Turn on **Listen on open**.
2. Unlock your phone and try **“Hey Google, open NixSync.”** When Android shows the speech prompt, say **“blue at 40 percent”**, **“lights off”** or **“sunset”**.
3. To speak while the app is open, tap **Voice → Speak now**. Stop **Room mic** first. A power or colour command ends active sync.

Assistant or Gemini opens the app. Android’s speech service handles one English command at a time. Launch support varies by phone, and this feature does not pair lights with Google Home.

## First connection

1. Set up your light in its own app, enable local control if needed, then close that app. For Wi-Fi lights, join the same network, your phone hotspot or the controller’s direct Wi-Fi. Stay connected if Android warns that the network has no internet.
2. Open **Connect lights**. Choose **Find on Wi-Fi** or **Bluetooth**. If discovery misses a Wi-Fi device, choose its family under **Connect by IP**, enter its private IPv4 address and tap **Connect**.
3. Tap a result to add it. Connecting turns the group on in your saved colour. Tap **Test mint** to check that each device responds.
4. Tap **Add another light** to extend the group. Tap **Done** to start using it. Stop sync before changing the group. **Remove** disconnects one device and leaves its last colour in place.

## Supported controllers

| Controller | How to connect | Notes |
| --- | --- | --- |
| Magic Home Wi-Fi | Find on Wi-Fi or IP | RGB channels of models `0x04`, `0x06`, `0x07`, `0x08`, `0x25`, `0x33`. The app verifies the status packet before control. |
| WLED | Find on Wi-Fi or IP | Local JSON API on port 80. Applies to selected segments. Chase appears for a WLED-only group when each device reports multiple LEDs and the effect slot. |
| WiZ RGB | Find on Wi-Fi or IP | Enable local communication. Requires an RGB module. Low brightness may be limited. |
| Govee | Find on Wi-Fi or IP | Requires a model with **LAN Control** enabled. Close apps using UDP port 4002. |
| LIFX Colour | Find on Wi-Fi or IP | Standard LAN protocol on port 56700. Multi-zone lights receive a single colour. |
| Yeelight RGB | Find on Wi-Fi or IP | Requires LAN control, Music mode and a network that allows the light to connect back to your phone. |
| Shelly RGBW2 Gen 1 | IP only | Set Color mode first. Requires access to the local HTTP API without a password. |
| LEDnetWF | Bluetooth | Try the alternate colour format if needed. |
| ELK-BLEDOM | Bluetooth | Compatible DuoCo Strip models using FFF0/FFF3 or FFE5/FFE9. |
| Triones | Bluetooth | Compatible HappyLighting, LEDBLE and related FFD5/FFD9 models. |

V2 adds experimental profiles. Tests use simulated controllers. Firmware, radio coverage and network speed affect compatibility and timing. A discovery result alone does not confirm RGB support. Cloud-only lights, arbitrary Bluetooth devices and unlisted protocols cannot be controlled directly.

A four-wire **+ R G B** strip changes as one unit. A moving trail needs addressable hardware. Joining two different direct Wi-Fi access points at once generally won’t work. Set up both lights on the same router or hotspot instead.

## Choose a mode

| Mode | What it does |
| --- | --- |
| Colour | Drag the wheel, tap one of eight swatches or adjust brightness. **On** restores the saved colour. **Off** stops active sync. |
| Effects | Scroll through 22 effects. Adjust speed and brightness. A single Magic Home 0x33 can run twelve controller fades. Groups use phone effects. Keep NixSync open for phone effects such as Candle, Custom fade and Deep ocean. |
| Music | Choose **Device audio** for wired or Bluetooth earphones. Try one of ten effects, including Bass pulse and Stereo tint. Use **Room mic** for music on speakers. |
| Screen | **Dominant** follows a prominent colour while **Average** blends the scene. Choose transition speed and brightness, start sync, then share the app you want to watch. |

Music and Screen support **Start preview** before connecting a light.

Stop synchronization from the app or its notification.

## Troubleshooting

### The controller was found but won't connect

Check that the selected profile matches the light and that the local network allows communication between devices. Close the original lighting app and check the IP address again. Magic Home automatically retries a broken socket. If a Bluetooth device drops out, scan again.

### The audio meter stays flat

Some players block Android playback capture.

Try another track or player. A room mic needs audible speakers.

### The screen turns dark

Protected video can appear black during screen sharing.

Select a different video or check that the chosen app is visible.

Android may stop sharing when the phone locks.

### A fade has no effect

On a single Magic Home 0x33, choose **Run from phone** and leave NixSync visible. Other profiles automatically run the standard effects on the phone.

## Privacy

- Screen mode samples small frames in memory.
- Device audio uses Android playback capture.
- Room mic listens only when selected.
- NixSync processes music and screen samples in memory. It does not save or upload them.
- Android’s speech service may process voice audio online. NixSync does not store voice recordings or transcripts.
- Devices receive local discovery, status and lighting commands. Use a trusted local network.
- Preferences and saved light addresses stay on the phone. Voice commands use connected lights first. If none are connected, NixSync tries the saved group. Use **Voice → Forget group and disable voice launch** to clear the group.
- The optional **Glow** launcher icons can also be opened by other apps while your phone is unlocked.

## Build and test

Open the project root in Android Studio. The app code on `main` is v3.1.

### Requirements

- JDK 17
- Android SDK 35
- Build Tools 35.0.0
- Gradle 8.9

The repository does not include a Gradle wrapper.

Run this command to build the debug APK.

```sh
gradle :app:assembleDebug
```

The debug APK is written to this folder.

```text
app/build/outputs/apk/debug/
```

The signed APK linked above uses a separate signing key.

Android requires the same signing certificate for an in-place update. The private key is kept out of this repository.

### Testing

Run the standalone tests from the project root with a JDK and a POSIX shell.

```sh
sh test/run.sh
```

The standalone tests cover the following behaviour.

- English voice commands, brightness limits and saved group validation in v3.0
- Audio filtering
- Stereo mixing
- Screen colour sampling
- Effect generation
- Magic Home, Bluetooth and LAN packet formats
- HTTP replies, invalid responses and redirects
- Eight output queues with a deliberately blocked light
- Packet validation
- Recovery after a simulated controller closes its socket

Assistant launches, speech recognition, Android sharing prompts and controller firmware need device testing.

The screenshots above show the bundled interface with simulated controller data.

## References

- [Magic Home Wi-Fi protocol and model data](https://github.com/lightinglibs/flux_led)
- [LEDnetWF Bluetooth protocol](https://github.com/8none1/lednetwf_ble)
- [WLED JSON API](https://kno.wled.ge/interfaces/json-api/) and [effects](https://kno.wled.ge/features/effects/)
- [WiZ local protocol](https://github.com/sbidy/pywizlight)
- [Govee LAN API](https://app-h5.govee.com/user-manual/wlan-guide)
- [LIFX LAN packets](https://lan.developer.lifx.com/docs/encoding-a-packet)
- [Yeelight LAN specification](https://www.yeelight.com/download/Yeelight_Inter-Operation_Spec.pdf)
- [Shelly Gen 1 API](https://shelly-api-docs.shelly.cloud/gen1/)
- [ELK-BLEDOM format](https://github.com/muntahics/ELK-BLEDOM)
- [Triones command reference](https://github.com/madhead/saberlight/blob/master/protocols/Triones/protocol.md)
- [Android playback capture](https://developer.android.com/media/platform/av-capture)
- [Android media projection](https://developer.android.com/media/grow/media-projection)

## Support

If you find NixSync useful, consider giving this repository a star.

Found a bug or have a feature request?

[Report an issue](https://github.com/nizamparkerz/NixSync/issues)

## Developer

Developed by **Nizamudheen TP (Nix)**.

[GitHub Profile](https://github.com/nizamparkerz)

NixSync is an independent project and is not affiliated with the listed manufacturers.

---

<p align="center">
  <b>NixSync · Bring your lights to life.</b>
</p>
