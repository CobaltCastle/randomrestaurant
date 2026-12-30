# Random Restaurant
An Android app to solve the "I don't know, where do you want to eat" issue my wife and I sonetimes have.

The app starts empty: open settings (top right) to add your categories and restaurants.

The switch at the top of the main screen has two sides. **Location** has a tile for each category (like a part of town). **Cuisine** has a tile for each cuisine among your visible restaurants, gathered from all categories. The **I'm Feeling Lucky** button at the bottom picks from every category that isn't hidden. Tap a tile and the app shuffles through the names, then suggests a random restaurant there. It never suggests the same place twice in a row. For the picked restaurant you get:

+ **Directions**, which opens Google Maps with directions to it.
+ **Menu**, which opens a Google search for its menu.
+ **Hours** for today, from Google (needs a Places API key, see below). Tap them to see the whole week.

With a Google Places API key, the app only picks restaurants that are open now or open within 30 minutes. You can change the minutes, or turn this off, in settings.

Tap the settings button in the top right to:

+ Add new categories, and rename or delete them. Each category has an area (like "Columbus, OH") that's added to Google searches so the nearby restaurant is found.
+ Pick the color of each category's button and its text (choose Edit in the category's menu), and of the I'm Feeling Lucky button. Tap a color to open a color wheel: the ring sets the hue and the triangle the shade, or type hex or RGB values.
+ Hide a category so its button doesn't show on the main screen, without losing its restaurants.
+ Reorder the category tiles by dragging their handles.
+ Add or remove restaurants in each category, each with an optional cuisine. Tap a restaurant to rename it or change its cuisine. With a Places API key, adding a restaurant shows Google's matches near the category's area with their addresses, so you can tap the right one (for example, which McDonald's). Its cuisine is filled in from Google if you didn't type one. The pin next to an older restaurant confirms its address the same way.

### Keeping your data
Every change is saved on the phone in the shared Documents folder, as `Documents/RandomRestaurant/random-restaurant.json`. App updates never remove your data, and that file also stays when you uninstall the app.

After a reinstall the app looks there first. Android 11 and newer don't let a reinstalled app open files from its earlier install until you say so, so the app asks you to approve the folder once: tap **Continue**, **Use this folder**, then **Allow**. (Android 10 and older ask for storage access instead.) If there's no file there, you can pick one from somewhere else or start fresh.

To load a file from anywhere else later, go to **Settings > Saved file > Load from a file**. It's copied to the Documents folder, and changes are saved there, not to the file you picked.

## Get the APK
Publish a release on GitHub with a tag like `v1.0.5`. The **Android build** GitHub Action builds the app and attaches `random-restaurants.apk` to that release (it takes a few minutes), and the app's version shows as 1.0.5. Download it from the **Releases** page and install it on your phone (you may need to allow installs from unknown sources).

Every other push also builds the app: open the run under the repository's **Actions** tab and download the `random-restaurants` artifact, which contains `random-restaurants.apk`.

All builds are signed with the same key (`debug.keystore` in the repo), so a new version installs over the old one and keeps your data.

## Opening hours (Google Places API key)
Hours come from the Google Places API, which needs an API key:

1. In the [Google Cloud console](https://console.cloud.google.com/), create a project, turn on billing, and enable **Places API (New)**.
2. Create an API key. Restrict it to **Places API (New)**, and preferably to Android apps with package `com.randomrestaurant.app`.
3. Give the key to the build:
   + For the GitHub build, add it as a repository secret named `PLACES_API_KEY` (Settings > Secrets and variables > Actions).
   + For a local build, add `PLACES_API_KEY=your-key` to `local.properties`.

Hours are remembered for 24 hours in `Documents/RandomRestaurant/cached-hours.json`, so Google is asked at most once a day per restaurant. If Google can't be reached or the key is out of uses for the day, the app uses the last hours it got, however old.

Without a key the app works as before and shows a note where the hours would be.

## Build it yourself
Open the project in Android Studio and press Run, or from the command line:

```
./gradlew assembleDebug
```

The APK is written to _app/build/outputs/apk/debug/app-debug.apk_.
