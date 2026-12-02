# Lish Name Vidio (Smart Video Renamer)

Aplikasi Android native (Kotlin + Jetpack Compose + Material 3 + Storage Access Framework + Media3 ExoPlayer + Room) untuk mengelola, memberi tag, mengurutkan ulang dengan drag & drop, dan mengganti nama file video secara fisik (`TAG_001.EXT`) langsung di penyimpanan perangkat.

## Build Otomatis di GitHub Actions

Repository ini sudah dilengkapi workflow `.github/workflows/android-build.yml` yang otomatis berjalan pada setiap `push` ke branch `main`/`master`, `pull_request`, atau dijalankan manual melalui tab **Actions -> Build Android APK -> Run workflow**.

Workflow ini otomatis:
1. Menyiapkan JDK 21 (Temurin) dan Android SDK (`android-36.1` / `36`).
2. Memulihkan `debug.keystore` dari `debug.keystore.base64`.
3. Menjalankan `./gradlew :app:assembleDebug` serta verifikasi kompilasi Release & `lintVitalAnalyzeRelease`.
4. Mengunggah file `app-debug.apk` pada bagian **Artifacts** di halaman GitHub Actions.

### Build Release APK/AAB Bertanda Tangan di GitHub (Opsional)
Tambahkan secrets berikut di **Settings -> Secrets and variables -> Actions** repository GitHub Anda:
- `RELEASE_KEYSTORE_BASE64`: isi file keystore upload (`.jks`, alias `upload`) dalam format Base64.
- `STORE_PASSWORD`: password keystore.
- `KEY_PASSWORD`: password key alias `upload`.

## Build Lokal Setelah `git clone`

```bash
# 1. Pulihkan debug.keystore (sekali saja setelah clone)
base64 -d debug.keystore.base64 > debug.keystore

# 2. Build Debug APK
chmod +x gradlew
./gradlew :app:assembleDebug
```

Output APK berada di: `app/build/outputs/apk/debug/app-debug.apk`.
