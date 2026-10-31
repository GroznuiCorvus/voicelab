---
name: voicelab-restored-from-reports
description: "VoiceLab (college practice project, ПО-2408) — days 1–7 rebuilt from отчеты/*.docx, following the Dub Together plan; days 8–23 done with reports ПР 15–30"
metadata:
  node_type: memory
  type: project
  originSessionId: 7dd7eed9-af19-4a6a-9faa-d1fb53d9e9a3
  modified: 2026-10-28T14:42:33.432Z
---

VoiceLab is a student web app (Java 17 servlets/JSP, Maven, Tomcat 9, MySQL 8). Built day-by-day as practical works (ПР 8 = day 1 … day N = ПР N+7). Source was lost with the old PC; on 2026-10-20 days 1–7 were reconstructed from the reports in `отчеты/`.

On 2026-10-20 the user re-planned days 8–25 to make the project like the game **Dub Together**. The detailed plan is `отчеты/План разработки VoiceLab (дни 7-25) — Dub Together.docx` — follow it day by day; standing request: "делай дальше по плану и на каждый день отчёт" (a .docx per day built by `tools/report/dayNN.mjs`).

Design: taste-skill app-screen rules, Inter, colour only on data, but dark purple backgrounds at the user's request (2026-10-21). Login/register show the same lobby example on the left (Showcase, «Пингвины Мадагаскара», made-up nicknames — the user asked not to show test-user names there).

Product decisions from the user (2026-10-21): no role choice at registration (everyone MAIN_USER, can upload video and dub); no voice tags — profile has a free-text «О себе» (`users.bio`, 300 chars) instead. 2026-10-24: no round timer and no round count — a round ends when every player has dubbed their lines (host can kick an idle player; 60 s without connection loses the place); apply this to plan days 14–15.

Progress (2026-10-26): days 8–25 done (whole plan); reports ПР 15–32 in `отчеты/`, ПР 15/16 later amended with the above changes. /test/all runs everything: 406 server + 20 in-browser checks pass. Chat sync now gzips the transcript into 40 MB parts. Voting (day 17) also has no timer: ends when all voted or host ends it. Day 18 «По ролям» also has no per-line 30 s timer: the player passes the turn («Дальше»), the host skips a stuck line. Day 19: mixdown/export (WAV, MP3 via lamejs, WebM), /replay share links, weekly gallery. Day 20: admin panel, blocking, moderation, notifications, lobby invites. Day 21: security (CSP, rate limits, SameSite), /test/all, docs/checklist.xlsx. Day 22: clock sync, video drift correction, 4-window stand (Edge, Firefox, skewed clock, phone on 3G), docs/sync-report.xlsx. Day 23: BaseController/BaseDAO/api.js refactor, testpages package + release profile, Javadoc clean. Day 24: explanatory note built by tools/note/make_note.mjs (39 pp). Day 25: defense prep in tools/demo (clean Tomcat + HTTPS 8443, demo set, rehearsals, scenario docx, VoiceLab.pptx). Plan finished — further work only on user request. 2026-10-28 (after plan, user request): whole-project review fixes; new video sources VK Видео + Rutube and Kinopoisk film search (/test/sources). User refused pirate sites (Kinogo) — only legal embeds/trailers. YouTube on this cloud server shows «вы не бот» — not our bug. Kinopoisk API key not yet provided by the user. Don't reset the DB without asking: it holds the user's own account/pack («Глент») and the demo set. The plan's real hardware (second laptop, phone, 3 mics) was simulated — reports say so. 2026-10-31: speech transcription (whisper.cpp, user permitted running it; accurate model for Russian). Then the user picked JUnit tests + GitHub Actions from an ideas list (65 tests, `.github/workflows/tests.yml`; mvn package now runs tests). Then «оптимизируй все» (31.10): DB pool, static cache+gzip, lobby sweeper fix. Then stats+achievements and subtitles (.srt + burned into WebM). Remaining ideas not chosen yet: QR in lobby, Docker, PWA, take text check + timing accuracy, big-screen mode, highlights reel, scene translation, profanity filter, persistent whisper-server, public server.

**Why:** the teacher grades against the reports/plan, so file names, URLs and test pages (/test/*) should match the plan, and reports must reflect what the code actually does.

**How to apply:** keep the established style (Russian comments, `// ===== SECTION =====` blocks, PreparedStatement DAOs, a /test/* page per day, migration script in database/migrations/ for schema changes). Many sources are CRLF — multi-line replacements must normalise line endings. The Bash tool turns \r\n escapes in a command into real line breaks, so write edit scripts containing escapes with the Write tool. Files once vanished from a OneDrive folder; the repo is now on private GitHub — commit and push after each day.
