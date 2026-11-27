package com.court.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDate;

@Data
@TableName("booking_slot")
public class BookingSlot {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long bookingId;
    private Long courtId;
    private LocalDate bookDate;
    private Integer slotHour;
}
