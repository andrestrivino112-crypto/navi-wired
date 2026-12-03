package ec.edu.naviwired.social.mapper;
import ec.edu.naviwired.social.model.*;
import ec.edu.naviwired.social.dto.response.*;
public final class SocialDtoMapper {
    private SocialDtoMapper() {}
    public static PersonaResponse toResponse(Persona v) { return new PersonaResponse(v.id(), v.alias(), v.descripcion(), v.avatarUrl()); }
    public static AmistadResponse toResponse(Amistad v) { return new AmistadResponse(v.id(), v.usuarioId(), v.alias(), v.avatarUrl(), v.estado(), v.enviada(), v.sinLeer(), v.ultimoMensaje(), v.actualizadoEn()); }
    public static MensajeDirectoResponse toResponse(MensajeDirecto v) { return new MensajeDirectoResponse(v.id(), v.amistadId(), v.emisorId(), v.alias(), v.tipo(), v.contenido(), v.archivoUrl(), v.mime(), v.duracionMs(), v.creadoEn(), v.editadoEn(), v.leidoEn()); }
}
