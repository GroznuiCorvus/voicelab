package com.voicelab.util;

/**
 * Минимальная запись JSON без внешних библиотек (для небольших ответов /api/*).
 */
public final class JsonUtil {

    private JsonUtil() {
    }

    /**
     * Строка в кавычках с экранированием. Символы &lt; &gt; &amp; тоже экранируются (\\u003c и т.п.),
     * чтобы ответ нельзя было использовать для XSS, даже если его откроют как HTML.
     */
    public static String quote(String s) {
        if (s == null) {
            return "null";
        }
        StringBuilder sb = new StringBuilder(s.length() + 2).append('"');
        for (char ch : s.toCharArray()) {
            switch (ch) {
                case '"': sb.append("\\\""); break;
                case '\\': sb.append("\\\\"); break;
                case '\n': sb.append("\\n"); break;
                case '\r': sb.append("\\r"); break;
                case '\t': sb.append("\\t"); break;
                case '<': sb.append("\\u003c"); break;
                case '>': sb.append("\\u003e"); break;
                case '&': sb.append("\\u0026"); break;
                default:
                    if (ch < 0x20) {
                        sb.append(String.format("\\u%04x", (int) ch));
                    } else {
                        sb.append(ch);
                    }
            }
        }
        return sb.append('"').toString();
    }
}
