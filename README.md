<p align="center"><img src="logo.png" width="220" alt="STORM NEOGEO Logo" /></p>
<h1 align="center">STORM NEOGEO</h1>

<img src="https://img.shields.io/badge/Platform-AES%20%7C%20MVS%20%7C%20CD%20%7C%20X%20%7C%20NGP%20%7C%20NGPC-00E5FF?style=flat-square" alt="Platforms" />
<img src="https://img.shields.io/badge/Core-Geolith%20%7C%20NeoCD%20%7C%20Beetle%20NeoPop-3B82F6?style=flat-square" alt="Core" />
<img src="https://img.shields.io/badge/Android-API%2026%2B%20%7C%20Kotlin%20Compose-10B981?style=flat-square" alt="Android" />
<img src="https://img.shields.io/badge/Desktop-Windows%20x64%20%7C%20Avalonia%20.NET-6366F1?style=flat-square" alt="Desktop" />
<img src="https://img.shields.io/badge/Graphics-Vulkan%201.1%20%7C%20GLES%203.0%20%7C%20librashader-F59E0B?style=flat-square" alt="Graphics" />
<img src="https://img.shields.io/badge/License-MPL--2.0-8B5CF6?style=flat-square" alt="License MPL-2.0" />

> Бесплатный кроссплатформенный эмулятор SNK Neo Geo AES, MVS, CD, X, Neo Geo Pocket и Pocket Color для Android и Windows x64 с ядрами Geolith, NeoCD и Beetle NeoPop.

