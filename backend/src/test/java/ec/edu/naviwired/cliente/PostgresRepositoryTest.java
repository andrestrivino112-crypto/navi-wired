package ec.edu.naviwired.cliente;

import ec.edu.naviwired.cliente.exception.ClienteDuplicadoException;
import ec.edu.naviwired.cliente.exception.ClienteNoEncontradoException;

import ec.edu.naviwired.cliente.dto.request.ClienteRequest;
import ec.edu.naviwired.cliente.model.Cliente;
import ec.edu.naviwired.cliente.repository.*;
import ec.edu.naviwired.cliente.service.*;
import jakarta.validation.Validation;
import ec.edu.naviwired.seguridad.repository.JdbcUsuarioRepository;
import ec.edu.naviwired.publicacion.repository.JdbcPublicacionRepository;
import ec.edu.naviwired.publicacion.service.PublicacionService;
import ec.edu.naviwired.chat.repository.JdbcChatRepository;
import ec.edu.naviwired.chat.bot.ChatBotProvider.Respuesta;
import ec.edu.naviwired.shared.exception.PermisoException;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;

/** Solo se ejecuta con la base de pruebas creada explícitamente por scripts/verify.py. */
@EnabledIfEnvironmentVariable(named="TEST_DB_URL",matches=".*navi_junit$")
class PostgresRepositoryTest {
    static DriverManagerDataSource ds;
    static JdbcClienteRepository repo;
    @BeforeAll static void conectar() {
        ds=new DriverManagerDataSource(System.getenv("TEST_DB_URL"),System.getenv("TEST_DB_USER"),System.getenv("TEST_DB_PASSWORD"));
        repo=new JdbcClienteRepository(ds);
    }
    private Cliente crear(String correo) { return repo.save(Cliente.nuevo("María","Pérez",correo,"","NAVI",null)); }
    private static ClienteService servicio() {
        var validador=new ValidadorClienteImpl(Validation.buildDefaultValidatorFactory().getValidator());
        return new ClienteServiceImpl(repo,new JdbcClienteExternoRepository(ds),new JdbcOrigenRepository(ds),validador,new ClasificadorLote(validador));
    }
    @Test void crudYCorreoPropio() {
        String correo=UUID.randomUUID()+"@test.local";
        Cliente c=crear(correo);
        try {
            assertNotNull(c.id());assertTrue(repo.existsByCorreo(correo));assertFalse(repo.existsByCorreoAndIdNot(correo,c.id()));
            var service=servicio();
            var actualizado=service.actualizarCliente(c.id(),new ClienteRequest("  María José "," Pérez ",correo.toUpperCase(Locale.ROOT),null));
            assertEquals("María José",repo.findById(c.id()).orElseThrow().nombre());assertEquals("",actualizado.telefono());
            assertTrue(repo.findAll(Integer.MAX_VALUE).stream().anyMatch(v->v.id().equals(c.id())));
        } finally { assertTrue(repo.deleteById(c.id()));assertFalse(repo.deleteById(c.id())); }
    }
    @Test void uniqueResisteConcurrencia() throws Exception {
        String correo=UUID.randomUUID()+"@test.local";
        try(var pool=Executors.newFixedThreadPool(4)) {
            List<Callable<Boolean>> tareas=new ArrayList<>();
            for(int i=0;i<8;i++) tareas.add(()->{try{crear(correo);return true;}catch(ClienteDuplicadoException e){return false;}});
            long exitos=0;for(var f:pool.invokeAll(tareas)) if(f.get()) exitos++;
            assertEquals(1,exitos);
        } finally { repo.findAll(Integer.MAX_VALUE).stream().filter(v->v.correo().equals(correo)).forEach(v->repo.deleteById(v.id())); }
    }
    @Test void filasAfectadasDetectanAusencia() {
        assertFalse(repo.update(new Cliente(Long.MAX_VALUE,"A","B","a@b.co","","NAVI",null,null)));assertFalse(repo.deleteById(Long.MAX_VALUE));
        assertThrows(ClienteNoEncontradoException.class,()->servicio().actualizarCliente(Long.MAX_VALUE,new ClienteRequest("A","B","a@b.co","")));
    }
    @Test void chatHaceRollbackDelParYPublicacionValidaAutor() throws Exception {
        var usuarios=new JdbcUsuarioRepository(ds);String uid=UUID.randomUUID().toString().substring(0,8);
        var a=usuarios.crear("a"+uid,"a"+uid+"@test.local","hash-exclusivo-de-prueba");
        var b=usuarios.crear("b"+uid,"b"+uid+"@test.local","hash-exclusivo-de-prueba");
        var chat=new JdbcChatRepository(ds);var pubs=new PublicacionService(new JdbcPublicacionRepository(ds));
        try {
            assertThrows(AccesoDatosException.class,()->chat.guardarIntercambio(a.id(),"hola",new Respuesta("x".repeat(8001),"reglas","")));
            assertTrue(chat.historial(a.id(),80).isEmpty());
            chat.guardarIntercambio(a.id(),"hola",new Respuesta("hola","reglas",""));
            chat.guardarIntercambio(a.id(),"Me llamo Mara",new Respuesta("Entendido","reglas",""),Map.of("nombre","Mara"));
            assertEquals(Map.of("nombre","Mara"),new JdbcChatRepository(ds).memoria(a.id()));
            assertTrue(chat.memoria(b.id()).isEmpty());
            assertEquals(4,chat.historial(a.id(),80).size());assertTrue(chat.historial(b.id(),80).isEmpty());
            var pub=pubs.crear(a.id(),"señal");
            assertThrows(PermisoException.class,()->pubs.eliminar(b.id(),pub.id()));pubs.eliminar(a.id(),pub.id());
            chat.borrar(a.id());assertTrue(chat.historial(a.id(),80).isEmpty());assertTrue(chat.memoria(a.id()).isEmpty());
        } finally {
            try(var c=ds.getConnection();var ps=c.prepareStatement("DELETE FROM chat_mensaje WHERE usuario_id IN (?,?)");var users=c.prepareStatement("DELETE FROM usuario WHERE id IN (?,?)")) {
                ps.setLong(1,a.id());ps.setLong(2,b.id());ps.executeUpdate();users.setLong(1,a.id());users.setLong(2,b.id());users.executeUpdate();
            }
        }
    }
}
