package com.court;

import com.court.config.DataSeeder;
import com.court.task.BookingSettleTask;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.mockito.MockedStatic;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.MockMvcPrint;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;

import static java.util.concurrent.TimeUnit.SECONDS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mockStatic;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

@SpringBootTest(classes = CourtApplication.class, webEnvironment = SpringBootTest.WebEnvironment.MOCK,
        properties = {"spring.h2.console.enabled=false", "spring.datasource.username=sa",
                "spring.datasource.password=", "spring.datasource.driver-class-name=org.h2.Driver",
                "app.jwt.secret=hoops-integration-fixture-signing-key-not-for-production"})
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
@ActiveProfiles("h2")
abstract class HoopsIntegrationSupport {
    @DynamicPropertySource
    static void isolatedDatabase(DynamicPropertyRegistry registry) {
        String url = "jdbc:h2:mem:hoops_" + UUID.randomUUID()
                + ";MODE=MySQL;DATABASE_TO_LOWER=TRUE;CASE_INSENSITIVE_IDENTIFIERS=TRUE;LOCK_TIMEOUT=15000";
        registry.add("spring.datasource.url", () -> url);
        registry.add("spring.datasource.hikari.jdbc-url", () -> url);
    }

    // Only background/demo entry points are replaced; HTTP, auth and all transactions are real.
    @MockBean private DataSeeder seeder;
    @MockBean private BookingSettleTask scheduler;
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate db;

    private static final String PASSWORD = "fixture-password";
    private static final String HASH = new BCryptPasswordEncoder(4).encode(PASSWORD);
    Actor member;
    long court;
    LocalDate day;
    private Actor administrator;

    record Actor(long id, String token) {}
    record Write(Actor actor, String path, Map<String, ?> body) {}
    record Reply(int http, JsonNode body) {
        int code() { return body.required("code").intValue(); }

        JsonNode expect(int expected) {
            assertThat(http).as("HTTP status for %s", body).isIn(200, expected);
            assertThat(code()).as("HOOPS response: %s", body).isEqualTo(expected);
            return body.path("data");
        }

        void rejected(Integer... allowed) {
            assertThat(code()).as("HOOPS response: %s", body).isIn(List.of(allowed));
            expect(code());
        }
    }

    @BeforeEach
    void createFixtures() throws Exception {
        member = actor("USER");
        court = newCourt();
        day = LocalDate.now().plusDays(2);
        while (day.getDayOfWeek() == DayOfWeek.SATURDAY || day.getDayOfWeek() == DayOfWeek.SUNDAY) {
            day = day.plusDays(1);
        }
    }

    Actor actor(String role) throws Exception {
        String name = "it_" + UUID.randomUUID().toString().replace("-", "").substring(0, 16);
        db.update("INSERT INTO sys_user(username,password,nickname,role,balance,credit_score) VALUES (?,?,?,?,100.00,80)",
                name, HASH, name, role);
        JsonNode session = send(post("/api/auth/login"), null, Map.of("username", name, "password", PASSWORD)).expect(200);
        return new Actor(session.required("user").required("id").longValue(), session.required("token").textValue());
    }

    Actor admin() throws Exception {
        if (administrator == null) administrator = actor("ADMIN");
        return administrator;
    }

    long newCourt() {
        String name = "IT-" + UUID.randomUUID();
        db.update("INSERT INTO court(name,court_type,price,peak_price,open_hour,close_hour) VALUES (?,'INDOOR',12.35,18.40,0,24)", name);
        return db.queryForObject("SELECT id FROM court WHERE name=?", Long.class, name);
    }

    Write create(Actor who, long courtId, int start, int end) {
        return new Write(who, "/api/bookings", Map.of("courtId", courtId, "date", day.toString(), "startHour", start, "endHour", end));
    }

    Write recharge(String amount) {
        return new Write(member, "/api/user/recharge", Map.of("amount", new BigDecimal(amount)));
    }

    Write cancel(Actor who, boolean byAdmin, long id) {
        return new Write(who, (byAdmin ? "/api/admin/bookings/" : "/api/bookings/") + id + "/cancel", null);
    }

    JsonNode book(int start, int end) throws Exception {
        return write(create(member, court, start, end)).expect(200);
    }

    static String key() { return UUID.randomUUID().toString(); }
    static String epoch() { return Long.toString(Instant.now().getEpochSecond()); }

    Reply write(Write op) throws Exception { return write(op, key(), epoch()); }

    Reply write(Write op, String key, String epoch) throws Exception {
        var request = post(op.path());
        if (key != null) request.header("Idempotency-Key", key);
        if (epoch != null) request.header("X-Request-Time", epoch);
        return send(request, op.actor(), op.body());
    }

    Reply read(String path, Actor who) throws Exception { return send(get(path), who, null); }

    Reply send(MockHttpServletRequestBuilder request, Actor who, Object body) throws Exception {
        if (who != null) request.header("Authorization", "Bearer " + who.token());
        if (body != null) request.contentType(APPLICATION_JSON).content(json.writeValueAsBytes(body));
        var result = mvc.perform(request).andReturn().getResponse();
        return new Reply(result.getStatus(), json.readTree(result.getContentAsByteArray()));
    }

    int number(String sql, Object... args) { return db.queryForObject(sql, Integer.class, args); }

    void balance(Actor who, String expected) {
        assertThat(db.queryForObject("SELECT balance FROM sys_user WHERE id=?", BigDecimal.class, who.id()))
                .isEqualByComparingTo(expected);
    }

    void oneEntry(Actor who, String type, String amount, String after) {
        record Entry(BigDecimal amount, BigDecimal after) {}
        assertThat(db.query("SELECT amount,balance_after FROM wallet_log WHERE user_id=? AND log_type=?",
                (rs, row) -> new Entry(rs.getBigDecimal(1), rs.getBigDecimal(2)), who.id(), type))
                .singleElement().satisfies(entry -> {
                    assertThat(entry.amount()).isEqualByComparingTo(amount);
                    assertThat(entry.after()).isEqualByComparingTo(after);
                });
    }

    // MockMvc dispatches synchronously. Only the calling thread's local business time is moved;
    // JWT/QR expiry and epoch-second write headers continue using real time.
    static MockedStatic<Clock> atLocalTime(LocalDateTime dateTime) {
        ZoneId zone = ZoneId.systemDefault();
        Clock fixed = Clock.fixed(dateTime.atZone(zone).toInstant(), zone);
        var clock = mockStatic(Clock.class, CALLS_REAL_METHODS);
        clock.when(Clock::systemDefaultZone).thenReturn(fixed);
        return clock;
    }

    // Separate servlet threads and committed fixtures, never a shared test-managed transaction.
    static List<Reply> concurrent(Callable<Reply> first, Callable<Reply> second) throws Exception {
        var gate = new CyclicBarrier(2);
        var pool = Executors.newFixedThreadPool(2);
        try {
            var a = pool.submit(() -> { gate.await(10, SECONDS); return first.call(); });
            var b = pool.submit(() -> { gate.await(10, SECONDS); return second.call(); });
            return List.of(a.get(30, SECONDS), b.get(30, SECONDS));
        } finally {
            pool.shutdownNow();
            assertThat(pool.awaitTermination(10, SECONDS)).as("both HTTP workers stopped").isTrue();
        }
    }

    List<Integer> slots(long bookingId) {
        return db.queryForList("SELECT slot_hour FROM booking_slot WHERE booking_id=? ORDER BY slot_hour", Integer.class, bookingId);
    }

    String state(long id) { return db.queryForObject("SELECT status FROM booking WHERE id=?", String.class, id); }
}