**Версия:** `1.0.5` | **GitHub:** [ReiKatari/STORM_NEOGEO](https://github.com/ReiKatari/STORM_NEOGEO) | **Релизы:** [GitHub Releases](https://github.com/ReiKatari/STORM_NEOGEO/releases/tag/1.0.5) | **STORM GAMES WORLD:** [Страница каталога](https://stormgamesworld.ru/programs?repo=STORM_NEOGEO) | **Конфиденциальность:** [PRIVACY_POLICY.md](PRIVACY_POLICY.md) | **Лицензии:** [THIRD_PARTY_LICENSES.md](THIRD_PARTY_LICENSES.md)

## О проекте

**STORM NEOGEO** - бесплатный эмулятор с открытым исходным кодом (MPL-2.0, без рекламы, без платных подписок и без телеметрии) для аркадного и портативного семейства систем **SNK Neo Geo** на **Android 8.0+ (API 26+)** и **Windows 10/11 (x64)**.

Объединяет три проверенных нативных ядра (`Geolith`, `NeoCD`, `Beetle NeoPop`) под управлением единого рантайма **STORM CORE** с ускорителем **STORM COMPILER** (`alignas(64)`, runtime-выбор CPUID AVX2/SSSE3/SSE2, ARM64 NEON `vmaxvq_u32` и быстрые неатомарные счетчики `FastMemCache`).

## Технологический стек

- **Языки и рантаймы**: C11, C++17, Kotlin, C# (.NET)
- **Ядра эмуляции**: Geolith (BSD-3-Clause), NeoCD (LGPL-3.0), Beetle NeoPop (GPL-2.0), rcheevos (MIT)
- **Сжатие и образы**: zlib 1.3.2 (zlib License), libchdr (BSD-3-Clause), Zstandard (BSD-3-Clause)
- **Android UI**: Jetpack Compose, Material UI, Coil, AndroidX
- **Windows UI**: Avalonia UI, SkiaSharp
- **Графика и шейдеры**: Vulkan 1.1, OpenGL ES 3.0, librashader
- **Звук**: Google Oboe (AAudio / OpenSL ES), двухступенчатая стереопанорама DSP
- **Оптимизации и сборка**: CMake, Ninja, MSVC x64, LLVM Clang, libadrenotools

## Поддерживаемые платформы и форматы

| Платформа | Ядро и форматы | BIOS / Примечания |
| --- | --- | --- |
| **SNK Neo Geo MVS / AES / Neo Geo X** | Geolith (`.neo`, `.zip`) | Аркадный и домашний BIOS в папке `bios/` |
| **SNK Neo Geo CD** | NeoCD (`.chd`, `.cue`, `.iso`, `.bin`) | BIOS Neo Geo CD в папке `bios/` |
| **SNK Neo Geo Pocket / Pocket Color** | Beetle NeoPop (`.ngp`, `.ngc`, `.ngpc`, `.npc`) | Встроенная HLE-эмуляция BIOS |
| **SNK Hyper Neo Geo 64** | Модульный слот (код `-2`) | Зарезервирован для будущей реализации |

### Пакеты релиза `1.0.5`

| Платформа | Файл | Описание |
| --- | --- | --- |
| Android (arm64-v8a, armeabi-v7a, x86_64) | `STORM_NEOGEO_1.0.5.apk` | Подписанный установочный APK (Android 8.0+, API 26+) |
| Windows x64 (Установщик) | `STORM_NEOGEO_1.0.5_Setup.exe` | Подписанный установщик Windows 10/11 (x64) |
| Windows x64 (Portable) | `STORM_NEOGEO_1.0.5_Windows.zip` | Портативный архив с нативным ядром DLL |

## Ключевые возможности

- **Три ядра и STORM COMPILER:** изолированные библиотеки `Geolith`, `NeoCD` и `Beetle NeoPop`, SIMD-ускорение CPUID/NEON, флаги компоновщика Release (`/Gy`, `/OPT:REF`, `/OPT:ICF`, `--gc-sections`, выравнивание 16 КБ на Android).
- **Графика, драйверы и скины:** Vulkan 1.1 / GLES 3.0, шейдеры RetroArch `.slang`/`.slangp`, калибровка ТВ, 35 аутентичных 3D-скинов, 35 безелов, фирменная неоновая иконка `storm_neogeo_logo` и пользовательские драйверы Vulkan / Turnip (`libadrenotools`).
- **Звук:** низколатентный Oboe и двухступенчатая стереопанорама DSP с кэшированием коэффициентов по частоте дискретизации.
- **Игровой процесс:** быстрые сохранения и загрузка (слот 0, `F5`/`F8`), перемотка с переиспользуемым буфером `rewind_scratch` без аллокаций в кадре, ускорение, читы, поиск по памяти RAM, RetroAchievements и мультиплеер на 2 игроков.
- **Чистый сканер и обложки:** поддерживаются только форматы SNK Neo Geo с изолированным кэшем `boxart_neogeo` и защитой от коллизий при нулевом CRC32.
- **Единое хранилище на Android:** все пользовательские данные автоматически организуются в `/storage/emulated/0/STORM NEOGEO/` с 13 стандартными подпапками (`bios`, `saves`, `states`, `cheats`, `covers`, `screenshots`, `shaders`, `bezels`, `roms`, `logs`, `settings`, `drivers`, `cache`) и безопасным резервным режимом Scoped Storage.
- **Полная унификация интерфейса на 12 языках:** темные модальные диалоги, адаптивные панели `FlowRow` и `WrapPanel` без горизонтальной прокрутки списков, отсутствие сокращений и автоматические проверки геометрии оверлея на 6 разрешениях.
- **Интеграция с каталогом и обновлениями:** встроенный просмотр совместимых игр и переводов, автоматическая проверка свежих версий с зеркал GitHub и `stormgamesworld.ru`.

## Инструкция по использованию и горячие клавиши

### Быстрый старт (Android и Windows)

1. Установите `STORM_NEOGEO_1.0.5.apk` (Android 8.0+) или `STORM_NEOGEO_1.0.5_Setup.exe` / распакуйте `STORM_NEOGEO_1.0.5_Windows.zip` (Windows 10/11 x64).
2. При первом запуске на Android разрешите доступ к хранилищу, чтобы приложение создало каталог `/storage/emulated/0/STORM NEOGEO/` (при отказе автоматически используется защищенное хранилище приложения).
3. Укажите папку с играми `.neo`, `.chd`, `.cue`, `.iso`, `.ngp`, `.ngc`, `.zip` или `.7z` (либо поместите файлы в `/storage/emulated/0/STORM NEOGEO/roms/`).
4. Запустите игру из библиотеки, настройте шейдеры, 3D-скин или безел и используйте слоты быстрого сохранения.

### Горячие клавиши (Windows)

| Клавиша | Действие |
| --- | --- |
| `F1` | Меню паузы и настройки |
| `F5` | Быстрое сохранение (Quick Save, слот 0) |
| `F8` | Быстрая загрузка (Quick Load, слот 0) |
| `Tab` | Ускорение (Fast-Forward) |
| `Backspace` | Перемотка назад (Rewind) |
| `F11` | Полноэкранный режим |
| `Esc` | Закрытие диалогов и возврат в меню |

## Сборка из исходного кода

### Требования

- Android Studio / JDK 17, Android SDK (API 35+), Android NDK (r27+) и CMake 3.22+.
- Windows x64: Visual Studio 2022 Build Tools (MSVC x64), .NET 8/9 SDK, CMake 3.22+ и Ninja.

### Команды сборки

```powershell
# Android (щадящий фоновый режим Low-CPU)
.\gradlew.bat :app:assembleRelease --max-workers=2

# Windows x64 (нативное ядро + установщик, MSVC /MP2)
cmake -S core -B core/build_win -G Ninja -DCMAKE_BUILD_TYPE=Release
cmake --build core/build_win --parallel 4
powershell -ExecutionPolicy Bypass -File windows/Build_Installer.ps1
```

## Благодарности и открытые проекты (Credits)

- **Geolith (`libretro/geolith-libretro`):** Rupert Carmichael (https://github.com/libretro/geolith-libretro, BSD-3-Clause) - эмуляция SNK Neo Geo AES / MVS / Neo Geo X.
- **NeoCD (`libretro/neocd_libretro`):** авторы и участники NeoCD (https://github.com/libretro/neocd_libretro, LGPL-3.0) - эмуляция SNK Neo Geo CD.
- **Beetle NeoPop (`libretro/beetle-ngp-libretro`):** авторы Mednafen / NeoPop и libretro (https://github.com/libretro/beetle-ngp-libretro, GPL-2.0) - эмуляция SNK Neo Geo Pocket / Pocket Color.
- **zlib 1.3.2:** Jean-loup Gailly и Mark Adler (zlib License) - подмножество inflate для поддержки `.chd` на Windows.
- **melonDS (Android port):** `rafaelvcaetano` - независимый ориентир мобильной эргономики.
- **Особая благодарность за тестирование:** `master1274` (4PDA - https://4pda.to/forum/index.php?showuser=5042804).
- **RetroAchievements (`rcheevos`):** Jamiras и участники сообщества RetroAchievements (https://github.com/RetroAchievements/rcheevos, MIT).
- **librashader:** Ronny Chan / SnowflakePowered (https://github.com/SnowflakePowered/librashader, MPL-2.0 / MIT) - многопроходной конвейер шейдеров RetroArch `.slang` / `.slangp`.
- **Google Oboe:** Google LLC (https://github.com/google/oboe, Apache-2.0) - низколатентный вывод звука AAudio / OpenSL ES на Android.
- **libadrenotools:** Billy Laws / bylaw и участники (https://github.com/bylaws/libadrenotools, BSD-2-Clause) - загрузка пользовательских драйверов Vulkan / Turnip на arm64-v8a.
- **WatermelonDS:** `SapphireRhodonite` и участники (дизайн-система интерфейса и вдохновение для эргономики Watermelon UI).
- **Avalonia UI и SkiaSharp:** Avalonia Team и Microsoft / Mono (MIT) - кроссплатформенный интерфейс и рендеринг Windows x64.
- **Jetpack Compose, AndroidX и Coil:** Google LLC и Coil Contributors (Apache-2.0) - декларативный UI Android и асинхронная загрузка обложек.
- **Libretro Thumbnails & slang-shaders:** сообщество libretro (MIT / GPL-3.0 / Public Domain) - обложки и шейдерные пресеты.

## Лицензия, конфиденциальность и информация о бесплатности

- **STORM NEOGEO** - это на **100% бесплатное приложение с открытым исходным кодом** под лицензией [MPL-2.0](LICENSE).
- В приложении **нет** рекламы, рекламных SDK, платных подписок, скрытых покупок и телеметрии.
- **Политика конфиденциальности:** [PRIVACY_POLICY.md](PRIVACY_POLICY.md)
- **Сторонние лицензии и исходный код компонентов:** [THIRD_PARTY_LICENSES.md](THIRD_PARTY_LICENSES.md)
- **Официальная страница проекта:** [stormgamesworld.ru](https://stormgamesworld.ru/programs?repo=STORM_NEOGEO)
