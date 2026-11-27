package com.court;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
@MapperScan("com.court.mapper")
public class CourtApplication {
    public static void main(String[] args) {
        SpringApplication.run(CourtApplication.class, args);
    }
}
