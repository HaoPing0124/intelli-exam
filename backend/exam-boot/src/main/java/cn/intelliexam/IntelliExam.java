package cn.intelliexam;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@EnableScheduling
@SpringBootApplication
public class IntelliExam {
    public static void main(String[] args) {
        SpringApplication.run(IntelliExam.class, args);
    }
}
