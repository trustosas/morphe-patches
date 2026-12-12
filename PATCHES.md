# Patches

> Generated from `patches-list.json` — **v1.0.0-dev.1** (`dev`) · **4 patches** across **4 apps** · back to [README](README.md)

---

## Niagara Launcher (bitpit.launcher)

**Supported versions:** `1.16.41`

| Patch | Details |
|---|---|
| **WeatherMaster weather source** | Takes the at-a-glance weather from the patched WeatherMaster app instead of Niagara's own weather service, so no Niagara account is needed. Niagara pulls when the agenda is tapped and whenever WeatherMaster broadcasts new data. Requires the "WeatherMaster weather broadcast" patch applied to WeatherMaster. |

---

## WeatherMaster (com.pranshulgg.weather_master_app)

**Supported versions:** `3.11.1`

| Patch | Details |
|---|---|
| **WeatherMaster weather broadcast** | Shares the default location's weather with the patched Niagara Launcher. After every refresh (background updates and in-app) a broadcast tells Niagara there is new data, and Niagara pulls it over an AIDL service. Requires the "WeatherMaster weather source" patch applied to Niagara Launcher. |

---

## WeatherMaster (Play Store) (com.pranshulgg.weather_master)

**Supported versions:** `3.11.1`

| Patch | Details |
|---|---|
| **WeatherMaster weather broadcast** | Shares the default location's weather with the patched Niagara Launcher. After every refresh (background updates and in-app) a broadcast tells Niagara there is new data, and Niagara pulls it over an AIDL service. Requires the "WeatherMaster weather source" patch applied to Niagara Launcher. |

---

## XYZ app (com.example.app)

**Supported versions:** `2.0.0` `1.0.2`

| Patch | Details |
|---|---|
| **Example Patch** | Example patch to start with. |

---
