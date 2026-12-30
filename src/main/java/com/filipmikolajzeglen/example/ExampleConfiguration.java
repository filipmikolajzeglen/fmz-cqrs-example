package com.filipmikolajzeglen.example;

import com.filipmikolajzeglen.cqrs.spring.EnableCqrs;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
@EnableAutoConfiguration
@ComponentScan
@EnableCqrs
public class ExampleConfiguration
{
}
