package ec.edu.naviwired.chat.service;

import java.util.*;
import java.util.regex.Pattern;

/** Memoria explícita, acotada y visible. Nunca aprende instrucciones del asistente. */
public final class MemoriaConversacion {
    private MemoriaConversacion() {}
    public static Map<String,String> actualizar(Map<String,String> anterior,String texto) {
        Map<String,String> resultado=new LinkedHashMap<>(anterior);
        for(String frase:texto.split("[.!?\\n]+")) {
            // Una pregunta sobre el nombre/estudios nunca debe sobrescribir una declaración.
            if(frase.contains("¿") || frase.strip().matches("(?iu)^(cómo|como|qué|que|cuál|cual|recuerdas|sabes|dime|puedes)\\b.*")) continue;
            extraer(resultado,"nombre","(?:me llamo|mi nombre es)\\s+([^,;]{1,60})",frase);
            extraer(resultado,"estudios","(?:estudio|estoy estudiando)\\s+([^;]{1,160})",frase);
            extraer(resultado,"intereses","(?:me gusta|me gustan|mi pasatiempo es)\\s+([^;]{1,160})",frase);
            extraer(resultado,"objetivo","(?:mi objetivo es|quiero aprender)\\s+([^;]{1,160})",frase);
        }
        return resultado;
    }
    private static void extraer(Map<String,String> destino,String clave,String regex,String texto) {
        var m=Pattern.compile("\\b"+regex,Pattern.CASE_INSENSITIVE|Pattern.UNICODE_CASE).matcher(texto);
        while(m.find()) {
            String valor=m.group(1).split("(?iu)\\s+y\\s+(?=estudio|estoy estudiando|me gusta|quiero aprender|mi objetivo)",2)[0].strip();
            if(!valor.isBlank()) destino.put(clave,valor);
        }
    }
}
