"""Статичные копии экранов VoiceLab для проверки taste-skill (inspect.mjs) без Tomcat.
Разметка повторяет JSP (header.jsp, rooms.jsp, profile.jsp, login.jsp, home.jsp, index.jsp) с примерными данными;
style.css, js и icons.svg копируются из src/main/webapp — проверяется настоящий стиль проекта."""
import shutil
from html import escape
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
WEB = ROOT / "src" / "main" / "webapp"
OUT = Path(__file__).resolve().parent / "preview"

if OUT.exists():
    shutil.rmtree(OUT)
OUT.mkdir(parents=True)
for sub in ("css", "js", "img"):
    shutil.copytree(WEB / sub, OUT / sub)

ME = {"name": "VoiceMaster", "role": "Организатор", "email": "actor1@mail.com", "color": "#5b9dff",
      "avatar": "headphones", "tags": "баритон, драматический"}


def head(title):
    return f"""<!DOCTYPE html>
<html lang="ru">
<head>
<meta charset="UTF-8"><meta name="viewport" content="width=device-width, initial-scale=1">
<title>{escape(title)} — VoiceLab</title>
<link rel="preconnect" href="https://fonts.googleapis.com"><link rel="preconnect" href="https://fonts.gstatic.com" crossorigin>
<link rel="stylesheet" href="https://fonts.googleapis.com/css2?family=Inter:wght@400;500;600&display=swap">
<link rel="stylesheet" href="css/style.css">
<script src="js/theme.js"></script>
</head>"""


def avatar(key, color, cls="avatar"):
    return f'<span class="{cls}" style="--player:{color}"><svg aria-hidden="true"><use href="img/icons.svg#av-{key}"/></svg></span>'


def icon(name):
    return f'<svg class="icon" aria-hidden="true"><use href="img/icons.svg#{name}"/></svg>'


def shell(title, nav, body, scripts=()):
    def item(key, href, ic, label):
        cur = ' aria-current="page"' if key == nav else ""
        return f'<a class="nav-item" href="{href}"{cur}>{icon(ic)}{label}</a>'
    extra = "".join(f'<script src="js/{s}.js"></script>' for s in scripts)
    return f"""{head(title)}
<body data-ctx="" class="signed-in">
<div class="app">
  <aside class="sidebar" id="sidebar" aria-label="Разделы">
    <a class="wordmark" href="home.html"><span class="wordmark-mark"><svg aria-hidden="true"><use href="img/icons.svg#i-mark"/></svg></span>VoiceLab</a>
    <p class="group-label">Игра</p>
    {item('home', 'home.html', 'i-home', 'Главная')}
    {item('rooms', 'rooms.html', 'i-rooms', 'Комнаты')}
    <p class="group-label">Аккаунт</p>
    {item('profile', 'profile.html', 'i-user', 'Профиль игрока')}
    <div class="bottom">
      <a class="person" href="profile.html">{avatar(ME['avatar'], ME['color'])}<span><b>{ME['name']}</b><small>{ME['role']}</small></span></a>
      <a class="nav-item" href="index.html">{icon('i-logout')}Выйти</a>
    </div>
  </aside>
  <div class="main">
    <header class="topbar">
      <button type="button" class="btn btn-ghost btn-icon menu-toggle" data-menu-toggle aria-controls="sidebar" aria-expanded="false" aria-label="Открыть меню">{icon('i-menu')}</button>
      <nav class="crumbs" aria-label="Где вы"><a href="home.html">VoiceLab</a><span aria-hidden="true">/</span><b>{escape(title)}</b></nav>
      <div class="topbar-right">
        <button type="button" class="btn btn-ghost btn-icon theme-toggle" data-theme-toggle title="Сменить тему" aria-label="Сменить тему">{icon('i-sun')}</button>
        <span class="topbar-divider" aria-hidden="true"></span>
        <a class="person" href="profile.html" title="Профиль игрока">{avatar(ME['avatar'], ME['color'])}<span class="person-text"><b>{ME['name']}</b><small>{ME['role']}</small></span></a>
      </div>
    </header>
    <main class="canvas">
{body}
    </main>
    <footer class="footer">VoiceLab, переозвучка видео вместе с друзьями · 2026</footer>
  </div>
</div>
<script src="js/main.js"></script><script src="js/validation.js"></script>{extra}
</body></html>"""


