package com.voicelab.testpages;

import javax.servlet.ServletContextEvent;
import javax.servlet.ServletContextListener;
import javax.servlet.annotation.WebListener;

/**
 * Отмечает, что в сборку вошли проверочные страницы (день 23): стартовая страница показывает список /test/*
 * только при отметке testPages. В итоговой сборке ({@code mvn -P release package}) весь пакет
 * {@code com.voicelab.testpages} не компилируется — нет ни страниц, ни этого слушателя, и список не показывается.
 */
@WebListener
public class TestPagesListener implements ServletContextListener {

    /** Имя атрибута приложения, по которому index.jsp решает, показывать ли проверки. */
    public static final String ATTRIBUTE = "testPages";

    @Override
    public void contextInitialized(ServletContextEvent e) {
        e.getServletContext().setAttribute(ATTRIBUTE, Boolean.TRUE);
    }
}
