package com.court.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("court")
public class Court {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String name;
    /** INDOOR / OUTDOOR */
    private String courtType;
    private String floorType;
    private String location;
    private String description;
    /** 逗号分隔的设施标签 */
    private String features;
    private BigDecimal price;
    /** 高峰时段（18 点后及周末）单价 */
    private BigDecimal peakPrice;
    private Integer openHour;
    private Integer closeHour;
    private Integer capacity;
    private String themeColor;
    /** OPEN / MAINTAIN / CLOSED */
    private String status;
    private LocalDateTime createdAt;
}