def guest(title, body):
    return f"""{head(title)}
<body data-ctx="" class="guest">
<div class="main">
  <header class="topbar">
    <a class="wordmark" href="index.html"><span class="wordmark-mark"><svg aria-hidden="true"><use href="img/icons.svg#i-mark"/></svg></span>VoiceLab</a>
    <div class="topbar-right">
      <button type="button" class="btn btn-ghost btn-icon theme-toggle" data-theme-toggle title="Сменить тему" aria-label="Сменить тему">{icon('i-sun')}</button>
      <a class="btn btn-ghost" href="login.html">Войти</a>
      <a class="btn btn-primary" href="login.html">Регистрация</a>
    </div>
  </header>
  <main class="canvas">
{body}
  </main>
  <footer class="footer">VoiceLab, переозвучка видео вместе с друзьями · 2026</footer>
</div>
<script src="js/main.js"></script><script src="js/validation.js"></script>
</body></html>"""


STEPS = """<ol class="round-steps" aria-label="Как идёт раунд">
  <li><span><b>Соберитесь в лобби</b>Ведущий создаёт лобби, друзья входят по 6-значному коду</span></li>
  <li><span><b>Выберите пак</b>Сцена из видео с репликами персонажей</span></li>
  <li><span><b>Озвучьте свои реплики</b>Суфлёр подсказывает текст, каждая реплика записывается отдельным дублем</span></li>
  <li><span><b>Посмотрите и проголосуйте</b>Все версии идут поверх видео, лучшая попадает на пьедестал</span></li>
</ol>"""

# ---------- Комнаты: примерные данные (как в БД после дней 1–6) ----------
ROOMS = [
    {"id": 74, "title": "Тренировка — Me at the zoo", "desc": "Первое видео YouTube, 19 секунд. Попробовать режим и проверить микрофон",
     "owner": "VoiceMaster", "yt": "jNQXAC9IVRw", "dur": "0:19", "private": False, "status": "ACTIVE", "mine": True},
    {"id": 73, "title": "Припев на троих", "desc": "Клип на 3:33, три голоса по очереди",
     "owner": "VoiceMaster", "yt": "dQw4w9WgXcQ", "dur": "3:33", "private": False, "status": "ACTIVE", "mine": True},
    {"id": 2, "title": "Дубляж трейлера фильма", "desc": "Дубляж официального трейлера",
     "owner": "VoiceMaster", "yt": None, "dur": "2:30", "private": True, "status": "FINISHED", "mine": True},
    {"id": 1, "title": "Озвучка Аниме (Серия 1)", "desc": "Озвучка первой серии, 3 персонажа",
     "owner": "VoiceMaster", "yt": None, "dur": "23:40", "private": False, "status": "ACTIVE", "mine": True},
]
assert len({r["id"] for r in ROOMS}) == len(ROOMS)


def room_row(r):
    thumb = (f'<img class="thumb" src="https://i.ytimg.com/vi/{r["yt"]}/mqdefault.jpg" alt="" width="96" height="54" loading="lazy">'
             if r["yt"] else f'<span class="thumb thumb-empty">Без превью</span>')
    access = (f'<span class="tag">{icon("i-lock")}По приглашению</span>' if r["private"]
              else f'<span class="tag">{icon("i-globe")}Открытая</span>')
    pill = {"ACTIVE": '<span class="pill pill-positive">Идёт озвучка</span>',
            "FINISHED": '<span class="pill">Завершена</span>'}[r["status"]]
    meta = f'{r["owner"]} · {"по приглашению" if r["private"] else "открытая"} · {r["dur"]}'
    return f"""<tr>
<td class="c-room"><div class="cell-room">{thumb}<div class="text"><span class="title">{escape(r['title'])}</span><span class="sub">{escape(r['desc'])}</span><span class="mobile-meta">{meta}</span></div></div></td>
<td class="c-owner">{r['owner']}</td><td class="c-video n num">{r['dur']}</td><td class="c-privacy">{access}</td><td class="c-status">{pill}</td>
<td class="cell-actions"><a class="btn btn-sm" href="#">Изменить</a> <form class="inline"><button type="button" class="btn btn-danger btn-sm">Удалить</button></form></td>
</tr>"""


rooms_body = f"""<div class="title-row"><div><h1>Комнаты</h1><p class="sub">Открытые комнаты сообщества и ваши закрытые студии</p></div>
<div class="actions"><a class="btn btn-primary" href="#">Создать комнату</a></div></div>
<div class="notice notice-success">Комната создана</div>
<nav class="tabs" aria-label="Статус комнат"><a href="#" aria-current="page">Все</a><a href="#">Идёт озвучка</a><a href="#">Завершённые</a></nav>
<form class="toolbar" role="search" onsubmit="return false">
<label class="visually-hidden" for="rooms-q">Поиск</label><input id="rooms-q" type="search" placeholder="Название или описание">
<label class="visually-hidden" for="rooms-privacy">Доступ</label><select id="rooms-privacy"><option>Любой доступ</option><option>Открытые</option><option>По приглашению</option></select>
<button type="submit" class="btn">Найти</button><span class="spacer"></span><span class="count num">Комнат: {len(ROOMS)}</span></form>
<div class="table-wrap"><table class="rooms-table"><thead><tr><th scope="col">Комната</th><th scope="col">Владелец</th><th scope="col" class="n">Видео</th><th scope="col">Доступ</th><th scope="col">Статус</th><th scope="col"><span class="visually-hidden">Действия</span></th></tr></thead>
<tbody>{''.join(room_row(r) for r in ROOMS)}</tbody></table></div>"""

