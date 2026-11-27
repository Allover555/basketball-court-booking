package com.court.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@TableName("booking")
public class Booking {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String orderNo;
    private Long userId;
    private Long courtId;
    private LocalDate bookDate;
    private Integer startHour;
    private Integer endHour;
    private BigDecimal amount;
    private BigDecimal refundAmount;
    /** BOOKED 待使用 / CHECKED_IN 进行中 / COMPLETED 已完成 / CANCELLED 已取消 / NO_SHOW 爽约 */
    private String status;
    private String checkinCode;
    private String remark;
    private Integer reviewed;
    private LocalDateTime createdAt;
    private LocalDateTime checkinAt;
    private LocalDateTime cancelAt;

    // ---- 以下为展示用字段，不落库
    @TableField(exist = false)
    private String courtName;
    @TableField(exist = false)
    private String courtColor;
    @TableField(exist = false)
    private String courtLocation;
    @TableField(exist = false)
    private String courtType;
    @TableField(exist = false)
    private String nickname;
    @TableField(exist = false)
    private String username;
    @TableField(exist = false)
    private String avatarColor;
    /** 现在取消是否全额退款 */
    @TableField(exist = false)
    private Boolean freeCancel;
    /** 现在取消可退金额 */
    @TableField(exist = false)
    private BigDecimal refundIfCancel;
    /** 当前是否处于签到时间窗口 */
    @TableField(exist = false)
    private Boolean checkinOpen;
}
