Weather {{version}}: Weather 2. Accurate weather anywhere in the world, saved places, details for every tile, and a new look that follows Android.

Weather 2 is the worldwide rebuild that first shipped as 1.1.5, now under its own version number. If you already have 1.1.5, the app is the same; releases now come with written notes like these.

## New
- **Works anywhere.** Hours, sunrise, sunset and day and night now use each place's own time zone, so the forecast is local wherever you are. The Jakarta-only BMKG forecast has been replaced.
- **A more accurate forecast.** Each hour is the middle value of five weather models (ECMWF, GFS, ICON, JMA and the best local one), which is usually closer than any single model.
- **Real readings for "now".** When an airport is within 25 km, its latest report sets the current temperature, humidity, wind and sky, and nudges the next three hours. The line at the bottom names the station, for example "Observations: NOAA (WIHH)".
- **Rain in the next two hours.** When rain is close, the summary says "Rain starting in about 20 minutes" or "Rain stopping in about 45 minutes".
- **Saved places.**
  - Swipe between My location and the places you save; the dots at the bottom show where you are.
  - Tap the list button for Places: search any city or airport, preview it, then tap Add.
  - Tap the pencil to reorder places or remove them. A removed place can be brought back with Undo.
  - Your widgets show whichever place you looked at last.
- **Details for every tile.** Tap UV index, Air quality, Humidity, Wind, Rainfall or Sunrise/Sunset, the hourly row or a day in the 10-day list.
  - Each opens a sheet with the next 10 days to pick from, an hour-by-hour chart, a summary of the day and a short explanation.
  - Sunrise/Sunset adds first and last light, day length and how much it changed since yesterday.
- **A new icon.** A cookie-shaped sun over heat haze on a pale sky. On Android 13 and later, the themed version takes your wallpaper colours.

## Changed
- **Colours follow Android.** Cards, pills and buttons take your wallpaper colours and follow light or dark mode. They are slightly see-through, so the weather behind shows. The sky still shows the weather and the time of day.
- **The hourly row shows every hour** for the next 24 hours, instead of every three hours.
- **Units:** °F and mph only when you choose Fahrenheit in Settings → System → Languages → Regional preferences. Otherwise °C and km/h.
- **Widget previews:** the widget picker shows what each widget looks like. The widget settings sheet shows its preview on its own panel instead of over your home screen.

## Fixed
- **Widgets refresh on their own after an update.** Before, they could show a blank or "Updating…" card until you opened the app.
- **No more "Rain likely now" under a clear sky.** The rain icons in the hourly row now agree with the summary.
- **Larger text no longer breaks labels.** "Today" and "modelled" stay on one line, and nothing shows through under the clock when you scroll.
- **Location refused:** the app says so, shows your last known place, and offers an Allow button.
- **Landscape and tablets** keep phone proportions instead of stretching across the screen.

## Updating
- Coming from 1.1.5: nothing changes in the app apart from the version number.
- Install `weather-{{version}}.apk` from this release over the previous version. Your widgets stay.
- The first time you open it, the app fetches fresh weather, because the saved forecast format changed.
- Air quality shows the modelled reading in release builds.
