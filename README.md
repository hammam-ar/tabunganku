# Tabungan

Tabungan adalah aplikasi pencatat keuangan dan tabungan pribadi untuk Android. Aplikasi ini mengelola transaksi, akun penyimpanan, kategori, tagihan, statistik, cadangan data, dan ekspor XLSX secara lokal di perangkat.

## Teknologi

- **Jetpack Compose** untuk antarmuka Android.
- **Kotlin** untuk lapisan aplikasi Android.
- **Rust** untuk inti logika dan akses basis data.
- **UniFFI** untuk menjembatani Rust dengan Kotlin.
- **SQLite** melalui `rusqlite` untuk penyimpanan lokal.
- **WorkManager** untuk pemeriksaan tagihan dan pengingat berkala.
- **BiometricPrompt** untuk autentikasi sidik jari.

## Fitur

- Pencatatan pemasukan, pengeluaran, dan transfer.
- Pengelolaan akun penyimpanan, kategori, dan arsip.
- Tagihan berulang, pengingat jatuh tempo, dan autodebit.
- Statistik harian, bulanan, dan tahunan.
- Pencarian serta filter transaksi.
- Kunci aplikasi dengan PIN 6 digit dan biometrik.
- Cadangan/pemulihan basis data dan ekspor Excel `.xlsx`.
- Tema terang/gelap, pilihan mata uang, dan dukungan Bahasa Indonesia/English.

## Struktur Projek

```text
tabungan/
├── tabungan_android/       # Projek Android (Gradle)
│   └── app/src/main/
│       ├── java/           # Kotlin, Compose, dan binding UniFFI
│       ├── jniLibs/        # Library native Rust untuk arm64-v8a
│       └── res/            # Resource, string, tema, dan icon
└── tabungan_core/          # Crate Rust untuk logika inti
```

## Persyaratan Pengembangan

- Android Studio dengan Android SDK 34.
- JDK 17.
- Gradle Wrapper yang sudah tersedia di projek.
- Rust toolchain hanya diperlukan apabila mengubah `tabungan_core`.

## Menjalankan Projek

1. Buka folder `tabungan_android` sebagai projek Android.
2. Pastikan Android SDK tersedia dan `local.properties` mengarah ke SDK bila diperlukan.
3. Jalankan build debug:

```powershell
cd tabungan_android
.\gradlew.bat assembleDebug
```

APK debug akan dibuat di:

```text
tabungan_android/app/build/outputs/apk/debug/app-debug.apk
```

Untuk menjalankan aplikasi dari perangkat yang tersambung:

```powershell
.\gradlew.bat installDebug
```

## Build Rilis

Konfigurasi signing rilis membaca nilai berikut dari `tabungan_android/local.properties`:

```properties
RELEASE_STORE_FILE=my-release-key.jks
RELEASE_STORE_PASSWORD=...
RELEASE_KEY_ALIAS=...
RELEASE_KEY_PASSWORD=...
```

`local.properties` dan berkas keystore tidak disertakan dalam Git. Setelah konfigurasi tersedia, jalankan:

```powershell
cd tabungan_android
.\gradlew.bat assembleRelease
```

APK rilis akan dibuat di:

```text
tabungan_android/app/build/outputs/apk/release/app-release.apk
```

## Arsitektur Native

Saat ini library native Rust tersedia untuk **arm64-v8a** pada:

```text
tabungan_android/app/src/main/jniLibs/arm64-v8a/libtabungan_core.so
```

Perubahan pada `tabungan_core` memerlukan pembangunan ulang library Rust untuk target Android yang sesuai dan penyalinan hasilnya ke folder `jniLibs`.

## Rilis Pertama

Teks untuk GitHub Release v1.0.0 tersedia di [first-release.md](./first-release.md).
