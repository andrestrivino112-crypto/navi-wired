package ec.edu.naviwired.social.service;

import ec.edu.naviwired.shared.exception.*;
import org.springframework.stereotype.Service;
import javax.imageio.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.util.*;
import java.util.List;
import java.util.concurrent.*;
import tools.jackson.databind.json.JsonMapper;

@Service
public class AdjuntosService {
    private final Semaphore conversiones=new Semaphore(2);
    private final JsonMapper mapper;
    public AdjuntosService(JsonMapper mapper) { this.mapper=mapper; }
    public byte[] foto(byte[] bytes) {
        try(var entrada=ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
            var lectores=ImageIO.getImageReaders(entrada);
            if(!lectores.hasNext()) throw new IllegalArgumentException("Seleccione una foto PNG o JPEG válida");
            var lector=lectores.next();
            try {
                if(!Set.of("png","jpeg","jpg").contains(lector.getFormatName().toLowerCase(Locale.ROOT))) throw new IllegalArgumentException("Solo se admiten fotos PNG y JPEG");
                lector.setInput(entrada,true,true);int w=lector.getWidth(0),h=lector.getHeight(0);
                if(w<16 || h<16 || w>8192 || h>8192 || (long)w*h>16000000) throw new IllegalArgumentException("La foto admite entre 16×16 píxeles y 16 megapíxeles");
                var imagen=lector.read(0);double escala=Math.min(1,1600.0/Math.max(w,h));
                var resultado=new BufferedImage(Math.max(1,(int)(w*escala)),Math.max(1,(int)(h*escala)),BufferedImage.TYPE_INT_RGB);
                var g=resultado.createGraphics();
                try { g.setColor(new Color(7,20,56));g.fillRect(0,0,resultado.getWidth(),resultado.getHeight());g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BICUBIC);g.drawImage(imagen,0,0,resultado.getWidth(),resultado.getHeight(),null); } finally { g.dispose(); }
                var salida=new ByteArrayOutputStream();ImageIO.write(resultado,"jpg",salida);return salida.toByteArray();
            } finally { lector.dispose(); }
        } catch(IOException e) { throw new IllegalArgumentException("No se pudo leer la foto",e); }
    }
    public record Voz(byte[] datos,int duracionMs) {}
    public Voz voz(byte[] bytes) {
        boolean webm=bytes.length>4 && (bytes[0]&255)==0x1a && (bytes[1]&255)==0x45 && (bytes[2]&255)==0xdf && (bytes[3]&255)==0xa3;
        boolean ogg=bytes.length>4 && new String(bytes,0,4,java.nio.charset.StandardCharsets.US_ASCII).equals("OggS");
        boolean wav=bytes.length>12 && new String(bytes,0,4,java.nio.charset.StandardCharsets.US_ASCII).equals("RIFF") && new String(bytes,8,4,java.nio.charset.StandardCharsets.US_ASCII).equals("WAVE");
        boolean mp4=bytes.length>12 && new String(bytes,4,4,java.nio.charset.StandardCharsets.US_ASCII).equals("ftyp");
        if(!webm && !ogg && !wav && !mp4) throw new IllegalArgumentException("El archivo no contiene un audio compatible");
        if(!conversiones.tryAcquire()) throw new ConflictoException("Se están procesando otras notas de voz. Inténtalo en un momento");
        try {
            var info=mapper.readTree(ejecutar(List.of("ffprobe","-v","error","-protocol_whitelist","pipe","-i","pipe:0","-show_entries","stream=codec_type","-of","json"),bytes,32768));
            var streams=info.path("streams");
            if(streams.size()!=1 || !"audio".equals(streams.get(0).path("codec_type").asText())) throw new IllegalArgumentException("La nota debe contener una única pista de audio, sin vídeo");
            byte[] normalizado=ejecutar(List.of("ffmpeg","-nostdin","-hide_banner","-loglevel","error","-protocol_whitelist","pipe","-i","pipe:0","-map","0:a:0","-vn","-t","61","-ac","1","-ar","24000","-c:a","aac","-b:a","64k","-movflags","frag_keyframe+empty_moov","-f","mp4","pipe:1"),bytes,1048576);
            var detalles=mapper.readTree(ejecutar(List.of("ffprobe","-v","error","-protocol_whitelist","pipe","-i","pipe:0","-show_entries","format=duration","-of","json"),normalizado,32768));
            double segundos=Double.parseDouble(detalles.path("format").path("duration").asText("0"));
            if(!Double.isFinite(segundos) || segundos<=0 || segundos>60.5) throw new IllegalArgumentException("La nota de voz admite hasta 60 segundos");
            return new Voz(normalizado,(int)Math.round(segundos*1000));
        } catch(ServicioNoDisponibleException | IllegalArgumentException e) { throw e; }
        catch(RuntimeException e) { throw new IllegalArgumentException("No se pudo leer el audio. Usa WebM, OGG, M4A o WAV",e); }
        finally { conversiones.release(); }
    }
    private byte[] ejecutar(List<String> comando,byte[] datos,int limite) {
        Process proceso;
        try { proceso=new ProcessBuilder(comando).redirectError(ProcessBuilder.Redirect.DISCARD).start(); }
        catch(IOException e) { throw new ServicioNoDisponibleException("El servidor necesita ffmpeg y ffprobe para procesar las notas de voz"); }
        try(var tareas=Executors.newVirtualThreadPerTaskExecutor()) {
            var entrada=tareas.submit(()->{try(var s=proceso.getOutputStream()) { s.write(datos); }return true;});
            var salida=tareas.submit(()->{try(var s=proceso.getInputStream()) { return s.readNBytes(limite+1); }});
            try {
                if(!proceso.waitFor(12,TimeUnit.SECONDS)) throw new IllegalArgumentException("El audio tardó demasiado en procesarse");
                byte[] resultado=salida.get(2,TimeUnit.SECONDS);entrada.get(2,TimeUnit.SECONDS);
                if(proceso.exitValue()!=0 || resultado.length==0 || resultado.length>limite) throw new IllegalArgumentException("El audio está dañado o no es compatible");
                return resultado;
            } catch(InterruptedException e) { Thread.currentThread().interrupt();throw new ServicioNoDisponibleException("La conversión de voz fue interrumpida"); }
            catch(ExecutionException | TimeoutException e) { throw new IllegalArgumentException("No se pudo procesar el audio",e); }
            finally { proceso.destroyForcibly(); }
        }
    }
}
