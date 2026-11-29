package com.workaround.platform.gateway;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** 진입점. 빈 구성은 {@link PlatformApiController} 의 생성자 주입(@Value)이 맡는다. */
@SpringBootApplication
public class PlatformGatewayApplication {
  public static void main(String[] args) {
    SpringApplication.run(PlatformGatewayApplication.class, args);
  }
}
