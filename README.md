<p align="center">
  <img src="logo.png" width="220" alt="STORM NEOGEO Logo" />
</p>

<h1 align="center">STORM NEOGEO</h1>

<p align="center">
  <strong>Кроссплатформенный эмулятор SNK Neo Geo MVS, Neo Geo AES, Neo Geo CD, Neo Geo X, Neo Geo Pocket и Neo Geo Pocket Color для Android и Windows x64 (единое оптимизированное ядро STORM CORE + STORM COMPILER + Vulkan 1.1 + RetroArch librashader + 35 аутентичных 3D-скинов + 35 безелов + двухступенчатая стереопанорама DSP + интерфейс Watermelon / AuroraFluid)</strong><br />
  Версия <code>1.0.2</code> | Платформы: <code>Android (arm64-v8a, armeabi-v7a, x86_64)</code> и <code>Windows x64</code>
</p>

<p align="center">
  <a href="https://github.com/ReiKatari/STORM_NEOGEO">GitHub Repository</a> -
  <a href="https://github.com/ReiKatari/STORM_NEOGEO/releases/tag/1.0.2">Релиз STORM NEOGEO 1.0.2</a> -
  <a href="https://stormgamesworld.ru/programs?repo=STORM_NEOGEO">Страница на STORM GAMES WORLD</a> -
  <a href="PRIVACY_POLICY.md">Политика конфиденциальности (Privacy Policy)</a> -
  <a href="THIRD_PARTY_LICENSES.md">Лицензии и компоненты (Third-Party Licenses)</a>
</p>

---

## О проекте

**STORM NEOGEO** - бесплатный эмулятор с открытым исходным кодом (MPL-2.0, без рекламы, без платных подписок и без телеметрии) для аркадного и портативного семейства систем **SNK Neo Geo** на **Android 8.0+ (API 26+)** и **Windows 10/11 (x64)**.

Приложение объединяет три проверенных ядра эмуляции (`Geolith`, `NeoCD`, `Beetle NeoPop`) под управлением единого хост-рантайма **STORM CORE** с ускорителем **STORM COMPILER** (выравнивание кэш-линий `alignas(64)`, выбор SIMD AVX2/SSSE3/SSE2 через CPUID, ARM64 NEON `vmaxvq_u32` и неатомарные счетчики `FastMemCache`), поддерживает **12 языков интерфейса**, **RetroAchievements**, **локальный и сетевой мультиплеер**, **перемотку с переиспользуемым буфером без аллокаций в кадре**, **калибровку ТВ** и **полноэкранный режим без системных панелей**.

---

## Что нового в версии 1.0.2

- **Уникальная неоновая иконка без границ**: новая фирменная иконка STORM NEOGEO (Android `mipmap-*`, Adaptive Icon, `logo.png` и Windows `AppIcon.ico`).
- **Полный русский README и раздел благодарностей**: добавлены описания всех платформ, форматов, горячих клавиш, сборки и полный список открытых проектов.
- **Полная унификация интерфейса и оптимизация (316 правил)**: FlowRow вместо горизонтальных списков прокрутки, единые темные диалоги, проверка геометрии кнопок на 6 разрешениях, кэш коэффициентов стереопанорамы DSP и флаги компоновщика Release (`/Gy`, `/OPT:REF`, `/OPT:ICF`, `--gc-sections`, выравнивание 16 КБ на Android).

---

## Поддерживаемые платформы и форматы

| Платформа | Ядро | Форматы образов |
| --- | --- | --- |
| **SNK Neo Geo MVS / AES / Neo Geo X** | Geolith (BSD-3-Clause) | `.neo`, `.zip` |
| **SNK Neo Geo CD** | NeoCD (LGPL-3.0) | `.chd`, `.cue`, `.iso`, `.bin` |
| **SNK Neo Geo Pocket / Pocket Color** | Beetle NeoPop (GPL-2.0) | `.ngp`, `.ngc` |
| **SNK Hyper Neo Geo 64** | Модульный слот (в разработке) | Зарезервирован код возврата `-2` |

---

## Ключевые возможности

