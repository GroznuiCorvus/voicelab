<%@ page pageEncoding="UTF-8" %>
<%-- Общий подвал всех страниц: закрывает холст и каркас, подключает общие скрипты.
     Страница может подключить свои скрипты через переменную pageScripts (через запятую, без .js). --%>
        </main>
        <footer class="footer">VoiceLab, переозвучка видео вместе с друзьями · 2026</footer>
    </div>
<c:if test="${not empty sessionScope.user}"></div></c:if>

<script src="${pageContext.request.contextPath}/js/main.js${v}"></script>
<script src="${pageContext.request.contextPath}/js/validation.js${v}"></script>
<script src="${pageContext.request.contextPath}/js/api.js${v}"></script>
<c:if test="${not empty sessionScope.user}">
    <%-- Уведомления на всех страницах вошедшего (день 20) --%>
    <div class="toasts" data-toasts aria-live="polite"></div>
    <script src="${pageContext.request.contextPath}/js/ws-client.js${v}"></script>
    <script src="${pageContext.request.contextPath}/js/notifications.js${v}"></script>
</c:if>
<c:if test="${not empty pageScripts}">
    <c:forTokens var="script" items="${pageScripts}" delims=",">
        <script src="${pageContext.request.contextPath}/js/${script}.js${v}"></script>
    </c:forTokens>
</c:if>
</body>
</html>
