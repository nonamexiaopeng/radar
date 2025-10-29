package com.radar.config;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.servers.Server;
import org.springdoc.core.GroupedOpenApi;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.Arrays;
@Configuration
public class SwaggerConfig {
    @Bean
    public OpenAPI radarOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("Radar Data Processing API")
                        .description("用于雷达数据解析的接口文档")
                        .version("v1.0.0")
                        .contact(new Contact()
                                .name("彭玉浛")
                                .email("1296872358@qq.com")
                                .url("https://github.com/your-radar"))
                )
                .servers(Arrays.asList(
                        new Server().url("http://localhost:8080").description("Local environment")
                )
                );
                 }

}
// TODO 将该类注释掉