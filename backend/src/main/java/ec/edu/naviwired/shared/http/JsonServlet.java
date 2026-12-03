package ec.edu.naviwired.shared.http;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.*;
import java.io.IOException;

public abstract class JsonServlet extends HttpServlet {
    protected final JsonHttp json;
    protected JsonServlet(JsonHttp json) { this.json = json; }
    @Override protected void service(HttpServletRequest req, HttpServletResponse res) throws IOException {
        json.atender(res, () -> {
            try { super.service(req, res); }
            catch (ServletException e) { throw new IllegalStateException(e); }
        });
    }
}
