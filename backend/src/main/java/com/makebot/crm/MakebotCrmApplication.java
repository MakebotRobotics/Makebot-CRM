package com.makebot.crm;

import java.util.TimeZone;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class MakebotCrmApplication {

    public static void main(String[] args) {
        // Must run before the database connection is opened.
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
        SpringApplication.run(MakebotCrmApplication.class, args);
    }
}