package com.voicelab.util;

import java.io.IOException;
import java.io.Reader;
import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Logger;
import javax.mail.Authenticator;
import javax.mail.Message;
import javax.mail.MessagingException;
import javax.mail.PasswordAuthentication;
import javax.mail.Session;
import javax.mail.Transport;
import javax.mail.internet.InternetAddress;
import javax.mail.internet.MimeMessage;

/**
 * Отправка писем через SMTP (JavaMail).
 * Настройки почтового ящика лежат в файле conf/voicelab-mail.properties сервера Tomcat,
 * а не в проекте, — пароль не попадает в код и в war-архив.
 * Если файла нет (режим разработки), письмо не отправляется, а код пишется в журнал Tomcat.
 */
public final class MailService {

    private static final Logger LOG = Logger.getLogger(MailService.class.getName());
    private static final String CONFIG_FILE = "voicelab-mail.properties";

    /**
     * «Почтовый ящик» режима разработки: email → последний код.
     * Нужен проверочной странице /test/auth (адреса *.test на почту не отправляются).
     */
    private static final Map<String, String> DEV_OUTBOX = new ConcurrentHashMap<>();

    private static volatile Properties config;

    private MailService() {
    }

    /** Почта настроена: в conf Tomcat есть файл с сервером, логином и паролем. */
    public static boolean isConfigured() {
        Properties p = config();
        return notBlank(p.getProperty("mail.smtp.host"))
                && notBlank(p.getProperty("mail.username"))
                && notBlank(p.getProperty("mail.password"));
    }

    /**
     * Отправляет код подтверждения регистрации.
     * @return true — письмо ушло на почту; false — режим разработки (код напечатан в консоль Tomcat)
     */
    public static boolean sendVerificationCode(String email, String username, String code, int validMinutes)
            throws MessagingException {
        String subject = "VoiceLab — код подтверждения " + code;
        String text = "Здравствуйте, " + username + "!\n\n"
                + "Ваш код подтверждения для регистрации в VoiceLab: " + code + "\n\n"
                + "Введите его на странице регистрации. Код действует " + validMinutes + " минут.\n"
                + "Если вы не регистрировались в VoiceLab, просто проигнорируйте это письмо.\n\n"
                + "— Команда VoiceLab";

        if (!isConfigured() || email.toLowerCase().endsWith(".test")) {
            DEV_OUTBOX.put(email.toLowerCase(), code);
            LOG.info("[VoiceLab] Письмо НЕ отправлено (почта не настроена или адрес .test). "
                    + "Код для " + email + ": " + code);
            return false;
        }
        send(email, subject, text);
        return true;
    }

    /** Последний код, «отправленный» на адрес в режиме разработки (для проверочных страниц). */
    public static String devCode(String email) {
        return email == null ? null : DEV_OUTBOX.get(email.toLowerCase());
    }

    // ======================== Вспомогательные методы ========================

    private static void send(String to, String subject, String text) throws MessagingException {
        Properties p = config();
        String username = p.getProperty("mail.username");
        String password = p.getProperty("mail.password");
        boolean ssl = Boolean.parseBoolean(p.getProperty("mail.smtp.ssl", "true"));

        Properties props = new Properties();
        props.put("mail.smtp.host", p.getProperty("mail.smtp.host"));
        props.put("mail.smtp.port", p.getProperty("mail.smtp.port", ssl ? "465" : "587"));
        props.put("mail.smtp.auth", "true");
        if (ssl) {
            props.put("mail.smtp.ssl.enable", "true");
        } else {
            props.put("mail.smtp.starttls.enable", "true");
        }
        props.put("mail.smtp.connectiontimeout", "10000");
        props.put("mail.smtp.timeout", "10000");

        Session session = Session.getInstance(props, new Authenticator() {
            @Override
            protected PasswordAuthentication getPasswordAuthentication() {
                return new PasswordAuthentication(username, password);
            }
        });

        MimeMessage message = new MimeMessage(session);
        try {
            message.setFrom(new InternetAddress(p.getProperty("mail.from", username), "VoiceLab", "UTF-8"));
        } catch (UnsupportedEncodingException e) {
            throw new MessagingException("Неверный адрес отправителя", e);
        }
        message.setRecipients(Message.RecipientType.TO, InternetAddress.parse(to));
        message.setSubject(subject, "UTF-8");
        message.setText(text, "UTF-8");
        Transport.send(message);
    }

    private static Properties config() {
        if (config == null) {
            config = load();
        }
        return config;
    }

    private static Properties load() {
        Properties p = new Properties();
        String base = System.getProperty("catalina.base");
        if (base == null) {
            return p;
        }
        Path file = Paths.get(base, "conf", CONFIG_FILE);
        if (!Files.exists(file)) {
            LOG.info("[VoiceLab] Файл " + file + " не найден — письма не отправляются, коды пишутся в журнал");
            return p;
        }
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            p.load(reader);
        } catch (IOException e) {
            LOG.warning("[VoiceLab] Не удалось прочитать " + file + ": " + e);
        }
        return p;
    }

    private static boolean notBlank(String s) {
        return s != null && !s.trim().isEmpty();
    }
}
