package app.queueless;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import jakarta.servlet.Filter;
import java.util.regex.Pattern;
import org.junit.jupiter.api.*;
import org.springframework.mock.web.*;
import org.springframework.test.web.servlet.*;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;
import org.springframework.core.env.MapPropertySource;

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class WebTest extends PostgresTest {
    AnnotationConfigWebApplicationContext context;
    MockMvc mvc;

    @BeforeAll void boot() {
        context = new AnnotationConfigWebApplicationContext();
        context.setServletContext(new MockServletContext());
        context.getEnvironment().getPropertySources().addFirst(new MapPropertySource("test", databaseProperties()));
        context.register(QueueLess.class);
        context.refresh();
        var q = new ServiceQueue();
        q.code = "desk";
        q.name = "Desk";
        context.getBean(Queues.class).save(q);
        mvc = MockMvcBuilders.webAppContextSetup(context)
                .addFilters(context.getBean("springSecurityFilterChain", Filter.class)).build();
    }

    @AfterAll void close() { if (context != null) context.close(); }

    private String field(String json, String name) {
        var match = Pattern.compile("\"" + name + "\"\\s*:\\s*\"([^\"]+)\"").matcher(json);
        assertTrue(match.find(), "Expected field " + name);
        return match.group(1);
    }

    @Test void privateTicketLifecycleAndCsrf() throws Exception {
        var url = "/api/queues/desk/tickets";
        var json = "{\"name\":\"Private Visitor\",\"phone\":\"1234567890\"}";
        assertEquals(403, mvc.perform(post(url).contentType("application/json").content(json))
            .andReturn().getResponse().getStatus());

        var csrf = mvc.perform(get("/api/csrf")).andReturn();
        var session = (MockHttpSession) csrf.getRequest().getSession(false);
        String csrfBody = csrf.getResponse().getContentAsString();
        String header = field(csrfBody, "header");
        String token = field(csrfBody, "token");
        var joined = mvc.perform(post(url).session(session).header(header, token)
            .contentType("application/json").content(json)).andReturn().getResponse();
        assertEquals(201, joined.getStatus());
        String ticket = "/api/tickets/" + field(joined.getContentAsString(), "ticketKey");
        var view = mvc.perform(get(ticket)).andReturn().getResponse();
        assertEquals(200, view.getStatus());
        for (String body : new String[]{joined.getContentAsString(), view.getContentAsString()}) {
            for (String secret : new String[]{"Private Visitor", "1234567890", "\"id\"", "\"phone\""}) {
                assertFalse(body.contains(secret));
            }
        }
        assertEquals("no-referrer", view.getHeader("Referrer-Policy"));
        assertTrue(view.getHeader("Cache-Control").contains("no-store"));
        assertEquals(403, mvc.perform(delete(ticket)).andReturn().getResponse().getStatus());
        assertEquals(200, mvc.perform(delete(ticket).session(session).header(header, token))
                .andReturn().getResponse().getStatus());
        assertEquals(409, mvc.perform(delete(ticket).session(session).header(header, token))
                .andReturn().getResponse().getStatus());
    }

    @Test void publicPageAndRestrictedPaths() throws Exception {
        var page = mvc.perform(get("/q/desk")).andReturn().getResponse();
        assertEquals(200, page.getStatus());
        assertTrue(page.getContentAsString().contains("Get token"));
        assertNotNull(page.getHeader("Content-Security-Policy"));
        assertEquals(403, mvc.perform(get("/api/staff/queues/desk")).andReturn().getResponse().getStatus());
        assertEquals(403, mvc.perform(get("/actuator/env")).andReturn().getResponse().getStatus());
        assertEquals(404, mvc.perform(get("/api/queues/missing")).andReturn().getResponse().getStatus());
    }
}
