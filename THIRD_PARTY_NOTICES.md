# Third-Party Notices - STORM NEOGEO

**STORM NEOGEO** incorporates or interacts with open-source software, emulation cores, libraries, standards, and utilities developed by their respective authors. All trademarks and copyrights belong to their respective owners.

## Attributed Components and Upstream Projects

### Ядра эмуляции и референсы

- **Geolith (`libretro/geolith-libretro`):** Rupert Carmichael - эмуляция SNK Neo Geo AES / MVS / Neo Geo X.
- **NeoCD (`libretro/neocd_libretro`):** авторы и участники NeoCD - эмуляция SNK Neo Geo CD.
- **Beetle NeoPop (`libretro/beetle-ngp-libretro`):** авторы Mednafen / NeoPop и libretro - эмуляция SNK Neo Geo Pocket / Pocket Color.

### Форматы, архивы, аудио и образы

- **zlib:** Jean-loup Gailly и Mark Adler - подмножество inflate для поддержки `.chd` на Windows.
- **Google Oboe:** Google LLC - низколатентный вывод звука AAudio / OpenSL ES на Android.

### Шейдеры, графика и масштабирование

- **librashader:** Ronny Chan / SnowflakePowered - многопроходной конвейер шейдеров RetroArch `.slang` / `.slangp`.
- **Libretro Thumbnails & slang-shaders:** сообщество libretro - обложки и шейдерные пресеты.

### Библиотеки, интерфейсные фреймворки и рантаймы

- **melonDS (Android port):** `rafaelvcaetano` - независимый ориентир мобильной эргономики.
- **WatermelonDS:** `SapphireRhodonite` и участники (дизайн-система интерфейса и вдохновение для эргономики Watermelon UI).
- **Jetpack Compose, AndroidX и Coil:** Google LLC и Coil Contributors - декларативный UI Android и асинхронная загрузка обложек.
- **Rust, Tao, Wry, Axum, Tokio, WebView2, WASAPI, XInput, WebGL2:** авторы и сообщества соответствующих открытых проектов - основа нового настольного клиента Windows.

### Драйверы GPU

- **libadrenotools:** Billy Laws / bylaw и участники - загрузка пользовательских драйверов Vulkan / Turnip на arm64-v8a.

### Инструменты, сервисы и тестирование

- **Особая благодарность за тестирование:** `master1274` (4PDA - https://4pda.to/forum/index.php?showuser=5042804).
- **RetroAchievements (`rcheevos`):** Jamiras и участники сообщества RetroAchievements.

## Prebuilt Native Libraries (Android `jniLibs`)

The repository includes prebuilt native shared libraries required for reproducible Android APK packaging:

- `app/src/main/jniLibs/arm64-v8a/liblibrashader.so`
- `app/src/main/jniLibs/armeabi-v7a/liblibrashader.so`
- `app/src/main/jniLibs/x86_64/liblibrashader.so`

## License Compliance

Upstream third-party components retain their original licenses (MIT, Apache-2.0, BSD, MPL-2.0, LGPL, or GPL as specified in their respective source trees and upstream repositories).
