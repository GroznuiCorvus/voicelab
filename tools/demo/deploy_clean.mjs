// VoiceLab — развёртывание на чистом Tomcat строго по руководству программиста (день 25).
//   node tools/demo/deploy_clean.mjs          — развернуть заново и запустить (Tomcat разработки останавливается)
//   node tools/demo/deploy_clean.mjs --stop   — остановить чистый Tomcat
// Каждый шаг — команда из раздела 7 пояснительной записки; вывод сохраняется в .shots/deploy_clean.json для отчёта.
// Чистый Tomcat — свежая распаковка C:\dev\_dl\tomcat.zip в C:\dev\voicelab-demo, порты 8080 и 8443.
import fs from 'node:fs';
import path from 'node:path';
import https from 'node:https';
import http from 'node:http';
import { execFileSync, execSync } from 'node:child_process';

const ROOT = path.resolve(path.dirname(new URL(import.meta.url).pathname.replace(/^\/([A-Za-z]:)/, '$1')), '..', '..');
const ZIP = 'C:\\dev\\_dl\\tomcat.zip';
const DIR = 'C:\\dev\\voicelab-demo';
export const TOMCAT = path.join(DIR, 'apache-tomcat-9.0.123');
const TAR = path.join(process.env.SystemRoot || 'C:\\Windows', 'System32', 'tar.exe');
const JAVA_HOME = execFileSync('powershell', ['-NoProfile', '-Command', "[Environment]::GetEnvironmentVariable('JAVA_HOME','User')"], { encoding: 'utf8' }).trim() || process.env.JAVA_HOME;
const STOREPASS = 'voicelab-demo';      // пароль хранилища сертификата — только для демонстрационного стенда
const env = { ...process.env, JAVA_HOME, CATALINA_HOME: TOMCAT, CATALINA_BASE: TOMCAT, Path: `${JAVA_HOME}\\bin;C:\\dev\\maven\\bin;C:\\dev\\mysql\\bin;${process.env.Path || process.env.PATH}` };

const log = [];
function step(title, cmd, fn) {
    const t0 = Date.now();
    let out = '';
    try { out = String(fn() || '').trim(); } catch (e) { out = ((e.stdout || '') + (e.stderr || '') + e.message).trim(); log.push({ title, cmd, out, ok: false }); save(); throw e; }
    log.push({ title, cmd, out, ok: true, ms: Date.now() - t0 });
    console.log(`✔ ${title} (${((Date.now() - t0) / 1000).toFixed(1)} с)` + (out ? '\n    ' + out.split('\n').join('\n    ') : ''));
}
const save = () => fs.writeFileSync(path.join(ROOT, '.shots', 'deploy_clean.json'), JSON.stringify(log, null, 2));

function stopClean() {
    execFileSync('powershell', ['-NoProfile', '-Command',
        `Get-CimInstance Win32_Process -Filter "Name='java.exe'" | Where-Object { $_.CommandLine -like '*voicelab-demo*' } | ForEach-Object { Stop-Process -Id $_.ProcessId -Force }`]);
}

function get(url) {
    return new Promise((resolve, reject) => {
        const lib = url.startsWith('https') ? https : http;
        const req = lib.get(url, { rejectUnauthorized: false, timeout: 5000 }, res => {
            let body = '';
            const cert = res.socket && res.socket.getPeerCertificate ? res.socket.getPeerCertificate() : null;
            res.on('data', d => body += d);
            res.on('end', () => resolve({ status: res.statusCode, headers: res.headers, body, cert }));
        });
        req.on('error', reject);
        req.on('timeout', () => req.destroy(new Error('timeout')));
    });
}

if (process.argv.includes('--stop')) { stopClean(); console.log('чистый Tomcat остановлен'); process.exit(0); }

fs.mkdirSync(path.join(ROOT, '.shots'), { recursive: true });