- **35 аутентичных 3D-скинов и 35 безелов** (по 5 стилей для всех 7 вариантов платформ, одинаково на Android и Windows).
- **Единый интерфейс на 12 языках** без сокращений, без горизонтальных списков прокрутки и с адаптивными панелями `FlowRow` / `WrapPanel`.
- **Графика и звук**: Vulkan 1.1 / GLES 3.0, шейдеры RetroArch `.slang`/`.slangp`, двухступенчатая стереопанорама DSP с кэшированием коэффициентов по частоте дискретизации, калибровочные ТВ-таблицы и низколатентный вывод Oboe.
- **Игровой процесс**: сохранения и автосохранения, перемотка без выделения памяти на кадре, быстрая перемотка вперед, читы, поиск по памяти RAM, RetroAchievements и мультиплеер на 2 игроков.

---

## Управление и сборка

- **Сенсорный оверлей:** крестовина, кнопки `A`/`B`/`C`/`D`, `SELECT`, `START`, автоскрытие при подключении физического геймпада и встроенный редактор раскладки с проверкой отсутствия перекрытий.
- **Windows x64 (горячие клавиши):** `F1` пауза/меню, `F5`/`F8` быстрое сохранение/загрузка, `Tab` ускорение, `Backspace` перемотка, `F11` полный экран, `Esc` закрытие диалогов.
- **Сборка:** Android - `gradlew.bat :app:assembleRelease`; Windows x64 - CMake (MSVC x64) + `windows\Build_Installer.ps1`.

---

## Благодарности и открытые проекты (Credits)

- **Geolith (`libretro/geolith-libretro`):** Rupert Carmichael (https://github.com/libretro/geolith-libretro, BSD-3-Clause) - эмуляция SNK Neo Geo AES / MVS / Neo Geo X.
- **NeoCD (`libretro/neocd_libretro`):** авторы и участники NeoCD (https://github.com/libretro/neocd_libretro, LGPL-3.0) - эмуляция SNK Neo Geo CD.
- **Beetle NeoPop (`libretro/beetle-ngp-libretro`):** авторы Mednafen / NeoPop и libretro (https://github.com/libretro/beetle-ngp-libretro, GPL-2.0) - эмуляция SNK Neo Geo Pocket / Pocket Color.
- **zlib 1.3.2:** Jean-loup Gailly и Mark Adler (zlib License) - подмножество inflate для поддержки `.chd` на Windows.
- **Особая благодарность за тестирование:** `master1274` (4PDA - https://4pda.to/forum/index.php?showuser=5042804).
- **RetroAchievements (`rcheevos`):** Jamiras и участники сообщества RetroAchievements (https://github.com/RetroAchievements/rcheevos, MIT).
- **librashader:** Ronny Chan / SnowflakePowered (https://github.com/SnowflakePowered/librashader, MPL-2.0 / MIT) - многопроходной конвейер шейдеров RetroArch `.slang` / `.slangp`.
- **Google Oboe:** Google LLC (https://github.com/google/oboe, Apache-2.0) - низколатентный вывод звука AAudio / OpenSL ES на Android.
- **libadrenotools:** Billy Laws / bylaw и участники (https://github.com/bylaws/libadrenotools, BSD-2-Clause) - загрузка пользовательских драйверов Vulkan / Turnip на arm64-v8a.
- **WatermelonDS:** `SapphireRhodonite` и участники (дизайн-система интерфейса и вдохновение для эргономики Watermelon UI).
- **Avalonia UI и SkiaSharp:** Avalonia Team и Microsoft / Mono (MIT) - кроссплатформенный интерфейс и рендеринг Windows x64.
- **Jetpack Compose, AndroidX и Coil:** Google LLC и Coil Contributors (Apache-2.0) - декларативный UI Android и асинхронная загрузка обложек.
- **Libretro Thumbnails & slang-shaders:** сообщество libretro (MIT / GPL-3.0 / Public Domain) - обложки и шейдерные пресеты.
- **Лицензирование и приватность:** исходный код оболочки распространяется под **MPL-2.0** (без рекламы, без платных подписок, без телеметрии); см. [PRIVACY_POLICY.md](PRIVACY_POLICY.md) и [THIRD_PARTY_LICENSES.md](THIRD_PARTY_LICENSES.md).
