# VoiceLab

Учебный проект (колледж, группа ПО-2408, предмет «Технология разработки ПО»): браузерная игра-вечеринка для совместной
переозвучки видео по образцу Dub Together. Разработка идёт по дням практики; каждый день — практическая работа с отчётом.

## Стек
Java 17 (сервлеты + JSP + JSTL, пакет `javax.*`), Maven (war → `target/VoiceLab.war`), Apache Tomcat 9, MySQL 8 (`voicelab_db`,
пользователь `voicelab` / `voicelab123`), обычный CSS и JS без фреймворков.

## Где что
- `отчеты/` — отчёты по дням (ПР 8–14 = дни 1–7) и **план на дни 7–25**: `План разработки VoiceLab (дни 7-25) — Dub Together.docx`. Работа идёт строго по этому плану.
- `database/setup.sql` — пересоздаёт базу с тестовыми данными; `database/migrations/` — изменения схемы для уже развёрнутой базы.
- `src/main/java/com/voicelab/` — `models`, `dao` (только PreparedStatement), `util`, `filters`, `controllers`.
- `src/main/webapp/` — `WEB-INF/views/*.jsp` (общие `common/header.jsp`, `footer.jsp`), `css/style.css`, `js/`, `img/icons.svg`.
- Проверочные страницы `/test/users`, `/test/rooms`, `/test/auth`, `/test/roomcontroller`, `/test/profile`, `/test/dashboard`, `/test/packs`, `/test/packcreator`, `/test/editor`, `/test/lobby`, `/test/studio`, `/test/takes`, `/test/effects`, `/test/round`, `/test/roles`, `/test/exports` — по одной на день, ссылки на стартовой.
- `tools/report/` — сценарии отчётов `dayNN.mjs` (скриншоты Playwright + docx по образцу ПР 13); перед запуском `node tools/report/serve.mjs`.
- `.claude/skills/` — навыки проекта: `design-taste-frontend` (taste-skill), `web-design-guidelines`, `playwright-cli`.
- `.mcp.json` — MCP-сервер Context7 (свежая документация библиотек; ключ API необязателен).
- `.claude-sync/` — копия памяти и журнала чата Claude Code для переноса на другой компьютер (см. «Другой компьютер»).

