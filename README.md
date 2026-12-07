# OggleBox

Your telly, but better. A pop-art home screen and IPTV player for Android TV (built for the Nvidia Shield).

Signs in to any Xtream Codes IPTV service with a server address, username and password, typed on the TV.
No logins are stored in this code.

## What it does

- **Start-up**: big cartoon eyes behind red glasses look round, then become the O's of OggleBox.
- **Home / Pop Wall**: carry on watching, new recordings and live favourites, with artwork printed in two inks.
- **Live TV**: every channel by group, guide info, instant channel list, favourites.
- **Films & Series**: your provider's library, resume where you stopped, next episode plays on.
- **Recording**: record what's on now, or a whole series. Saves to the Shield or a USB drive.
- **Multiview**: up to four channels, never more than your plan allows.
- **Tidy**: hide groups, Irish and UK first, dead channels tucked away.
- **The eyes**: the logo's eyes follow what you're on, doze when you leave it paused, and give the side-eye when a channel won't play.

## Install on the Shield

Every push to `main` builds the app on GitHub Actions and publishes it. The newest build is always at:

    https://github.com/<your-username>/ogglebox/releases/latest/download/ogglebox.apk

Type that into the **Downloader** app on the Shield to install or update.

## Build it yourself

Open in Android Studio, or run `gradle assembleRelease` with Gradle 8.9+ and JDK 17.

Fonts: Archivo Black, Bricolage Grotesque and Outfit (SIL Open Font License).