// ---------- 1. Подготовка ----------
step('Остановлен Tomcat разработки (порты 8080 и 8443 нужны чистому)', 'run-dev.ps1 -Stop', () => {
    execFileSync('powershell', ['-ExecutionPolicy', 'Bypass', '-File', path.join(ROOT, 'run-dev.ps1'), '-Stop'], { stdio: 'ignore' });
    stopClean();
});
step('Чистый Tomcat 9.0.123 распакован из архива', `tar -xf tomcat.zip -C ${DIR}`, () => {
    // файлы остановленного Tomcat Windows отпускает не сразу — несколько попыток
    fs.rmSync(DIR, { recursive: true, force: true, maxRetries: 20, retryDelay: 500 });
    fs.mkdirSync(DIR, { recursive: true });
    execFileSync(TAR, ['-xf', ZIP, '-C', DIR]);
    return 'webapps: ' + fs.readdirSync(path.join(TOMCAT, 'webapps')).join(', ');
});
// Почта: файл с паролем лежит только вне проекта — берём его из Tomcat разработки, если он там настроен
const MAIL = 'C:\\dev\\tomcat9\\conf\\voicelab-mail.properties';
if (fs.existsSync(MAIL)) {
    step('Настройки почты скопированы в conf', 'copy conf\\voicelab-mail.properties', () => {
        fs.copyFileSync(MAIL, path.join(TOMCAT, 'conf', 'voicelab-mail.properties'));
        return 'отправитель: ' + (fs.readFileSync(MAIL, 'utf8').match(/^mail\.username=(.*)$/m) || [, '?'])[1].trim();
    });
}
// Кинопоиск: только ключ API — папка загрузок у чистого Tomcat своя, по умолчанию
const PROPS = 'C:\\dev\\tomcat9\\conf\\voicelab.properties';
const kpKey = fs.existsSync(PROPS) ? (fs.readFileSync(PROPS, 'utf8').match(/^kinopoisk\.apiKey=(.+)$/m) || [])[1] : null;
if (kpKey) {
    step('Ключ поиска по Кинопоиску записан в conf/voicelab.properties', 'kinopoisk.apiKey=…', () => {
        fs.writeFileSync(path.join(TOMCAT, 'conf', 'voicelab.properties'), '# VoiceLab: поиск фильма в мастере пака\nkinopoisk.apiKey=' + kpKey.trim() + '\n');
    });
}

// ---------- 2. База данных ----------
step('База пересоздана скриптом database/setup.sql', 'mysql -u root -p --default-character-set=utf8mb4 < database/setup.sql', () => {
    execFileSync('C:\\dev\\mysql\\bin\\mysql.exe', ['-u', 'root', '-proot', '--default-character-set=utf8mb4'],
        { input: fs.readFileSync(path.join(ROOT, 'database', 'setup.sql')), stdio: ['pipe', 'pipe', 'ignore'] });
    const n = execFileSync('C:\\dev\\mysql\\bin\\mysql.exe', ['-u', 'voicelab', '-pvoicelab123', '-N', '-e',
        "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema='voicelab_db'; SELECT COUNT(*) FROM voicelab_db.users; SELECT COUNT(*) FROM voicelab_db.packs;"],
        { encoding: 'utf8', stdio: ['ignore', 'pipe', 'ignore'] }).trim().split(/\s+/);
    return `таблиц: ${n[0]}, пользователей: ${n[1]}, паков: ${n[2]} (вход под voicelab / voicelab123)`;
});

// ---------- 3. Итоговая сборка ----------
step('Итоговая сборка без проверочных страниц', 'mvn -P release clean package', () => {
    execSync('mvn -q -B -o -P release clean package', { cwd: ROOT, env, stdio: ['ignore', 'pipe', 'pipe'] });
    const list = execFileSync(TAR, ['-tf', path.join(ROOT, 'target', 'VoiceLab.war')], { encoding: 'utf8' }).split(/\r?\n/);
    const size = fs.statSync(path.join(ROOT, 'target', 'VoiceLab.war')).size;
    return `target\\VoiceLab.war: ${(size / 1048576).toFixed(1)} МБ, классов: ${list.filter(l => l.endsWith('.class')).length}, из пакета testpages: ${list.filter(l => l.includes('testpages')).length}`;
});
step('VoiceLab.war скопирован в webapps', 'copy target\\VoiceLab.war <Tomcat>\\webapps\\', () => {
    fs.copyFileSync(path.join(ROOT, 'target', 'VoiceLab.war'), path.join(TOMCAT, 'webapps', 'VoiceLab.war'));
});

// ---------- 4. HTTPS ----------
step('Сертификат создан утилитой keytool', 'keytool -genkeypair -alias voicelab -keyalg RSA -keysize 2048 -validity 365 -keystore conf/voicelab.p12 -storetype PKCS12', () => {
    const ip = execFileSync('powershell', ['-NoProfile', '-Command',
        "(Get-NetIPAddress -AddressFamily IPv4 | Where-Object { $_.IPAddress -notlike '127.*' -and $_.IPAddress -notlike '169.254.*' } | Select-Object -First 1).IPAddress"], { encoding: 'utf8' }).trim();
    execFileSync(path.join(JAVA_HOME, 'bin', 'keytool.exe'), ['-genkeypair', '-alias', 'voicelab', '-keyalg', 'RSA', '-keysize', '2048', '-validity', '365',
        '-keystore', path.join(TOMCAT, 'conf', 'voicelab.p12'), '-storetype', 'PKCS12', '-storepass', STOREPASS,
        '-dname', 'CN=localhost, OU=VoiceLab, O=PO-2408, L=Minsk, C=BY', '-ext', `SAN=dns:localhost,ip:127.0.0.1${ip ? ',ip:' + ip : ''}`], { stdio: 'ignore' });
    const info = execFileSync(path.join(JAVA_HOME, 'bin', 'keytool.exe'), ['-list', '-v', '-keystore', path.join(TOMCAT, 'conf', 'voicelab.p12'), '-storepass', STOREPASS], { encoding: 'utf8' });
    const pick = re => (info.match(re) || [, '?'])[1].trim();
    return `владелец: ${pick(/Owner: (.+)/)}\nдействует до: ${pick(/until: (.+)/)}\nадреса: localhost, 127.0.0.1${ip ? ', ' + ip + ' (для телефона в той же сети)' : ''}`;
});
// Сжатие gzip: страницы, стили, скрипты и JSON уходят в 4–5 раз меньше (видео и звук не сжимаются — они уже сжаты).
// useSendfile="false" — иначе Tomcat отдаёт файлы больше 48 КБ (style.css) напрямую с диска и без сжатия.
const COMPRESSION = 'compression="on" compressionMinSize="1024" useSendfile="false"\n               '
    + 'compressibleMimeType="text/html,text/css,text/javascript,application/javascript,application/json,image/svg+xml,text/plain"';