## Состояние (на 21.10.2026)
- Дни 1–7 восстановлены по отчётам (исходники со старого компьютера пропали).
- День 8 сделан: вход и регистрация в две колонки, `validation.js` + `/api/check`, профиль игрока (аватар, цвет, проверка микрофона, смена пароля), светлая тема.
- Интерфейс переделан навыком taste-skill (Inter, слои светлотой, цвет только на данных — зелёный `#c6f24e`, белая кнопка-«таблетка», боковая панель + верхняя строка), фоны по просьбе — тёмно-фиолетовые. Редизайн описан в отчёте ПР 15.
- День 9 сделан (ПР 16): главная с каталогом паков, страница пака; вход и регистрация с примером лобби (Showcase, «Пингвины Мадагаскара»).
- День 10 сделан (ПР 17): база из 16 таблиц (паки, персонажи, реплики, раунды, дубли, голоса, подписки, лайки, жалобы; rooms — лобби с join_code), PackDAO/RoundDAO/TakeDAO/VoteDAO, LobbyCodeUtil, каталог из базы, лайк. Проверок всего 145.
- День 11 сделан (ПР 18): мастер /packs/new (файл MP4/WebM до 100 МБ или YouTube, обрезка до 2 мин, кадр-превью, фоновая дорожка), UploadServlet (сигнатуры), MediaServlet (Range), черновик и его удаление с файлами. Загрузки — в `C:dev	omcat9oicelab-uploads` (или `uploads.dir` в `conf/voicelab.properties` Tomcat). Пример видео для отчётов: `C:devsamplessintel_trailer-480p.mp4` (download.blender.org). Проверок всего 176.
- День 12 сделан (ПР 19): редактор /packs/edit (волна decodeAudioData, автопоиск речи, блоки реплик, персонажи до 8, предпросмотр с суфлёром), автосохранение JSON /packs/markup, публикация с отметкой о правах (rights_confirmed, published_at; миграция day12_publish.sql). Проверок всего 195.
- День 13 сделан (ПР 20): лобби /lobby/new, /lobby/{код} (комната = лобби), WebSocket /ws/lobby/{код} (LobbyWebSocket, пакет lobby: LobbyManager, LobbyState — в памяти; место 60 с, до 8 игроков, гость — зритель), ws-client.js с переподключением; таймера и числа раундов нет (миграция day13_lobby.sql удаляет round_seconds/round_count). Проверок всего 222.
- День 14 сделан (ПР 21): «Начать» в лобби создаёт раунд (LobbyManager.start, роли — Round.assignRoles: персонажи по очереди игрокам по ID), студия /studio/{раунд} (StudioController; player.js — общий плеер видео/YouTube, им же пользуется редактор; prompter.js — отсчёт 3-2-1 и караоке; timeline.js), сценарий /api/packs/{id}/script. «По ролям»: игроков не больше персонажей. Проверок всего 238.
- День 15 сделан (ПР 22): запись в студии (recorder.js — MediaRecorder WebM/Opus, noise-gate.js, latency.js — калибровка хлопком → users.latency_ms), TakeController: POST /api/takes (своя реплика, фаза RECORDING, WebM до 5 МБ, замена дубля, takes.offset_ms), GET /api/rounds/{id} (студия опрашивает раз в 3 с), POST /api/latency; RoundProgress — когда все записали, раунд → REVIEW (замена таймера). Файлы дублей лежат в voicelab-uploads/take и удаляются вместе с паком (не при удалении комнаты напрямую в базе). Исправлено: main.js скрывал и скрытые блоки .notice-success. Миграция day15_takes.sql. Проверок всего 258.
- День 16 сделан (ПР 23): effects.js (6 эффектов, chain/play/render через OfflineAudioContext — тот же код для студии, просмотра и экспорта), worklets/pitch-shifter.js (AudioWorklet, задержка 30 мс компенсируется), эффект на реплику, смена без перезаписи POST /api/takes/effect, самопрослушивание; эффект PHONE (миграция day16_effects.sql). /test/effects — 8 проверок сервера + 10 измерений звука в браузере (их не видно при подсчёте HTML без браузера). Проверок сервера всего 266. В tools/report/shots.mjs снимок элемента отключает закреплённую верхнюю строку.
- День 17 сделан (ПР 24): RoundService (lobby) — фазы RECORDING → REVIEW → VOTING → RESULTS → FINISHED только на сервере, рассылка по WebSocket лобби (каждому своё: mine, myVote), версии в случайном порядке без имён, startAt от сервера, ScheduledExecutorService для смены версий; ScoreService (3/2/1 + 1 за все реплики, общее место при равенстве), RoundDAO.leaderboard, голосуют и зрители, ResultsController /results/{раунд}; студия: round.js, playback.js, voting.js. Проверок сервера всего 287.
- День 18 сделан (ПР 25): режим «По ролям» — роли в лобби (RoleAssignmentService: взять/отказаться, ведущий переназначает, «Случайно»; при начале свободные роли раздаются, лишние игроки — зрители, персонаж без игрока — оригинал; Round.assignRoles удалён, роль игрока — round_players.character_id), очередь реплик в RoundService (checkTurn до сохранения дубля, turnStart → остальные смотрят вместе, passTurn «Дальше», skipLine ведущим, membersChanged — реплики ушедшего пропускаются), общий просмотр без голосования, реакции значками r-* (не эмодзи), итоги с cast, таблица saved_dubs + DubController /api/dubs, вкладка «Мои озвучки» → /results/{раунд} с пересмотром (dub-replay.js). Студия: turns.js через точки расширения studio.js (turn, onNext, onRecordStart, focusLine), блоки режима — data-mode. Тесты дней 14–15 переписаны под новые правила (день 15 — параллельный режим). Миграция day18_roles.sql. Проверок сервера всего 311.
- День 19 сделан (ПР 26): export.js — сведение в OfflineAudioContext (оригинал своего клипа −10 % на репликах или фоновая дорожка, дубли с offset/latency и эффектами, выравнивание громкости, компрессор, −1 дБ), workers/encoder-worker.js (WAV PCM 16 бит, MP3 lamejs 192 кбит/с; lib/lame.min.js, LGPL), видео WebM через canvas + MediaRecorder с fixDuration (у YouTube — только звук). ExportController: POST /api/exports (игрок раунда после итогов, параллельно — своя версия, сигнатура, лимит 20), файл с Range и ?download=1, /replay/{id} и /replay/s/{ключ} без входа, share/public/like/delete (удаляет владелец или админ). Файлы — voicelab-uploads/export, MediaServlet их не отдаёт; удаляются с паком. Галерея недели и «Мои файлы» на главной. Миграция day19_exports.sql (exports: user_id, round_id, version_of, WEBM, kind, share_key, is_public; таблица export_likes — всего 18 таблиц). /test/exports — 33 проверки сервера + 10 в браузере. Проверок сервера всего 344. Bash-инструмент превращает \r\n в командах в настоящие переводы строк — правки с такими escape писать через Write.
- Следующий шаг: день 20 (панель администратора, модерация, уведомления); на каждый день — отчёт в `отчеты/`.

