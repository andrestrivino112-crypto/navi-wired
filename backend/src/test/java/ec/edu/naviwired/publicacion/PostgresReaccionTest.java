package ec.edu.naviwired.publicacion;

import ec.edu.naviwired.publicacion.repository.JdbcPublicacionRepository;
import ec.edu.naviwired.publicacion.service.PublicacionService;
import ec.edu.naviwired.seguridad.repository.JdbcUsuarioRepository;
import ec.edu.naviwired.shared.exception.NoEncontradoException;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named="TEST_DB_URL",matches=".*navi_junit$")
class PostgresReaccionTest {
    DriverManagerDataSource ds;
    PublicacionService service;
    long a,b,post;
    @BeforeEach void preparar() {
        ds=new DriverManagerDataSource(System.getenv("TEST_DB_URL"),System.getenv("TEST_DB_USER"),System.getenv("TEST_DB_PASSWORD"));
        service=new PublicacionService(new JdbcPublicacionRepository(ds));
        var users=new JdbcUsuarioRepository(ds);
        String suffix=UUID.randomUUID().toString().substring(0,8);
        a=users.crear("like_a_"+suffix,"a_"+suffix+"@test.local","hash-solo-de-prueba").id();
        b=users.crear("like_b_"+suffix,"b_"+suffix+"@test.local","hash-solo-de-prueba").id();
        post=service.crear(a,"Una señal en el muro").id();
    }
    @AfterEach void limpiar() throws Exception {
        try(var c=ds.getConnection();var posts=c.prepareStatement("DELETE FROM publicacion WHERE usuario_id=?");
            var users=c.prepareStatement("DELETE FROM usuario WHERE id IN (?,?)")) {
            posts.setLong(1,a);posts.executeUpdate();
            users.setLong(1,a);users.setLong(2,b);users.executeUpdate();
        }
    }
    @Test void cambiaQuitaYPersisteSinMezclarPersonas() {
        var first=service.reaccionar(a,post,"like");
        assertEquals(1,first.likes());assertEquals(0,first.dislikes());assertEquals("like",first.miReaccion());
        service.reaccionar(b,post,"dislike");
        var repeated=service.reaccionar(a,post,"like");
        assertEquals(1,repeated.likes());assertEquals(1,repeated.dislikes());
        var changed=service.reaccionar(a,post,"dislike");
        assertEquals(0,changed.likes());assertEquals(2,changed.dislikes());
        var cleared=service.reaccionar(b,post,null);
        assertNull(cleared.miReaccion());assertEquals(1,cleared.dislikes());
        var fresh=new JdbcPublicacionRepository(ds).findById(post,a).orElseThrow();
        assertEquals("dislike",fresh.miReaccion());assertEquals(1,fresh.dislikes());
        assertEquals(1,service.actualizar(a,post,"Señal editada").dislikes());
    }
    @Test void votosConcurrentesSonUnicosYElBorradoEliminaReacciones() throws Exception {
        try(var pool=Executors.newFixedThreadPool(4)) {
            List<Callable<Void>> tasks=new ArrayList<>();
            for(int i=0;i<12;i++) tasks.add(()->{service.reaccionar(a,post,"like");return null;});
            for(var future:pool.invokeAll(tasks)) future.get();
        }
        assertEquals(1,new JdbcPublicacionRepository(ds).findById(post,b).orElseThrow().likes());
        service.eliminar(a,post);
        try(var c=ds.getConnection();var query=c.prepareStatement("SELECT count(*) FROM publicacion_reaccion WHERE publicacion_id=?")) {
            query.setLong(1,post);try(var rs=query.executeQuery()) {rs.next();assertEquals(0,rs.getLong(1));}
        }
        assertThrows(NoEncontradoException.class,()->service.reaccionar(a,post,"like"));
    }
    @Test void tipoInvalidoNoModificaElVoto() {
        service.reaccionar(a,post,"like");
        for(String value:List.of("LIKE","","corazon","1"))
            assertThrows(IllegalArgumentException.class,()->service.reaccionar(a,post,value));
        assertEquals("like",new JdbcPublicacionRepository(ds).findById(post,a).orElseThrow().miReaccion());
    }
}
