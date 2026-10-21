package com.voicelab.util;

/**
 * Минимальная запись и разбор JSON без внешних библиотек (ответы /api/*, автосохранение разметки пака).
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

    // ===== Разбор JSON (день 12: автосохранение разметки пака присылает JSON) =====

    /** Самая глубокая вложенность и самая длинная строка — защита от слишком больших и «бесконечных» запросов. */
    private static final int MAX_DEPTH = 16;
    private static final int MAX_LENGTH = 1_000_000;

    /**
     * Разбирает JSON в объекты Java: объект → Map (порядок ключей сохраняется), массив → List,
     * строка → String, число → Double, true/false → Boolean, null → null.
     * @throws IllegalArgumentException текст не является правильным JSON
     */
    public static Object parse(String text) {
        if (text == null || text.length() > MAX_LENGTH) {
            throw new IllegalArgumentException("Пустой или слишком большой JSON");
        }
        Parser p = new Parser(text);
        Object value = p.value(0);
        p.skipSpaces();
        if (p.pos != text.length()) {
            throw p.error("лишние символы после JSON");
        }
        return value;
    }

    private static final class Parser {
        private final String s;
        private int pos;

        Parser(String s) {
            this.s = s;
        }

        Object value(int depth) {
            if (depth > MAX_DEPTH) throw error("слишком глубокая вложенность");
            skipSpaces();
            if (pos >= s.length()) throw error("неожиданный конец");
            char c = s.charAt(pos);
            switch (c) {
                case '{': return object(depth);
                case '[': return array(depth);
                case '"': return string();
                case 't': return word("true", Boolean.TRUE);
                case 'f': return word("false", Boolean.FALSE);
                case 'n': return word("null", null);
                default:
                    if (c == '-' || (c >= '0' && c <= '9')) return number();
                    throw error("неожиданный символ «" + c + "»");
            }
        }

        private java.util.Map<String, Object> object(int depth) {
            java.util.Map<String, Object> map = new java.util.LinkedHashMap<>();
            pos++;
            skipSpaces();
            if (peek() == '}') { pos++; return map; }
            while (true) {
                skipSpaces();
                if (peek() != '"') throw error("ожидалось имя поля в кавычках");
                String key = string();
                skipSpaces();
                expect(':');
                map.put(key, value(depth + 1));
                skipSpaces();
                char c = next();
                if (c == '}') return map;
                if (c != ',') throw error("ожидалась запятая или «}»");
            }
        }

        private java.util.List<Object> array(int depth) {
            java.util.List<Object> list = new java.util.ArrayList<>();
            pos++;
            skipSpaces();
            if (peek() == ']') { pos++; return list; }
            while (true) {
                list.add(value(depth + 1));
                skipSpaces();
                char c = next();
                if (c == ']') return list;
                if (c != ',') throw error("ожидалась запятая или «]»");
            }
        }

        private String string() {
            pos++; // открывающая кавычка
            StringBuilder sb = new StringBuilder();
            while (true) {
                char c = next();
                if (c == '"') return sb.toString();
                if (c < 0x20) throw error("управляющий символ в строке");
                if (c != '\\') { sb.append(c); continue; }
                char e = next();
                switch (e) {
                    case '"': case '\\': case '/': sb.append(e); break;
                    case 'b': sb.append('\b'); break;
                    case 'f': sb.append('\f'); break;
                    case 'n': sb.append('\n'); break;
                    case 'r': sb.append('\r'); break;
                    case 't': sb.append('\t'); break;
                    case 'u':
                        if (pos + 4 > s.length()) throw error("неполный \\u");
                        try {
                            sb.append((char) Integer.parseInt(s.substring(pos, pos + 4), 16));
                        } catch (NumberFormatException ex) {
                            throw error("неверный \\u");
                        }
                        pos += 4;
                        break;
                    default: throw error("неверная escape-последовательность");
                }
            }
        }

        private Double number() {
            int start = pos;
            if (peek() == '-') pos++;
            while (pos < s.length() && "0123456789.eE+-".indexOf(s.charAt(pos)) >= 0) pos++;
            try {
                double d = Double.parseDouble(s.substring(start, pos));
                if (!Double.isFinite(d)) throw error("слишком большое число");
                return d;
            } catch (NumberFormatException e) {
                throw error("неверное число");
            }
        }

        private Object word(String word, Object value) {
            if (!s.startsWith(word, pos)) throw error("неизвестное слово");
            pos += word.length();
            return value;
        }

        void skipSpaces() {
            while (pos < s.length() && Character.isWhitespace(s.charAt(pos))) pos++;
        }

        private char peek() {
            return pos < s.length() ? s.charAt(pos) : '\0';
        }

        private char next() {
            if (pos >= s.length()) throw error("неожиданный конец");
            return s.charAt(pos++);
        }

        private void expect(char c) {
            if (next() != c) throw error("ожидался символ «" + c + "»");
        }

        IllegalArgumentException error(String what) {
            return new IllegalArgumentException("Неверный JSON (позиция " + pos + "): " + what);
        }
    }
}
