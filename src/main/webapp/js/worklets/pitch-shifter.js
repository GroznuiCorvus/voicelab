/*
 * VoiceLab — сдвиг высоты голоса без изменения длительности (день 16), обработчик AudioWorklet.
 * Звук пишется в кольцевой буфер и читается двумя «головками» с переменной задержкой: задержка меняется
 * со скоростью (1 − ratio), поэтому головка читает быстрее (выше голос) или медленнее (ниже), а длительность
 * остаётся прежней. Головки сдвинуты на половину окна и плавно сменяют друг друга (sin² + cos² = 1) — без щелчков.
 * Средняя задержка — половина окна (WINDOW / 2); effects.js учитывает её, чтобы голос не отставал от видео.
 *   new AudioWorkletNode(ctx, 'vl-pitch-shifter', { processorOptions: { ratio: 1.498 } })
 */
const WINDOW_SEC = 0.06;

class PitchShifter extends AudioWorkletProcessor {
    constructor(options) {
        super();
        this.ratio = (options.processorOptions && options.processorOptions.ratio) || 1;
        this.window = Math.round(WINDOW_SEC * sampleRate);
        this.size = 1;
        while (this.size < this.window * 2 + 4) this.size <<= 1;   // степень двойки — индекс по маске
        this.buffer = new Float32Array(this.size);
        this.write = 0;
        this.phase = 0;
    }

    read(delay) {
        const pos = this.write - delay;
        const i = Math.floor(pos), frac = pos - i, mask = this.size - 1;
        const a = this.buffer[i & mask], b = this.buffer[(i + 1) & mask];
        return a + (b - a) * frac;
    }

    process(inputs, outputs) {
        const input = inputs[0][0], output = outputs[0][0];
        if (!output) return true;
        const step = (1 - this.ratio) / this.window;
        for (let n = 0; n < output.length; n++) {
            this.buffer[this.write & (this.size - 1)] = input ? input[n] : 0;
            let out = 0;
            for (let k = 0; k < 2; k++) {
                let ph = this.phase + k * 0.5;
                ph -= Math.floor(ph);
                const s = Math.sin(Math.PI * ph);
                out += this.read(1 + ph * this.window) * s * s;
            }
            output[n] = out;
            this.write++;
            this.phase += step;
            this.phase -= Math.floor(this.phase);
        }
        // остальные каналы выхода — копия первого (дубль записан в моно)
        for (let c = 1; c < outputs[0].length; c++) outputs[0][c].set(output);
        return true;
    }
}

registerProcessor('vl-pitch-shifter', PitchShifter);
