package com.court.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("review")
public class Review {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long bookingId;
    private Long userId;
    private Long courtId;
    private Integer rating;
    private String content;
    private LocalDateTime createdAt;
    @TableField(exist = false)
    private String nickname;
    @TableField(exist = false)
    private String avatarColor;
    @TableField(exist = false)
    private String courtName;
}
