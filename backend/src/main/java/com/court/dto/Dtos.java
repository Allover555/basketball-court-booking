package com.court.dto;

import jakarta.validation.constraints.*;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

public final class Dtos {
    private Dtos() {}

    @Data
    public static class LoginReq {
        @NotBlank(message = "请输入用户名")
        private String username;
        @NotBlank(message = "请输入密码")
        private String password;
    }

    @Data
    public static class RegisterReq {
        @NotBlank(message = "请输入用户名")
        @Pattern(regexp = "^[a-zA-Z0-9_]{4,20}$", message = "用户名为 4-20 位字母、数字或下划线")
        private String username;
        @NotBlank(message = "请输入密码")
        @Size(min = 6, max = 32, message = "密码长度为 6-32 位")
        private String password;
        @NotBlank(message = "请输入昵称")
        @Size(max = 16, message = "昵称最多 16 个字")
        private String nickname;
        @Pattern(regexp = "^$|^1[0-9]{10}$", message = "手机号格式不正确")
        private String phone;
    }

    @Data
    public static class ProfileReq {
        @NotBlank(message = "请输入昵称")
        @Size(max = 16, message = "昵称最多 16 个字")
        private String nickname;
        @Pattern(regexp = "^$|^1[0-9]{10}$", message = "手机号格式不正确")
        private String phone;
        private String avatarColor;
    }

    @Data
    public static class PasswordReq {
        @NotBlank(message = "请输入原密码")
        private String oldPassword;
        @NotBlank(message = "请输入新密码")
        @Size(min = 6, max = 32, message = "密码长度为 6-32 位")
        private String newPassword;
    }

    @Data
    public static class RechargeReq {
        @NotNull(message = "请输入金额")
        @DecimalMin(value = "1", message = "单次至少充值 1 元")
        @DecimalMax(value = "5000", message = "单次最多充值 5000 元")
        @Digits(integer = 4, fraction = 2, message = "金额最多保留两位小数")
        private BigDecimal amount;
    }

    @Data
    public static class BookingReq {
        @NotNull(message = "请选择场地")
        private Long courtId;
        @NotNull(message = "请选择日期")
        private LocalDate date;
        @NotNull(message = "请选择开始时段")
        @Min(value = 0, message = "开始时段不正确")
        @Max(value = 23, message = "开始时段不正确")
        private Integer startHour;
        @NotNull(message = "请选择结束时段")
        @Min(value = 1, message = "结束时段不正确")
        @Max(value = 24, message = "结束时段不正确")
        private Integer endHour;
        @Size(max = 200, message = "备注最多 200 字")
        private String remark;
    }

    @Data
    public static class ReviewReq {
        @NotNull
        private Long bookingId;
        @NotNull(message = "请打分")
        @Min(value = 1, message = "评分 1-5")
        @Max(value = 5, message = "评分 1-5")
        private Integer rating;
        @Size(max = 500, message = "评价最多 500 字")
        private String content;
    }

    @Data
    public static class CheckinReq {
        @NotBlank(message = "请输入签到码")
        @Size(max = 64, message = "签到码格式不正确")
        private String code;
    }

    /** 用户扫描场地签到屏二维码得到的内容 */
    @Data
    public static class ScanReq {
        @NotBlank(message = "二维码内容为空")
        @Size(max = 128, message = "二维码内容不正确")
        private String content;
    }

    @Data
    public static class CourtReq {
        @NotBlank(message = "请输入场地名称")
        private String name;
        @NotBlank(message = "请选择场地类型")
        private String courtType;
        private String floorType;
        private String location;
        private String description;
        private String features;
        @NotNull(message = "请输入价格")
        @DecimalMin(value = "0", message = "价格不能为负")
        @DecimalMax(value = "99999.99", message = "小时单价过高")
        @Digits(integer = 5, fraction = 2, message = "价格最多保留两位小数")
        private BigDecimal price;
        @NotNull(message = "请输入高峰价格")
        @DecimalMin(value = "0", message = "价格不能为负")
        @DecimalMax(value = "99999.99", message = "小时单价过高")
        @Digits(integer = 5, fraction = 2, message = "价格最多保留两位小数")
        private BigDecimal peakPrice;
        @NotNull @Min(0) @Max(23)
        private Integer openHour;
        @NotNull @Min(1) @Max(24)
        private Integer closeHour;
        @Min(1)
        private Integer capacity;
        private String themeColor;
        @NotBlank
        private String status;
    }

    @Data
    public static class NoticeReq {
        @NotBlank(message = "请输入标题")
        @Size(max = 100)
        private String title;
        @NotBlank(message = "请输入内容")
        @Size(max = 2000)
        private String content;
        private Integer pinned;
    }

    @Data
    public static class UserAdminReq {
        @Min(value = 0, message = "状态不正确")
        @Max(value = 1, message = "状态不正确")
        private Integer status;
        @Min(value = 0, message = "信用分范围 0-100")
        @Max(value = 100, message = "信用分范围 0-100")
        private Integer creditScore;
        @Size(max = 50, message = "调整原因最多 50 字")
        private String reason;
    }
}
