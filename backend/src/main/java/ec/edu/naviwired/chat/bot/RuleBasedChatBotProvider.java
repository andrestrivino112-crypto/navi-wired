package ec.edu.naviwired.chat.bot;

import ec.edu.naviwired.chat.model.Mensaje;
import java.text.Normalizer;
import java.util.*;

/** Bot de reglas explícito. El contexto procede de PostgreSQL, no de una memoria global. */
public class RuleBasedChatBotProvider implements ChatBotProvider {
    public String modo() { return "reglas"; }
    public Respuesta responder(String texto,List<Mensaje> contexto,Map<String,String> memoria) {
        if(memoria.containsKey("nombre") && texto.toLowerCase(Locale.ROOT).matches(".*(mi nombre|c[oó]mo me llamo|recuerdas.*nombre).*"))
            return new Respuesta("Me dijiste que te llamas "+memoria.get("nombre")+". Ese dato permanece en tu memoria hasta que reinicies la conversación.","reglas","");
        return responder(texto,contexto);
    }
    public Respuesta responder(String texto,List<Mensaje> contexto) {
        String t=Normalizer.normalize(texto.toLowerCase(Locale.ROOT),Normalizer.Form.NFD).replaceAll("\\p{M}","");
        String respuesta;
        if(t.matches(".*\\b(hola|buenas|hey|saludos)\\b.*")) respuesta="Hola. Hay una señal al otro lado. Soy Echo, un bot de reglas. ¿De qué te gustaría hablar?";
        else if(t.matches(".*\\b(adios|chao|hasta luego|nos vemos)\\b.*")) respuesta="Hasta luego. La conversación quedará guardada para cuando vuelvas.";
        else if(t.contains("ayuda") || t.contains("contacto") || t.contains("publica")) respuesta="Desde Contactos puedes guardar, buscar y editar tu directorio. En Publicaciones puedes compartir ideas y editar tus propios mensajes. En Ajustes puedes cambiar tu foto, banner y preferencias de pantalla.";
        else if(t.contains("quien eres") || t.contains("eres real") || t.contains("inteligencia")) respuesta="Soy Echo, un personaje virtual con respuestas por reglas. No soy consciente ni observo tu equipo. Solo proceso lo que escribes aquí.";
        else if(t.contains("me llamo ")) respuesta="Un nombre es una pequeña señal entre tantas. Lo guardaré en la memoria de esta conversación. Puedes consultar tus datos en «Qué recuerda Echo» y eliminarlos con «Borrar chat».";
        else if(t.contains("mi nombre") || t.contains("como me llamo")) {
            respuesta=contexto.stream().filter(m->m.rol().equals("user") && m.contenido().toLowerCase(Locale.ROOT).contains("me llamo ")).reduce((a,b)->b)
                    .map(m->"Antes escribiste: «"+m.contenido().substring(0,Math.min(m.contenido().length(),160))+"». Ese es el nombre que compartiste conmigo.").orElse("Todavía no encuentro tu nombre en el contexto reciente. Puedes escribir «me llamo…».");
        }
        else if(t.contains("wired") || t.contains("lain") || t.contains("navi")) respuesta="Aquí, la Wired es una pequeña red de conversaciones. Puedes recorrerla con calma: contactos, mensajes y este rincón de texto.";
        else if(t.contains("musica")) respuesta="La música puede cambiar el color de una habitación. ¿Qué escuchas cuando buscas un momento de calma?";
        else if(t.contains("triste") || t.contains("solo") || t.contains("cansad")) respuesta="Suena a un día difícil. Podemos hablar un rato. A veces también ayuda descansar y compartir lo que pasa con alguien de confianza.";
        else if(t.contains("gracias")) respuesta="Gracias por dejar una señal aquí. ¿Seguimos conversando?";
        else if(t.equals("si") && !contexto.isEmpty()) respuesta="Te leo. Puedes contarme un poco más o escribir «ayuda» para explorar este sistema.";
        else {
            String[] opciones={"Te leo. Mis reglas son pequeñas; si me cuentas algo sobre música, la Wired o tu nombre, podré seguir mejor la conversación.","Hay espacio para otra idea. ¿Qué parte de eso te interesa más? Soy un bot de reglas y a veces necesitaré una pista.","Esa señal no está en mis reglas todavía. Podemos hablar de música, de este escritorio o de cómo te ha ido el día."};
            respuesta=opciones[Math.floorMod(Objects.hash(texto,contexto.size()),opciones.length)];
        }
        return new Respuesta(respuesta,"reglas","");
    }
}