AVATARS = ["mic", "headphones", "clapper", "masks", "film", "speaker", "wave", "note", "star", "bolt", "moon", "play"]
COLORS = ["#5b9dff", "#4dd4e8", "#5ee6a8", "#ffd23f", "#ff9f43", "#ff7a6b", "#ff6fb1", "#d9b38c"]
av_opts = "".join(f'<label class="option" title="{k}"><input type="radio" name="avatar" value="{k}"{" checked" if k == ME["avatar"] else ""}>{avatar(k, ME["color"])}<span class="visually-hidden">{k}</span></label>' for k in AVATARS)
col_opts = "".join(f'<label class="option" title="{c}"><input type="radio" name="playerColor" value="{c}"{" checked" if c == ME["color"] else ""}><span class="swatch" style="--player:{c}"></span><span class="visually-hidden">{c}</span></label>' for c in COLORS)

profile_body = f"""<div class="settings">
<div class="title-row"><div><h1>Профиль игрока</h1><p class="sub">{ME['name']} · {ME['role']} · {ME['email']}</p></div></div>
<form onsubmit="return false"><section class="settings-section">
<div class="settings-label"><h2>Как вас видят в лобби</h2><p>Аватар и цвет отмечают вас в списке игроков, а цветом подсвечиваются ваши реплики в студии.</p>
<div class="well lobby-preview" data-profile-preview><div class="row">{avatar(ME['avatar'], ME['color'])}<span class="grow"><b>{ME['name']}</b><span class="sub">Ведущий · готов</span></span><span class="mic-dot on" title="Микрофон включён"></span></div></div></div>
<div class="panel">
<fieldset class="field"><legend>Аватар</legend><div class="avatar-grid">{av_opts}</div></fieldset>
<fieldset class="field"><legend>Цвет игрока</legend><div class="color-grid">{col_opts}</div></fieldset>
<div class="field"><label for="voiceTags">Голосовые теги</label><input id="voiceTags" type="text" value="{ME['tags']}"><span class="hint">По ним организаторы подбирают актёров на роли</span></div>
<div class="form-actions"><button type="submit" class="btn btn-primary">Сохранить профиль</button></div>
</div></section></form>
<section class="settings-section" data-mic-check>
<div class="settings-label"><h2>Микрофон</h2><p>В студии каждая реплика записывается отдельным дублем. Говорите обычным голосом: зелёная полоса должна доходить примерно до середины.</p></div>
<div class="panel">
<div class="field"><label for="micDevice">Устройство</label><select id="micDevice" data-mic-device><option>Микрофон (Realtek High Definition Audio)</option></select></div>
<div class="mic-meter" role="img" aria-label="Уровень сигнала микрофона"><span data-mic-level style="width:54%"></span></div>
<div class="mic-scale" aria-hidden="true"><span>−60 дБ</span><span>−30 дБ</span><span>0 дБ</span></div>
<p class="mic-status is-ok" data-mic-status>Микрофон работает</p>
<div class="form-actions"><button type="button" class="btn btn-ghost">Выключить</button><button type="button" class="btn">Записать 3 секунды</button></div>
</div></section>
<section class="settings-section">
<div class="settings-label"><h2>Пароль</h2><p>Не меньше 6 символов, хотя бы одна буква и одна цифра. Текущая сессия останется открытой.</p></div>
<div class="panel"><form data-validate novalidate onsubmit="return false">
<div class="field"><label for="currentPassword">Текущий пароль</label><input id="currentPassword" type="password" required></div>
<div class="field"><label for="newPassword">Новый пароль</label><input id="newPassword" type="password" value="Dubbing2026" data-rule="password" data-strength></div>
<div class="field"><label for="confirmPassword">Повторите новый пароль</label><input id="confirmPassword" type="password" value="Dubbing2026" data-match="newPassword"></div>
<div class="form-actions"><button type="submit" class="btn">Сменить пароль</button></div>
</form></div></section>
</div>"""

