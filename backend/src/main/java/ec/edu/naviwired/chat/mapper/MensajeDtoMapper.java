package ec.edu.naviwired.chat.mapper;
import ec.edu.naviwired.chat.model.Mensaje;
import ec.edu.naviwired.chat.dto.response.MensajeResponse;
public final class MensajeDtoMapper {
    private MensajeDtoMapper() {}
    public static MensajeResponse toResponse(Mensaje value) {
        return new MensajeResponse(value.id(), value.rol(), value.contenido(), value.proveedor(), value.aviso(), value.creadoEn());
    }
}