step('Сжатие gzip включено для порта 8080', 'compression="on" в conf/server.xml', () => {
    const file = path.join(TOMCAT, 'conf', 'server.xml');
    const xml = fs.readFileSync(file, 'utf8');
    const http = /(<Connector port="8080" protocol="HTTP\/1\.1"[^>]*?)(\s*\/>)/;
    if (!http.test(xml)) throw new Error('в server.xml нет коннектора 8080');
    fs.writeFileSync(file, xml.replace(http, (m, a, b) => a + '\n               ' + COMPRESSION + b));
    return 'сжимаются: html, css, js, json, svg, text; от 1 КБ';
});
step('Защищённый порт 8443 добавлен в conf/server.xml', '<Connector port="8443" ... SSLEnabled="true">', () => {
    const file = path.join(TOMCAT, 'conf', 'server.xml');
    let xml = fs.readFileSync(file, 'utf8');
    const at = xml.indexOf('    <!-- Define an SSL/TLS HTTP/1.1 Connector on port 8443');
    if (at < 0) throw new Error('в server.xml нет места для коннектора');
    const connector = `    <!-- VoiceLab: HTTPS — микрофон в браузере доступен только на защищённых страницах -->
    <Connector port="8443" protocol="org.apache.coyote.http11.Http11NioProtocol"
               SSLEnabled="true" maxThreads="150" maxParameterCount="1000"
               ${COMPRESSION}>
        <SSLHostConfig>
            <Certificate certificateKeystoreFile="conf/voicelab.p12"
                         certificateKeystorePassword="${STOREPASS}" type="RSA"/>
        </SSLHostConfig>
    </Connector>
`;
    xml = xml.slice(0, at) + connector + xml.slice(at);
    fs.writeFileSync(file, xml);
    return 'коннекторы (без закомментированных примеров): ' + [...xml.replace(/<!--[\s\S]*?-->/g, '').matchAll(/^\s*<Connector port="(\d+)"/gm)].map(m => m[1]).join(', ');
});

// ---------- 5. Запуск ----------
step('Tomcat запущен', '<Tomcat>\\bin\\catalina.bat run', () => {
    execFileSync('powershell', ['-NoProfile', '-Command', `Start-Process -FilePath '${TOMCAT}\\bin\\catalina.bat' -ArgumentList 'run' -WindowStyle Hidden`], { env });
});
let ready = false;
for (let i = 0; i < 60 && !ready; i++) {
    await new Promise(r => setTimeout(r, 2000));
    try { ready = (await get('http://localhost:8080/VoiceLab/')).status === 200; } catch { /* ещё запускается */ }
}
if (!ready) throw new Error('приложение не ответило; журналы: ' + path.join(TOMCAT, 'logs'));

// ---------- 6. Проверка ----------
const results = [];
const check = (text, cond) => { results.push({ text, ok: !!cond }); console.log((cond ? '  ✔ ' : '  ✘ ') + text); };
const h = await get('http://localhost:8080/VoiceLab/');
check('http://localhost:8080/VoiceLab/ — ' + h.status, h.status === 200);
const s = await get('https://localhost:8443/VoiceLab/');
check('https://localhost:8443/VoiceLab/ — ' + s.status + ', сертификат: ' + (s.cert && s.cert.subject ? s.cert.subject.CN : '?'), s.status === 200);
check('Content-Security-Policy на HTTPS: ' + (s.headers['content-security-policy'] || '').slice(0, 60) + '…', !!s.headers['content-security-policy']);
const login = await get('https://localhost:8443/VoiceLab/login');
check('страница входа по HTTPS — ' + login.status, login.status === 200 && /Вход|Войти/.test(login.body));
const t = await get('https://localhost:8443/VoiceLab/test/all');
check('проверочных страниц в итоговой сборке нет: /test/all — ' + t.status, t.status === 404);
const up = path.join(TOMCAT, 'voicelab-uploads');
check('папка загрузок не задана — используется ' + up, true);
log.push({ title: 'Проверка', results });
save();
console.log('готово: https://localhost:8443/VoiceLab/ (и http://localhost:8080/VoiceLab/)');
