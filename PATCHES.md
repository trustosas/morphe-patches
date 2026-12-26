# Patches

> Generated from `patches-list.json` — **v1.7.0-dev.3** (`dev`) · **12 patches** across **4 apps** · back to [README](README.md)

---

## Just (Video) Player (com.brouken.player)

| Patch | Details |
|---|---|
| **Fix Vorbis cover art with lowercase tags** | Vorbis comment names are case-insensitive, but the player only recognises the cover art tag (METADATA_BLOCK_PICTURE) in capitals. Files tagged "metadata_block_picture" (lowercase) showed no cover art. Makes that comparison ignore case. |
| **Open in Just Player share target** | Adds an "Open in" entry to the Android share sheet so a video or audio file shared from another app (Gallery, Files, Telegram, ...) plays in Just Player. |
| **Use title tag instead of filename** | Reads the title from the media's embedded tags instead of forcing the filename, so media session consumers such as scrobblers get the real track title. |

---

## Niagara Launcher (bitpit.launcher)

**Supported versions:** `1.16.41`

| Patch | Details |
|---|---|
| **Niagara weather bridge debug log** | Writes a timeline of the weather bridge (pulls, binds, refreshes, applied data) to weather_bridge.log in the app's external files folder. For troubleshooting only: leave it off otherwise, the log costs time and storage. |
| **Open WeatherMaster** | Opens WeatherMaster instead of OpenWeather when long-pressing the hourly weather strip. WeatherMaster must be installed.<br><sub>Options: WeatherMaster package</sub> |
| **WeatherMaster weather source** | Takes the at-a-glance weather from the patched WeatherMaster app instead of Niagara's own weather service, so no Niagara account is needed. Niagara pulls when the agenda is tapped and whenever WeatherMaster broadcasts new data. Requires the "WeatherMaster weather broadcast" patch applied to WeatherMaster. |

---

## WeatherMaster (com.pranshulgg.weather_master_app)

**Supported versions:** `3.11.1`

| Patch | Details |
|---|---|
| **Mute background update failures** | Creates WeatherMaster's "Background update failed" notification channel turned off. It can be turned back on in the system notification settings. |
| **WeatherMaster weather bridge debug log** | Writes a timeline of the weather bridge (publishes, binds, refresh requests, update worker states and failures) to weather_bridge.log in the app's external files folder. For troubleshooting only: leave it off otherwise, the log costs time and storage. |
| **WeatherMaster weather broadcast** | Shares the default location's weather with the patched Niagara Launcher. After every refresh (background updates and in-app) a broadcast tells Niagara there is new data, and Niagara pulls it over an AIDL service. Requires the "WeatherMaster weather source" patch applied to Niagara Launcher. |

---

## WeatherMaster (Play Store) (com.pranshulgg.weather_master)

**Supported versions:** `3.11.1`

| Patch | Details |
|---|---|
| **Mute background update failures** | Creates WeatherMaster's "Background update failed" notification channel turned off. It can be turned back on in the system notification settings. |
| **WeatherMaster weather bridge debug log** | Writes a timeline of the weather bridge (publishes, binds, refresh requests, update worker states and failures) to weather_bridge.log in the app's external files folder. For troubleshooting only: leave it off otherwise, the log costs time and storage. |
| **WeatherMaster weather broadcast** | Shares the default location's weather with the patched Niagara Launcher. After every refresh (background updates and in-app) a broadcast tells Niagara there is new data, and Niagara pulls it over an AIDL service. Requires the "WeatherMaster weather source" patch applied to Niagara Launcher. |

---
