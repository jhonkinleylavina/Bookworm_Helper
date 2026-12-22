# Bookworm Helper

Android overlay for Bookworm Adventures: reads the 4x4 tile board from the screen and lists the
longest words you can spell. It only suggests words; it never taps for you. No internet permission;
screen images are processed in memory and never saved.

## Install
Download [release/BookwormHelper.apk](release/BookwormHelper.apk) to the phone and open it (allow
installs from unknown sources), or run `adb install -r release/BookwormHelper.apk`. Android 8.0+.

## Use
1. Open Bookworm Helper, allow "display over other apps", tap **Start overlay** and share the **entire screen**.
2. Open the game and tap **Calibrate board**. Drag the corners so the red lines fall between the tiles, then **Save**.
   This is remembered for each screen orientation.
3. Suggestions refresh when the board changes, and stay put while you pick tiles for a word.

- Bubble: green = watching, grey = paused, red = capture ended (tap to restart). Tap it to rescan or reopen the panel.
- White words are common; grey ones under "Less common" are more likely to be refused by the game.
- If the game refuses a word, tap its ✕. It is never suggested again, unless you tap **Undo** or use
  **Restore hidden words** in the app. Uninstalling the app also forgets hidden words.
- Tap a letter in the panel to correct it. The shape is remembered. Orange letters are uncertain.
- Drag the panel by its title. Scanning pauses while the panel or bubble covers the board.

## Limits
- Android asks for screen-capture consent every session, and may end capture when the phone locks.
- The game's own dictionary is not available, so it may still refuse some words. Words come from the
  public-domain ENABLE list, split into common and rare using SCOWL ([notice](app/src/main/assets/THIRD_PARTY_NOTICES.txt)).
- Gem bonuses and letter values are not considered; each group is sorted by length only.
- Letter shapes come from the Cooper Black font. Another game or tile font needs corrections first.

## Develop
Needs the Android SDK and JDK 17+ (`JAVA_HOME` can point to Android Studio's `jbr` folder).

    ./gradlew testDebugUnitTest assembleDebug

The build output folder is not in Git. After a rebuild, refresh the downloadable copy:

    cp app/build/outputs/apk/debug/app-debug.apk release/BookwormHelper.apk

Unit tests read real boards cropped from `samples/`. `assembleDebugAndroidTest` builds a fake game
that shows those screenshots full screen, for trying the overlay without the game:

    adb shell am start -n com.bookwormhelper.test/com.bookwormhelper.fakegame.FakeGameActivity --ei index 0

`tools/make_templates.py` regenerates the letter shapes, and `tools/make_words.py` the word lists.
