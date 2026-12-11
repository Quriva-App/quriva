**English** · [Bahasa Indonesia](README.id.md)

![Quriva: your daily Qur'an companion](docs/readme-cover.png)

**[Download the Android APK][release]** · **[Support via Ko-fi][kofi]** · [Report an issue][issues]

# Quriva for Android

Read the Qur'an with the bundled Kemenag RI translation or choose an English translation in the player, listen to your favorite reciters, and pick up where you left off. Quriva is a free, open-source Android app. The Arabic text of all 114 surahs is bundled, so you can start reading without downloading anything else.

[Install](#install-quriva) · [Reading guide](#reading-guide) · [Offline access](#offline-access) · [Daily worship](#daily-worship) · [Sources](#sources) · [For developers](#for-developers)

## Install Quriva

1. On a device running **Android 7.0 or newer**, open the [official releases page][release]. Choose the latest stable release and download the **`.apk`** file from **Assets**. You can also read the [Quriva 5.0 release notes][release-notes].
2. Open the APK from your downloads. If Android asks, allow installs from the app you used to open the file.
3. Open **Quriva**. Tap the reading card on Home to start from Al-Fatihah or continue from your last verse.

| Already using… | How to update |
| :--- | :--- |
| A stable Quriva release before 5.0 (`com.quriva.app`) | Install the 5.0 APK or newer from the releases page without uninstalling the app. Starting with 5.0, Quriva checks for updates at `Quriva-App/quriva`. |
| Quriva Dev (`com.quriva.app.dev`) | You can install the stable release alongside Dev. They keep settings and progress separately. |

Prayer times use the city you select and do not require location permission. The **Display over other apps** permission is only needed if you enable the floating player controls (Dynamic Island).

## Reading guide

### Find and save verses

In **Search**, enter a reference like `2:255`, a snippet of Arabic text, or a word from the bundled Indonesian translation. To read in order, open **Read** and choose from 114 surahs, 30 juz, or 604 mushaf pages. You can also browse hizb, rub, and manzil divisions. When reading without audio, scroll past the end of Al-Fatihah (1:7) to continue into Al-Baqarah (2:1) without starting the player.

Bookmark a verse to return to it easily, or write a private note. You can adjust the Arabic text size, hide the translation for focused reading, and enable optional color-coded tajweed with a built-in guide and short quiz.

### Choose a reciter and recording

In **Home → See all**, search for a reciter's name or type `Quranify`. Open their profile, choose **Play recitation**, or tap **About this reciter** to read the biography and available links. If a reciter appears in both Quranify and Way2Quran, choose the profile with the provider you want to hear.

**Why does Next sometimes skip surahs?** The player follows the recording list of the selected edition. For example, [Jaber Al Qaytan][jaber]'s edition has 18 recordings: after Al-Baqarah (2), the next recording is Al-Anfal (8). If audio is paused, Previous and Next in the player and Dynamic Island keep it paused.

Use **Repeat surah** to hear the same recording again, or let the player continue to the end of the edition. The player offers **Cover** and **Verses** views. When a recording includes verse timings, the current verse is highlighted, its translation is shown, and you can tap a verse to play from there. Use **Follow/Free** to control automatic scrolling, adjust playback speed from 0.75x to 2x, and choose additional translations, including English, in the player settings. You can also pick a player backdrop: sand dunes, a lake, or a forest, all available offline.

### Review memorization

In **Memorization & Murajaah**, choose a verse range, hide the Arabic text or translation, and try to recite from memory. Reveal the answer to compare. Mark passages that need review and see the **Review today** list on your next session.

## Offline access

| Need | What is available |
| :--- | :--- |
| Reading and searching | Uthmani Arabic text, the Kemenag RI Indonesian translation, verse search, and mushaf navigation are bundled in the APK. Additional translations, including English, are fetched online. |
| Listening without a network | Before you travel, open **Offline audio**. Choose an available reciter, download by surah or juz, and check the **Saved** filter. You can also limit downloads to Wi-Fi. |
| Browsing the Quranify catalog | Profiles and surah lists are available offline. Connecting to the internet loads photos and plays original recordings from `media.quranify.pro`. |
| Saving progress | In **Settings → App**, use **Full backup** to copy settings and progress. Downloaded audio and cache are not included. |

## Daily worship

<details>
<summary><b>Prayer times, qibla, and Friday</b></summary>

Choose one of 29 Indonesian cities to calculate prayer times offline. Select the Kemenag RI, Muslim World League, ISNA, or Umm al-Qura method, then set reminders and adhan playback. The home-screen widget shows a countdown to the next prayer. For qibla direction, use the compass or read the angle from north.

On the **Friday** page, open Surah Al-Kahf and mark the day's practices. The Islamic calendar lists Ayyamul Bidh and estimated dates for major holidays; you can adjust the Hijri date by up to two days.

</details>

<details>
<summary><b>Duas, dhikr, Asmaul Husna, and Arbain Nawawi</b></summary>

Search daily duas, count repetitions for morning or evening dhikr, and bookmark favorites. The offline collection also includes the 99 Names of Allah and 42 hadiths from Arbain Nawawi. Hadith translations in the Arbain collection are in English.

</details>

<details>
<summary><b>Khatam plan, reading history, and accessibility</b></summary>

Choose a khatam target of 30–365 days to see your daily share of verses and pages. The activity calendar records reading and recitation; the worship tracker covers prayer, dhikr, tilawah, and memorization.

The interface is available in English and Indonesian. In Settings, you can enlarge controls, increase contrast, reduce motion, or keep the screen on while reading.

</details>

## Sources

Thanks to [Quranify][quranify] for permission to use its catalog, photos, and recordings. The bundled catalog contains **9,366 recordings from 92 editions**: 69 editions cover all 114 surahs, and 23 cover part of the surahs. Examples of complete editions: [Mishary Rashid Alafasy][mishary], [Abdullah Al Khalaf][abdullah], and [Khalifa Al Taniji][khalifa]. On Quranify profiles, biographies are available in English, Arabic, or Russian when provided.

| Material | Source and license |
| :--- | :--- |
| Text and audio | [Quran.com](https://quran.com) for Qur'an data and verse-by-verse recitation; Kemenag RI for the Indonesian translation. [Way2Quran](https://way2quran.com) provides its own profiles, photos, and recordings. Quriva also uses recordings from [MP3Quran](https://mp3quran.net). |
| Adhan sound | [Azan.ogg by Andrewler](https://commons.wikimedia.org/wiki/File:Azan.ogg), [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/). |
| Player background photos | US National Park Service, public domain: [Mesquite Flat Sand Dunes](https://commons.wikimedia.org/wiki/File:Late_afternoon_on_Mesquite_Flat_Sand_Dunes.jpg), [Lake McDonald](https://commons.wikimedia.org/wiki/File:Morning_Reflections_at_Lake_McDonald_%2818750990873%29.jpg), and [Redwood and fog](https://commons.wikimedia.org/wiki/File:Redwood_and_fog.jpg). |
| Fonts and collections | [Amiri license](app/src/main/assets/licenses/amiri-OFL.txt), plus [attribution for duas, dhikr, Asmaul Husna, and hadith](app/src/main/assets/licenses/). |

## Support Quriva

If Quriva helps your daily recitation, you can **[donate via Ko-fi][kofi]**. Donations are voluntary. In the app, the same link is available under **Settings → App → About → Support Quriva on Ko-fi**.

You can also help through [GitHub Issues][issues]. For reading corrections, include the surah and verse number. For audio issues, mention the reciter, recording provider, and surah so we can check the same edition.

## For developers

Quriva is built by **Bang syaii** with Kotlin, Jetpack Compose, and Media3. To build a debug APK from the repository root, install JDK 17 or 21 and Android SDK Platform 36, then run:

```sh
./gradlew :app:assembleDebug
```

The output is at `app/build/outputs/apk/debug/app-debug.apk`. See the [Android configuration](app/build.gradle.kts) for SDK versions, the [app code](app/src/main/java/com/quriva/app/) for the player and UI, and [LICENSE](LICENSE) for the MIT license covering Quriva's code.

[release]: https://github.com/Quriva-App/quriva/releases
[release-notes]: https://github.com/Quriva-App/quriva/releases/tag/v5.0
[kofi]: https://ko-fi.com/quriva_official
[issues]: https://github.com/Quriva-App/quriva/issues
[quranify]: https://quranify.pro/en/reciters
[mishary]: https://quranify.pro/en/reciters/mishary-rashid-alafasy-kw
[abdullah]: https://quranify.pro/en/reciters/abdullah-al-khalaf-sa
[khalifa]: https://quranify.pro/en/reciters/khalifa-al-taniji-ae
[jaber]: https://quranify.pro/en/reciters/jaber-al-qaytan-kw
