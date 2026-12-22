# STORM NEOGEO 1.0.4

## RU
- Унифицирован каталог STORM GAMES WORLD в точном соответствии со стандартом STORM DREAM: 3 выпадающих меню с уникальными иконками Neo Geo (MVS/AES/X, CD, Pocket, Pocket Color) без лишних вкладок (`E323`).
- Исправлена загрузка тяжёлых образов Neo Geo CD `.chd` и архивов без `readBytes()` OOM: прямой доступ к файлам, потоковое копирование буфером 64 КБ, автовыбор `bios`/`saves` и исправление расширения `.part` (`E327`).
- Добавлена SIMD-векторизация (ARM64 NEON / x86_64 SSE2) конвертации кадров RGB565/XRGB8888 без делений (`E329`), а также подтверждены диалог доступа к хранилищу (`E324`), стартовый экран (`E325`) и диалог обновления с кнопкой Назад (`E326`).
- Устранено схлопывание диалога обновления: оболочка карточки ограничена по высоте без внешнего `verticalScroll` (`E318`).
- Усилена двухэтапная стереопанорама DSP (`C++` и Windows `C#`): вогнутая кривая `pow(t, 0.68)`, буфер 512 сэмплов, двойной отвод Haas (86/211), мягкий лимитер без клиппинга и точный проход на уровне 0 (`E319`).
- Возвращён единый тёмный запрос доступа к хранилищу `/storage/emulated/0/STORM NEOGEO/` при первом запуске (после первого кадра, поддержка API 30+ и API < 30, автоперескан при выдаче прав, `E320`).
- Удалён перехват комбинации `START + SELECT` / `START + MODE` для открытия меню паузы: нажатие чисто передаётся в игру (`E321`).
- Убраны дубли скорости ускорения и перемотки из раздела «Система и BIOS»: настройки оставлены строго в «Управление и геймпады» (`E322`).

## EN
- Unified STORM GAMES WORLD to match STORM DREAM 1:1 with 3 icon dropdowns and bespoke Neo Geo platform PNG icons (MVS/AES/X, CD, Pocket, Pocket Color), removing inline pills (`E323`).
- Fixed large Neo Geo CD `.chd` and archive loading without `readBytes()` OOM via direct `File` pass-through, 64 KB streaming copy, default `bios`/`saves` wiring, and `.part` rename before inspection (`E327`).
- Vectorized RGB565/XRGB8888 pixel conversion with division-free ARM64 NEON / x86_64 SSE2 SIMD (`E329`) and verified storage prompt (`E324`), empty-library startup (`E325`), and update dialog back bar (`E326`).
- Fixed update dialog collapse by keeping the outer card shell bounded with zero nested `verticalScroll` (`E318`).
- Upgraded dual-stage Stereo Panorama DSP (`C++` and Windows `C#`): concave `pow(t, 0.68)` curve, 512-sample ring buffer, dual-tap Haas decorrelator (86/211), clip-free soft-knee limiter, and bit-exact L0 passthrough (`E319`).
- Restored the first-launch post-first-frame dark storage permission prompt for `/storage/emulated/0/STORM NEOGEO/` covering API 30+ and API < 30 with automatic rescan once granted (`E320`).
- Removed the `START + SELECT` / `START + MODE` quick-menu intercept so the combo passes cleanly to games (`E321`).
- Removed duplicate Fast-Forward and Rewind speed entries from System & BIOS, keeping them solely inside Controls & Gamepads (`E322`).

## DE
- Update-Dialog ohne verschachteltes `verticalScroll` begrenzt (`E318`), zweistufiges Dual-Tap-Haas-Stereopanorama-DSP verbessert (`E319`), erster dunkler Speicherberechtigungs-Dialog für `/storage/emulated/0/STORM NEOGEO/` wiederhergestellt (`E320`), `START + SELECT`-Menükürzel entfernt (`E321`) und doppelte Vorspul-/Rückspul-Einträge bereinigt (`E322`).

