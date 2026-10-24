/*
 * VoiceLab — голосовые эффекты на Web Audio API (день 16). Один код для трёх мест:
 * прослушивания и самопрослушивания в студии (AudioContext), просмотра версий (день 17) и экспорта (OfflineAudioContext, день 19).
 *   VLEffects.ready(ctx) → Promise              — подключить обработчик AudioWorklet (сдвиг высоты) к контексту
 *   VLEffects.chain(ctx, effect, input, output, { duration }) → { latency, stop() }
 *   VLEffects.play(ctx, buffer, effect, when)   — проиграть дубль с эффектом; голос не сдвигается относительно видео
 *   VLEffects.render(buffer, effect) → Promise<AudioBuffer> — дубль с эффектом той же длительности (для проверки и экспорта)
 * Эффекты: CHIPMUNK «Бурундук» (+7 полутонов), GIANT «Монстр» (−6 полутонов и лёгкий перегруз), ECHO «Эхо»
 * (задержка 250 мс, обратная связь 40 %), ROBOT «Робот» (кольцевая модуляция синусом 50 Гц),
 * PHONE «Телефон» (полоса 300–3400 Гц, лёгкие искажения), RADIO «Рация» (500–2500 Гц, компрессор, шипение, щелчки).
 */
(function () {
    'use strict';

    var LIST = [
        { id: 'NONE', name: 'Без эффекта' },
        { id: 'CHIPMUNK', name: 'Бурундук' },
        { id: 'GIANT', name: 'Монстр' },
        { id: 'ECHO', name: 'Эхо' },
        { id: 'ROBOT', name: 'Робот' },
        { id: 'PHONE', name: 'Телефон' },
        { id: 'RADIO', name: 'Рация' }
    ];
    var PITCH = { CHIPMUNK: Math.pow(2, 7 / 12), GIANT: Math.pow(2, -6 / 12) };
    var PITCH_LATENCY = 0.03;    // средняя задержка сдвига высоты — половина окна 60 мс (worklets/pitch-shifter.js)
    var loaded = typeof WeakMap === 'function' ? new WeakMap() : null;
    var base = (document.currentScript && document.currentScript.src.replace(/effects\.js.*$/, '')) || 'js/';

    function ready(ctx) {
        if (loaded && loaded.has(ctx)) return loaded.get(ctx);
        var p = ctx.audioWorklet ? ctx.audioWorklet.addModule(base + 'worklets/pitch-shifter.js') : Promise.reject(new Error('AudioWorklet не поддерживается'));
        if (loaded) loaded.set(ctx, p);
        return p;
    }

    /** Мягкое ограничение (перегруз): чем больше amount, тем сильнее «рычание». */
    function shaper(ctx, amount) {
        var ws = ctx.createWaveShaper(), n = 1024, curve = new Float32Array(n);
        for (var i = 0; i < n; i++) {
            var x = i / (n - 1) * 2 - 1;
            curve[i] = Math.tanh(amount * x) / Math.tanh(amount);
        }
        ws.curve = curve;
        ws.oversample = '2x';
        return ws;
    }

    function band(ctx, low, high) {
        var hp = ctx.createBiquadFilter(), lp = ctx.createBiquadFilter();
        hp.type = 'highpass'; hp.frequency.value = low; hp.Q.value = 0.7;
        lp.type = 'lowpass'; lp.frequency.value = high; lp.Q.value = 0.7;
        hp.connect(lp);
        return { input: hp, output: lp };
    }

    function noise(ctx, seconds) {
        var buf = ctx.createBuffer(1, Math.max(1, Math.round(ctx.sampleRate * seconds)), ctx.sampleRate), d = buf.getChannelData(0);
        for (var i = 0; i < d.length; i++) d[i] = Math.random() * 2 - 1;
        return buf;
    }

    /**
     * Цепочка эффекта от input к output. Узлы, которые сами издают звук (шипение, щелчки, генератор «Робота»),
     * запускаются здесь и останавливаются stop(). opt.duration — длина фразы (для щелчка «Рации» в конце).
     */
    function chain(ctx, effect, input, output, opt) {
        opt = opt || {};
        var sources = [];
        var latency = 0;
        var now = opt.when !== undefined ? opt.when : ctx.currentTime;
        switch (effect) {
            case 'CHIPMUNK':
            case 'GIANT': {
                var pitch = new AudioWorkletNode(ctx, 'vl-pitch-shifter', { processorOptions: { ratio: PITCH[effect] } });
                latency = PITCH_LATENCY;
                input.connect(pitch);
                if (effect === 'GIANT') {
                    var drive = shaper(ctx, 2.2), level = ctx.createGain();
                    level.gain.value = 0.85;
                    pitch.connect(drive);
                    drive.connect(level);
                    level.connect(output);
                } else {
                    pitch.connect(output);
                }
                break;
            }
            case 'ECHO': {
                var delay = ctx.createDelay(1), feedback = ctx.createGain(), wet = ctx.createGain();
                delay.delayTime.value = 0.25;
                feedback.gain.value = 0.4;
                wet.gain.value = 0.6;
                input.connect(output);                   // прямой звук — без задержки, голос не сдвигается
                input.connect(delay);
                delay.connect(feedback);
                feedback.connect(delay);
                delay.connect(wet);
                wet.connect(output);
                break;
            }
            case 'ROBOT': {
                // кольцевая модуляция: сигнал умножается на синус 50 Гц (генератор управляет усилением)
                var ring = ctx.createGain(), osc = ctx.createOscillator();
                ring.gain.value = 0;
                osc.frequency.value = 50;
                osc.connect(ring.gain);
                input.connect(ring);
                ring.connect(output);
                osc.start(now);
                sources.push(osc);
                break;
            }
            case 'PHONE': {
                var b = band(ctx, 300, 3400), crunch = shaper(ctx, 1.6);
                input.connect(b.input);
                b.output.connect(crunch);
                crunch.connect(output);
                break;
            }
            case 'RADIO': {
                var r = band(ctx, 500, 2500), comp = ctx.createDynamicsCompressor();
                comp.threshold.value = -28; comp.ratio.value = 8; comp.attack.value = 0.003; comp.release.value = 0.1;
                input.connect(r.input);
                r.output.connect(comp);
                comp.connect(output);
                // шипение эфира
                var hiss = ctx.createBufferSource(), hissGain = ctx.createGain(), hissBand = band(ctx, 1500, 6000);
                hiss.buffer = noise(ctx, 2);
                hiss.loop = true;
                hissGain.gain.value = 0.025;
                hiss.connect(hissBand.input);
                hissBand.output.connect(hissGain);
                hissGain.connect(output);
                hiss.start(now);
                sources.push(hiss);
                // щелчок кнопки рации в начале и в конце фразы
                [0, opt.duration].forEach(function (at) {
                    if (at === undefined) return;
                    var click = ctx.createBufferSource(), cg = ctx.createGain();
                    click.buffer = noise(ctx, 0.02);
                    cg.gain.value = 0.35;
                    click.connect(cg);
                    cg.connect(output);
                    click.start(now + Math.max(0, at - (at ? 0.02 : 0)));
                    sources.push(click);
                });
                break;
            }
            default:
                input.connect(output);
        }
        return {
            latency: latency,
            stop: function (when) { sources.forEach(function (s) { try { s.stop(when || 0); } catch (e) { /* уже остановлен */ } }); }
        };
    }

    /**
     * Проиграть буфер дубля с эффектом в момент when (offset — с какой секунды дубля). Сдвиг высоты задерживает звук на 30 мс —
     * поэтому чтение буфера начинается на 30 мс раньше: голос остаётся точно под видео.
     * @return { source, stop() }
     */
    function play(ctx, buffer, effect, when, output, offset) {
        var source = ctx.createBufferSource();
        source.buffer = buffer;
        var from = offset || 0;
        var fx = chain(ctx, effect, source, output || ctx.destination, { when: when, duration: buffer.duration - from });
        source.start(when, Math.min(from + fx.latency, buffer.duration));
        fx.stop(when + buffer.duration - from + 0.05);
        return { source: source, stop: function () { try { source.stop(); } catch (e) { /* уже */ } fx.stop(); } };
    }

    /** Дубль с эффектом через OfflineAudioContext — та же длительность, что у исходного дубля. */
    function render(buffer, effect) {
        var Offline = window.OfflineAudioContext || window.webkitOfflineAudioContext;
        var off = new Offline(buffer.numberOfChannels, buffer.length, buffer.sampleRate);
        return ready(off).then(function () {
            play(off, buffer, effect, 0);
            return off.startRendering();
        });
    }

    window.VLEffects = { list: LIST, ready: ready, chain: chain, play: play, render: render, PITCH: PITCH };
})();
