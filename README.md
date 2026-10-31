# VoiceLab

Браузерная игра-вечеринка для совместной переозвучки видео (по образцу Dub Together). Учебный проект по предмету
«Технология разработки ПО», группа ПО-2408.

Игроки заходят в лобби по коду, получают реплики из короткого фрагмента фильма, записывают их микрофоном прямо
в браузере, накладывают голосовые эффекты, смотрят все версии сцены и голосуют за лучшую. Есть два режима:
параллельный (каждый озвучивает всю сцену) и «По ролям» (каждый — своего персонажа, по очереди). Готовую озвучку
можно скачать (WAV, MP3, видео WebM) и выложить в общую галерею.

Сцену можно взять из своего видеофайла или из ролика YouTube, VK Видео и Rutube: ссылка с отметкой времени сразу
задаёт начало сцены, а поиск фильма на Кинопоиске подставляет название и официальные трейлеры и отрывки
(Кинопоиск отдаёт только описание и ссылки на ролики — сами фильмы не встраиваются). Текст реплик для пака
из своего видео можно получить автоматически: кнопка «Расшифровать речь» в редакторе распознаёт речь сцены
программой whisper.cpp на сервере.

## Стек
Java 17 (сервлеты, JSP, JSTL, WebSocket), Apache Tomcat 9, MySQL 8, Maven; CSS и JavaScript без фреймворков
(Web Audio API, MediaRecorder, AudioWorklet).

## Запуск
1. База: `mysql -u root -p --default-character-set=utf8mb4 < database/setup.sql` — создаёт `voicelab_db`,
   пользователя `voicelab` и тестовые данные.
2. Сборка: `mvn clean package` → `target/VoiceLab.war` (с проверочными страницами `/test/*`);
   `mvn -P release clean package` — итоговая сборка без них.
3. Скопировать war в `webapps` Tomcat 9 и открыть http://localhost:8080/VoiceLab/.
   Микрофон в браузере работает только на `localhost` или по HTTPS — настройка HTTPS описана в руководстве
   программиста (пояснительная записка, раздел 7).
4. Необязательно — поиск фильма на Кинопоиске: получить ключ на kinopoiskapiunofficial.tech и вписать
   `kinopoisk.apiKey=…` в `conf/voicelab.properties` Tomcat. Без ключа мастер пака работает со ссылками.
5. Необязательно — расшифровка речи: скачать `whisper-bin-x64.zip` со страницы выпусков github.com/ggml-org/whisper.cpp
   и модели с huggingface.co/ggerganov/whisper.cpp: `ggml-small.bin` (быстрая) и `ggml-large-v3-turbo-q5_0.bin`
   (точная — для русского почти без ошибок, около 2 с на секунду сцены на 4 ядрах). Пути — `whisper.cli`,
   `whisper.model` и `whisper.model.accurate` в `conf/voicelab.properties` (по умолчанию — папка `C:\dev\whisper`).
   Без программы кнопки «Расшифровать речь» в редакторе нет.

На компьютере разработчика всё это делает `run-dev.ps1`.

## Структура
| Папка | Что внутри |
|---|---|
| `src/main/java/com/voicelab` | `models`, `dao` (JDBC, PreparedStatement), `controllers`, `lobby` (лобби и раунды в памяти), `service`, `filters`, `util`, `demo` (пример лобби на входе), `testpages` |
| `src/main/webapp` | страницы JSP, `css/style.css`, `js/` (студия, эффекты, экспорт, синхронизация) |
| `database` | `setup.sql` и миграции для уже развёрнутой базы |
| `tools/report`, `tools/note`, `tools/demo` | сценарии отчётов, пояснительной записки и подготовки к защите |
| `docs` | чек-лист сценариев и найденных ошибок, отчёт о синхронизации |
| `отчеты` | отчёты по практическим работам, пояснительная записка, презентация и сценарий демонстрации |

## Быстродействие
- Соединения с MySQL — из пула (`DBConnection`, tomcat-jdbc из `lib` Tomcat; в war не входит).
- Стили и скрипты подключаются с `?v=<контрольная сумма>` и кэшируются браузером на год (`StaticCacheFilter`).
- Сжатие gzip включается в `conf/server.xml`: к коннектору добавить
  `compression="on" compressionMinSize="1024" useSendfile="false"` и
  `compressibleMimeType="text/html,text/css,text/javascript,application/javascript,application/json,image/svg+xml,text/plain"`
  (`tools/demo/deploy_clean.mjs` делает это сам).

## Проверка
- `mvn test` — 73 модульных теста JUnit 5 (`src/test/java`): ссылки на ролики, формы, пароли, лимиты, JSON,
  сигнатуры файлов, очки, разметка пака, нарезка речи, субтитры, значки. На GitHub их при каждом push запускает
  `.github/workflows/tests.yml` вместе с итоговой сборкой и Javadoc.
- `/test/all` — все автоматические проверки по дням разработки с общим итогом.
- `node tools/report/smoke23.mjs` — дымовой прогон интерфейса в браузере.
- `mvn javadoc:javadoc` и `node tools/javadoc-check.mjs` — документация программиста.

## Видео в примерах
Sintel и Elephants Dream — © Blender Foundation, лицензия CC BY (download.blender.org).
Кодер MP3 — lamejs (LGPL), `src/main/webapp/lib/lame.min.js`.
