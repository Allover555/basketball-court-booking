package com.court;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class HoopsHeatmapTest extends HoopsIntegrationSupport {
    @Test
    void heatmapCountsReservedDaysButExcludesCancellationsAndNonOperatingHours() throws Exception {
        db.update("UPDATE court SET open_hour=9,close_hour=18 WHERE id=?", court);
        for (int i = 0; i < 3; i++) {
            String unique = UUID.randomUUID().toString().replace("-", "");
            db.update("INSERT INTO booking(order_no,user_id,court_id,book_date,start_hour,end_hour,amount,status,checkin_code) VALUES(?,?,?,?,10,12,24.70,?,?)",
                    unique, member.id(), court, LocalDate.now().minusDays(i+1), i==2 ? "CANCELLED" : "COMPLETED", unique.substring(0,8));
        }
        JsonNode map = read("/api/admin/dashboard?days=7", admin()).expect(200).required("courtHeatmap");
        String name = db.queryForObject("SELECT name FROM court WHERE id=?", String.class, court);
        int row = -1;
        for (int i=0;i<map.required("courts").size();i++) if (map.get("courts").get(i).asText().equals(name)) row=i;
        assertThat(row).isNotNegative();
        int cells=0;
        for (JsonNode cell : map.required("cells")) {
            if (cell.get(1).asInt()!=row) continue;
            String hour = map.get("hours").get(cell.get(0).asInt()).asText();
            boolean occupied = hour.equals("10:00") || hour.equals("11:00");
            assertThat(cell.get(2).decimalValue()).isEqualByComparingTo(occupied ? "28.6" : "0");
            assertThat(cell.get(3).asInt()).isEqualTo(occupied ? 2 : 0);
            cells++;
        }
        assertThat(cells).isEqualTo(9);
    }
}
