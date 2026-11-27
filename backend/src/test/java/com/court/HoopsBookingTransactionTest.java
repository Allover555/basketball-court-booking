package com.court;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

class HoopsBookingTransactionTest extends HoopsIntegrationSupport {
    @ParameterizedTest(name = "weekend={0}, [{1},{2}) costs {3}")
    @CsvSource({"false,16,17,12.35,87.65", "false,17,19,30.75,69.25", "false,18,20,36.80,63.20", "true,10,11,18.40,81.60"})
    void bookingPriceDebitAndOccupiedHoursAgree(boolean weekend, int start, int end, String amount, String after) throws Exception {
        if (weekend) day = LocalDate.now().with(TemporalAdjusters.next(DayOfWeek.SATURDAY));
        var order = book(start, end);
        assertThat(order.required("amount").decimalValue()).isEqualByComparingTo(amount);
        assertThat(slots(order.required("id").longValue())).isEqualTo(IntStream.range(start, end).boxed().toList());
        balance(member, after);
        oneEntry(member, "PAY", "-" + amount, after);
    }

    @Test
    void insufficientFundsRollBackBookingSlotsAndDebit() throws Exception {
        db.update("UPDATE sys_user SET balance=12.34 WHERE id=?", member.id());
        write(create(member, court, 10, 11)).rejected(400, 409);
        balance(member, "12.34");
        assertThat(number("SELECT COUNT(*) FROM booking WHERE user_id=?", member.id())).isZero();
        assertThat(number("SELECT COUNT(*) FROM booking_slot WHERE court_id=?", court)).isZero();
        assertThat(number("SELECT COUNT(*) FROM wallet_log WHERE user_id=?", member.id())).isZero();
    }

    @Test
    void sameCourtRaceCommitsOneOrderAndOnlyTheWinnersDebit() throws Exception {
        assertOverlappingRace(actor("USER"), court);
    }

    @Test
    void oneUserRacingTwoCourtsCannotBookOverlappingHours() throws Exception {
        assertOverlappingRace(member, newCourt());
    }

    private void assertOverlappingRace(Actor secondActor, long secondCourt) throws Exception {
        Write left = create(member, court, 10, 12);
        Write right = create(secondActor, secondCourt, 11, 13);
        List<Reply> replies = concurrent(() -> write(left), () -> write(right));
        assertThat(replies).as("exactly one winner: %s", replies).filteredOn(r -> r.code() == 200).hasSize(1);
        int winner = replies.get(0).code() == 200 ? 0 : 1;
        var order = replies.get(winner).expect(200);
        var rejected = replies.get(1 - winner);
        if (secondCourt == court) rejected.expect(409); else rejected.rejected(400, 409);

        Actor payer = winner == 0 ? member : secondActor;
        long id = order.required("id").longValue();
        assertThat(order.required("userId").longValue()).isEqualTo(payer.id());
        assertThat(order.required("courtId").longValue()).isEqualTo(winner == 0 ? court : secondCourt);
        assertThat(state(id)).isEqualTo("BOOKED");
        assertThat(slots(id)).containsExactly(10 + winner, 11 + winner);
        assertThat(number("SELECT COUNT(*) FROM booking WHERE court_id IN (?,?)", court, secondCourt)).isOne();
        assertThat(number("SELECT COUNT(*) FROM booking_slot WHERE court_id IN (?,?)", court, secondCourt)).isEqualTo(2);
        oneEntry(payer, "PAY", "-24.70", "75.30");
        balance(payer, "75.30");
        if (member.id() != secondActor.id()) {
            Actor loser = winner == 0 ? secondActor : member;
            balance(loser, "100.00");
            assertThat(number("SELECT COUNT(*) FROM wallet_log WHERE user_id=?", loser.id())).isZero();
        }
    }

    @Test
    void crossCourtOverlapIsRejectedButTouchingIntervalsAreAllowed() throws Exception {
        long secondCourt = newCourt();
        book(10, 12);
        write(create(member, secondCourt, 11, 13)).rejected(400, 409);
        var next = write(create(member, secondCourt, 12, 13)).expect(200);
        assertThat(slots(next.required("id").longValue())).containsExactly(12);
        assertThat(number("SELECT COUNT(*) FROM booking WHERE user_id=?", member.id())).isEqualTo(2);
        balance(member, "62.95");
    }

    @ParameterizedTest(name = "late cancel by admin: {0}")
    @ValueSource(booleans = {false, true})
    void lateCancellationRoundsRefundToCentsOrPaysInFullForAdmin(boolean byAdmin) throws Exception {
        long id = book(10, 11).required("id").longValue();
        Write cancellation = cancel(byAdmin ? admin() : member, byAdmin, id);
        String key = key(), time = epoch();
        String expectedRefund = byAdmin ? "12.35" : "6.18";
        String after = byAdmin ? "100.00" : "93.83";
        try (var ignored = atLocalTime(day.atTime(9, 30))) {
            Reply receipt = write(cancellation, key, time);
            assertThat(receipt.expect(200).required("refundAmount").decimalValue()).isEqualByComparingTo(expectedRefund);
            assertThat(write(cancellation, key, time)).isEqualTo(receipt);
        }
        assertThat(db.queryForObject("SELECT refund_amount FROM booking WHERE id=?", BigDecimal.class, id)).isEqualByComparingTo(expectedRefund);
        balance(member, after);
        oneEntry(member, "REFUND", expectedRefund, after);
        assertThat(number("SELECT credit_score FROM sys_user WHERE id=?", member.id())).isEqualTo(byAdmin ? 80 : 75);
        assertThat(number("SELECT COUNT(*) FROM credit_log WHERE user_id=?", member.id())).isEqualTo(byAdmin ? 0 : 1);
    }

    @Test
    void racingMemberAndAdminCancellationsCannotDoubleRefund() throws Exception {
        long id = book(10, 11).required("id").longValue();
        Write ownerCancel = cancel(member, false, id), adminCancel = cancel(admin(), true, id);
        var replies = concurrent(() -> write(ownerCancel), () -> write(adminCancel));
        assertThat(replies).filteredOn(r -> r.code() == 200).hasSize(1);
        for (Reply reply : replies) {
            if (reply.code() == 200) reply.expect(200); else reply.rejected(400, 409);
        }
        assertThat(state(id)).isEqualTo("CANCELLED");
        assertThat(slots(id)).isEmpty();
        oneEntry(member, "REFUND", "12.35", "100.00");
        balance(member, "100.00");
    }
}