## Решения по продукту
- Выбора роли при регистрации нет (с 21.10.2026): каждый новый пользователь — MAIN_USER, может загружать своё видео, создавать паки и лобби. GUEST и ADMIN назначает только администратор; Viewer_01 — тестовый гость.
- Таймера раунда и числа раундов нет (с 24.10.2026, решение пользователя): запись заканчивается, когда все игроки озвучили свои реплики; от зависания защищают исключение игрока ведущим и потеря места через 60 с без связи; следующую сцену ведущий начинает из лобби. План (дни 14–17) про таймер — выполнять с этой поправкой. Голосование (день 17) тоже без таймера: заканчивается, когда проголосовали все, у кого есть за кого, или ведущий нажимает «Подвести итоги»; запись ведущий может завершить досрочно («Завершить запись»). Таймер сервера остаётся только у показа версий (сцена + пауза). «По ролям» (день 18) — без 30 с на реплику: ход передаёт игрок кнопкой «Дальше», застрявшую реплику пропускает ведущий.
- Голосовых тегов нет: в профиле вместо них описание «о себе» (`users.bio`, до 300 символов, миграция `day08_profile.sql`); при регистрации не спрашивается.

## Правила кода
- Комментарии и тексты интерфейса — по-русски; разделы в классах размечены `// ===== РАЗДЕЛ =====`.
- Права проверяются на сервере; вывод пользовательских данных в JSP только через `c:out`.
- Каждый день — своя проверочная страница `/test/...` и при изменении схемы — скрипт в `database/migrations/`.
- Дизайн: правила taste-skill для экранов приложения (`.claude/skills/design-taste-frontend/references/app-screens.md`), без градиентов, стекла, теней, эмодзи и фиолетового. Превью без Tomcat: `python .taste-skill/build_preview.py`, проверка: `node .claude/skills/design-taste-frontend/scripts/inspect.mjs --app .taste-skill/preview/rooms.html --allow icon-chips`.

## Другой компьютер
1. `winget install Git.Git GitHub.cli OpenJS.NodeJS.LTS`, затем `npm install -g @playwright/cli@latest`.
2. `gh auth login`, `gh repo clone <логин>/voicelab` в нужную папку, открыть её в VS Code.
3. `powershell -ExecutionPolicy Bypass -File restore-claude.ps1` — вернуть память и чат Claude Code; перезапустить VS Code.
4. Перед уходом с компьютера: `powershell -ExecutionPolicy Bypass -File sync-claude.ps1`, затем `git add -A`, `git commit -m "..."`, `git push`.

## Среда разработки (компьютер RAGHU)
- JDK 17 (Temurin, `JAVA_HOME`), Maven `C:\dev\maven`, Tomcat 9.0.123 `C:\dev\tomcat9`, MySQL 8.4.13 `C:\dev\mysql` (данные `C:\dev\mysql-data`, служба `MySQL84`, root / `root` — только локально).
- Собрать и перезапустить: `powershell -ExecutionPolicy Bypass -File run-dev.ps1`, остановить: `... run-dev.ps1 -Stop`. Приложение: http://localhost:8080/VoiceLab/
- Пересоздать базу: `Get-Content database\setup.sql -Raw -Encoding UTF8 | C:\dev\mysql\bin\mysql.exe -u root -proot --default-character-set=utf8mb4`.
