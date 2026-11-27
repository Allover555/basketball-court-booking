package com.court.config;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * 生产部署时前端打包进 resources/static，由后端一并提供。
 * 前端使用 history 路由，刷新 /courts/1 这类地址时转发到 index.html。
 */
@Controller
public class SpaController {
    @GetMapping({"/", "/{a:(?!api$)[^\\.]*}", "/{a:(?!api$)[^\\.]*}/{b:[^\\.]*}", "/{a:(?!api$)[^\\.]*}/{b:[^\\.]*}/{c:[^\\.]*}"})
    public String forward() {
        return "forward:/index.html";
    }
}
