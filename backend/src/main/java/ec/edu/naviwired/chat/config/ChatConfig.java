package ec.edu.naviwired.chat.config;
import ec.edu.naviwired.chat.bot.*;
import ec.edu.naviwired.chat.controller.ChatServlet;
import ec.edu.naviwired.chat.service.ChatService;
import ec.edu.naviwired.shared.http.JsonHttp;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.servlet.ServletRegistrationBean;
import org.springframework.context.annotation.*;
import tools.jackson.databind.json.JsonMapper;

@Configuration
public class ChatConfig {
    @Bean public ChatBotProvider chatBotProvider(@Value("${navi.chat.provider}") String modo,@Value("${navi.chat.ollama-url}") String url,@Value("${navi.chat.ollama-model}") String modelo,JsonMapper mapper) {
        return switch(modo) {
            case "rules" -> new RuleBasedChatBotProvider();
            case "ollama" -> new OllamaChatBotProvider(url,modelo,mapper);
            default -> throw new IllegalArgumentException("CHAT_PROVIDER debe ser rules u ollama");
        };
    }
    @Bean public ServletRegistrationBean<ChatServlet> chatServlet(ChatService s,JsonHttp j) { return new ServletRegistrationBean<>(new ChatServlet(s,j),"/api/chat/*"); }
}
