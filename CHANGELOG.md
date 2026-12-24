# NixSync changelog

[All releases](https://github.com/nizamparkerz/NixSync/releases) · [Setup guide](README.md#first-connection)

Each release includes a signed APK for Android 12 or later. If you download the installer ZIP, extract it and open the APK inside.

## [v3.0](https://github.com/nizamparkerz/NixSync/releases/tag/v3.0) · Voice control

- Open **Voice → Speak now** to change power, colour, brightness or effects with one English command. Try “warm white”, “blue at 40 percent”, “candle” or “stop sync”.
- Choose **Set up voice** to save the current lights and enable **Listen on open**. With your phone unlocked, try “Hey Google, open NixSync”. Wait for Android’s speech prompt, then say your command.
- Voice commands use the connected group first. If no lights are connected, NixSync tries to reconnect to the saved group. Asking for “lights off” skips the usual start colour.
- Enable optional **Nix On** and **Nix Off** launcher icons for quick power control. Other apps can open these icons while the phone is unlocked.

Assistant and Gemini launch support varies by device. Speech recognition runs through Android’s speech service, which may use the internet. This release does not add Google Home pairing.

[Voice settings](https://github.com/nizamparkerz/NixSync/blob/v3.0/docs/voice.png) · [Source](https://github.com/nizamparkerz/NixSync/tree/v3.0)

## [v2.0](https://github.com/nizamparkerz/NixSync/releases/tag/v2.0) · Multi-light sync

- Group up to eight Wi-Fi and Bluetooth lights. Control power, colour, brightness, music and screen sync together.
- Added profiles for WLED, WiZ RGB, Govee LAN, LIFX Colour, Yeelight RGB and Shelly RGBW2 Gen 1, alongside Magic Home.
- Added Bluetooth support for compatible LEDnetWF, ELK-BLEDOM and Triones controllers.
- Gave each light its own output queue so a slow controller can skip frames without holding up the others.
- Added Chase for compatible addressable WLED strips.

## [v1.2](https://github.com/nizamparkerz/NixSync/releases/tag/v1.2) · Magic Home

- Control a Magic Home RGB light over local Wi-Fi. Choose a colour, adjust brightness and switch the light on or off.
- Sync with device audio, including playback through earphones, or use the room microphone.
- Match the light to a movie with average or dominant screen colours.
