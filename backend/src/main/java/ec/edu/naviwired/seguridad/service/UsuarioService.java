package ec.edu.naviwired.seguridad.service;

import ec.edu.naviwired.seguridad.dto.request.*;
import ec.edu.naviwired.seguridad.dto.response.*;
import ec.edu.naviwired.seguridad.model.Preferencias;
import ec.edu.naviwired.seguridad.model.Usuario;
import ec.edu.naviwired.seguridad.repository.UsuarioRepository;
import ec.edu.naviwired.perfil.repository.PerfilImagenRepository;
import ec.edu.naviwired.shared.exception.*;
import org.springframework.security.crypto.password.Pbkdf2PasswordEncoder;
import org.springframework.stereotype.Service;
import tools.jackson.databind.json.JsonMapper;
import java.util.Locale;
import java.util.Set;

@Service
public class UsuarioService {
    private final UsuarioRepository repo;
    private final JsonMapper mapper;
    private final PerfilImagenRepository imagenes;
    private final CedulaService cedulas;
    private final Pbkdf2PasswordEncoder encoder = new Pbkdf2PasswordEncoder("",16,600000,256);
    private final String dummyHash = encoder.encode("navi-invalid-account");
    public UsuarioService(UsuarioRepository repo, JsonMapper mapper, PerfilImagenRepository imagenes,
                          CedulaService cedulas) {
        this.repo = repo;
        this.mapper = mapper;
        this.imagenes = imagenes;
        this.cedulas = cedulas;
    }
    public UsuarioResponse registrar(CredencialesRequest d) {
        cedulas.consumirReto(d.retoId(), d.respuesta());
        String alias=Validacion.texto(d.alias(), "El alias", 32).toLowerCase(Locale.ROOT);
        if (!alias.matches("[a-z0-9_.-]{3,32}")) throw new IllegalArgumentException("El alias debe tener 3 a 32 letras, números, puntos, guiones o guiones bajos");
        validarPassword(d.password());
        return completarAcceso(repo.crear(alias, Validacion.correo(d.correo()), encoder.encode(d.password())));
    }
    public UsuarioResponse login(CredencialesRequest d) {
        String correo=Validacion.correo(d.correo());
        if(d.password()==null || d.password().length()>128) throw new IllegalArgumentException("CredencialesRequest inválidas");
        var u=repo.findByCorreo(correo);
        boolean valido=encoder.matches(d.password(), u.map(Usuario::passwordHash).orElse(dummyHash));
        if (!valido || u.isEmpty()) return null;
        return completarAcceso(u.get());
    }
    private UsuarioResponse completarAcceso(Usuario usuario) {
        var respuesta = vista(usuario);
        cedulas.cancelarReto();
        return respuesta;
    }
    public UsuarioResponse obtener(Long id) { return vista(repo.findById(id).orElseThrow(()->new NoEncontradoException("La cuenta ya no existe"))); }
    public UsuarioResponse perfil(Long id, PerfilRequest p) {
        String descripcion=Validacion.opcional(p.descripcion(), "La descripción", 240);
        if(!repo.descripcion(id,descripcion)) throw new NoEncontradoException("La cuenta ya no existe");
        return obtener(id);
    }
    public UsuarioResponse preferencias(Long id, PreferenciasRequest datos) {
        Preferencias p=new Preferencias(datos.crt(),datos.sonido(),datos.acento(),datos.animaciones());
        if(p.crt()<0 || p.crt()>30 || p.acento()==null || !Set.of("azul","cian","violeta","ambar").contains(p.acento())) throw new IllegalArgumentException("Preferencias inválidas");
        if(!repo.preferencias(id,mapper.writeValueAsString(p))) throw new NoEncontradoException("La cuenta ya no existe");
        return obtener(id);
    }
    private void validarPassword(String password) {
        if(password==null || password.length()<8 || password.length()>128) throw new IllegalArgumentException("La contraseña debe tener entre 8 y 128 caracteres");
    }
    private PreferenciasResponse preferenciasVista(Preferencias p) { return new PreferenciasResponse(p.crt(),p.sonido(),p.acento(),p.animaciones()); }
    private UsuarioResponse vista(Usuario u) {
        var urls=imagenes.urls(u.id());
        return new UsuarioResponse(u.id(),u.alias(),u.correo(),u.descripcion(),preferenciasVista(mapper.readValue(u.preferencias(),Preferencias.class)),urls.get("avatar"),urls.get("banner"));
    }
}
