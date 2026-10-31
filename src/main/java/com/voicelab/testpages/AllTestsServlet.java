package com.voicelab.testpages;

import java.io.IOException;
import java.io.PrintWriter;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

/**
 * Сводная проверочная страница (день 21): http://localhost:8080/VoiceLab/test/all
 * Запускает все проверочные страницы дней 3–22 по очереди во фрейме и показывает общий итог.
 * По очереди, а не одновременно: проверки создают и удаляют временные лобби и раунды тех же тестовых
 * пользователей и не должны мешать друг другу. Проверки звука (дни 16 и 19) выполняет браузер — страница ждёт,
 * пока список #audio получит data-state="done", и считает их тоже.
 */
@WebServlet("/test/all")
public class AllTestsServlet extends HttpServlet {

    /** Путь, день и что проверяется — как на стартовой странице. */
    static final String[][] PAGES = {
            {"users", "3", "User и UserDAO"},
            {"rooms", "4", "Room, RoomDAO и MediaDAO"},
            {"auth", "5", "Регистрация, вход, код из письма"},
            {"roomcontroller", "6", "Управление комнатами и права"},
            {"profile", "8", "Профиль игрока и проверка форм"},
            {"dashboard", "9", "Главная и каталог паков"},
            {"packs", "10", "Паки, раунды, дубли и голоса в базе"},
            {"packcreator", "11", "Загрузка видео, перемотка, черновик пака"},
            {"editor", "12", "Разметка реплик и публикация пака"},
            {"lobby", "13", "Лобби по коду и WebSocket"},
            {"studio", "14", "Студия записи: сценарий, роли, суфлёр"},
            {"takes", "15", "Запись реплик: дубли, перезапись, конец записи"},
            {"effects", "16", "Голосовые эффекты: сервер и звук"},
            {"round", "17", "Параллельный режим: просмотр, голосование, итоги"},
            {"roles", "18", "Режим «По ролям»: роли, очередь реплик, общая озвучка"},
            {"exports", "19", "Сведение и экспорт: файлы, «Поделиться», галерея"},
            {"admin", "20", "Администрирование, модерация, уведомления"},
            {"security", "21", "Безопасность: инъекции, XSS, права, загрузки, подбор, заголовки"},
            {"sync", "22", "Синхронизация: часы, задержка микрофона, подстройка видео, обрывы"},
            {"sources", "+", "Источники видео: VK Видео, Rutube, отметка времени, поиск на Кинопоиске"},
            {"speech", "+", "Расшифровка реплик: whisper.cpp на сервере, права, проверка звука"},
            {"stats", "+", "Статистика игрока, значки, игрок недели, субтитры .srt и в видео"}
    };

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        resp.setContentType("text/html;charset=UTF-8");
        PrintWriter out = resp.getWriter();
        TestHttp.begin(out, "VoiceLab — все проверки", "Все автоматические проверки VoiceLab (дни 3–22)");
        out.println("<style>.run{width:100%;height:0;border:0;visibility:hidden}td.n{text-align:right}"
                + "#summary{margin:14px 0;font-size:18px}tr.is-running td{color:#fc6}</style>");
        out.println("<p id='summary' data-state='running'>Проверки идут по очереди…</p>");
        out.println("<table><thead><tr><th>День</th><th>Страница</th><th>Что проверяется</th>"
                + "<th>Успешно</th><th>Ошибок</th><th>Время, с</th></tr></thead><tbody>");
        for (String[] p : PAGES) {
            out.println("<tr data-page='" + p[0] + "'><td>" + p[1] + "</td><td><a href='" + p[0] + "'>/test/" + p[0] + "</a></td><td>"
                    + TestHttp.esc(p[2]) + "</td><td class='n ok'>—</td><td class='n fail'>—</td><td class='n time'>—</td></tr>");
        }
        out.println("</tbody></table><ol id='failures'></ol><iframe class='run' title='Проверка'></iframe>");
        out.println("<script>" + RUNNER + "</script></body></html>");
    }

    /** Запуск по очереди: загрузить страницу во фрейм, дождаться проверок звука, посчитать ✔ и ✘. */
    private static final String RUNNER = """
            (function () {
              var rows = Array.prototype.slice.call(document.querySelectorAll('tr[data-page]'));
              var frame = document.querySelector('iframe.run'), summary = document.getElementById('summary');
              var total = { ok: 0, fail: 0 }, started = Date.now();
              function wait(doc, done) {
                var audio = doc.getElementById('audio'), t0 = Date.now();
                (function check() {
                  if (!audio || audio.getAttribute('data-state') === 'done' || Date.now() - t0 > 180000) done();
                  else setTimeout(check, 300);
                })();
              }
              function run(i) {
                if (i >= rows.length) {
                  summary.textContent = 'Итого: ' + total.ok + ' проверок выполнено, ошибок: ' + total.fail + ', страниц: ' + rows.length
                    + ', время ' + Math.round((Date.now() - started) / 1000) + ' с';
                  summary.className = total.fail ? 'fail' : 'ok';
                  summary.setAttribute('data-state', 'done');
                  return;
                }
                var row = rows[i], t0 = Date.now();
                row.className = 'is-running';
                summary.textContent = 'Идёт /test/' + row.getAttribute('data-page') + ' (' + (i + 1) + ' из ' + rows.length + ')…';
                frame.onload = function () {
                  var doc = frame.contentDocument;
                  wait(doc, function () {
                    var ok = doc.querySelectorAll('li.ok').length;
                    var bad = Array.prototype.slice.call(doc.querySelectorAll('li.fail, p.fail'));
                    total.ok += ok; total.fail += bad.length;
                    row.querySelector('.ok').textContent = ok;
                    row.querySelector('.fail').textContent = bad.length;
                    row.querySelector('.time').textContent = ((Date.now() - t0) / 1000).toFixed(1);
                    row.className = bad.length ? 'fail' : '';
                    bad.forEach(function (b) {
                      var li = document.createElement('li');
                      li.className = 'fail';
                      li.textContent = '/test/' + row.getAttribute('data-page') + ': ' + b.textContent;
                      document.getElementById('failures').appendChild(li);
                    });
                    run(i + 1);
                  });
                };
                frame.src = row.getAttribute('data-page');
              }
              run(0);
            })();
            """;
}
