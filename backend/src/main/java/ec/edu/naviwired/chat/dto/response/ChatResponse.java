package ec.edu.naviwired.chat.dto.response;
public record ChatResponse(String modo, String modelo, java.util.Map<String,String> memoria, java.util.List<MensajeResponse> mensajes) {}
