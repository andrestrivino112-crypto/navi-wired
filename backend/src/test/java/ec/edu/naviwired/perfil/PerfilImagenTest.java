package ec.edu.naviwired.perfil;
import ec.edu.naviwired.perfil.service.PerfilImagenService;
import org.junit.jupiter.api.Test;
import java.awt.image.BufferedImage;
import java.io.*;
import javax.imageio.ImageIO;
import static org.junit.jupiter.api.Assertions.*;
class PerfilImagenTest {
    private byte[] png(int width,int height) throws IOException {
        var bytes=new ByteArrayOutputStream();ImageIO.write(new BufferedImage(width,height,BufferedImage.TYPE_INT_RGB),"png",bytes);return bytes.toByteArray();
    }
    @Test void recodificaYRecortaSinConfiarEnExtension() throws Exception {
        var avatar=ImageIO.read(new ByteArrayInputStream(PerfilImagenService.normalizar("avatar",png(90,60))));
        var banner=ImageIO.read(new ByteArrayInputStream(PerfilImagenService.normalizar("banner",png(90,60))));
        assertEquals(512,avatar.getWidth());assertEquals(512,avatar.getHeight());
        assertEquals(1600,banner.getWidth());assertEquals(500,banner.getHeight());
    }
    @Test void rechazaContenidoFalsoVacioPequenoYExcesivo() throws Exception {
        assertThrows(IllegalArgumentException.class,()->PerfilImagenService.normalizar("avatar","<svg/>".getBytes()));
        assertThrows(IllegalArgumentException.class,()->PerfilImagenService.normalizar("avatar",new byte[0]));
        assertThrows(IllegalArgumentException.class,()->PerfilImagenService.normalizar("avatar",png(15,15)));
        assertThrows(IllegalArgumentException.class,()->PerfilImagenService.normalizar("avatar",new byte[2097153]));
    }
}
