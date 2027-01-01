package com.wcc.server;

import com.wcc.server.config.properties.JwtProperties;
import com.wcc.server.config.properties.ResumePlusProperties;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

@SpringBootApplication
@EnableConfigurationProperties({JwtProperties.class, ResumePlusProperties.class,
        com.wcc.server.config.properties.AiServiceProperties.class,
        com.wcc.server.config.properties.AiCryptoProperties.class})
@MapperScan("com.wcc.server.mapper")
public class ServerApplication {

    public static void main(String[] args) {
        SpringApplication.run(ServerApplication.class, args);
        System.out.println("启动成功 —— ResumePlus 后端服务");
    }

}
