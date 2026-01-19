package top.iszlxiao.partygame;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
@MapperScan("top.iszlxiao.partygame.mapper")
public class PartyGameApplication {

    public static void main(String[] args) {
        SpringApplication.run(PartyGameApplication.class, args);
    }

}
