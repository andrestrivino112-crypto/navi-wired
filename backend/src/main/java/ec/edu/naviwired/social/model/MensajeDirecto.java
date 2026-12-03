package ec.edu.naviwired.social.model;
public record MensajeDirecto(Long id,Long amistadId,Long emisorId,String alias,String tipo,String contenido,String archivoUrl,String mime,Integer duracionMs,String creadoEn,String editadoEn,String leidoEn) {}
