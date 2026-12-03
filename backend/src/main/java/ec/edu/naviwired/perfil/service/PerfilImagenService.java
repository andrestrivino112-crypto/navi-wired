package ec.edu.naviwired.perfil.service;

import ec.edu.naviwired.perfil.repository.PerfilImagenRepository;
import ec.edu.naviwired.shared.exception.NoEncontradoException;
import org.springframework.stereotype.Service;
import javax.imageio.*;
import javax.imageio.stream.ImageInputStream;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.util.Set;

@Service
public class PerfilImagenService {
    private final PerfilImagenRepository repo;
    public PerfilImagenService(PerfilImagenRepository repo) { this.repo=repo; }
    public static void validarTipo(String tipo) {
        if(!Set.of("avatar","banner").contains(tipo)) throw new NoEncontradoException("Tipo de imagen no encontrado");
    }
    public static int limite(String tipo) { validarTipo(tipo);return (tipo.equals("avatar")?2:5)*1024*1024; }
    public byte[] obtener(Long usuario,String tipo) {
        validarTipo(tipo);return repo.obtener(usuario,tipo).orElseThrow(()->new NoEncontradoException("Todavía no hay imagen"));
    }
    public void guardar(Long usuario,String tipo,byte[] datos) { repo.guardar(usuario,tipo,normalizar(tipo,datos)); }
    public void eliminar(Long usuario,String tipo) { validarTipo(tipo);repo.eliminar(usuario,tipo); }
    /** Comprueba dimensiones antes de decodificar, recorta al centro y elimina metadatos. */
    public static byte[] normalizar(String tipo,byte[] datos) {
        int max=limite(tipo);
        if(datos.length==0 || datos.length>max) throw new IllegalArgumentException("La imagen supera el límite permitido o está vacía");
        try(ImageInputStream entrada=ImageIO.createImageInputStream(new ByteArrayInputStream(datos))) {
            var lectores=ImageIO.getImageReaders(entrada);
            if(!lectores.hasNext()) throw new IllegalArgumentException("Seleccione una imagen PNG o JPEG válida");
            ImageReader lector=lectores.next();
            try {
                if(!Set.of("png","jpeg","jpg").contains(lector.getFormatName().toLowerCase(java.util.Locale.ROOT))) throw new IllegalArgumentException("Solo se admiten PNG y JPEG");
                lector.setInput(entrada,true,true);
                int w=lector.getWidth(0),h=lector.getHeight(0);
                if(w<16 || h<16 || w>8192 || h>8192 || (long)w*h>16000000) throw new IllegalArgumentException("La imagen debe tener al menos 16×16 píxeles y como máximo 16 megapíxeles");
                BufferedImage original=lector.read(0);
                int ancho=tipo.equals("avatar")?512:1600,alto=tipo.equals("avatar")?512:500;
                BufferedImage salida=new BufferedImage(ancho,alto,BufferedImage.TYPE_INT_RGB);
                Graphics2D g=salida.createGraphics();
                try {
                    g.setColor(new Color(7,20,56));g.fillRect(0,0,ancho,alto);
                    g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BICUBIC);
                    double escala=Math.max((double)ancho/w,(double)alto/h);
                    int dw=(int)Math.ceil(w*escala),dh=(int)Math.ceil(h*escala);
                    g.drawImage(original,(ancho-dw)/2,(alto-dh)/2,dw,dh,null);
                } finally { g.dispose(); }
                ByteArrayOutputStream bytes=new ByteArrayOutputStream();ImageIO.write(salida,"jpg",bytes);return bytes.toByteArray();
            } finally { lector.dispose(); }
        } catch(IOException e) { throw new IllegalArgumentException("No se pudo leer la imagen; compruebe que no esté dañada",e); }
    }
}
