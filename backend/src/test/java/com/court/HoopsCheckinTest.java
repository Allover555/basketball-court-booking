package com.court;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.parallel.Execution;
import org.junit.jupiter.api.parallel.ExecutionMode;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.test.context.TestPropertySource;

import java.time.LocalDateTime;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

// Settlement sweeps a whole database. Give this class its own context/database and run its cases serially.
@TestPropertySource(properties = {"app.booking.checkin-early-minutes=60", "app.booking.noshow-after-minutes=30",
        "app.credit.checkin-reward=2", "app.credit.noshow-penalty=10"})
@Execution(ExecutionMode.SAME_THREAD)
class HoopsCheckinTest extends HoopsIntegrationSupport {
    enum Channel { FRONT_DESK, COURT_QR }

    private Reply checkin(Channel channel, JsonNode booking) throws Exception {
        if (channel == Channel.FRONT_DESK) {
            return send(post("/api/admin/checkin"), admin(), Map.of("code", booking.required("checkinCode").asText()));
        }
        var qr = read("/api/admin/courts/" + court + "/checkin-qr", admin()).expect(200);
        return send(post("/api/bookings/scan-checkin"), member, Map.of("content", qr.required("content").asText()));
    }

    private boolean advertisedOpen(long id) throws Exception {
        return read("/api/bookings/" + id, member).expect(200).required("checkinOpen").booleanValue();
    }

    private void credit(int score, Integer... deltas) {
        assertThat(number("SELECT credit_score FROM sys_user WHERE id=?", member.id())).isEqualTo(score);
        assertThat(db.queryForList("SELECT delta FROM credit_log WHERE user_id=? ORDER BY id", Integer.class, member.id()))
                .containsExactly(deltas);
    }

    @ParameterizedTest
    @EnumSource(Channel.class)
    void checkinOpensBeforeDeadlineAndRepeatingCannotEarnMoreCredit(Channel channel) throws Exception {
        var booking = book(10, 12);
        long id = booking.required("id").longValue();
        try (var ignored = atLocalTime(day.atTime(8, 59, 59))) {
            checkin(channel, booking).rejected(400, 409);
            assertThat(advertisedOpen(id)).isFalse();
            assertThat(state(id)).isEqualTo("BOOKED");
            credit(80);
        }
        LocalDateTime firstCheckin;
        try (var ignored = atLocalTime(day.atTime(10, 29, 58))) {
            assertThat(advertisedOpen(id)).isTrue();
            var checked = checkin(channel, booking).expect(200);
            assertThat(checked.required("id").longValue()).isEqualTo(id);
            assertThat(checked.required("status").asText()).isEqualTo("CHECKED_IN");
            firstCheckin = db.queryForObject("SELECT checkin_at FROM booking WHERE id=?", LocalDateTime.class, id);
            assertThat(firstCheckin).isNotNull();
        }
        // A distinct time, but still before the deadline: a repeat cannot replace the original check-in.
        try (var ignored = atLocalTime(day.atTime(10, 29, 59))) {
            checkin(channel, booking).rejected(400, 409);
            assertThat(advertisedOpen(id)).isFalse();
        }
        assertThat(state(id)).isEqualTo("CHECKED_IN");
        assertThat(db.queryForObject("SELECT checkin_at FROM booking WHERE id=?", LocalDateTime.class, id)).isEqualTo(firstCheckin);
        credit(82, 2);
    }

    @ParameterizedTest(name = "{0}: {1}s past deadline")
    @CsvSource({"FRONT_DESK,0", "FRONT_DESK,60", "COURT_QR,0", "COURT_QR,60"})
    void noShowDeadlineClosesCheckinBeforeEndAndSettlesOnlyOnce(Channel channel, int secondsPast) throws Exception {
        var booking = book(10, 12);
        long id = booking.required("id").longValue();
        try (var ignored = atLocalTime(day.atTime(10, 30).plusSeconds(secondsPast))) {
            // Reject even if the scheduled sweep has not run yet.
            assertThat(state(id)).isEqualTo("BOOKED");
            checkin(channel, booking).rejected(400, 409);
            assertThat(advertisedOpen(id)).isFalse();
            send(post("/api/admin/settle"), admin(), null).expect(200);
            send(post("/api/admin/settle"), admin(), null).expect(200);
            checkin(channel, booking).rejected(400, 409);
        }
        assertThat(state(id)).isEqualTo("NO_SHOW");
        assertThat(number("SELECT COUNT(*) FROM booking WHERE id=? AND checkin_at IS NOT NULL", id)).isZero();
        credit(70, -10);
    }
}
