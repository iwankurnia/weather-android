# Weather 1.1: accurate weather anywhere, and detail sheets

Agreed with Iwan on 2026-11-29. This updates the [original design](2026-11-01-weather-app-design.md), replacing its "Data sources" section and the Jakarta-only assumptions.

## Why

- **Inaccurate:** Iwan finds today's temperature, rain timing and condition all off. "Now" is guessed between 3-hour BMKG steps, and the forecast row moves in 3-hour blocks.
- **Jakarta only:** BMKG only covers the 1,508 Jabodetabek kelurahan in the bundled list. Times are pinned to `Asia/Jakarta` throughout, so in Tokyo or London "now", the hours, day/night and the background are all wrong.

## Data, worldwide

| What | Source | How |
|---|---|---|
| Forecast: hourly for 10 days, plus 15-minute data where available | **Open-Meteo**, five models in one call: `best_match`, `ecmwf_ifs025`, `gfs_seamless`, `icon_seamless`, `jma_seamless` | For each hour, the **median** of the models that have a value. The condition is the most common one, with `best_match` breaking ties. Wind direction is a speed-weighted vector average. Sunrise and sunset come from the first model that has them. |
| "Now" | **METAR** from the nearest airport (`aviationweather.gov/api/data/metar`, free, no key) | Used when the station is within 25 km and the report is under 90 minutes old. It sets the current temperature, humidity (from the dew point), wind and condition. The difference between the station and the model temperature fades linearly to zero over the next 3 hours. Otherwise, Open-Meteo's `current` blend. |
| Rain in the next hour | Open-Meteo `minutely_15` precipitation (median of the models) | "Rain starting in about 20 minutes" when rain starts within 2 hours. It comes from the radar-assimilated short-range models in Europe and North America, and is interpolated from hourly data elsewhere. |
| Air quality | Unchanged: WAQI station, falling back to Open-Meteo CAMS | Release APKs carry no WAQI token, so they show the modelled reading. |
| Area name | Unchanged: Android `Geocoder` | Works anywhere. |
| Time zone | Open-Meteo `timezone=auto` | The returned zone is stored on `Place` and used for "now", the hours, day/night, the sun arc, the widgets and "Today". |

- **Removed:** BMKG (client, parser, throttle, cache entries, condition codes), the kelurahan list and `tools/build_kelurahan.py`.
  - **Why:** its 3-hour steps and coarse conditions were part of the inaccuracy, and it can never work outside Indonesia.
  - **What would bring it back:** if the model blend turns out measurably worse than BMKG in Jakarta.
- **Radar was considered and dropped.** RainViewer's free API no longer serves forecast frames: on 2026-11-29 it returned 13 past frames and 0 for the next 30 minutes.
- **Forecast row:** hourly pills for the next 24 hours, like iOS Weather, instead of 3-hour steps.
- **Units:** °C and km/h, unless the phone's regional preference explicitly asks for Fahrenheit (Settings → Regional preferences → Temperature), which gives °F and mph. The language alone never switches units, because many phones in Indonesia run English (United States), whose default is Fahrenheit. Found in the end-to-end test. Rain is always in mm.
- **Credits line:** "Updated hh:mm · Weather: Open-Meteo.com · Observations: NOAA (WIHH) · Air quality: WAQI". The observations credit appears only when a station was used.

## Detail sheets (like iOS)

Tapping any of the six tiles opens a full-height Material 3 bottom sheet: UV, Air quality, Humidity, Wind, Rainfall, Sun. So does the hourly row (Conditions, today) or a day in the 10-day list (Conditions, that day). Each sheet has:
- a 10-day strip to switch day
- the day's headline value
- a hand-drawn hour-by-hour chart (Compose Canvas, no chart library)
- a daily summary
- an "About" card

Layout: **A** from `mockups/detail-sheets.html` (Iwan's choice, 2026-11-29). It has a day strip, the headline, an "Hour by hour" chart card, a daily summary card and an "About" card. Hourly US AQI (5 days, CAMS) is added to the Open-Meteo air request for the Air quality sheet.

## Saved places (like iOS)

- **Pages:** each place is a page you swipe between on the main screen. Current location comes first (marked with a location arrow), then the saved places in your order, with page dots at the bottom.
- **Places screen:** opened from a list button in the top bar. It has a search field, then one card per place showing local time, condition, temperature and high/low, tinted to that place's weather. You can add, reorder and remove places. Current location can't be removed. Tapping a card jumps to its page.
- **Search:** Open-Meteo's geocoding API (`geocoding-api.open-meteo.com/v1/search`, free, no key, worldwide). Results look like "Bandung · West Java, Indonesia". Tapping a result opens a preview with Add and Cancel.
- **Location refused:** the current-location page asks for permission, and saved places still work.
- **Widgets follow the app (Iwan's choice):** they show whichever place was last open in the app. The background refresh fetches that place: the phone's location for current location, the stored coordinates for a saved place.
- **Storage:** the list of places is one small JSON file with name, region, coordinates and order. The last snapshot is cached per place, so swiping between pages shows weather straight away and refreshes in the background.

## Colours follow Android (Iwan's choice, 2026-11-30)

- **Material You on the weather pages.** Cards, pills, chips, tiles, the 10-day rows and the credits line now take the phone's own colour scheme (wallpaper colours), in light or dark tones to match the system setting. Sheets, Places, the state screens and the widgets already did. The sky and the text drawn straight on it still follow the weather and the time of day, as before.
- **Light cards on a night sky** are expected in light mode, and dark cards on a day sky in dark mode.
- **Light-surface icons.** On light cards, the forecast pills and 10-day rows use darker variants of the weather icons (`wx_*_onlight`). These have the same shapes, with darker clouds, moon and haze lines, because the white clouds disappeared on light surfaces.
- **Slightly see-through cards** (70% opaque, `CARD_ALPHA`; first 88%, then more transparent at Iwan's request so cards blend with the sky in light and dark), so the weather behind shows faintly. This replaces the solid cards from the UI audit fix; the gaps between 10-day rows show the sky again to match. The pull-to-refresh disc stays solid.

## App icon

**Current (Iwan approved, 2026-11-30, "Yes, roll out"):** one set for Files, Gallery, Weather and Music, drawn to sit with the phone's own icons.

- A white circle with one bold glyph, a gradient from the top left, and a faint tinted shadow 1.6 units below.
- Weather's glyph is a deep-blue cloud (#6EC6FF → #1663EE) in front of the family's 12-lobe cookie sun (#FFD91A → #FF8500).
- **Themed icon:** the cloud is solid; the sun is at 55%.
- **Source:** `docs/design/icon-2026-11/icons.py` in files-android (commit 639643f). Edit the script there, not the generated drawables.
- **Files:** `res/drawable/ic_launcher_{background,foreground,monochrome}.xml`. `mipmap-anydpi/ic_launcher.xml` is unchanged.

**Before (2.0.7 and earlier):** "Heat haze" (concept 2 of `mockups/app-icon-concepts.html`).

- A pastel cookie half-sun with coral rays over two haze waves, on a pale sky #E4F3FF.
- Flat fills.
- The same offset shadow as the gallery's icon.

## Checks

- **Unit tests:** the blend (median, mode, ties, nulls, missing models), METAR parsing and its station correction with the fade, time zones (Jakarta, Tokyo, London across midnight), units, and the next-hour rain line.
- **Emulator:** location set to Jakarta, Tokyo and London. The background, hours, sun arc, widgets and "Today" should be local and plausible.
- **Shipped** as 1.1.5 on 2026-11-30, then renamed **Weather 2** (2.0.6) the same day at Iwan's request.