login_body = f"""<div class="auth">
<section class="auth-intro"><h1>Озвучивайте видео с друзьями</h1><p>Один раунд VoiceLab занимает 5–10 минут: соберитесь, выберите сцену, озвучьте и сравните версии.</p>{STEPS}</section>
<section class="panel" aria-labelledby="login-title"><h2 id="login-title">Вход в VoiceLab</h2><p>По логину или email</p>
<div class="notice notice-error" role="alert">Неверный логин или пароль</div>
<form data-validate novalidate onsubmit="return false">
<div class="field"><label for="login">Логин или email</label><input id="login" type="text" value="VoiceMaster" required></div>
<div class="field"><label for="password">Пароль</label><input id="password" type="password" required></div>
<button type="submit" class="btn btn-primary btn-block">Войти</button></form>
<p class="form-footer">Нет аккаунта? <a href="#">Зарегистрироваться</a></p></section></div>"""

home_body = f"""<div class="title-row"><div><h1>Главная</h1><p class="sub">Создайте комнату со сценой из YouTube или зайдите в открытую</p></div>
<div class="actions"><a class="btn btn-primary" href="#">Создать комнату</a></div></div>
<div class="grid">
<section class="panel span-7"><header><h2>Перед первой игрой</h2></header><div class="rows">
<div class="row"><span class="grow"><b>Проверьте микрофон</b><span class="sub">Полоса уровня и пробная запись на 3 секунды</span></span><a class="btn btn-sm" href="profile.html">Проверить</a></div>
<div class="row"><span class="grow"><b>Выберите аватар и цвет</b><span class="sub">Ими вас отмечают в лобби и в студии</span></span><a class="btn btn-sm" href="profile.html">Настроить</a></div>
<div class="row"><span class="grow"><b>Найдите комнату</b><span class="sub">Открытые комнаты сообщества и ваши студии</span></span><a class="btn btn-sm" href="rooms.html">Открыть список</a></div>
</div></section>
<section class="panel span-5"><header><h2>Ваш профиль</h2><a class="card-link" href="profile.html">Изменить</a></header>
<div class="person">{avatar(ME['avatar'], ME['color'], 'avatar avatar-lg')}<span><b>{ME['name']}</b><small>{ME['role']}</small></span></div>
<div class="rows" style="margin-top:12px"><div class="row"><span class="grow muted">Email</span><span>{ME['email']}</span></div>
<div class="row"><span class="grow muted">Голосовые теги</span><span>{ME['tags']}</span></div></div></section>
</div>"""

index_body = f"""<div class="landing"><section><h1>Переозвучка видео с друзьями</h1>
<p class="lead">Соберитесь в лобби по коду, озвучьте сцену из видео реплика за репликой и выберите лучшую версию голосованием. Работает в браузере, нужен только микрофон.</p>
<div class="actions"><a class="btn btn-primary" href="login.html">Создать аккаунт</a><a class="btn" href="login.html">Войти</a></div>{STEPS}</section>
<section class="panel"><header><h2>Проверки для разработки</h2><span class="meta">по дням практики</span></header><div class="rows">
<a class="row" href="#"><span class="grow"><b>День 3</b><span class="sub">User и UserDAO</span></span><span class="muted num">11 проверок</span></a>
<a class="row" href="#"><span class="grow"><b>День 4</b><span class="sub">Room, RoomDAO и MediaDAO</span></span><span class="muted num">14 проверок</span></a>
<a class="row" href="#"><span class="grow"><b>День 5</b><span class="sub">Регистрация, вход, код из письма</span></span><span class="muted num">30 проверок</span></a>
<a class="row" href="#"><span class="grow"><b>День 6</b><span class="sub">Управление комнатами и права</span></span><span class="muted num">22 проверки</span></a>
<a class="row" href="#"><span class="grow"><b>День 7</b><span class="sub">Элементы интерфейса</span></span><span class="muted">образец</span></a>
<a class="row" href="#"><span class="grow"><b>День 8</b><span class="sub">Профиль игрока и проверка форм</span></span><span class="muted num">19 проверок</span></a>
</div></section></div>"""

pages = {
    "rooms.html": shell("Комнаты", "rooms", rooms_body),
    "profile.html": shell("Профиль игрока", "profile", profile_body, ("profile",)),
    "home.html": shell("Главная", "home", home_body),
    "login.html": guest("Вход", login_body),
    "index.html": guest("Переозвучка видео вместе", index_body),
}
# Значки встраиваются в страницу: при открытии превью с диска (file://) Chrome не загружает
# <use href="img/icons.svg#..."> из отдельного файла. В приложении на Tomcat внешний спрайт работает.
import re
sprite = re.sub(r"<!--.*?-->", "", (WEB / "img" / "icons.svg").read_text(encoding="utf-8"), flags=re.S)
sprite = sprite.replace("<svg ", '<svg style="display:none" aria-hidden="true" ', 1)
for name, html in pages.items():
    html = re.sub(r"(<body[^>]*>)", lambda m: m.group(1) + "\n<div data-inline-sprite>" + sprite + "</div>", html, count=1)
    (OUT / name).write_text(html.replace("img/icons.svg#", "#"), encoding="utf-8")
print("готово:", ", ".join(pages))