## FR
- Fenêtre de mise à jour bornée sans `verticalScroll` imbriqué (`E318`), DSP stéréo panorama double prise Haas renforcé (`E319`), demande initiale d'accès à `/storage/emulated/0/STORM NEOGEO/` restaurée (`E320`), raccourci menu `START + SELECT` supprimé (`E321`) et doublons avance rapide/rembobinage retirés (`E322`).

## ES
- Diálogo de actualización acotado sin `verticalScroll` anidado (`E318`), DSP de panorama estéreo Haas de doble toma mejorado (`E319`), aviso inicial de permisos para `/storage/emulated/0/STORM NEOGEO/` restaurado (`E320`), atajo `START + SELECT` eliminado (`E321`) y duplicados de avance/rebobinado quitados (`E322`).

## IT
- Finestra di aggiornamento limitata senza `verticalScroll` annidato (`E318`), DSP panorama stereo Haas a doppio tap potenziato (`E319`), richiesta iniziale per `/storage/emulated/0/STORM NEOGEO/` ripristinata (`E320`), scorciatoia `START + SELECT` rimossa (`E321`) e duplicati velocità rimossi (`E322`).

## PT-BR
- Diálogo de atualização limitado sem `verticalScroll` aninhado (`E318`), DSP de panorama estéreo Haas de duplo tap aprimorado (`E319`), pedido inicial de acesso para `/storage/emulated/0/STORM NEOGEO/` restaurado (`E320`), atalho `START + SELECT` removido (`E321`) e duplicatas de velocidade removidas (`E322`).

## JA
- 更新ダイアログの入れ子スクロールを解消 (`E318`)、デュアルタップHaasステレオパノラマDSPを強化 (`E319`)、初回起動時の `/storage/emulated/0/STORM NEOGEO/` 権限確認を復元 (`E320`)、`START + SELECT` メニュー起動を削除 (`E321`)、重複していた早送り/巻き戻し速度設定を整理しました (`E322`)。

## ZH
- 修复更新弹窗嵌套滚动导致的折叠 (`E318`),升级双抽头 Haas 立体声全景 DSP (`E319`),恢复首次启动对 `/storage/emulated/0/STORM NEOGEO/` 的暗色存储权限提示 (`E320`),移除 `START + SELECT` 快捷菜单拦截 (`E321`),并删除系统与 BIOS 中重复的加速/倒带速度项 (`E322`)。

## KO
- 업데이트 대화상자 중첩 스크롤 붕괴 수정 (`E318`), 듀얼 탭 Haas 스테레오 파노라마 DSP 강화 (`E319`), 첫 실행 `/storage/emulated/0/STORM NEOGEO/` 저장소 권한 프롬프트 복원 (`E320`), `START + SELECT` 퀵메뉴 단축키 제거 (`E321`), 시스템 및 BIOS의 중복 배속/되감기 설정을 정리했습니다 (`E322`).

## HI
- अपडेट संवाद के नेस्टेड स्क्रॉल पतन को ठीक किया (`E318`), डुअल-टैप Haas स्टीरियो पैनोरमा DSP को अपग्रेड किया (`E319`), `/storage/emulated/0/STORM NEOGEO/` के लिए प्रथम लॉन्च स्टोरेज अनुमति संवाद बहाल किया (`E320`), `START + SELECT` मेनू शॉर्टकट हटाया (`E321`) और डुप्लीकेट स्पीड सेटिंग्स साफ कीं (`E322`).

## ID
- Memperbaiki kolaps dialog pembaruan akibat scroll bersarang (`E318`), meningkatkan DSP panorama stereo Haas dual-tap (`E319`), memulihkan permintaan izin awal untuk `/storage/emulated/0/STORM NEOGEO/` (`E320`), menghapus pintasan menu `START + SELECT` (`E321`), dan menghapus duplikat pengaturan kecepatan (`E322`).
