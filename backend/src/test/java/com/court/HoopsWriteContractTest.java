package com.court;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

class HoopsWriteContractTest extends HoopsIntegrationSupport {
    enum Endpoint { RECHARGE, CREATE, MEMBER_CANCEL, ADMIN_CANCEL }
    enum InvalidHeader { MISSING_KEY, MISSING_TIME, NOT_A_UUID, NOT_EPOCH_SECONDS, EXPIRED }

    // Each alternative would succeed with its own key, not fail on an occupied slot or cancelled order.
    private Write example(Endpoint endpoint, int offset) throws Exception {
        return switch (endpoint) {
            case RECHARGE -> recharge(offset == 0 ? "12.34" : "21.43");
            case CREATE -> create(member, court, 10 + offset, 11 + offset);
            case MEMBER_CANCEL, ADMIN_CANCEL -> {
                long id = book(10 + offset, 11 + offset).required("id").longValue();
                boolean byAdmin = endpoint == Endpoint.ADMIN_CANCEL;
                yield cancel(byAdmin ? admin() : member, byAdmin, id);
            }
        };
    }

    private record Effects(BigDecimal balance, List<String> bookings, List<Integer> hours, int walletEntries) {}

    private Effects effects() {
        return new Effects(db.queryForObject("SELECT balance FROM sys_user WHERE id=?", BigDecimal.class, member.id()),
                db.queryForList("SELECT status FROM booking WHERE user_id=? ORDER BY id", String.class, member.id()),
                db.queryForList("SELECT slot_hour FROM booking_slot WHERE court_id=? ORDER BY slot_hour", Integer.class, court),
                number("SELECT COUNT(*) FROM wallet_log WHERE user_id=?", member.id()));
    }

    static Stream<Arguments> invalidHeaders() {
        return Arrays.stream(Endpoint.values()).flatMap(endpoint -> Arrays.stream(InvalidHeader.values())
                .map(header -> Arguments.of(endpoint, header)));
    }

    @ParameterizedTest(name = "{0}: {1}")
    @MethodSource("invalidHeaders")
    void invalidWriteHeadersCauseNoMutation(Endpoint endpoint, InvalidHeader header) throws Exception {
        Write request = example(endpoint, 0);
        var before = effects();
        String key = switch (header) {
            case MISSING_KEY -> null;
            case NOT_A_UUID -> "not-a-uuid";
            default -> key();
        };
        String time = switch (header) {
            case MISSING_TIME -> null;
            case NOT_EPOCH_SECONDS -> "not-an-epoch";
            case EXPIRED -> Long.toString(Instant.now().minusSeconds(61).getEpochSecond());
            default -> epoch();
        };
        write(request, key, time).rejected(400, 408, 409, 422);
        assertThat(effects()).isEqualTo(before);
    }

    @ParameterizedTest
    @EnumSource(Endpoint.class)
    void changedPayloadConflictsWithoutAnotherWrite(Endpoint endpoint) throws Exception {
        Write first = example(endpoint, 0);
        Write changed = example(endpoint, 1); // For a bodyless cancel the input is the booking ID.
        String key = key(), time = epoch();
        Reply receipt = write(first, key, time);
        receipt.expect(200);
        var after = effects();
        write(changed, key, time).expect(409);
        assertThat(write(first, key, time)).isEqualTo(receipt);
        assertThat(effects()).isEqualTo(after);
    }

    @ParameterizedTest
    @EnumSource(Endpoint.class)
    void freshTimestampReplaysCachedWriteButStaleTimestampCannot(Endpoint endpoint) throws Exception {
        Write request = example(endpoint, 0);
        String key = key();
        Reply receipt = write(request, key, Long.toString(Instant.now().minusSeconds(30).getEpochSecond()));
        receipt.expect(200);
        var after = effects();
        // A fresh timestamp is not part of the identity of the command.
        assertThat(write(request, key, epoch())).isEqualTo(receipt);
        write(request, key, Long.toString(Instant.now().minusSeconds(61).getEpochSecond())).rejected(400, 408, 409, 422);
        assertThat(effects()).isEqualTo(after);
    }

    @Test
    void authenticatedRechargeReplaysOriginalBalanceAndCreditsOnlyOnce() throws Exception {
        Write charge = recharge("12.34");
        String key = key(), time = epoch();
        Reply receipt = write(charge, key, time);
        assertThat(receipt.expect(200).decimalValue()).isEqualByComparingTo("112.34");
        assertThat(write(charge, key, time)).isEqualTo(receipt);
        balance(member, "112.34");
        oneEntry(member, "RECHARGE", "12.34", "112.34");

        // A retry must return the receipt, not the now different current balance.
        write(recharge("1.01")).expect(200);
        assertThat(write(charge, key, time)).isEqualTo(receipt);
        balance(member, "113.35");
        assertThat(number("SELECT COUNT(*) FROM wallet_log WHERE user_id=?", member.id())).isEqualTo(2);
    }

