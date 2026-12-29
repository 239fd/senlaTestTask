package by.senla.senlatest;

import org.springframework.boot.SpringApplication;

public class TestSenlaTestApplication {

    public static void main(String[] args) {
        SpringApplication.from(SenlaTestApplication::main).with(TestcontainersConfiguration.class).run(args);
    }

}
