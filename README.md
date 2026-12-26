# Graphy Weather

![Graphy Weather](docs/screenshot.png)

Fork of [AF Wind Widget](https://github.com/auborddulit/AF-Wind-Widget)
(itself a fork of [AF Weather Widget](https://github.com/Gitsaibot/AF-Weather-Widget)):
a compact graphical weather widget for Android showing **temperature, rain,
mean wind and gusts**, with the **KMI / IRM** (Royal Meteorological Institute
of Belgium) as an additional data source.
**The modifications of this fork are entirely written by Claude AI**,
since I have no experience programming for Android.

## What this fork adds

- **KMI / IRM data source** (settings → Update settings → Data source): hourly
  temperature, precipitation, mean wind and gusts for Belgium, the Netherlands
  and Luxembourg, from the `getForecasts` operation of the KMI app API
  ([documentation](https://github.com/jdejaegh/irm-kmi-api/wiki/API-documentation)).
- **KMI city search**: the "Add location" dialog can search the KMI city list
  (`searchCities`). The KMI city code is stored with the location and used for
  the forecast; coordinates (needed for sunrise/sunset) are looked up with
  Open-Meteo geocoding. Locations found with the worldwide search also work
  with KMI (forecast by coordinates) as long as they are in the Benelux.
- **Graph length = available forecast**: the graph shows all the hourly
  forecast the source provides, up to 48 hours (KMI and Open-Meteo: 48 h).
- **Scrollable graph**: setting *Appearance → Graph → Width of one hour*
  (default 16 dp). When the forecast is wider than the widget, tap the
  **left / right edge** of the widget to scroll back / forward (small arrows
  show where more is available); the middle still opens the settings. The
  graph returns to the current hour at the next automatic update after
  10 minutes. "Fit to widget" restores the original behaviour.
  (Android home-screen widgets cannot scroll horizontally with a swipe, so
  scrolling is done with taps; the redraw uses the stored forecast, no
  download.)

Everything else is unchanged from AF Wind Widget: wind/gust dots with a strong
wind threshold, feels-like and cloud veil (Open-Meteo), several icon styles,
moon phases, settings backup.

KMI gives no humidity, feels-like temperature or cloud cover: with KMI these
parts of the widget are simply not drawn.

## Licences

Code: CC0 1.0 (see [`LICENSE`](LICENSE)), except `MultiKey.java` and
`Pair.java` (Apache 2.0). Icons: MET Norway/Yr (MIT), Meteocons (MIT),
Material Symbols (Apache 2.0). Libraries: AndroidX, Material Components and
Gson (Apache 2.0). Weather data: Open-Meteo (CC BY 4.0), MET Norway
(CC BY 4.0 / NLOD 2.0), KMI/IRM (© KMI/IRM, not open data).

This app is not affiliated with or endorsed by KMI/IRM, Météo-France,
Open-Meteo or MET Norway.
