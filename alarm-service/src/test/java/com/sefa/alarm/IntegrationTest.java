package com.sefa.alarm;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@SpringBootTest(properties = {
                "spring.kafka.consumer.auto-offset-reset=earliest",
                "spring.testcontainers.beans.startup=parallel"
})

@Import(TestcontainersConfiguration.class)
public @interface IntegrationTest {
}
