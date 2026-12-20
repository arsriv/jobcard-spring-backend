package com.jobcard.management;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.data.mongodb.config.EnableMongoAuditing;

@org.springframework.scheduling.annotation.EnableScheduling
@SpringBootApplication
@EnableMongoAuditing
public class JobCardManagementApplication {

    public static void main(String[] args) {
        SpringApplication.run(JobCardManagementApplication.class, args);
    }
}