    @Test
    void simultaneousAuthenticatedRechargeDeliveriesShareOneReceipt() throws Exception {
        Write charge = recharge("12.34");
        String key = key(), time = epoch();
        var replies = concurrent(() -> write(charge, key, time), () -> write(charge, key, time));
        assertThat(replies.get(0).expect(200).decimalValue()).isEqualByComparingTo("112.34");
        assertThat(replies.get(1)).isEqualTo(replies.get(0));
        oneEntry(member, "RECHARGE", "12.34", "112.34");
        balance(member, "112.34");
    }

    @ParameterizedTest
    @CsvSource({"1.00,101.00", "5000.00,5100.00"})
    void rechargeAcceptsInclusiveAmountLimits(String amount, String after) throws Exception {
        assertThat(write(recharge(amount)).expect(200).decimalValue()).isEqualByComparingTo(after);
        balance(member, after);
        oneEntry(member, "RECHARGE", amount, after);
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1.00", "0.99", "1.005", "5000.01"})
    void invalidRechargeDoesNotRoundOrPost(String amount) throws Exception {
        write(recharge(amount)).rejected(400, 422);
        balance(member, "100.00");
        assertThat(number("SELECT COUNT(*) FROM wallet_log WHERE user_id=?", member.id())).isZero();
    }

    @ParameterizedTest
    @ValueSource(strings = {"price", "peakPrice"})
    void subCentCourtRatesAreRejectedOnCreateAndUpdate(String field) throws Exception {
        String name = "sub-cent-" + key();
        var rates = Map.of("name", name, "courtType", "INDOOR", "status", "OPEN", "openHour", 8, "closeHour", 22,
                "price", new BigDecimal(field.equals("price") ? "12.345" : "12.35"),
                "peakPrice", new BigDecimal(field.equals("peakPrice") ? "18.405" : "18.40"));
        send(post("/api/admin/courts"), admin(), rates).rejected(400, 422);
        send(put("/api/admin/courts/" + court), admin(), rates).rejected(400, 422);
        assertThat(number("SELECT COUNT(*) FROM court WHERE name=?", name)).isZero();
        assertThat(number("SELECT COUNT(*) FROM court WHERE id=? AND price=12.35 AND peak_price=18.40", court)).isOne();
    }

    @Test
    void createReplayReturnsOriginalBookingEvenAfterCancellation() throws Exception {
        Write order = create(member, court, 10, 11);
        String key = key(), time = epoch();
        Reply receipt = write(order, key, time);
        long id = receipt.expect(200).required("id").longValue();
        assertThat(receipt.body().required("data").required("status").asText()).isEqualTo("BOOKED");
        write(cancel(member, false, id)).expect(200);
        assertThat(write(order, key, time)).isEqualTo(receipt);
        assertThat(state(id)).isEqualTo("CANCELLED");
        assertThat(slots(id)).isEmpty();
        assertThat(number("SELECT COUNT(*) FROM booking WHERE user_id=?", member.id())).isOne();
        balance(member, "100.00");
        oneEntry(member, "PAY", "-12.35", "87.65");
        oneEntry(member, "REFUND", "12.35", "100.00");
    }

    @ParameterizedTest(name = "admin cancel: {0}")
    @ValueSource(booleans = {false, true})
    void cancelReplayRefundsOwnerOnceAndReleasesSlots(boolean byAdmin) throws Exception {
        long id = book(17, 19).required("id").longValue();
        Write cancellation = cancel(byAdmin ? admin() : member, byAdmin, id);
        String key = key(), time = epoch();
        Reply receipt = write(cancellation, key, time);
        var result = receipt.expect(200);
        assertThat(result.required("status").asText()).isEqualTo("CANCELLED");
        assertThat(result.required("refundAmount").decimalValue()).isEqualByComparingTo("30.75");
        assertThat(write(cancellation, key, time)).isEqualTo(receipt);
        write(cancellation).rejected(400, 409); // A different command cannot refund an already cancelled booking.
        assertThat(state(id)).isEqualTo("CANCELLED");
        assertThat(slots(id)).isEmpty();
        oneEntry(member, "REFUND", "30.75", "100.00");
        balance(member, "100.00");
        if (byAdmin) balance(admin(), "100.00");
    }

    @Test
    void anonymousMemberAndForeignOwnerCannotCancelForSomeoneElse() throws Exception {
        long id = book(10, 11).required("id").longValue();
        var before = effects();
        Reply anonymous = write(cancel(null, false, id));
        assertThat(anonymous.http()).isEqualTo(401);
        anonymous.expect(401);
        Reply forbidden = write(cancel(member, true, id));
        assertThat(forbidden.http()).isEqualTo(403);
        forbidden.expect(403);
        Actor other = actor("USER");
        write(cancel(other, false, id)).rejected(400, 403, 404);
        read("/api/bookings/" + id, other).rejected(400, 403, 404);
        assertThat(effects()).isEqualTo(before);
        balance(other, "100.00");
    }
}
