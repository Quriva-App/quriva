[English](README.md) · **Bahasa Indonesia**

![Quriva: teman tilawah harian](docs/readme-cover-id.png)

**[Unduh APK Android][rilis]** · **[Donasi melalui Ko-fi][kofi]** · [Laporkan masalah][issues]

# Quriva untuk Android

Baca Al-Qur'an dengan terjemahan Kemenag RI bawaan atau pilih terjemahan bahasa Inggris di pemutar, dengarkan qari pilihanmu, lalu kembali ke ayat terakhir. Quriva adalah aplikasi Android gratis dan bersumber terbuka. Teks Arab 114 surah sudah ada di dalam aplikasi, jadi kamu bisa mulai membaca tanpa mengunduh apa pun lagi.

[Pemasangan](#pasang-quriva) · [Panduan tilawah](#panduan-tilawah) · [Akses offline](#akses-offline) · [Ibadah harian](#ibadah-harian) · [Sumber](#sumber-sources) · [Pengembangan](#untuk-pengembang)

## Pasang Quriva

1. Di perangkat dengan **Android 7.0 atau lebih baru**, buka [halaman rilis resmi][rilis]. Pilih rilis stabil terbaru, lalu unduh berkas **`.apk`** dari bagian **Assets**. Kamu juga bisa membaca [catatan rilis Quriva 5.0][catatan-rilis].
2. Buka APK dari daftar unduhan. Jika Android meminta izin, izinkan pemasangan dari aplikasi yang kamu pakai untuk membuka berkas itu.
3. Buka **Quriva**. Ketuk kartu bacaan di Beranda untuk mulai dari Al-Fatihah atau melanjutkan dari ayat terakhir.

| Jika sudah memakai… | Cara memperbarui |
| :--- | :--- |
| Quriva stabil sebelum 5.0 (`com.quriva.app`) | Pasang APK 5.0 atau yang lebih baru dari halaman rilis tanpa mencopot aplikasi. Mulai 5.0, Quriva memeriksa pembaruan di `Quriva-App/quriva`. |
| Quriva Dev (`com.quriva.app.dev`) | Kamu bisa memasang versi stabil berdampingan dengan Dev. Keduanya menyimpan pengaturan dan progres secara terpisah. |

Jadwal salat memakai kota yang kamu pilih dan tidak memerlukan izin lokasi. Izin **Gambar di atas aplikasi lain** hanya diperlukan jika kamu mengaktifkan kontrol pemutar melayang (Dynamic Island).

## Panduan tilawah

### Menemukan dan menyimpan ayat

Di **Cari**, masukkan rujukan seperti `2:255`, potongan teks Arab, atau kata dari terjemahan Indonesia bawaan. Untuk membaca berurutan, buka **Baca** dan pilih dari 114 surah, 30 juz, atau 604 halaman mushaf. Kamu juga bisa menjelajah pembagian hizb, rub, dan manzil. Saat membaca tanpa audio, gulir melewati akhir Al-Fatihah (1:7) untuk masuk ke Al-Baqarah (2:1) tanpa menyalakan pemutar.

Tandai ayat dengan **bookmark** agar mudah kembali, atau tulis catatan pribadi. Kamu juga bisa menyesuaikan ukuran teks Arab, menyembunyikan terjemahan untuk mode fokus, dan mengaktifkan tajwid berwarna dengan panduan serta kuis singkat.

### Memilih qari dan rekaman

Di **Beranda → Lihat semua**, cari nama qari atau ketik `Quranify`. Buka profilnya, pilih **Putar tilawah**, atau ketuk **Tentang qari** untuk melihat biografi dan tautan yang tersedia. Jika seorang qari muncul di Quranify dan Way2Quran, pilih profil dengan nama penyedia yang ingin kamu dengarkan.

**Mengapa tombol Berikutnya kadang melewati beberapa surah?** Pemutar mengikuti daftar rekaman milik edisi pilihanmu. Misalnya, edisi [Jaber Al Qaytan][jaber] memiliki 18 rekaman: setelah Al-Baqarah (2), rekaman berikutnya adalah Al-Anfal (8). Kalau audio sedang dijeda, tombol **Sebelumnya** dan **Berikutnya** di pemutar maupun Dynamic Island mempertahankan jeda itu.

Gunakan **Ulangi surah** untuk mendengar rekaman yang sama, atau biarkan pemutar lanjut sampai akhir edisi. Pemutar menyediakan tampilan **Sampul** dan **Ayat**. Saat rekaman memiliki penanda ayat, ayat yang sedang dilantunkan disorot, terjemahannya ditampilkan, dan kamu bisa mengetuk ayat untuk memutar dari ayat tersebut. Gunakan **Ikuti/Bebas** untuk mengatur gerak gulir otomatis, atur kecepatan dari 0,75x hingga 2x, dan pilih terjemahan tambahan, termasuk bahasa Inggris, di pengaturan pemutar. Kamu juga bisa memilih latar pemutar: bukit pasir, danau, atau hutan, semuanya tersedia offline.

### Mengulang hafalan

Di **Hafalan & Murajaah**, pilih rentang ayat, sembunyikan teks Arab atau terjemahannya, lalu coba baca dari ingatan. Buka jawabannya untuk membandingkan bacaanmu. Tandai hafalan yang perlu diulang dan lihat daftar **Murajaah hari ini** pada sesi berikutnya.

## Akses offline

| Kebutuhan | Apa yang tersedia |
| :--- | :--- |
| Membaca dan mencari | Teks Arab Utsmani, terjemahan Indonesia Kemenag RI, pencarian ayat, dan navigasi mushaf sudah ada di APK. Terjemahan tambahan, termasuk bahasa Inggris, diambil online. |
| Mendengarkan tanpa jaringan | Sebelum bepergian, buka **Audio offline**. Pilih qari yang tersedia di sana, unduh per surah atau per juz, lalu periksa filter **Tersimpan**. Kamu juga bisa membatasi unduhan ke Wi-Fi. |
| Menjelajah katalog Quranify | Profil dan daftar surah tersedia offline. Untuk memuat foto dan memutar rekaman asli dari `media.quranify.pro`, sambungkan perangkat ke internet. |
| Menyimpan progres | Di **Pengaturan → Aplikasi**, gunakan **Backup lengkap** untuk menyalin pengaturan dan progres. Audio unduhan dan cache tidak ikut dalam cadangan. |

## Ibadah harian

<details>
<summary><b>Jadwal salat, kiblat, dan Jumat</b></summary>

Pilih salah satu dari 29 kota Indonesia untuk menghitung jadwal salat secara offline. Pilih metode Kemenag RI, Muslim World League, ISNA, atau Umm al-Qura, lalu atur pengingat dan pemutaran adzan. Widget beranda menampilkan hitung mundur ke waktu salat berikutnya. Untuk arah kiblat, gunakan kompas atau baca sudutnya dari utara.

Di halaman **Jumat**, buka Surah Al-Kahf dan tandai amalan hari itu. Kalender Islam mencantumkan Ayyamul Bidh dan perkiraan tanggal hari besar; kamu bisa menyesuaikan tanggal Hijriah hingga dua hari.

</details>

<details>
<summary><b>Doa, dzikir, Asmaul Husna, dan Arbain Nawawi</b></summary>

Cari doa harian, hitung pengulangan dzikir pagi atau petang, dan tandai bacaan favorit. Koleksi offline juga memuat 99 Asmaul Husna dan 42 hadis Arbain Nawawi. Terjemahan hadis dalam koleksi Arbain menggunakan bahasa Inggris.

</details>

<details>
<summary><b>Rencana khatam, riwayat tilawah, dan aksesibilitas</b></summary>

Pilih target khatam 30–365 hari untuk melihat jatah ayat dan halaman per hari. Kalender aktivitas mencatat bacaan serta murottal; pelacak ibadah menyediakan daftar salat, dzikir, tilawah, dan hafalan.

Antarmuka tersedia dalam bahasa Indonesia dan Inggris. Di Pengaturan, kamu bisa memperbesar kontrol, menaikkan kontras, mengurangi animasi, atau mempertahankan layar menyala selama membaca.

</details>

## Sumber (Sources)

Terima kasih kepada [Quranify][quranify] atas izin menggunakan katalog, foto, dan rekamannya. Katalog bawaan memuat **9.366 rekaman dari 92 edisi**: 69 edisi mencakup seluruh 114 surah, dan 23 edisi mencakup sebagian surah. Contoh edisi lengkap: [Mishary Rashid Alafasy][mishary], [Abdullah Al Khalaf][abdullah], dan [Khalifa Al Taniji][khalifa]. Di profil Quranify, kamu dapat membaca biografi dalam bahasa Inggris, Arab, atau Rusia jika tersedia.

| Materi | Sumber dan lisensi |
| :--- | :--- |
| Teks dan audio | [Quran.com](https://quran.com) untuk data Al-Qur'an dan murottal per ayat; Kemenag RI untuk terjemahan Indonesia. [Way2Quran](https://way2quran.com) menyediakan profil, foto, dan rekamannya sendiri. Quriva juga menggunakan rekaman [MP3Quran](https://mp3quran.net). |
| Suara adzan | [Azan.ogg oleh Andrewler](https://commons.wikimedia.org/wiki/File:Azan.ogg), [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/). |
| Foto latar pemutar | US National Park Service, domain publik: [Mesquite Flat Sand Dunes](https://commons.wikimedia.org/wiki/File:Late_afternoon_on_Mesquite_Flat_Sand_Dunes.jpg), [Lake McDonald](https://commons.wikimedia.org/wiki/File:Morning_Reflections_at_Lake_McDonald_%2818750990873%29.jpg), dan [Redwood and fog](https://commons.wikimedia.org/wiki/File:Redwood_and_fog.jpg). |
| Font dan koleksi | [Lisensi Amiri](app/src/main/assets/licenses/amiri-OFL.txt), serta [atribusi untuk doa, dzikir, Asmaul Husna, dan hadis](app/src/main/assets/licenses/). |

## Dukung Quriva

Jika Quriva menemani tilawahmu, kamu bisa **[berdonasi melalui Ko-fi Quriva][kofi]**. Donasi bersifat sukarela. Di aplikasi, tautan yang sama tersedia di **Pengaturan → Aplikasi → Tentang → Dukung Quriva di Ko-fi**.

Kamu juga bisa membantu lewat [GitHub Issues][issues]. Untuk koreksi bacaan, sertakan surah dan nomor ayat. Untuk masalah audio, sebutkan qari, penyedia rekaman, dan surah yang diputar agar kami bisa memeriksa edisi yang sama.

## Untuk pengembang

Quriva dibuat oleh **Bang syaii** dengan Kotlin, Jetpack Compose, dan Media3. Untuk membuat APK debug dari akar repositori, siapkan JDK 17 atau 21 dan Android SDK Platform 36, lalu jalankan:

```sh
./gradlew :app:assembleDebug
```

Hasilnya ada di `app/build/outputs/apk/debug/app-debug.apk`. Lihat [konfigurasi Android](app/build.gradle.kts) untuk versi SDK, [kode aplikasi](app/src/main/java/com/quriva/app/) untuk pemutar dan antarmuka, serta [LICENSE](LICENSE) untuk lisensi MIT kode Quriva.

[rilis]: https://github.com/Quriva-App/quriva/releases
[catatan-rilis]: https://github.com/Quriva-App/quriva/releases/tag/v5.0
[kofi]: https://ko-fi.com/quriva_official
[issues]: https://github.com/Quriva-App/quriva/issues
[quranify]: https://quranify.pro/en/reciters
[mishary]: https://quranify.pro/en/reciters/mishary-rashid-alafasy-kw
[abdullah]: https://quranify.pro/en/reciters/abdullah-al-khalaf-sa
[khalifa]: https://quranify.pro/en/reciters/khalifa-al-taniji-ae
[jaber]: https://quranify.pro/en/reciters/jaber-al-qaytan-kw
