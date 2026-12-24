
# NixSync | Magic Home RGB Music & Screen Sync

![Version](https://img.shields.io/badge/Version-1.2-blue)
![Android](https://img.shields.io/badge/Android-12%2B-green)
![Magic Home](https://img.shields.io/badge/Magic%20Home-Compatible-orange)
![GitHub Downloads](https://img.shields.io/github/downloads/nizamparkerz/NixSync/total)

**Turn your RGB LED strip into an immersive music and movie lighting experience.**

NixSync is an Android application designed for compatible Magic Home Wi-Fi RGB LED controllers. Synchronize your LED strip with music, movies, screen colours or your favourite lighting effects over your local network.

Developed by **Nizamudheen TP (Nix)**.

## 📥 Download

[Download NixSync v1.2](https://github.com/nizamparkerz/NixSync/releases/latest)

Download the APK from the release Assets section and install it on your Android device.

**Minimum requirement:** Android 12 or later.

## 📱 Screenshots

<p align="center">
  <img src="docs/colour.png" width="30%" alt="Magic Home RGB colour control">
  <img src="docs/music.png" width="30%" alt="Magic Home LED music synchronization">
  <img src="docs/screen.png" width="30%" alt="Magic Home screen and movie synchronization">
</p>

## ✨ Features

- Real-time music synchronization
- Screen colour and movie synchronization
- Device audio capture with wired and Bluetooth earphones
- Room microphone music detection
- Custom RGB colour wheel
- 22 lighting effects
- 10 music-reactive effects
- Adjustable brightness and transition speed
- Automatic Wi-Fi controller discovery
- Manual IP connection
- Local network and phone hotspot support
- Experimental LEDnetWF Bluetooth support
- Music and screen preview without connecting a light

## 🔌 Supported Controllers

NixSync primarily targets Magic Home Wi-Fi RGB controllers using model `0x33`.

Standard four-wire RGB LED strips change colour as a single unit. Individual LED animations and moving trails require addressable LED strips.

Compatibility with other Magic Home controller models is not guaranteed.

## 🚀 First Connection

1. Power on your LED controller.
2. Close the Magic Home application.
3. Connect to the controller's Wi-Fi or its existing local network.
4. If Android reports no internet access, keep the Wi-Fi connection active.
5. Open NixSync.
6. Select **Connect strip → Find on Wi-Fi**.
7. Choose your LED controller.
8. Use **Test mint** to verify the connection.
9. Tap **Done**.

If automatic discovery fails, use **Connect by IP** and enter the controller's local IP address.

Connecting restores your saved colour.

## 🎨 Lighting Modes

| Mode | Description |
| --- | --- |
| Colour | RGB colour wheel, eight colour swatches, brightness and power control. |
| Effects | 22 lighting effects with adjustable speed and brightness. |
| Music | 10 audio-reactive effects, including Bass pulse and Stereo tint. |
| Screen | Synchronize LED colours with movies, videos and screen content. |

### Colour Mode

Choose a custom RGB colour, select a preset or adjust brightness.

**On** restores your saved colour. **Off** stops active synchronization.

### Effects Mode

Choose from 22 lighting effects.

Twelve fades can run directly on the controller. Phone-generated effects such as Candle, Custom fade and Deep ocean require NixSync to remain open.

### Music Mode

Choose between:

- **Device audio:** Capture supported internal audio while using wired or Bluetooth earphones.
- **Room mic:** React to music playing through speakers.

Some Android media applications may restrict internal audio capture.

### Screen Mode

- **Dominant:** Follows a prominent screen colour.
- **Average:** Blends the colours of the scene.

Adjust brightness and transition speed, start synchronization and select the application you want to share.

Music and Screen modes support **Start preview** without connecting an LED controller.

Stop synchronization from the application or its notification.

## 🛠️ Troubleshooting

### Controller found but not connecting

Close Magic Home and confirm that your phone and controller can communicate over Wi-Fi.

NixSync checks the controller model and retries after a broken socket.

If the controller's IP address changes, discover it again.

### Audio meter not responding

Some media players block Android playback capture.

Try another track or application. Alternatively, use Room mic with audible speakers.

### Screen synchronization appears black

Protected video content may appear black during Android screen sharing.

Try another video or application. Screen sharing may also stop when your phone locks.

### Lighting effects not working

Select **Run from phone** and keep NixSync visible.

## 🔒 Privacy

- Screen frames are sampled in memory.
- Internal audio uses Android playback capture.
- Microphone access is used only when Room mic is selected.
- Audio recordings and screen images are not saved or uploaded.
- The LED controller receives lighting commands.
- Control preferences and the last working IP address are stored locally.

## 💻 Build from Source

Open the repository root in Android Studio.

### Requirements

- JDK 17
- Android SDK 35
- Android Build Tools 35.0.0
- Gradle 8.9

The repository does not include a Gradle wrapper.

Build the debug APK:

```sh
gradle :app:assembleDebug
```

Output location:

```text
app/build/outputs/apk/debug/
```

The signed release uses a separate signing key. Android requires matching signing certificates for in-place application updates.

The private signing key is not included in the repository.

## 🧪 Testing

Run the standalone tests using a JDK and POSIX shell:

```sh
sh test/run.sh
```

Tests cover:

- Audio filtering
- Stereo mixing
- Screen colour sampling
- Lighting effect generation
- Packet validation
- Controller connection recovery

Android screen-sharing permissions and controller firmware compatibility require physical device testing.

The screenshots show the bundled interface using simulated controller data.

## 📚 References

- [Magic Home Wi-Fi protocol](https://github.com/lightinglibs/flux_led)
- [LEDnetWF Bluetooth protocol](https://github.com/8none1/lednetwf_ble)
- [Android playback capture](https://developer.android.com/media/platform/av-capture)
- [Android media projection](https://developer.android.com/media/grow/media-projection)

## ⭐ Support

If you find NixSync useful, consider starring this repository.

Report bugs and suggest improvements through [GitHub Issues](https://github.com/nizamparkerz/NixSync/issues).

## 👨‍💻 Developer

**Nizamudheen TP (Nix)**

[GitHub Profile](https://github.com/nizamparkerz)

NixSync is an independent project and is not affiliated with Magic Home.

---

Magic Home RGB LED Controller | Android Music Sync | Wi-Fi LED Strip | Screen Sync | Audio Reactive Lighting | RGB Controller
