# NixSync

Match a Magic Home RGB strip to a film, music or a colour you choose. NixSync runs on Android 12 and later, and sends commands over your local network.

**Version 1.2** · [Download APK](downloads/NixSync-1.2.apk?raw=true) · [ZIP installer](downloads/NixSync-1.2-Installer.zip?raw=true) · [SHA-256 checksums](downloads/SHA256SUMS)

<p>
  <img src="docs/colour.png" width="30%" alt="Colour wheel with brightness and power controls">
  <img src="docs/music.png" width="30%" alt="Music controls for device audio and earphones">
  <img src="docs/screen.png" width="30%" alt="Screen glow in Average mode">
</p>

## First connection

1. Power the controller and close Magic Home. Join the controller’s Wi-Fi, or use the network or phone hotspot it already knows. Keep the direct Wi-Fi connection if Android warns that it has no internet access.
2. Open **Connect strip → Find on Wi-Fi** and choose the controller. If discovery fails, enter its local IP address under **Connect by IP**.
3. Connecting turns the light on in your saved colour. Use **Test mint** to confirm control, then tap **Done**.

The Wi-Fi protocol targets Magic Home model `0x33`. The four-wire RGB strip changes colour as one unit. Moving trails require an addressable strip. The app includes experimental Bluetooth support for LEDnetWF-style controllers.

## Choose a mode

| Mode | What it does |
| --- | --- |
| Colour | Drag the wheel, tap one of eight swatches or adjust brightness. **On** restores the saved colour. **Off** stops active sync. |
| Effects | Scroll through 22 effects. Adjust speed and brightness. Twelve fades can run on the controller. Keep NixSync open for phone effects such as Candle, Custom fade and Deep ocean. |
| Music | Choose **Device audio** for wired or Bluetooth earphones. Try one of ten effects, including Bass pulse and Stereo tint. Use **Room mic** for music on speakers. |
| Screen | **Dominant** follows a prominent colour while **Average** blends the scene. Choose transition speed and brightness, start sync, then share the app you want to watch. |

Music and Screen support **Start preview** before connecting a light. Stop from the app or its notification.

## Troubleshooting

- **The controller was found but won’t connect.** Close Magic Home and make sure the phone can still reach the light over Wi-Fi. The app checks the model on connection and retries after a broken socket. If the IP changes, find the strip again.
- **The audio meter stays flat.** Some players block Android playback capture. Try another track or player. A room mic needs audible speakers.
- **The screen turns dark.** Protected video can appear black to screen sharing. Select a different video or check that the chosen app is visible. Android may stop sharing when the phone locks.
- **A fade has no effect.** Choose **Run from phone** and leave NixSync visible.

## Privacy

Screen mode samples small frames in memory. Device audio uses Android playback capture. Room mic listens only when selected. Audio and screen images are never saved or uploaded. The strip receives light commands. The app remembers control preferences and the last working IP on the phone. This personal build includes a controller suffix as a pairing hint.

## Build and test

Open the repository root in Android Studio. Use JDK 17, Android SDK 35, Build Tools 35.0.0 and an installed Gradle 8.9. The repository does not include a Gradle wrapper.

```sh
gradle :app:assembleDebug
```

The debug APK appears in `app/build/outputs/apk/debug/`. The signed installer under `downloads/` uses a separate signing key. Android requires the same signing certificate for an in-place update. The private key is kept out of this repository.

Run the standalone tests from the project root with a JDK and a POSIX shell.

```sh
sh test/run.sh
```

These checks exercise audio filtering and stereo mixing, screen colour sampling, effect generation, packet validation and recovery after a simulated controller closes its socket. Android sharing prompts and controller firmware need device testing. The screenshots above show the bundled interface with simulated controller data.

## References

- [Magic Home Wi-Fi protocol and model data](https://github.com/lightinglibs/flux_led)
- [LEDnetWF Bluetooth protocol](https://github.com/8none1/lednetwf_ble)
- [Android playback capture](https://developer.android.com/media/platform/av-capture)
- [Android media projection](https://developer.android.com/media/grow/media-projection)
