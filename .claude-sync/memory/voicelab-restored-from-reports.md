---
name: voicelab-restored-from-reports
description: "VoiceLab (college practice project, ПО-2408) — days 1–7 rebuilt from отчеты/*.docx on 2026-10-20, now following the Dub Together plan; day 8 done"
metadata:
  node_type: memory
  type: project
  originSessionId: 7dd7eed9-af19-4a6a-9faa-d1fb53d9e9a3
  modified: 2026-10-20T21:01:31.482Z
---

VoiceLab is a student web app (Java 17 servlets/JSP, Maven, Tomcat 9, MySQL 8). Built day-by-day as practical works (ПР 8 = day 1 … ПР 14 = day 7). Source was lost with the old PC; on 2026-10-20 days 1–7 were reconstructed from the reports in `отчеты/`.

On 2026-10-20 the user re-planned days 8–25 to make the project like the game **Dub Together** (lobby by code, packs = video scenes with marked lines, «Параллельный» mode with voting, «По ролям» mode, voice effects, export). The detailed plan is `отчеты/План разработки VoiceLab (дни 7-25) — Dub Together.docx` — follow it day by day.

Design: on 2026-10-21 the UI was fully redesigned with the taste-skill (.claude/skills/design-taste-frontend, app-screen run, style `true-black-flat`, seed 2140912347): #000/#111/#2a2a2a lightness steps, Inter, lime #c6f24e only on data (mic level), white pill primary, sidebar+64px top bar shell, SVG sprite img/icons.svg (12 avatar icons, no emoji), player colours as pale tints via `--player`. This deliberately departs from the day-7 report (glass/violet) — the day-9 report should mention the redesign. Static previews: `.taste-skill/build_preview.py` → `.taste-skill/preview/`, checked with `inspect.mjs --app --allow icon-chips` (avatars are identity circles).

Progress: day 8 (login/register two-column + validation.js + /api/check, profile with avatar/color/mic check/password change, light theme, /test/profile) written 2026-10-20. Next is day 9 (dashboard + pack catalog).

**Why:** the teacher grades against the reports/plan, so file names, URLs and test pages (/test/*) should match the plan.

**How to apply:** keep the established style (Russian comments, `// ===== SECTION =====` blocks, PreparedStatement DAOs, a /test/* page per day, migration script in database/migrations/ for schema changes). As of 2026-10-20 the PC had no JDK/Maven/MySQL/Tomcat, so nothing had been compiled yet. On 2026-10-20 23:10 all project files vanished from the OneDrive Desktop folder (not in Recycle Bin; cause unknown, likely OneDrive) and were restored by replaying Write/Edit calls from the session transcript — check files exist before editing, and push the user toward a backup (git).
