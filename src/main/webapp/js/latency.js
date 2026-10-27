/*
 * VoiceLab — калибровка задержки микрофона хлопком (день 15).
 *   VLLatency.calibrate(audioContext, micStream, { onBeat: fn(n) }) → Promise<мс>
 * Звучат четыре сигнала через равные промежутки, игрок хлопает в ладоши на пятый — в ритм, поэтому
 * время реакции почти не мешает. Задержка = когда хлопок пришёл в микрофон − когда должен был прозвучать пятый сигнал.
 * Обычно 50–200 мс; результат сохраняется в профиле и учитывается при сведении дублей (день 17).
 */
(function () {
    'use strict';

    var BEAT = 0.6, BEEPS = 4, CLAP_LEVEL = 0.3, WAIT_AFTER = 1.2;
    var PRECISION = 15;      // мс: время хлопка известно с точностью до куска звука (512 отсчётов ≈ 11 мс)

    window.VLLatency = {
        calibrate: function (ctx, stream, opt) {
            return new Promise(function (resolve, reject) {
                var source = ctx.createMediaStreamSource(stream);
                // ScriptProcessor отдаёт звук кусками по 512 отсчётов (≈ 11 мс) вместе со временем аудиоконтекста
                var proc = ctx.createScriptProcessor(512, 1, 1);
                var silent = ctx.createGain();
                silent.gain.value = 0;
                var t0 = ctx.currentTime + 0.4, expected = t0 + BEAT * BEEPS, onset = null;

                proc.onaudioprocess = function (e) {
                    if (onset !== null) return;
                    var data = e.inputBuffer.getChannelData(0);
                    var blockStart = ctx.currentTime - data.length / ctx.sampleRate;
                    if (blockStart < expected - BEAT / 2) return;          // хлопки раньше половины такта не считаем
                    for (var i = 0; i < data.length; i++) {
                        if (Math.abs(data[i]) >= CLAP_LEVEL) { onset = blockStart + i / ctx.sampleRate; break; }
                    }
                };
                source.connect(proc);
                proc.connect(silent);
                silent.connect(ctx.destination);

                for (var k = 0; k < BEEPS; k++) {
                    var osc = ctx.createOscillator(), env = ctx.createGain();
                    osc.frequency.value = k === BEEPS - 1 ? 1320 : 880;
                    env.gain.setValueAtTime(0.0001, t0 + k * BEAT);
                    env.gain.exponentialRampToValueAtTime(0.4, t0 + k * BEAT + 0.01);
                    env.gain.exponentialRampToValueAtTime(0.0001, t0 + k * BEAT + 0.12);
                    osc.connect(env);
                    env.connect(ctx.destination);
                    osc.start(t0 + k * BEAT);
                    osc.stop(t0 + k * BEAT + 0.15);
                    (function (n) { setTimeout(function () { if (opt && opt.onBeat) opt.onBeat(n); }, (t0 + n * BEAT - ctx.currentTime) * 1000); })(k + 1);
                }
                setTimeout(function () { if (opt && opt.onBeat) opt.onBeat(BEEPS + 1); }, (expected - ctx.currentTime) * 1000);

                setTimeout(function () {
                    source.disconnect();
                    proc.disconnect();
                    if (onset === null) { reject(new Error('Хлопка не слышно — хлопните громче, ближе к микрофону')); return; }
                    var ms = Math.round((onset - expected) * 1000);
                    // чуть раньше сигнала в пределах точности замера — это «точно в ритм», задержка 0 (день 23)
                    if (ms < -PRECISION) reject(new Error('Хлопок прозвучал раньше сигнала — попробуйте ещё раз'));
                    else if (ms > 1000) reject(new Error('Хлопок слишком поздно — попробуйте ещё раз'));
                    else resolve(Math.max(0, ms));
                }, (expected + WAIT_AFTER - ctx.currentTime) * 1000);
            });
        }
    };
})();
